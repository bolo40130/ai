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
    private val maxDurationSeconds: Int = MAX_DURATION_SECONDS
) : AutoCloseable {
    private val recording = AtomicBoolean(false)
    @Volatile private var audioRecord: AudioRecord? = null
    @Volatile private var worker: Thread? = null

    init {
        require(sampleRate == SAMPLE_RATE) { "Whisper input must be 16 kHz" }
        require(maxDurationSeconds in 1..MAX_DURATION_SECONDS)
    }

    fun isRecording(): Boolean = recording.get()

    @Synchronized
    fun start(
        onComplete: (FloatArray) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!recording.compareAndSet(false, true)) {
            onError("语音录音已经在进行中。")
            return
        }
        try {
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
            worker = Thread {
                val maxSamples = sampleRate * maxDurationSeconds
                val samples = FloatArray(maxSamples)
                val shortBuffer = ShortArray(maxOf(2048, minBufferBytes / 2))
                var written = 0
                try {
                    recorder.startRecording()
                    while (recording.get() && written < maxSamples) {
                        val count = recorder.read(shortBuffer, 0, shortBuffer.size, AudioRecord.READ_BLOCKING)
                        if (count > 0) {
                            val accepted = minOf(count, maxSamples - written)
                            for (index in 0 until accepted) {
                                samples[written + index] = shortBuffer[index] / 32768.0f
                            }
                            written += accepted
                        } else if (count < 0) {
                            if (recording.get()) throw IllegalStateException("麦克风读取失败：$count")
                            break
                        }
                    }
                    recording.set(false)
                    if (written < sampleRate / 2) {
                        throw IllegalStateException("录音太短，请至少说话半秒。")
                    }
                    onComplete(samples.copyOf(written))
                } catch (error: Exception) {
                    if (recording.get()) onError(error.message ?: "录音失败")
                    else if (written >= sampleRate / 2) onComplete(samples.copyOf(written))
                    else onError("录音已取消。")
                } finally {
                    recording.set(false)
                    runCatching { recorder.release() }
                    if (audioRecord === recorder) audioRecord = null
                }
            }.apply {
                name = "PersonalAI-OfflineASR-Capture"
                start()
            }
        } catch (error: Exception) {
            recording.set(false)
            audioRecord?.let { runCatching { it.release() } }
            audioRecord = null
            onError(error.message ?: "无法启动录音")
        }
    }

    @Synchronized
    fun stop() {
        if (!recording.getAndSet(false)) return
        audioRecord?.let { recorder -> runCatching { recorder.stop() } }
    }

    override fun close() {
        stop()
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val MAX_DURATION_SECONDS = 90
    }
}
