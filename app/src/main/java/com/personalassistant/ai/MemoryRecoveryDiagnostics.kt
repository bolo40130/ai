package com.personalassistant.ai

import org.json.JSONException

/**
 * Read-only classification of local-memory recovery failures.
 *
 * The encrypted store is never deleted or overwritten on a read/decrypt error:
 * classification only improves the diagnostic message and lets the UI/backup
 * flow explain whether the likely cause is a missing key, corrupted ciphertext,
 * malformed JSON or an invalid schema. It does not reset data, and it cannot
 * prove that a wrong key vs tampered ciphertext is the root cause without
 * attempting decryption; those share an AEAD authentication failure.
 */
object MemoryRecoveryDiagnostics {
    enum class Category {
        /** Android Keystore key missing/unavailable/unrecoverable. */
        KEY_UNAVAILABLE,

        /** AEAD authentication failed: wrong key, tampered/truncated ciphertext or AAD. */
        CIPHERTEXT_AUTHENTICATION_FAILED,

        /** Plaintext decoded but is not valid JSON. */
        JSON_CORRUPT,

        /** JSON parsed but a required field/type/range is invalid. */
        SCHEMA_INVALID,

        /** File-level problem (size, read, encoding). */
        FILE_INVALID,

        UNKNOWN
    }

    data class Diagnosis(
        val category: Category,
        val code: String,
        val userMessage: String
    )

    fun classify(error: Throwable?): Diagnosis {
        val category = when (error) {
            null -> Category.UNKNOWN
            is JSONException -> Category.JSON_CORRUPT
            is java.security.KeyStoreException,
            is java.security.UnrecoverableKeyException,
            is java.security.InvalidKeyException -> Category.KEY_UNAVAILABLE
            is javax.crypto.AEADBadTagException -> Category.CIPHERTEXT_AUTHENTICATION_FAILED
            is IllegalArgumentException -> when {
                error.message?.contains("JSON") == true -> Category.JSON_CORRUPT
                error.message?.contains("字段") == true ||
                    error.message?.contains("格式") == true ||
                    error.message?.contains("无效") == true ||
                    error.message?.contains("范围") == true ||
                    error.message?.contains("大小") == true -> Category.SCHEMA_INVALID
                else -> Category.UNKNOWN
            }
            else -> {
                val chain = messageChain(error)
                when {
                    chain.contains("keystore") || chain.contains("unrecoverablekey") ||
                        chain.contains("invalidkey") || chain.contains("no such key") ->
                        Category.KEY_UNAVAILABLE
                    chain.contains("aead") || chain.contains("bad tag") ||
                        chain.contains("authentication") || chain.contains("mac") ->
                        Category.CIPHERTEXT_AUTHENTICATION_FAILED
                    chain.contains("json") || chain.contains("unterminated") ||
                        chain.contains("expected") -> Category.JSON_CORRUPT
                    else -> Category.UNKNOWN
                }
            }
        }
        return Diagnosis(
            category = category,
            code = category.name,
            userMessage = when (category) {
                Category.KEY_UNAVAILABLE ->
                    "加密密钥不可用或已失效；原加密文件已保留，需在本机恢复密钥或从备份恢复。"
                Category.CIPHERTEXT_AUTHENTICATION_FAILED ->
                    "密文或密钥校验失败（可能是密钥变更、密文损坏或被篡改）；原加密文件已保留，未重置记忆。"
                Category.JSON_CORRUPT ->
                    "解密后的记忆内容不是有效 JSON；原加密文件已保留，可从备份恢复。"
                Category.SCHEMA_INVALID ->
                    "记忆数据结构或字段无效；原加密文件已保留，未自动清空，可从备份恢复。"
                Category.FILE_INVALID ->
                    "记忆文件无法读取或超出安全大小；原文件已保留。"
                Category.UNKNOWN ->
                    "本地记忆读取失败；原数据已保留，未重置记忆。"
            }
        )
    }

    private fun messageChain(error: Throwable): String {
        val parts = mutableListOf<String>()
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 8) {
            parts += current.javaClass.simpleName.lowercase()
            current.message?.let { parts += it.lowercase() }
            current = current.cause
            depth++
        }
        return parts.joinToString(" ")
    }
}
