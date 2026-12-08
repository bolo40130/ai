package com.personalassistant.ai

import java.math.BigInteger
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class DeviceEnrollmentCryptoTest {
    @Test
    fun convertsDerEcdsaSignatureToP1363FixedWidth() {
        val der = byteArrayOf(
            0x30, 0x06, 0x02, 0x01, 0x01, 0x02, 0x01, 0x02
        )
        val expected = ByteArray(64).apply {
            this[31] = 1
            this[63] = 2
        }
        assertArrayEquals(expected, ecdsaDerToP1363(der))
    }

    @Test
    fun stripsDerSignPaddingAndPreservesHighBitCoordinates() {
        val der = byteArrayOf(
            0x30, 0x08,
            0x02, 0x02, 0x00, 0x80.toByte(),
            0x02, 0x02, 0x00, 0x7f
        )
        val actual = ecdsaDerToP1363(der)
        assertEquals(64, actual.size)
        assertEquals(0x80.toByte(), actual[31])
        assertEquals(0x7f.toByte(), actual[63])
    }

    @Test
    fun rejectsMalformedDerSignature() {
        assertThrows(IllegalArgumentException::class.java) {
            ecdsaDerToP1363(byteArrayOf(0x31, 0x00))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ecdsaDerToP1363(byteArrayOf(0x30, 0x02, 0x02, 0x00))
        }
    }


    @Test
    fun base64UrlEncodingRoundTripsWithoutPadding() {
        val bytes = ByteArray(32) { (it * 7).toByte() }
        val encoded = encodeBase64Url(bytes)
        assertFalse(encoded.contains("="))
        assertArrayEquals(bytes, decodeBase64Url(encoded))
    }

    @Test
    fun p256CoordinatesAreUnsignedAndExactlyThirtyTwoBytes() {
        val value = BigInteger("80", 16)
        val encoded = ecCoordinateToBytes(value)
        assertEquals(32, encoded.size)
        assertEquals(0x80.toByte(), encoded.last())
        assertEquals(0.toByte(), encoded.first())
    }
}
