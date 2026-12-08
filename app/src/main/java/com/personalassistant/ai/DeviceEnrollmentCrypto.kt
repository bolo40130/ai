package com.personalassistant.ai

import android.util.Base64
import java.math.BigInteger
import java.security.interfaces.ECPublicKey

internal fun encodeBase64Url(bytes: ByteArray): String =
    Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

internal fun decodeBase64Url(value: String): ByteArray =
    Base64.decode(value, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

internal fun ecCoordinateToBytes(value: BigInteger, size: Int = 32): ByteArray {
    val encoded = value.toByteArray()
    val unsigned = if (encoded.size > size && encoded[0] == 0.toByte()) {
        encoded.copyOfRange(encoded.size - size, encoded.size)
    } else encoded
    require(unsigned.size <= size) { "Invalid P-256 coordinate length." }
    return ByteArray(size - unsigned.size) + unsigned
}

internal fun p256PublicJwk(publicKey: ECPublicKey): org.json.JSONObject =
    org.json.JSONObject()
        .put("kty", "EC")
        .put("crv", "P-256")
        .put("x", encodeBase64Url(ecCoordinateToBytes(publicKey.w.affineX)))
        .put("y", encodeBase64Url(ecCoordinateToBytes(publicKey.w.affineY)))

/** Convert Android's ASN.1 DER ECDSA signature to WebCrypto's 64-byte P1363 r||s format. */
internal fun ecdsaDerToP1363(der: ByteArray, coordinateSize: Int = 32): ByteArray {
    require(der.size >= 8 && der[0] == 0x30.toByte()) { "Invalid ECDSA signature sequence." }
    var offset = 1
    val sequenceLength = readDerLength(der, offset).also { offset = it.second }.first
    require(offset + sequenceLength == der.size) { "Invalid ECDSA signature length." }

    fun readInteger(): ByteArray {
        require(offset < der.size && der[offset++] == 0x02.toByte()) { "Invalid ECDSA integer." }
        val parsedLength = readDerLength(der, offset)
        val length = parsedLength.first
        offset = parsedLength.second
        require(length in 1..(coordinateSize + 1) && offset + length <= der.size) {
            "Invalid ECDSA integer length."
        }
        var value = der.copyOfRange(offset, offset + length)
        offset += length
        while (value.size > 1 && value[0] == 0.toByte()) value = value.copyOfRange(1, value.size)
        require(value.size <= coordinateSize) { "ECDSA integer exceeds curve size." }
        return ByteArray(coordinateSize - value.size) + value
    }

    val r = readInteger()
    val s = readInteger()
    require(offset == der.size) { "Unexpected ECDSA signature data." }
    return r + s
}

private fun readDerLength(bytes: ByteArray, start: Int): Pair<Int, Int> {
    require(start < bytes.size) { "Missing DER length." }
    val first = bytes[start].toInt() and 0xff
    if (first < 0x80) return first to (start + 1)
    val count = first and 0x7f
    require(count in 1..2 && start + 1 + count <= bytes.size) { "Invalid DER length." }
    var length = 0
    for (index in 0 until count) length = (length shl 8) or (bytes[start + 1 + index].toInt() and 0xff)
    require(length >= 0x80) { "Non-canonical DER length." }
    return length to (start + 1 + count)
}


/** Convert WebCrypto's 64-byte P1363 r||s signature to ASN.1 DER for JCA verification. */
internal fun ecdsaP1363ToDer(signature: ByteArray, coordinateSize: Int = 32): ByteArray {
    require(coordinateSize > 0 && signature.size == coordinateSize * 2) {
        "Invalid P1363 ECDSA signature length."
    }
    fun integerBytes(input: ByteArray): ByteArray {
        var first = 0
        while (first < input.lastIndex && input[first] == 0.toByte()) first++
        val trimmed = input.copyOfRange(first, input.size)
        return if ((trimmed[0].toInt() and 0x80) != 0) byteArrayOf(0) + trimmed else trimmed
    }
    fun lengthBytes(length: Int): ByteArray {
        require(length >= 0)
        if (length < 0x80) return byteArrayOf(length.toByte())
        val bytes = mutableListOf<Byte>()
        var remaining = length
        while (remaining > 0) {
            bytes.add(0, (remaining and 0xff).toByte())
            remaining = remaining ushr 8
        }
        require(bytes.size <= 2) { "ECDSA DER value is too large." }
        return byteArrayOf((0x80 or bytes.size).toByte()) + bytes.toByteArray()
    }
    fun derInteger(value: ByteArray): ByteArray {
        val positive = integerBytes(value)
        return byteArrayOf(0x02) + lengthBytes(positive.size) + positive
    }
    val r = derInteger(signature.copyOfRange(0, coordinateSize))
    val s = derInteger(signature.copyOfRange(coordinateSize, coordinateSize * 2))
    val content = r + s
    return byteArrayOf(0x30) + lengthBytes(content.size) + content
}
