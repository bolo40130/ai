package com.personalassistant.ai

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bounded, in-memory mono PCM capture for the offline ASR pipeline.
 * No audio file is written. Samples are normalized to Float [-1, 1] at 16 kHz.
 */
class OfflineAsrRecorder(
    private val sampleRate: Int = SAMPLE_RATE,
    private val maxDurationSeconds: Int = MAX_DURATION_SECONDS,
    private val vadDetectorFactory: (() -> TenVadDetector?)? = null,
    private val audioSessionFactory: ((() -> Unit) -> VoiceAudioSession)? = null,
    /**
     * Optional runtime microphone-permission guard. Production callers already
     * verify RECORD_AUDIO before [start]; this also protects future call paths.
     */
    private val hasRecordPermission: (() -> Boolean)? = null
) : AutoCloseable {
    private val recording = AtomicBoolean(false)
    // Shared by focus-loss, manual-stop, and Activity-lifecycle cancellation.
    private val captureStartGate = AudioCaptureStartGate()
    // Remains true until native capture resources and the terminal callback are finished.
    private val captureActive = AtomicBoolean(false)
    @Volatile private var audioRecord: AudioRecord? = null
    @Volatile private var worker: Thread? = null

    init {
        require(sampleRate == SAMPLE_RATE) { "Whisper input must be 16 kHz" }
        require(maxDurationSeconds in 1..MAX_DURATION_SECONDS)
    }

    fun isRecording(): Boolean = recording.get()

    /** True through capture teardown and delivery of its terminal callback. */
    fun isCaptureActive(): Boolean = captureActive.get()

    @Suppress("MissingPermission") // 调用方 MainActivity 在启动前已校验 RECORD_AUDIO；方法内另有运行时兜底检查。
    @Synchronized
    fun start(
        onComplete: (FloatArray) -> Unit,
        onError: (String) -> Unit,
        onAutoStop: () -> Unit = {},
        onCaptureReleased: () -> Unit = {}
    ) {
        if (!captureActive.compareAndSet(false, true)) {
            onError("上一段录音仍在结束，请稍候再试。")
            return
        }
        recording.set(true)
        try {
            if (hasRecordPermission != null && !hasRecordPermission.invoke()) {
                throw SecurityException("未获得麦克风权限，请在系统设置中允许录音后重试。")
            }
            val minBufferBytes = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            check(minBufferBytes > 0) { "设备不支持 16 kHz 单声道录音" }
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBufferBytes * 2, sampleRate)
            )
            check(recorder.state == AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                "麦克风初始化失败"
            }
            audioRecord = recorder
            val captureThread = Thread {
                val maxSamples = sampleRate * maxDurationSeconds
                // Grow a compact PCM16 buffer only as needed. Most utterances are
                // much shorter than 90 seconds, so avoid reserving the full FloatArray.
                var pcmSamples = ShortArray(minOf(maxSamples, sampleRate * INITIAL_BUFFER_SECONDS))
                val shortBuffer = ShortArray(maxOf(2048, minBufferBytes / 2))
                var written = 0
                var captured: FloatArray? = null
                var failureMessage: String? = null
                var endedBySilence = false
                var vadDetector: TenVadDetector? = null
                var audioSession: VoiceAudioSession? = null
                val endpointDetector = SpeechTurnDetector(sampleRate = sampleRate)
                val vadHop = ShortArray(TenVadDetector.HOP_SIZE)
                var vadHopCount = 0
                try {
                    // TEN VAD runs locally on 16 ms hops. If its small native
                    // library cannot be loaded, fall back to a conservative RMS gate.
                    vadDetector = runCatching { vadDetectorFactory?.invoke() }.getOrNull()
                    if (!recording.get()) throw InterruptedException("录音已取消。")
                    if (audioSessionFactory != null) {
                        audioSession = audioSessionFactory.invoke {
                            captureStartGate.cancel {
                                recording.set(false)
                                runCatching { recorder.stop() }
                            }
                        }
                        check(audioSession.acquire()) {
                            "无法获取语音录音音频焦点，请关闭其他通话或录音应用后重试。"
                        }
                        audioSession.attachEffects(recorder.audioSessionId)
                    }
                    // Focus can be revoked between acquire() and startRecording().
                    // Re-check the capture flag so that a revoked session never
                    // starts the microphone after its stop callback has already run.
                    val started = captureStartGate.startIfActive(
                        isActive = { recording.get() },
                        startCapture = { recorder.startRecording() }
                    )
                    if (!started) throw InterruptedException("录音已取消。")
                    while (recording.get() && written < maxSamples) {
                        val count = recorder.read(shortBuffer, 0, shortBuffer.size, AudioRecord.READ_BLOCKING)
                        if (count > 0) {
                            val accepted = minOf(count, maxSamples - written)
                            val required = written + accepted
                            if (required > pcmSamples.size) {
                                val grown = minOf(maxSamples, maxOf(required, pcmSamples.size * 2))
                                val expanded = pcmSamples.copyOf(grown)
                                pcmSamples.fill(0)
                                pcmSamples = expanded
                            }
                            System.arraycopy(shortBuffer, 0, pcmSamples, written, accepted)
                            written = required
                            var sampleIndex = 0
                            while (sampleIndex < accepted) {
                                val take = minOf(vadHop.size - vadHopCount, accepted - sampleIndex)
                                System.arraycopy(shortBuffer, sampleIndex, vadHop, vadHopCount, take)
                                vadHopCount += take
                                sampleIndex += take
                                if (vadHopCount == vadHop.size) {
                                    val voiced = vadDetector?.let { detector ->
                                        runCatching { detector.probability(vadHop) >= TenVadDetector.DEFAULT_THRESHOLD }
                                            .getOrDefault(VoiceEnergyGate.isVoiced(vadHop))
                                    } ?: VoiceEnergyGate.isVoiced(vadHop)
                                    if (endpointDetector.accept(voiced, vadHop.size)) {
                                        endedBySilence = true
                                        recording.set(false)
                                        break
                                    }
                                    vadHop.fill(0)
                                    vadHopCount = 0
                                }
                            }
                            if (endedBySilence) break
                        } else if (count < 0) {
                            if (recording.get()) throw IllegalStateException("麦克风读取失败：$count")
                            break
                        }
                    }
                    recording.set(false)
                    if (endedBySilence) onAutoStop()
                    if (written < sampleRate / 2) {
                        failureMessage = "录音太短，请至少说话半秒。"
                    } else {
                        captured = Pcm16Normalizer.toFloatArray(pcmSamples, written)
                    }
                } catch (error: Exception) {
                    if (recording.get()) failureMessage = error.message ?: "录音失败"
                    else if (written >= sampleRate / 2) {
                        captured = Pcm16Normalizer.toFloatArray(pcmSamples, written)
                    } else failureMessage = "录音已取消。"
                } finally {
                    recording.set(false)
                    // The normalized FloatArray is an independent copy. Clear the
                    // temporary PCM16 capture buffers as soon as conversion ends.
                    pcmSamples.fill(0)
                    shortBuffer.fill(0)
                    vadHop.fill(0)
                    runCatching { vadDetector?.close() }
                    runCatching { audioSession?.close() }
                    runCatching { recorder.release() }
                    if (audioRecord === recorder) audioRecord = null
                }
                // Invoke exactly one terminal callback, after the microphone is released.
                // If delivery itself fails, wipe the normalized PCM copy as well; the
                // capture buffers above have already been cleared at this point.
                try {
                    val completedSamples = captured
                    try {
                        if (completedSamples != null) {
                            onComplete(completedSamples)
                        } else {
                            onError(failureMessage ?: "录音失败")
                        }
                    } catch (callbackError: Exception) {
                        completedSamples?.fill(0.0f)
                        if (completedSamples != null) {
                            runCatching {
                                onError("无法交付识别音频：" + (callbackError.message ?: "回调失败"))
                            }
                        }
                    }
                } finally {
                    captureActive.set(false)
                    if (worker === Thread.currentThread()) worker = null
                    runCatching { onCaptureReleased() }
                }
            }.apply {
                name = "PersonalAI-OfflineASR-Capture"
            }
            // Publish the worker reference before start(); otherwise a very short
            // capture could finish and clear worker before this assignment occurs.
            worker = captureThread
            captureThread.start()
        } catch (error: Exception) {
            recording.set(false)
            worker = null
            audioRecord?.let { runCatching { it.release() } }
            audioRecord = null
            captureActive.set(false)
            onError(error.message ?: "无法启动录音")
            runCatching { onCaptureReleased() }
        }
    }

    @Synchronized
    fun stop() {
        // Serialize every stop path with startRecording(), including manual stop
        // and Activity backgrounding, not only asynchronous audio-focus loss.
        captureStartGate.cancel {
            if (recording.getAndSet(false)) {
                audioRecord?.let { recorder -> runCatching { recorder.stop() } }
            }
        }
    }

    override fun close() {
        stop()
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val MAX_DURATION_SECONDS = 90
        private const val INITIAL_BUFFER_SECONDS = 5
    }
}
