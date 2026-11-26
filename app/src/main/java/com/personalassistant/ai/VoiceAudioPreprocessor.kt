package com.personalassistant.ai

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Decodes a user-selected audio file with Android's platform codecs and writes
 * mono, signed 16-bit, 16 kHz PCM WAV for the ZONOS3 MECT-B2 speaker encoder.
 * The output is capped at 60 seconds. All work stays in app-private storage.
 */
object VoiceAudioPreprocessor {
    const val TARGET_SAMPLE_RATE = 16_000
    const val MAX_REFERENCE_SECONDS = 60

    fun prepare(source: File, target: File, startSeconds: Int = 0): Long {
        require(source.isFile && source.length() > 0L) { "找不到原始音频文件。" }
        require(startSeconds >= 0) { "起始时间不能小于 0。" }

        target.parentFile?.mkdirs()
        val rawMono = File(target.parentFile, "voice_decode_mono.tmp")
        try {
            val decoded = decodeToMonoPcm16(source, rawMono)
            require(decoded.first > 0 && decoded.second > 0L) { "音频中没有可解码的声音数据。" }
            val (sampleRate, sampleCount) = decoded
            val startFrame = min(sampleCount, startSeconds.toLong() * sampleRate)
            require(startFrame < sampleCount) { "起始时间超过音频长度。" }
            val available = sampleCount - startFrame
            val takeFrames = min(available, MAX_REFERENCE_SECONDS.toLong() * sampleRate)
            val outputFrames = min(
                MAX_REFERENCE_SECONDS * TARGET_SAMPLE_RATE,
                ceil(takeFrames.toDouble() * TARGET_SAMPLE_RATE / sampleRate).toInt()
            )
            require(outputFrames >= TARGET_SAMPLE_RATE) { "选中的片段不足 1 秒。" }

            DataInputStream(BufferedInputStream(FileInputStream(rawMono))).use { input ->
                val totalBytes = rawMono.length()
                require(totalBytes / 2L == sampleCount) { "临时音频数据不完整。" }
                val samples = ShortArray(sampleCount.toInt())
                for (i in samples.indices) samples[i] = input.readShortLE()

                BufferedOutputStream(FileOutputStream(target)).use { output ->
                    writeWavHeader(output, outputFrames)
                    for (outIndex in 0 until outputFrames) {
                        val sourcePosition = startFrame.toDouble() +
                            outIndex.toDouble() * sampleRate / TARGET_SAMPLE_RATE
                        val leftIndex = min(sampleCount - 1L, floor(sourcePosition).toLong()).toInt()
                        val rightIndex = min(sampleCount - 1L, leftIndex.toLong() + 1L).toInt()
                        val fraction = (sourcePosition - leftIndex).coerceIn(0.0, 1.0)
                        val value = samples[leftIndex] * (1.0 - fraction) + samples[rightIndex] * fraction
                        val pcm = value.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        output.write(pcm and 0xff)
                        output.write((pcm shr 8) and 0xff)
                    }
                }
            }
            return outputFrames.toLong() * 1000L / TARGET_SAMPLE_RATE
        } finally {
            rawMono.delete()
        }
    }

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
                var idleLoops = 0
                while (!outputDone) {
                    if (!inputDone) {
                        val inputIndex = decoder.dequeueInputBuffer(10_000)
                        if (inputIndex >= 0) {
                            val inputBuffer = decoder.getInputBuffer(inputIndex)
                                ?: throw IllegalStateException("无法读取解码输入缓冲区。")
                            inputBuffer.clear()
                            val size = extractor.readSampleData(inputBuffer, 0)
                            if (size < 0) {
                                decoder.queueInputBuffer(
                                    inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(
                                    inputIndex, 0, size, extractor.sampleTime,
                                    if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0)
                                        0 else 0
                                )
                                extractor.advance()
                            }
                        }
                    }

                    when (val outputIndex = decoder.dequeueOutputBuffer(info, 10_000)) {
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val format = decoder.outputFormat
                            sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            pcmEncoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            } else AudioFormat.ENCODING_PCM_16BIT
                        }
                        MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            idleLoops++
                            if (inputDone && idleLoops > 100) {
                                throw IllegalStateException("音频解码超时。")
                            }
                        }
                        else -> if (outputIndex >= 0) {
                            idleLoops = 0
                            val buffer = decoder.getOutputBuffer(outputIndex)
                            if (buffer != null && info.size > 0 &&
                                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                            ) {
                                if (sampleRate <= 0 || channelCount <= 0) {
                                    val format = decoder.outputFormat
                                    sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                    channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                    pcmEncoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                        format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                                    } else AudioFormat.ENCODING_PCM_16BIT
                                }
                                buffer.position(info.offset)
                                buffer.limit(info.offset + info.size)
                                totalFrames += writeDownmixedPcm16(
                                    buffer.slice().order(ByteOrder.LITTLE_ENDIAN),
                                    channelCount,
                                    pcmEncoding,
                                    output
                                )
                            }
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputDone = true
                            }
                            decoder.releaseOutputBuffer(outputIndex, false)
                        }
                    }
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

    private fun writeDownmixedPcm16(
        buffer: ByteBuffer,
        channels: Int,
        encoding: Int,
        output: BufferedOutputStream
    ): Long {
        require(channels > 0) { "音频声道数无效。" }
        val bytesPerSample = when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> 4
            AudioFormat.ENCODING_PCM_8BIT -> 1
            else -> 2
        }
        val frameBytes = channels * bytesPerSample
        val frames = buffer.remaining() / frameBytes
        repeat(frames) {
            var sum = 0.0
            repeat(channels) {
                val value = when (encoding) {
                    AudioFormat.ENCODING_PCM_FLOAT -> (buffer.float).toDouble()
                    AudioFormat.ENCODING_PCM_8BIT -> ((buffer.get().toInt() and 0xff) - 128) / 128.0
                    else -> (buffer.short / 32768.0)
                }
                sum += value.coerceIn(-1.0, 1.0)
            }
            val pcm = (sum / channels * 32767.0).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            output.write(pcm and 0xff)
            output.write((pcm shr 8) and 0xff)
        }
        return frames.toLong()
    }

    private fun writeWavHeader(output: BufferedOutputStream, frames: Int) {
        val dataBytes = frames * 2
        output.write("RIFF".toByteArray(Charsets.US_ASCII))
        output.writeIntLE(36 + dataBytes)
        output.write("WAVEfmt ".toByteArray(Charsets.US_ASCII))
        output.writeIntLE(16)
        output.writeShortLE(1)
        output.writeShortLE(1)
        output.writeIntLE(TARGET_SAMPLE_RATE)
        output.writeIntLE(TARGET_SAMPLE_RATE * 2)
        output.writeShortLE(2)
        output.writeShortLE(16)
        output.write("data".toByteArray(Charsets.US_ASCII))
        output.writeIntLE(dataBytes)
    }

    private fun DataInputStream.readShortLE(): Short {
        val low = read()
        val high = read()
        if (low < 0 || high < 0) throw IllegalStateException("临时音频文件被截断。")
        return ((high shl 8) or low).toShort()
    }

    private fun BufferedOutputStream.writeIntLE(value: Int) {
        write(value and 0xff)
        write((value shr 8) and 0xff)
        write((value shr 16) and 0xff)
        write((value shr 24) and 0xff)
    }

    private fun BufferedOutputStream.writeShortLE(value: Int) {
        write(value and 0xff)
        write((value shr 8) and 0xff)
    }
}
