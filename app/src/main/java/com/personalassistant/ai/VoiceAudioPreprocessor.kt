package com.personalassistant.ai

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

/**
 * Decodes audio locally, scores 20 ms PCM frames, and writes only the best
 * continuous <=60 s reference segment as mono signed PCM16 at 16 kHz or 44.1 kHz.
 * TEN VAD uses a separate 16-kHz stream; MECT-B2 uses its model-resident 44.1-kHz
 * resampler unless the imported source is already 16 kHz.
 *
 * This is lightweight energy/VAD-style screening, not neural speech recognition
 * or source separation. It cannot reliably distinguish speech from music.
 */

/**
 * Streaming windowed-sinc resampler for mono PCM16.
 *
 * The 64-tap Blackman-windowed low-pass filter removes content above the
 * destination Nyquist frequency before decimation. Input is consumed
 * sequentially and retained in a fixed-size ring buffer.
 */
internal class StreamingPcm16Resampler(
    private val sourceSampleCount: Long,
    private val sourceSampleRate: Int,
    private val targetSampleRate: Int,
    private val readSourceSample: () -> Int
) {
    val outputSampleCount: Long =
        if (sourceSampleCount <= 0L || sourceSampleRate <= 0 || targetSampleRate <= 0) 0L
        else ceil(sourceSampleCount.toDouble() * targetSampleRate / sourceSampleRate).toLong()

    private val identity = sourceSampleRate == targetSampleRate
    private val taps = 64
    private val left = taps / 2 - 1
    private val right = taps - left - 1
    private val phases = 1024
    private val ring = ShortArray(taps)
    private val coefficients = if (identity) emptyArray() else buildCoefficients()
    private var nextInputIndex = 0L
    private var nextOutputIndex = 0L
    private var lastSample = 0

    init {
        require(sourceSampleCount >= 0L) { "源音频采样数量无效。" }
        require(sourceSampleRate > 0 && targetSampleRate > 0) { "音频采样率无效。" }
    }

    fun read(destination: ShortArray, offset: Int, length: Int): Int {
        require(offset >= 0 && length >= 0 && offset <= destination.size - length)
        val count = min(length.toLong(), outputSampleCount - nextOutputIndex).toInt()
        if (count <= 0) return 0

        if (identity) {
            repeat(count) { index ->
                destination[offset + index] = readNextInputSample().toShort()
                nextOutputIndex++
            }
            return count
        }

        repeat(count) { outputOffset ->
            val position = nextOutputIndex.toDouble() * sourceSampleRate / targetSampleRate
            val center = floor(position).toLong()
            val phase = (((position - center) * phases).toInt()).coerceIn(0, phases - 1)
            val requiredInput = (center + right).coerceAtMost(sourceSampleCount - 1L)
            ensureInputThrough(requiredInput)

            var sum = 0.0
            val phaseCoefficients = coefficients[phase]
            for (tap in 0 until taps) {
                val sourceIndex = (center + tap - left).coerceIn(0L, sourceSampleCount - 1L)
                sum += sampleAt(sourceIndex) * phaseCoefficients[tap]
            }
            destination[offset + outputOffset] = sum.roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            nextOutputIndex++
        }
        return count
    }

    private fun readNextInputSample(): Int {
        val sample = readSourceSample().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        ring[(nextInputIndex % taps).toInt()] = sample.toShort()
        lastSample = sample
        nextInputIndex++
        return sample
    }

    private fun ensureInputThrough(index: Long) {
        while (nextInputIndex <= index && nextInputIndex < sourceSampleCount) {
            readNextInputSample()
        }
    }

    private fun sampleAt(index: Long): Int {
        if (index >= sourceSampleCount - 1L && nextInputIndex >= sourceSampleCount) return lastSample
        if (index < nextInputIndex - taps || index >= nextInputIndex) {
            throw IllegalStateException("Resampler input window moved outside its ring buffer.")
        }
        return ring[(index % taps).toInt()].toInt()
    }

    private fun buildCoefficients(): Array<DoubleArray> {
        val ratio = min(1.0, targetSampleRate.toDouble() / sourceSampleRate)
        val cutoff = 0.5 * ratio * 0.94
        return Array(phases) { phase ->
            val fraction = phase.toDouble() / phases
            val row = DoubleArray(taps)
            var total = 0.0
            for (tap in 0 until taps) {
                val distance = tap - left - fraction
                val normalizedDistance = distance / (taps / 2.0)
                val window = if (kotlin.math.abs(normalizedDistance) >= 1.0) 0.0 else {
                    0.42 + 0.5 * cos(PI * normalizedDistance) +
                        0.08 * cos(2.0 * PI * normalizedDistance)
                }
                val argument = 2.0 * cutoff * distance
                val sinc = if (kotlin.math.abs(argument) < 1e-12) 1.0
                    else sin(PI * argument) / (PI * argument)
                val coefficient = 2.0 * cutoff * sinc * window
                row[tap] = coefficient
                total += coefficient
            }
            if (kotlin.math.abs(total) > 1e-12) {
                for (tap in row.indices) row[tap] /= total
            }
            row
        }
    }
}

object VoiceAudioPreprocessor {
    const val TARGET_SAMPLE_RATE = 16_000 // TEN VAD input rate
    const val SPEAKER_ENCODER_SAMPLE_RATE = 44_100 // MECT-B2's model-matched resampling input
    const val MAX_REFERENCE_SECONDS = 60
    private const val FRAME_MILLIS = 20
    private const val MIN_VOICED_SECONDS = 15.0
    private const val MIN_VOICED_RATIO = 0.30
    private const val MAX_CLIPPING_RATIO = 0.02
    private const val MAX_DECODED_PCM_BYTES = 128L * 1024L * 1024L
    private const val MAX_SOURCE_DURATION_SECONDS = 5L * 60L
    private const val MAX_DECODER_IDLE_NANOS = 60_000_000_000L

    data class AnalysisResult(
        val outputDurationMs: Long,
        val preparedSampleRate: Int,
        val selectedStartSeconds: Int,
        val selectedDurationSeconds: Int,
        val voicedRatio: Double,
        val averageRmsDbfs: Double,
        val peakDbfs: Double,
        val clippingRatio: Double,
        val estimatedNoiseDbfs: Double,
        val vadEngine: String,
        val elapsedMs: Long,
        val decodedDurationMs: Long
    )

    private data class Frame(
        val rms: Double,
        val peak: Int,
        val clippedSamples: Int,
        val sampleCount: Int
    )

    fun prepare(source: File, target: File, context: Context): AnalysisResult {
        val startedAtNanos = System.nanoTime()
        require(source.isFile && source.length() > 0L) { "找不到原始音频文件。" }
        target.parentFile?.mkdirs()
        val rawMono = File(target.parentFile, "voice_decode_mono.tmp")
        try {
            val decoded = decodeToMonoPcm16(source, rawMono)
            require(decoded.first > 0 && decoded.second > 0L) { "音频中没有可解码的声音数据。" }
            val (sampleRate, sampleCount) = decoded
            require(sampleCount <= Int.MAX_VALUE.toLong()) { "音频解码后的采样数量过大。" }

            val frameSamples = max(1, sampleRate * FRAME_MILLIS / 1000)
            val frames = analyzeFrames(rawMono, sampleCount, frameSamples)
            require(frames.isNotEmpty()) { "没有可分析的音频帧。" }
            val sortedRms = frames.map { it.rms }.sorted()
            val noiseFloor = sortedRms[(sortedRms.size * 0.20).toInt().coerceIn(0, sortedRms.lastIndex)]
            val voiceThreshold = max(0.006, noiseFloor * 2.5)
            val energyVoiced = BooleanArray(frames.size) { index ->
                frames[index].rms >= voiceThreshold && frames[index].peak >= 500
            }
            val detector = TenVadDetector.createOrNull(context)
            val vadVoiced = if (detector != null) {
                try {
                    detectVadFrames(rawMono, sampleRate, sampleCount, frameSamples, frames.size, detector)
                } catch (_: Exception) {
                    null
                } finally {
                    detector.close()
                }
            } else null
            val voiced = vadVoiced ?: energyVoiced
            val vadEngine = if (vadVoiced != null) "TEN VAD" else "能量检测（离线备用）"

            val windowFrames = min(
                frames.size,
                ceil(MAX_REFERENCE_SECONDS * 1000.0 / FRAME_MILLIS).toInt()
            )
            val stepFrames = max(1, 1000 / FRAME_MILLIS)
            var bestStart = 0
            var bestScore = Double.NEGATIVE_INFINITY
            var bestVoicedRatio = 0.0
            var bestRms = 0.0
            var bestPeak = 0
            var bestClipping = 0.0

            var start = 0
            while (start + windowFrames <= frames.size || (frames.size <= windowFrames && start == 0)) {
                val end = min(frames.size, start + windowFrames)
                var voicedFrames = 0
                var energy = 0.0
                var clipped = 0L
                var samples = 0L
                var peak = 0
                for (index in start until end) {
                    val frame = frames[index]
                    if (voiced[index]) voicedFrames++
                    energy += frame.rms * frame.rms * frame.sampleCount
                    clipped += frame.clippedSamples.toLong()
                    samples += frame.sampleCount.toLong()
                    peak = max(peak, frame.peak)
                }
                val ratio = if (end > start) voicedFrames.toDouble() / (end - start) else 0.0
                val rms = if (samples > 0L) sqrt(energy / samples) else 0.0
                val clipping = if (samples > 0L) clipped.toDouble() / samples else 0.0
                val rmsDb = toDbfs(rms)
                val score = ratio - clipping * 5.0 + (rmsDb.coerceIn(-45.0, -8.0) + 45.0) / 100.0
                if (score > bestScore) {
                    bestScore = score
                    bestStart = start
                    bestVoicedRatio = ratio
                    bestRms = rms
                    bestPeak = peak
                    bestClipping = clipping
                }
                if (frames.size <= windowFrames || start + windowFrames >= frames.size) break
                start += stepFrames
            }

            val selectedStartFrame = bestStart
            val selectedEndFrame = min(frames.size, selectedStartFrame + windowFrames)
            val selectedFrameCount = selectedEndFrame - selectedStartFrame
            val selectedSampleStart = min(sampleCount, selectedStartFrame.toLong() * frameSamples)
            val selectedSampleEnd = min(sampleCount, selectedEndFrame.toLong() * frameSamples)
            val selectedSamples = selectedSampleEnd - selectedSampleStart
            val voicedSeconds = bestVoicedRatio * selectedFrameCount * FRAME_MILLIS / 1000.0
            val rmsDbfs = toDbfs(bestRms)
            val peakDbfs = toDbfs(bestPeak / 32768.0)
            val noiseDbfs = toDbfs(noiseFloor)

            validateSelectedWindowQuality(
                voicedSeconds = voicedSeconds,
                voicedRatio = bestVoicedRatio,
                clippingRatio = bestClipping,
                averageRmsDbfs = rmsDbfs
            )

            val preparedSampleRate = speakerEncoderInputSampleRate(sampleRate)
            val outputFrames = min(
                MAX_REFERENCE_SECONDS * preparedSampleRate,
                ceil(selectedSamples.toDouble() * preparedSampleRate / sampleRate).toInt()
            )
            require(outputFrames >= preparedSampleRate) { "筛选后的音频不足 1 秒。" }
            Pcm16StreamReader(FileInputStream(rawMono)).use { input ->
                require(rawMono.length() % 2L == 0L && rawMono.length() / 2L == sampleCount) {
                    "临时音频数据不完整。"
                }
                input.skipSamples(selectedSampleStart)
                BufferedOutputStream(FileOutputStream(target)).use { output ->
                    writeWavHeader(output, outputFrames, preparedSampleRate)
                    writeResampledPcm16(
                        input = input,
                        output = output,
                        sourceSampleCount = selectedSamples,
                        outputFrames = outputFrames,
                        sourceSampleRate = sampleRate,
                        targetSampleRate = preparedSampleRate
                    )
                }
            }
            val durationMs = outputFrames.toLong() * 1000L / preparedSampleRate
            return AnalysisResult(
                outputDurationMs = durationMs,
                preparedSampleRate = preparedSampleRate,
                selectedStartSeconds = (selectedSampleStart / sampleRate.toLong().coerceAtLeast(1L)).toInt(),
                selectedDurationSeconds = (durationMs / 1000L).toInt(),
                voicedRatio = bestVoicedRatio,
                averageRmsDbfs = rmsDbfs,
                peakDbfs = peakDbfs,
                clippingRatio = bestClipping,
                estimatedNoiseDbfs = noiseDbfs,
                vadEngine = vadEngine,
                elapsedMs = (System.nanoTime() - startedAtNanos) / 1_000_000L,
                decodedDurationMs = sampleCount * 1000L / sampleRate
            )
        } finally {
            rawMono.delete()
        }
    }

    /**
     * Resamples the decoded mono PCM stream to 16 kHz and runs TEN VAD in
     * 256-sample (16 ms) hops. Decisions are aggregated back onto the existing
     * 20 ms analysis grid so candidate-window scoring remains continuous.
     */
    private fun detectVadFrames(
        raw: File,
        sampleRate: Int,
        sampleCount: Long,
        frameSamples: Int,
        frameCount: Int,
        detector: TenVadDetector
    ): BooleanArray {
        require(sampleCount > 0L) { "音频没有可分析的采样。" }
        val aggregator = VadFrameAggregator(
            frameCount = frameCount,
            sourceSampleRate = sampleRate,
            sourceFrameSamples = frameSamples
        )
        val hop = ShortArray(TenVadDetector.HOP_SIZE)
        try {
            Pcm16StreamReader(FileInputStream(raw)).use { input ->
                val resampler = StreamingPcm16Resampler(
                    sourceSampleCount = sampleCount,
                    sourceSampleRate = sampleRate,
                    targetSampleRate = TARGET_SAMPLE_RATE,
                    readSourceSample = { input.readShort() }
                )
                var targetOffset = 0
                while (targetOffset + hop.size <= resampler.outputSampleCount) {
                    val read = resampler.read(hop, 0, hop.size)
                    if (read != hop.size) break
                    val probability = detector.probability(hop)
                    aggregator.addHop(
                        targetStartSample = targetOffset,
                        hopSize = hop.size,
                        voiced = probability >= TenVadDetector.DEFAULT_THRESHOLD
                    )
                    targetOffset += hop.size
                }
            }
        } finally {
            hop.fill(0)
        }
        return aggregator.toBooleanArray(minimumVoicedRatio = 0.5)
    }

    /**
     * Resample the selected encoder-reference window with a bounded ring buffer.
     * This avoids retaining up to a minute of source PCM in a second full array.
     */
    private fun writeResampledPcm16(
        input: Pcm16StreamReader,
        output: BufferedOutputStream,
        sourceSampleCount: Long,
        outputFrames: Int,
        sourceSampleRate: Int,
        targetSampleRate: Int
    ) {
        require(sourceSampleCount > 0L && outputFrames > 0)
        val resampler = StreamingPcm16Resampler(
            sourceSampleCount = sourceSampleCount,
            sourceSampleRate = sourceSampleRate,
            targetSampleRate = targetSampleRate,
            readSourceSample = { input.readShort() }
        )
        require(resampler.outputSampleCount == outputFrames.toLong()) {
            "重采样输出长度与 WAV 头不一致。"
        }
        val buffer = ShortArray(4096)
        var writtenSamples = 0L
        try {
            while (true) {
                val count = resampler.read(buffer, 0, buffer.size)
                if (count == 0) break
                for (index in 0 until count) {
                    val pcm = buffer[index].toInt()
                    output.write(pcm and 0xff)
                    output.write((pcm shr 8) and 0xff)
                }
                writtenSamples += count
            }
        } finally {
            buffer.fill(0)
        }
        check(writtenSamples == outputFrames.toLong()) { "重采样音频长度不完整。" }
    }

    private fun analyzeFrames(raw: File, sampleCount: Long, frameSamples: Int): List<Frame> {
        val estimatedFrames = ((sampleCount + frameSamples - 1L) / frameSamples)
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val result = ArrayList<Frame>(estimatedFrames)
        Pcm16StreamReader(FileInputStream(raw)).use { input ->
            var remaining = sampleCount
            while (remaining > 0L) {
                val count = min(frameSamples.toLong(), remaining).toInt()
                var sumSquares = 0.0
                var peak = 0
                var clipped = 0
                repeat(count) {
                    val sample = input.readShort()
                    val absolute = kotlin.math.abs(sample)
                    peak = max(peak, absolute)
                    if (absolute >= 32760) clipped++
                    val normalized = sample / 32768.0
                    sumSquares += normalized * normalized
                }
                result.add(Frame(sqrt(sumSquares / count), peak, clipped, count))
                remaining -= count
            }
        }
        return result
    }

    private fun toDbfs(value: Double): Double =
        if (value <= 0.0000001) -140.0 else 20.0 * ln(value) / ln(10.0)

    private fun decodeToMonoPcm16(source: File, rawOutput: File): Pair<Int, Long> {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var sampleRate = 0
        var channelCount = 0
        var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
        var totalFrames = 0L
        try {
            extractor.setDataSource(source.absolutePath)
            var audioTrack = -1
            var inputFormat: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = index
                    inputFormat = format
                    break
                }
            }
            require(audioTrack >= 0 && inputFormat != null) { "文件中没有可识别的音轨。" }
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            extractor.selectTrack(audioTrack)
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()
            BufferedOutputStream(FileOutputStream(rawOutput)).use { output ->
                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                var lastProgressAtNanos = System.nanoTime()
                fun markDecoderProgress() {
                    lastProgressAtNanos = System.nanoTime()
                }
                fun ensureDecoderProgress() {
                    check(System.nanoTime() - lastProgressAtNanos <= MAX_DECODER_IDLE_NANOS) {
                        "音频解码连续 60 秒没有进展，已安全停止。请尝试转换音频格式后重试。"
                    }
                }
                while (!outputDone) {
                    if (!inputDone) {
                        val inputIndex = decoder.dequeueInputBuffer(10_000)
                        if (inputIndex >= 0) {
                            val inputBuffer = decoder.getInputBuffer(inputIndex)
                                ?: throw IllegalStateException("无法读取解码输入缓冲区。")
                            inputBuffer.clear()
                            val size = extractor.readSampleData(inputBuffer, 0)
                            if (size < 0) {
                                decoder.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                                markDecoderProgress()
                            } else {
                                decoder.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                                markDecoderProgress()
                            }
                        }
                    }
                    when (val outputIndex = decoder.dequeueOutputBuffer(info, 10_000)) {
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            markDecoderProgress()
                            val format = decoder.outputFormat
                            sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            pcmEncoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING))
                                format.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                        }
                        MediaCodec.INFO_TRY_AGAIN_LATER -> ensureDecoderProgress()
                        else -> if (outputIndex >= 0) {
                            val buffer = decoder.getOutputBuffer(outputIndex)
                            if (buffer != null && info.size > 0 &&
                                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                            ) {
                                if (sampleRate <= 0 || channelCount <= 0) {
                                    val format = decoder.outputFormat
                                    sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                    channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                    pcmEncoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING))
                                        format.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                                }
                                buffer.position(info.offset)
                                buffer.limit(info.offset + info.size)
                                val pcm = buffer.slice().order(ByteOrder.LITTLE_ENDIAN)
                                require(sampleRate > 0 && channelCount > 0) { "解码器返回了无效的采样率或声道数。" }
                                val bytesPerSample = pcmBytesPerSample(pcmEncoding)
                                val frameBytes = Math.multiplyExact(channelCount, bytesPerSample)
                                require(pcm.remaining() % frameBytes == 0) {
                                    "解码器返回了不完整的 PCM 音频帧。"
                                }
                                val framesInBuffer = pcm.remaining() / frameBytes
                                val maxFrames = maximumDecodedFrames(sampleRate)
                                require(totalFrames + framesInBuffer.toLong() <= maxFrames) {
                                    "解码后的音频超过 5 分钟或 128 MB 安全上限。"
                                }
                                totalFrames += writeDownmixedPcm16(pcm, channelCount, pcmEncoding, output)
                                markDecoderProgress()
                            }
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputDone = true
                                markDecoderProgress()
                            }
                            decoder.releaseOutputBuffer(outputIndex, false)
                        }
                    }
                    ensureDecoderProgress()
                }
            }
            require(sampleRate > 0 && totalFrames > 0L) { "无法从该音频格式解码出有效声音。" }
            return sampleRate to totalFrames
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            extractor.release()
        }
    }

    internal fun pcmBytesPerSample(encoding: Int): Int = when (encoding) {
        AudioFormat.ENCODING_PCM_FLOAT -> 4
        AudioFormat.ENCODING_PCM_8BIT -> 1
        AudioFormat.ENCODING_PCM_16BIT -> 2
        else -> throw IllegalArgumentException("解码器返回了暂不支持的 PCM 位深。")
    }

    /**
     * Applies the existing sample-acceptance thresholds independently of MediaCodec,
     * so quality-gate boundaries can be regression-tested on the JVM.
     */
    internal fun validateSelectedWindowQuality(
        voicedSeconds: Double,
        voicedRatio: Double,
        clippingRatio: Double,
        averageRmsDbfs: Double
    ) {
        require(voicedSeconds.isFinite() && voicedRatio.isFinite() &&
            clippingRatio.isFinite() && averageRmsDbfs.isFinite()
        ) { "音频质量分析结果无效，请更换音频后重试。" }
        require(voicedSeconds >= MIN_VOICED_SECONDS) {
            "清晰人声不足：检测到约 ${"%.1f".format(voicedSeconds)} 秒有效语音。请更换为更长、连续朗读的人声音频（建议至少 30 秒）。"
        }
        require(voicedRatio in MIN_VOICED_RATIO..1.0) {
            "人声比例偏低（${"%.0f".format(voicedRatio * 100)}%）。请更换为人声占比更高、没有背景音乐和明显环境声的音频。"
        }
        require(clippingRatio in 0.0..MAX_CLIPPING_RATIO) {
            "录音削波/爆音过多（${"%.1f".format(clippingRatio * 100)}%）。请更换为音量更合适、没有明显爆音的人声音频。"
        }
        require(averageRmsDbfs in -45.0..-6.0) {
            "录音音量不合适（平均音量 ${"%.1f".format(averageRmsDbfs)} dBFS）。请更换为在安静环境中录制、音量合适且清晰的人声音频。"
        }
    }

    internal fun maximumDecodedFrames(sampleRate: Int): Long {
        require(sampleRate > 0) { "音频采样率无效。" }
        return min(
            sampleRate.toLong() * MAX_SOURCE_DURATION_SECONDS,
            MAX_DECODED_PCM_BYTES / 2L
        )
    }

    internal fun writeDownmixedPcm16(
        buffer: ByteBuffer, channels: Int, encoding: Int, output: OutputStream
    ): Long {
        require(channels > 0) { "音频声道数无效。" }
        val bytesPerSample = pcmBytesPerSample(encoding)
        val frameBytes = Math.multiplyExact(channels, bytesPerSample)
        require(buffer.remaining() % frameBytes == 0) { "PCM 数据未对齐到完整音频帧。" }
        val frames = buffer.remaining() / frameBytes
        repeat(frames) {
            var sum = 0.0
            repeat(channels) {
                val value = when (encoding) {
                    AudioFormat.ENCODING_PCM_FLOAT -> buffer.float.toDouble()
                    AudioFormat.ENCODING_PCM_8BIT -> ((buffer.get().toInt() and 0xff) - 128) / 128.0
                    else -> buffer.short / 32768.0
                }
                require(value.isFinite()) { "解码音频包含非有限采样值。" }
                sum += value.coerceIn(-1.0, 1.0)
            }
            val pcm = (sum / channels * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            output.write(pcm and 0xff)
            output.write((pcm shr 8) and 0xff)
        }
        return frames.toLong()
    }

    internal fun speakerEncoderInputSampleRate(sourceSampleRate: Int): Int {
        require(sourceSampleRate > 0) { "音频采样率无效。" }
        return if (sourceSampleRate == TARGET_SAMPLE_RATE) TARGET_SAMPLE_RATE else SPEAKER_ENCODER_SAMPLE_RATE
    }

    private fun writeWavHeader(output: BufferedOutputStream, frames: Int, sampleRate: Int) {
        val dataBytes = frames * 2
        output.write("RIFF".toByteArray(Charsets.US_ASCII))
        output.writeIntLE(36 + dataBytes)
        output.write("WAVEfmt ".toByteArray(Charsets.US_ASCII))
        output.writeIntLE(16)
        output.writeShortLE(1)
        output.writeShortLE(1)
        output.writeIntLE(sampleRate)
        output.writeIntLE(sampleRate * 2)
        output.writeShortLE(2)
        output.writeShortLE(16)
        output.write("data".toByteArray(Charsets.US_ASCII))
        output.writeIntLE(dataBytes)
    }

    /**
     * Buffered little-endian PCM16 reader. Avoids repeated per-byte stream calls
     * when analyzing several minutes of imported audio.
     */
    private class Pcm16StreamReader(private val input: InputStream) : Closeable {
        private val buffer = ByteArray(64 * 1024)
        private var offset = 0
        private var limit = 0

        fun readShort(): Int {
            val low = readUnsignedByte()
            val high = readUnsignedByte()
            return ((high shl 8) or low).toShort().toInt()
        }

        fun skipSamples(sampleCount: Long) {
            var remainingBytes = sampleCount * 2L
            while (remainingBytes > 0L) {
                val bufferedBytes = (limit - offset).coerceAtLeast(0).toLong()
                if (bufferedBytes > 0L) {
                    val skipped = min(remainingBytes, bufferedBytes).toInt()
                    offset += skipped
                    remainingBytes -= skipped.toLong()
                } else {
                    val skipped = input.skip(remainingBytes)
                    if (skipped > 0L) {
                        remainingBytes -= skipped
                    } else {
                        readUnsignedByte()
                        remainingBytes--
                    }
                }
            }
        }

        private fun readUnsignedByte(): Int {
            while (offset >= limit) {
                limit = input.read(buffer)
                offset = 0
                if (limit < 0) throw IllegalStateException("临时音频文件被截断。")
                if (limit == 0) continue
            }
            return buffer[offset++].toInt() and 0xff
        }

        override fun close() {
            buffer.fill(0)
            input.close()
        }
    }

    private fun BufferedOutputStream.writeIntLE(value: Int) {
        write(value and 0xff); write((value shr 8) and 0xff)
        write((value shr 16) and 0xff); write((value shr 24) and 0xff)
    }

    private fun BufferedOutputStream.writeShortLE(value: Int) {
        write(value and 0xff); write((value shr 8) and 0xff)
    }
}
