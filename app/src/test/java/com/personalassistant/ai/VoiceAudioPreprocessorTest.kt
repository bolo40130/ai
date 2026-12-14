package com.personalassistant.ai

import android.media.AudioFormat
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class VoiceAudioPreprocessorTest {
    private fun decodeShorts(bytes: ByteArray): List<Int> {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return List(buffer.remaining()) { buffer.get().toInt() }
    }

    @Test
    fun downmixesStereoPcm16ToMonoAndPreservesFrameCount() {
        val input = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(10_000).putShort(30_000).putShort((-20_000).toShort()).putShort(20_000)
        input.flip()
        val output = ByteArrayOutputStream()

        val frames = VoiceAudioPreprocessor.writeDownmixedPcm16(
            input, 2, AudioFormat.ENCODING_PCM_16BIT, output
        )

        assertEquals(2L, frames)
        assertEquals(listOf(19_999, 0), decodeShorts(output.toByteArray()))
    }

    @Test
    fun downmixesPcmFloatAndClampsFiniteSamples() {
        val input = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            .putFloat(0.5f).putFloat(-0.5f).putFloat(2.0f).putFloat(0.0f)
        input.flip()
        val output = ByteArrayOutputStream()

        val frames = VoiceAudioPreprocessor.writeDownmixedPcm16(
            input, 2, AudioFormat.ENCODING_PCM_FLOAT, output
        )

        assertEquals(2L, frames)
        assertEquals(listOf(0, 16_383), decodeShorts(output.toByteArray()))
    }

    @Test
    fun downmixesUnsignedPcm8() {
        val input = ByteBuffer.wrap(byteArrayOf(0xff.toByte(), 0x00))
        val output = ByteArrayOutputStream()

        val frames = VoiceAudioPreprocessor.writeDownmixedPcm16(
            input, 2, AudioFormat.ENCODING_PCM_8BIT, output
        )

        assertEquals(1L, frames)
        assertEquals(listOf(-127), decodeShorts(output.toByteArray()))
    }

    @Test
    fun rejectsUnsupportedPcmEncodingInsteadOfMisreadingItAsPcm16() {
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.pcmBytesPerSample(999)
        }
    }

    @Test
    fun rejectsIncompleteInterleavedPcmFrame() {
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.writeDownmixedPcm16(
                ByteBuffer.wrap(byteArrayOf(1, 2, 3)),
                2,
                AudioFormat.ENCODING_PCM_16BIT,
                ByteArrayOutputStream()
            )
        }
    }

    @Test
    fun rejectsNonFiniteFloatPcm() {
        val input = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putFloat(Float.NaN)
        input.flip()
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.writeDownmixedPcm16(
                input, 1, AudioFormat.ENCODING_PCM_FLOAT, ByteArrayOutputStream()
            )
        }
    }

    @Test
    fun decodedPcmIsBoundedByFiveMinutesAnd128MiB() {
        assertEquals(4_800_000L, VoiceAudioPreprocessor.maximumDecodedFrames(16_000))
        assertEquals(67_108_864L, VoiceAudioPreprocessor.maximumDecodedFrames(384_000))
    }
}
