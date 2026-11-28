package com.personalassistant.ai

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Records a short, private, mono 16 kHz PCM WAV reference sample.
 * The file stays in the app's private files directory.
 */
class VoiceSampleRecorder {
    private val isRecording = AtomicBoolean(false)
    @Volatile private var recorder: AudioRecord? = null
    private var worker: Thread? = null

    fun start(
        output: File,
        onComplete: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        if (isRecording.get()) {
            onError("录音已经在进行中。")
            return
        }

        try {
            output.parentFile?.mkdirs()
            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) throw IllegalStateException("设备不支持 16 kHz PCM 录音")

            val audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer * 2, SAMPLE_RATE)
            )
            if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                audioRecord.release()
                throw IllegalStateException("无法初始化麦克风录音")
            }

            recorder = audioRecord
            isRecording.set(true)
            audioRecord.startRecording()

            worker = Thread {
                var totalBytes = 0
                var audioBuffer = ByteArray(0)
                try {
                    FileOutputStream(output).use { stream ->
                        stream.write(ByteArray(HEADER_SIZE))
                        audioBuffer = ByteArray(maxOf(minBuffer, 4096))
                        val startedAt = System.currentTimeMillis()
                        while (isRecording.get()) {
                            if (System.currentTimeMillis() - startedAt >= MAX_DURATION_MS) {
                                isRecording.set(false)
                                break
                            }
                            val count = audioRecord.read(audioBuffer, 0, audioBuffer.size)
                            if (count > 0) {
                                stream.write(audioBuffer, 0, count)
                                totalBytes += count
                            } else if (count < 0) {
                                if (!isRecording.get()) break
                                throw IllegalStateException("麦克风读取失败：$count")
                            }
                        }
                        stream.flush()
                    }
                    if (totalBytes < SAMPLE_RATE * 2) {
                        output.delete()
                        throw IllegalStateException("录音太短，请至少录制 1 秒。")
                    }
                    writeWavHeader(output, totalBytes)
                    onComplete(output)
                } catch (error: Exception) {
                    output.delete()
                    onError(error.message ?: "录音失败")
                } finally {
                    isRecording.set(false)
                    audioBuffer.fill(0)
                    try { audioRecord.release() } catch (_: Exception) {}
                    if (recorder === audioRecord) recorder = null
                }
            }.apply {
                name = "PersonalAI-VoiceRecorder"
                start()
            }
        } catch (error: Exception) {
            isRecording.set(false)
            recorder?.release()
            recorder = null
            onError(error.message ?: "无法开始录音")
        }
    }

    fun stop() {
        isRecording.set(false)
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
    }

    fun isActive(): Boolean = isRecording.get()

    private fun writeWavHeader(file: File, dataLength: Int) {
        val header = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(dataLength + 36)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1)
        header.putShort(1)
        header.putInt(SAMPLE_RATE)
        header.putInt(SAMPLE_RATE * 2)
        header.putShort(2)
        header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataLength)
        RandomAccessFile(file, "rw").use {
            it.seek(0)
            it.write(header.array())
        }
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val HEADER_SIZE = 44
        private const val MAX_DURATION_MS = 30_000L
    }
}
