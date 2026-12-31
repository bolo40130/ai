package com.personalassistant.ai

import javax.crypto.AEADBadTagException
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.fail
import org.junit.Test

class MemoryCryptoTest {
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
    private val aad = "com.personalassistant.ai:local-memory:envelope:v2".toByteArray()

    @Test
    fun encryptsAndDecryptsUtf8Memory() {
        val plaintext = "记住：我正在学习意大利语。 Ricorda: studio italiano.".toByteArray(Charsets.UTF_8)
        val encrypted = MemoryCrypto.encrypt(plaintext, key, aad)

        assertArrayEquals(plaintext, MemoryCrypto.decrypt(encrypted.iv, encrypted.ciphertext, key, aad))
        assertNotEquals(plaintext.toList(), encrypted.ciphertext.toList())
    }

    @Test
    fun usesFreshIvForEveryEncryption() {
        val plaintext = "same memory".toByteArray()
        val first = MemoryCrypto.encrypt(plaintext, key, aad)
        val second = MemoryCrypto.encrypt(plaintext, key, aad)

        assertNotEquals(first.iv.toList(), second.iv.toList())
        assertNotEquals(first.ciphertext.toList(), second.ciphertext.toList())
    }

    @Test
    fun rejectsCiphertextTampering() {
        val encrypted = MemoryCrypto.encrypt("private note".toByteArray(), key, aad)
        val tampered = encrypted.ciphertext.copyOf()
        tampered[tampered.lastIndex] = (tampered.last().toInt() xor 0x01).toByte()

        try {
            MemoryCrypto.decrypt(encrypted.iv, tampered, key, aad)
            fail("Tampered AES-GCM ciphertext must fail authentication")
        } catch (_: AEADBadTagException) {
            // Expected: GCM authentication detects ciphertext modification.
        }
    }

    @Test
    fun rejectsAuthenticatedMetadataTampering() {
        val encrypted = MemoryCrypto.encrypt("private note".toByteArray(), key, aad)
        val differentAad = "com.personalassistant.ai:local-memory:envelope:v3".toByteArray()

        try {
            MemoryCrypto.decrypt(encrypted.iv, encrypted.ciphertext, key, differentAad)
            fail("Changing authenticated envelope metadata must fail authentication")
        } catch (_: AEADBadTagException) {
            // Expected: AAD is covered by the GCM authentication tag.
        }
    }

    @Test
    fun readsIteration28V1PayloadWithoutAdditionalAuthenticatedData() {
        val plaintext = "legacy v1 encrypted memory".toByteArray()
        val legacy = MemoryCrypto.encrypt(plaintext, key)

        assertArrayEquals(plaintext, MemoryCrypto.decrypt(legacy.iv, legacy.ciphertext, key))
    }

    @Test
    fun rejectsWrongKey() {
        val encrypted = MemoryCrypto.encrypt("private note".toByteArray(), key, aad)
        val wrongKey = SecretKeySpec(ByteArray(32) { (it.toInt() + 1).toByte() }, "AES")

        try {
            MemoryCrypto.decrypt(encrypted.iv, encrypted.ciphertext, wrongKey, aad)
            fail("A mismatched key must fail GCM authentication")
        } catch (_: AEADBadTagException) {
            // Expected: key invalidation / wrong passphrase must not decrypt.
        }
    }

    @Test
    fun rejectsInvalidIvLength() {
        try {
            MemoryCrypto.decrypt(ByteArray(8), ByteArray(16), key)
            fail("Invalid IV length must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
