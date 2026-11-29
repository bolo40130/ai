package com.personalassistant.ai

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.crypto.spec.PBEKeySpec

/**
 * Password-protected portable backup envelope, independent of Android Keystore.
 * Plaintext is written only to a temporary file and published after GCM authentication.
 */
object PortableBackupCrypto {
    private val random = SecureRandom()
    private val magic = byteArrayOf(0x50, 0x41, 0x49, 0x42) // PAIB
    private const val VERSION = 1
    private const val ITERATIONS = 310_000
    private const val MIN_ITERATIONS = 200_000
    private const val MAX_ITERATIONS = 1_000_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val HEADER_BYTES = 4 + 1 + 4 + SALT_BYTES + IV_BYTES
    private const val MAX_BACKUP_BYTES = 512L * 1024L * 1024L
    private const val BUFFER_BYTES = 64 * 1024

    fun encryptFile(source: File, target: File, password: CharArray) {
        require(source.isFile && source.length() in 1..MAX_BACKUP_BYTES) {
            "备份文件不存在、为空或超过 512 MB。"
        }
        require(password.size >= 12) { "备份密码至少需要 12 个字符。" }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val header = header(ITERATIONS, salt, iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, ITERATIONS), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(header)
        writeAtomically(target) { output ->
            output.write(header)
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

    fun decryptFile(source: File, target: File, password: CharArray) {
        require(source.isFile && source.length() in (HEADER_BYTES + 16L)..(MAX_BACKUP_BYTES + HEADER_BYTES + 16L)) {
            "备份文件大小或格式无效。"
        }
        FileInputStream(source).use { input ->
            val header = ByteArray(HEADER_BYTES)
            readFully(input, header)
            require(header.copyOfRange(0, 4).contentEquals(magic)) { "这不是 Personal AI 备份文件。" }
            require(header[4].toInt() == VERSION) { "不支持的备份版本。" }
            val iterations = readInt(header, 5)
            require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "备份 KDF 参数超出安全范围。" }
            val salt = header.copyOfRange(9, 9 + SALT_BYTES)
            val iv = header.copyOfRange(9 + SALT_BYTES, HEADER_BYTES)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(header)
            writeAtomically(target) { output ->
                val buffer = ByteArray(BUFFER_BYTES)
                var total = 0L
                try {
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        val plain = cipher.update(buffer, 0, count)
                        if (plain != null) {
                            try {
                                total += plain.size
                                require(total <= MAX_BACKUP_BYTES) { "解密后的备份超过 512 MB。" }
                                output.write(plain)
                            } finally {
                                plain.fill(0)
                            }
                        }
                    }
                    val final = cipher.doFinal() // Wrong password/corruption fails before rename.
                    try {
                        total += final.size
                        require(total in 1..MAX_BACKUP_BYTES) { "解密后的备份为空或超过 512 MB。" }
                        output.write(final)
                    } finally {
                        final.fill(0)
                    }
                } finally {
                    buffer.fill(0)
                }
            }
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        return try {
            val encoded = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            try { SecretKeySpec(encoded, "AES") } finally { encoded.fill(0) }
        } finally {
            spec.clearPassword()
        }
    }

    private fun header(iterations: Int, salt: ByteArray, iv: ByteArray): ByteArray =
        ByteArray(HEADER_BYTES).also {
            magic.copyInto(it, 0)
            it[4] = VERSION.toByte()
            writeInt(it, 5, iterations)
            salt.copyInto(it, 9)
            iv.copyInto(it, 9 + SALT_BYTES)
        }

    private fun writeInt(target: ByteArray, offset: Int, value: Int) {
        target[offset] = (value ushr 24).toByte()
        target[offset + 1] = (value ushr 16).toByte()
        target[offset + 2] = (value ushr 8).toByte()
        target[offset + 3] = value.toByte()
    }

    private fun readInt(source: ByteArray, offset: Int): Int =
        ((source[offset].toInt() and 0xff) shl 24) or
            ((source[offset + 1].toInt() and 0xff) shl 16) or
            ((source[offset + 2].toInt() and 0xff) shl 8) or
            (source[offset + 3].toInt() and 0xff)

    private fun readFully(input: FileInputStream, bytes: ByteArray) {
        var offset = 0
        while (offset < bytes.size) {
            val count = input.read(bytes, offset, bytes.size - offset)
            if (count < 0) throw IllegalArgumentException("备份文件头不完整。")
            offset += count
        }
    }

    private fun writeAtomically(target: File, writer: (FileOutputStream) -> Unit) {
        val parent = target.absoluteFile.parentFile ?: throw IllegalArgumentException("备份目标目录无效。")
        if (!parent.exists() && !parent.mkdirs()) throw IllegalStateException("无法创建备份目录。")
        val temporary = File(parent, target.name + ".tmp")
        try {
            FileOutputStream(temporary).use { output ->
                writer(output)
                output.fd.sync()
            }
            Files.move(temporary.toPath(), target.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temporary.delete()
        }
    }
}
