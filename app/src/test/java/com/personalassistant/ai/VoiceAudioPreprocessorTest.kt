package com.personalassistant.ai

import android.media.AudioFormat
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import kotlin.math.PI
import kotlin.math.sin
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

    private fun resample(input: ShortArray, sourceRate: Int, targetRate: Int): ShortArray {
        var inputIndex = 0
        val resampler = StreamingPcm16Resampler(
            sourceSampleCount = input.size.toLong(),
            sourceSampleRate = sourceRate,
            targetSampleRate = targetRate,
            readSourceSample = { input[inputIndex++].toInt() }
        )
        val output = ShortArray(resampler.outputSampleCount.toInt())
        var offset = 0
        while (offset < output.size) {
            val count = resampler.read(output, offset, output.size - offset)
            if (count == 0) break
            offset += count
        }
        assertEquals(output.size, offset)
        return output
    }

    @Test
    fun resamplingPreservesAnInBandTone() {
        val input = ShortArray(48_000) { index ->
            (12_000.0 * sin(2.0 * PI * 1_000.0 * index / 48_000.0)).toInt().toShort()
        }

        val output = resample(input, 48_000, 16_000)
        val rms = output.drop(100).dropLast(100)
            .map { it.toDouble() * it.toDouble() }
            .average()
            .let { kotlin.math.sqrt(it) }
        val expectedRms = 12_000.0 / kotlin.math.sqrt(2.0)

        assertTrue("In-band tone should retain its level: rms=$rms", rms / expectedRms in 0.97..1.03)
    }

    @Test
    fun resamplingSuppressesToneJustAboveDestinationNyquist() {
        val input = ShortArray(48_000) { index ->
            (12_000.0 * sin(2.0 * PI * 8_500.0 * index / 48_000.0)).toInt().toShort()
        }

        val output = resample(input, 48_000, 16_000)
        val rms = output.drop(100).dropLast(100)
            .map { it.toDouble() * it.toDouble() }
            .average()
            .let { kotlin.math.sqrt(it) }

        assertTrue("Out-of-band tone should be attenuated before decimation: rms=$rms", rms < 1_200.0)
    }

    @Test
    fun sameRateConversionPreservesEveryPcmSample() {
        val input = ShortArray(257) { index -> ((index * 251) % 60_000 - 30_000).toShort() }

        assertEquals(input.toList(), resample(input, 16_000, 16_000).toList())
    }

    @Test
    fun resamplerHandlesSingleSampleInputWithoutReadingPastEnd() {
        val output = resample(shortArrayOf(12_345), 44_100, 16_000)

        assertEquals(1, output.size)
        assertEquals(12_345, output[0].toInt())
    }


    @Test
    fun speakerEncoderUsesPinned44100ResamplerUnlessInputIsAlready16k() {
        assertEquals(16_000, VoiceAudioPreprocessor.speakerEncoderInputSampleRate(16_000))
        assertEquals(44_100, VoiceAudioPreprocessor.speakerEncoderInputSampleRate(44_100))
        assertEquals(44_100, VoiceAudioPreprocessor.speakerEncoderInputSampleRate(48_000))
    }

    @Test
    fun speakerEncoderInputRateRejectsInvalidSourceRate() {
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.speakerEncoderInputSampleRate(0)
        }
    }


    @Test
    fun resamplingSuppressesOutOfBandToneFor44100EncoderInput() {
        val input = ShortArray(48_000) { index ->
            (12_000.0 * sin(2.0 * PI * 23_000.0 * index / 48_000.0)).toInt().toShort()
        }

        val output = resample(input, 48_000, 44_100)
        val rms = output.drop(100).dropLast(100)
            .map { it.toDouble() * it.toDouble() }
            .average()
            .let { kotlin.math.sqrt(it) }

        assertEquals(44_100, output.size)
        assertTrue("Out-of-band tone should be attenuated before 44.1 kHz conversion: rms=$rms", rms < 1_200.0)
    }


    @Test
    fun acceptsExactSpeakerSampleQualityBoundaries() {
        VoiceAudioPreprocessor.validateSelectedWindowQuality(
            voicedSeconds = 15.0,
            voicedRatio = 0.30,
            clippingRatio = 0.02,
            averageRmsDbfs = -45.0
        )
        VoiceAudioPreprocessor.validateSelectedWindowQuality(
            voicedSeconds = 60.0,
            voicedRatio = 1.0,
            clippingRatio = 0.0,
            averageRmsDbfs = -6.0
        )
    }

    @Test
    fun rejectsInsufficientVoicedDurationAndRatio() {
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.validateSelectedWindowQuality(14.99, 0.8, 0.0, -20.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.validateSelectedWindowQuality(20.0, 0.299, 0.0, -20.0)
        }
    }

    @Test
    fun rejectsClippingOutsideAllowedRange() {
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.validateSelectedWindowQuality(20.0, 0.8, 0.0201, -20.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.validateSelectedWindowQuality(20.0, 0.8, -0.001, -20.0)
        }
    }

    @Test
    fun rejectsQuietOrOverdrivenSpeakerSamples() {
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.validateSelectedWindowQuality(20.0, 0.8, 0.0, -45.01)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.validateSelectedWindowQuality(20.0, 0.8, 0.0, -5.99)
        }
    }

    @Test
    fun rejectsNonFiniteQualityMetrics() {
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.validateSelectedWindowQuality(Double.NaN, 0.8, 0.0, -20.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.validateSelectedWindowQuality(20.0, Double.POSITIVE_INFINITY, 0.0, -20.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.validateSelectedWindowQuality(20.0, 0.8, Double.NaN, -20.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VoiceAudioPreprocessor.validateSelectedWindowQuality(20.0, 0.8, 0.0, Double.NEGATIVE_INFINITY)
        }
    }
}
