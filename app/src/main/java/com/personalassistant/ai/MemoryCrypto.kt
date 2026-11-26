package com.personalassistant.ai

import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Small JVM-testable AES-GCM primitive; key lifecycle remains owned by Android Keystore. */
internal object MemoryCrypto {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12

    data class Payload(val iv: ByteArray, val ciphertext: ByteArray)

    @Throws(GeneralSecurityException::class)
    fun encrypt(plaintext: ByteArray, key: SecretKey): Payload {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return Payload(cipher.iv, cipher.doFinal(plaintext))
    }

    @Throws(GeneralSecurityException::class)
    fun decrypt(iv: ByteArray, ciphertext: ByteArray, key: SecretKey): ByteArray {
        require(iv.size == GCM_IV_BYTES) { "Invalid AES-GCM IV length" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }
}
