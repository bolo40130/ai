package com.personalassistant.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.system.Os
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts voice recordings, prepared references and speaker embeddings at rest.
 * AES-256 keys are non-exportable and held by Android Keystore.
 *
 * Envelope: magic(4) | version(1) | IV(12) | AES-GCM ciphertext+tag.
 * Profile and asset kind are authenticated as AAD to prevent cross-profile swaps.
 * File operations stream in bounded buffers; imports can be up to 100 MB.
 */
class VoiceSampleVault(
    context: Context,
    private val alias: String = DEFAULT_KEY_ALIAS,
    private val keyGuardDirectory: File = File(context.applicationContext.filesDir, "voice")
) {
    fun encryptFile(source: File, target: File, profile: String, kind: String) {
        require(source.isFile && source.length() in 1L..MAX_VOICE_ASSET_BYTES) {
            "声音文件为空或超过 100 MB，无法加密。"
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val guardDirectory = target.absoluteFile.parentFile
            ?: throw IllegalArgumentException("声音文件目标目录无效。")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(guardDirectory))
        cipher.updateAAD(aad(profile, kind))
        writeAtomically(target) { output ->
            output.write(MAGIC)
            output.write(VERSION.toInt())
            output.write(cipher.iv)
            FileInputStream(source).use { input ->
                val buffer = ByteArray(BUFFER_BYTES)
                try {
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        val encrypted = cipher.update(buffer, 0, count)
                        if (encrypted != null) {
                            try { output.write(encrypted) } finally { encrypted.fill(0) }
                        }
                    }
                } finally {
                    buffer.fill(0)
                }
            }
            val finalCiphertext = cipher.doFinal()
            try { output.write(finalCiphertext) } finally { finalCiphertext.fill(0) }
        }
    }

    fun decryptFile(source: File, target: File, profile: String, kind: String) {
        require(source.isFile &&
            source.length() in (HEADER_BYTES + TAG_BYTES).toLong()..(MAX_VOICE_ASSET_BYTES + HEADER_BYTES + TAG_BYTES)
        ) {
            "加密声音文件已损坏、不完整或超过 100 MB。"
        }
        FileInputStream(source).use { input ->
            val magic = ByteArray(MAGIC.size)
            readFully(input, magic)
            require(magic.contentEquals(MAGIC)) { "加密声音文件格式不受支持。" }
            require(input.read() == VERSION.toInt()) { "加密声音文件版本不受支持。" }
            val iv = ByteArray(IV_BYTES)
            var offset = 0
            while (offset < iv.size) {
                val count = input.read(iv, offset, iv.size - offset)
                if (count < 0) throw IllegalArgumentException("加密声音文件头不完整。")
                offset += count
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getExistingKey(), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(aad(profile, kind))
            writeAtomically(target) { output ->
                val buffer = ByteArray(BUFFER_BYTES)
                try {
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        val plain = cipher.update(buffer, 0, count)
                        if (plain != null) {
                            try { output.write(plain) } finally { plain.fill(0) }
                        }
                    }
                    // doFinal verifies the GCM tag. The temp file is not published before this succeeds.
                    val finalPlaintext = cipher.doFinal()
                    try { output.write(finalPlaintext) } finally { finalPlaintext.fill(0) }
                } finally {
                    buffer.fill(0)
                }
            }
        }
    }

    fun encryptBytes(plaintext: ByteArray, profile: String, kind: String): ByteArray {
        require(plaintext.isNotEmpty() && plaintext.size <= MAX_SMALL_ENVELOPE_BYTES) {
            "声音数据为空或超过安全大小上限。"
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(keyGuardDirectory))
        cipher.updateAAD(aad(profile, kind))
        val encrypted = cipher.doFinal(plaintext)
        return MAGIC + byteArrayOf(VERSION) + cipher.iv + encrypted
    }

    fun decryptBytes(envelope: ByteArray, profile: String, kind: String): ByteArray {
        require(envelope.size in (HEADER_BYTES + TAG_BYTES)..(MAX_SMALL_ENVELOPE_BYTES + HEADER_BYTES + TAG_BYTES)) {
            "加密声音文件已损坏、不完整或超过安全大小上限。"
        }
        require(envelope.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            "加密声音文件格式不受支持。"
        }
        require(envelope[MAGIC.size] == VERSION) { "加密声音文件版本不受支持。" }
        val iv = envelope.copyOfRange(MAGIC.size + 1, HEADER_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getExistingKey(), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(aad(profile, kind))
        return cipher.doFinal(envelope, HEADER_BYTES, envelope.size - HEADER_BYTES)
    }

    fun isEncrypted(file: File): Boolean {
        if (!file.isFile || file.length() < HEADER_BYTES + TAG_BYTES) return false
        return runCatching {
            FileInputStream(file).use { input ->
                val prefix = ByteArray(MAGIC.size)
                readFully(input, prefix)
                prefix.contentEquals(MAGIC)
            }
        }.getOrDefault(false)
    }

    private fun readFully(input: FileInputStream, target: ByteArray) {
        var offset = 0
        while (offset < target.size) {
            val count = input.read(target, offset, target.size - offset)
            if (count < 0) throw IllegalArgumentException("加密声音文件头不完整。")
            offset += count
        }
    }

    private fun writeAtomically(target: File, writer: (FileOutputStream) -> Unit) {
        val parent = target.absoluteFile.parentFile
            ?: throw IllegalArgumentException("声音文件目标目录无效。")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IllegalStateException("无法创建声音文件目录。")
        }
        val temporary = File(parent, target.name + ".tmp")
        try {
            FileOutputStream(temporary).use { stream ->
                writer(stream)
                stream.fd.sync()
            }
            // POSIX rename on the same app-storage filesystem atomically replaces
            // an existing target. Never delete the previous valid file before commit.
            try {
                Os.rename(temporary.absolutePath, target.absolutePath)
            } catch (error: Exception) {
                throw IllegalStateException("无法安全保存声音文件；旧文件已保留。", error)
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

    fun hasExistingKey(): Boolean = try {
        val key = getExistingKey()
        Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
        true
    } catch (_: Exception) {
        false
    }

    private fun getExistingKey(): SecretKey = synchronized(KEY_LOCK) {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        keyStore.getKey(alias, null) as? SecretKey
            ?: throw IllegalStateException(
                "本机声音档案加密密钥不存在；已有加密文件已保留，未创建替代密钥。"
            )
    }

    private fun getOrCreateKey(guardDirectory: File): SecretKey = synchronized(KEY_LOCK) {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return@synchronized it }
        val encryptedAssets = if (guardDirectory.exists()) {
            check(guardDirectory.isDirectory) { "无法安全检查声音档案目录；拒绝创建替代密钥。" }
            guardDirectory.listFiles()
                ?: throw IllegalStateException("无法读取声音档案目录；拒绝创建替代密钥。")
        } else {
            val parent = guardDirectory.absoluteFile.parentFile
            check(parent?.isDirectory == true && parent.canRead()) {
                "无法确认声音档案目录为空；拒绝创建替代密钥。"
            }
            emptyArray()
        }
        val hasEncryptedAssets = encryptedAssets.any { file ->
            file.isFile && file.name.endsWith(".venc", ignoreCase = true)
        }
        check(!hasEncryptedAssets) {
            "本机声音档案加密密钥不存在；已有加密文件已保留，拒绝创建无法解密旧档案的替代密钥。"
        }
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
        generator.generateKey()
    }

    companion object {
        private const val DEFAULT_KEY_ALIAS = "personal_ai_voice_samples_aes_gcm_v1"
        private val KEY_LOCK = Any()
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val VERSION: Byte = 1
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val TAG_BYTES = TAG_BITS / 8
        private const val HEADER_BYTES = 4 + 1 + IV_BYTES
        private const val BUFFER_BYTES = 64 * 1024
        private const val MAX_VOICE_ASSET_BYTES = 100L * 1024L * 1024L
        private const val MAX_SMALL_ENVELOPE_BYTES = 10 * 1024 * 1024
        private val MAGIC = byteArrayOf(0x50, 0x41, 0x49, 0x56) // PAIV
    }
}
