package com.personalassistant.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts voice recordings, prepared references and speaker embeddings at rest.
 * The AES-256 key is non-exportable and held by Android Keystore.
 *
 * Envelope: magic(4) | version(1) | IV(12) | AES-GCM ciphertext+tag.
 * Profile and asset kind are authenticated as AAD to prevent cross-profile swaps.
 */
class VoiceSampleVault(context: Context) {
    private val appContext = context.applicationContext
    private val alias = "personal_ai_voice_samples_aes_gcm_v1"

    fun encryptFile(source: File, target: File, profile: String, kind: String) {
        require(source.isFile && source.length() > 0L) { "声音文件为空，无法加密。" }
        val encrypted = encryptBytes(source.readBytes(), profile, kind)
        writeAtomically(target, encrypted)
    }

    fun decryptFile(source: File, target: File, profile: String, kind: String) {
        require(source.isFile) { "找不到加密声音文件。" }
        val plaintext = decryptBytes(source.readBytes(), profile, kind)
        writeAtomically(target, plaintext)
    }

    fun encryptBytes(plaintext: ByteArray, profile: String, kind: String): ByteArray {
        require(plaintext.isNotEmpty()) { "声音数据为空。" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD(aad(profile, kind))
        val encrypted = cipher.doFinal(plaintext)
        return MAGIC + byteArrayOf(VERSION) + cipher.iv + encrypted
    }

    fun decryptBytes(envelope: ByteArray, profile: String, kind: String): ByteArray {
        require(envelope.size >= HEADER_BYTES + TAG_BYTES) { "加密声音文件已损坏或不完整。" }
        require(envelope.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            "加密声音文件格式不受支持。"
        }
        require(envelope[MAGIC.size] == VERSION) { "加密声音文件版本不受支持。" }
        val ivStart = MAGIC.size + 1
        val iv = envelope.copyOfRange(ivStart, ivStart + IV_BYTES)
        val ciphertext = envelope.copyOfRange(HEADER_BYTES, envelope.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(aad(profile, kind))
        return cipher.doFinal(ciphertext)
    }

    fun isEncrypted(file: File): Boolean {
        if (!file.isFile || file.length() < HEADER_BYTES + TAG_BYTES) return false
        return runCatching {
            file.inputStream().use { input ->
                val prefix = ByteArray(MAGIC.size)
                input.read(prefix) == prefix.size && prefix.contentEquals(MAGIC)
            }
        }.getOrDefault(false)
    }

    private fun writeAtomically(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val temporary = File(target.parentFile, target.name + ".tmp")
        try {
            FileOutputStream(temporary).use { stream ->
                stream.write(bytes)
                stream.fd.sync()
            }
            if (target.exists() && !target.delete()) {
                throw IllegalStateException("无法替换旧的声音文件。")
            }
            if (!temporary.renameTo(target)) {
                throw IllegalStateException("无法安全保存声音文件。")
            }
        } finally {
            temporary.delete()
        }
    }

    private fun aad(profile: String, kind: String): ByteArray {
        require(profile in setOf("zh", "it", "mix")) { "无效的声音档案。" }
        require(kind in setOf("source", "prepared", "embedding")) { "无效的声音数据类型。" }
        return "com.personalassistant.ai:voice:v1:$profile:$kind".toByteArray(Charsets.UTF_8)
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val VERSION: Byte = 1
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val TAG_BYTES = TAG_BITS / 8
        private const val HEADER_BYTES = 4 + 1 + IV_BYTES
        private val MAGIC = byteArrayOf(0x50, 0x41, 0x49, 0x56) // PAIV
    }
}
