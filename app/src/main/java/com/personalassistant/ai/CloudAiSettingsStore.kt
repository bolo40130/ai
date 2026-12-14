package com.personalassistant.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.system.Os
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Local-only usage counters; these are not provider quota or remaining-balance data. */
data class CloudAiUsageSnapshot(
    val day: String,
    val requests: Int,
    val successful: Int,
    val failed: Int,
    val inputCharacters: Long,
    val outputCharacters: Long,
    val quotaErrors: Int
) {
    fun displayText(): String =
        "UTC 日统计（不是 Cloudflare 余额）：请求尝试 $requests 次，成功 $successful 次，失败 $failed 次；" +
            "输入上下文约 $inputCharacters 字符，输出约 $outputCharacters 字符，限额错误 $quotaErrors 次。"
}

/** Cloud credentials are encrypted with an Android Keystore AES-256-GCM key. */
data class CloudAiCredentials(
    val accountId: String,
    val apiToken: String,
    val modelId: String = CloudflareWorkersAiClient.DEFAULT_MODEL
)

class CloudAiSettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val credentialFile = File(appContext.filesDir, "cloud_ai_credentials.enc")
    private val keyAlias = "personal_ai_cloud_ai_credentials_v1"
    private val prefs = appContext.getSharedPreferences("cloud_ai_settings", Context.MODE_PRIVATE)

    @Synchronized
    fun save(credentials: CloudAiCredentials) {
        require(ACCOUNT_ID.matches(credentials.accountId)) { "Cloudflare Account ID 格式不正确。" }
        require(credentials.apiToken.isNotBlank() && credentials.apiToken.length <= MAX_API_TOKEN_CHARS) {
            "API Token 不能为空，且不能超过 8192 个字符。"
        }
        require(credentials.modelId in FREE_MODEL_ALLOWLIST) {
            "v1.0 仅允许使用已核验的 Cloudflare 免费模型；不会保存或调用其他模型。"
        }
        val plain = listOf(credentials.accountId, credentials.apiToken, credentials.modelId)
            .joinToString("\n").toByteArray(Charsets.UTF_8)
        val temporary = File(credentialFile.parentFile, credentialFile.name + ".tmp")
        var encrypted: ByteArray? = null
        var iv: ByteArray? = null
        var output: ByteArray? = null
        try {
            // Keep every sensitive intermediate inside the cleanup scope, including
            // failures during Keystore access, cipher initialization, or encryption.
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            encrypted = cipher.doFinal(plain)
            iv = cipher.iv
            output = iv + encrypted
            FileOutputStream(temporary).use { stream ->
                stream.write(output)
                stream.fd.sync()
            }
            // POSIX rename within the same app-private filesystem atomically replaces
            // the destination. If it fails, the previous credential file remains intact.
            Os.rename(temporary.absolutePath, credentialFile.absolutePath)
        } finally {
            temporary.delete()
            plain.fill(0)
            encrypted?.fill(0)
            iv?.fill(0)
            output?.fill(0)
        }
    }

    @Synchronized
    fun load(): CloudAiCredentials? {
        if (!credentialFile.isFile) return null
        require(credentialFile.length() in 1L..MAX_CREDENTIAL_FILE_BYTES) {
            "联网 AI 凭据文件超过安全大小上限；原文件已保留。"
        }
        val packed = credentialFile.readBytes()
        try {
            require(packed.size > GCM_IV_BYTES + GCM_TAG_BYTES) {
                "联网 AI 凭据文件不完整；请重新配置。"
            }
            val iv = packed.copyOfRange(0, GCM_IV_BYTES)
            val encrypted = packed.copyOfRange(GCM_IV_BYTES, packed.size)
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
                val plain = cipher.doFinal(encrypted)
                try {
                    val parts = String(plain, Charsets.UTF_8).split('\n')
                    require(parts.size == 3 && ACCOUNT_ID.matches(parts[0]) &&
                        parts[1].isNotBlank() && parts[2] in FREE_MODEL_ALLOWLIST
                    ) { "联网 AI 凭据内容无效或模型不在 v1.0 免费白名单内；请重新配置。" }
                    return CloudAiCredentials(parts[0], parts[1], parts[2])
                } finally {
                    plain.fill(0)
                }
            } finally {
                // Authentication/decryption can throw; wipe the IV and ciphertext too.
                encrypted.fill(0)
                iv.fill(0)
            }
        } catch (error: Exception) {
            throw IllegalStateException(
                "无法解密联网 AI 凭据。请重新输入 Cloudflare 凭据；本机聊天记忆不受影响。",
                error
            )
        } finally {
            packed.fill(0)
        }
    }

    fun setCloudPreferred(preferred: Boolean) {
        prefs.edit().putBoolean(KEY_CLOUD_PREFERRED, preferred).apply()
    }

    fun isCloudPreferred(): Boolean = prefs.getBoolean(KEY_CLOUD_PREFERRED, false)

    fun setShareMemory(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHARE_MEMORY, enabled).apply()
    }

    fun shouldShareMemory(): Boolean = prefs.getBoolean(KEY_SHARE_MEMORY, false)

    /** Local fallback requires an explicit user choice; it never sends data to another provider. */
    fun setFallbackToLocal(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FALLBACK_TO_LOCAL, enabled).apply()
    }

    fun shouldFallbackToLocal(): Boolean = prefs.getBoolean(KEY_FALLBACK_TO_LOCAL, false)

    /** Count a request attempt locally. Character counts are estimates, not provider tokens. */
    @Synchronized
    fun recordCloudRequestStarted(inputCharacters: Int) {
        resetUsageForTodayIfNeeded()
        prefs.edit()
            .putInt(KEY_REQUESTS, prefs.getInt(KEY_REQUESTS, 0) + 1)
            .putLong(KEY_INPUT_CHARACTERS, prefs.getLong(KEY_INPUT_CHARACTERS, 0L) + inputCharacters.coerceAtLeast(0))
            .apply()
    }

    @Synchronized
    fun recordCloudRequestFinished(outputCharacters: Int, succeeded: Boolean, quotaLimited: Boolean) {
        resetUsageForTodayIfNeeded()
        val editor = prefs.edit()
            .putLong(KEY_OUTPUT_CHARACTERS, prefs.getLong(KEY_OUTPUT_CHARACTERS, 0L) + outputCharacters.coerceAtLeast(0))
            .putInt(
                if (succeeded) KEY_SUCCESSFUL else KEY_FAILED,
                prefs.getInt(if (succeeded) KEY_SUCCESSFUL else KEY_FAILED, 0) + 1
            )
        if (quotaLimited) editor.putInt(KEY_QUOTA_ERRORS, prefs.getInt(KEY_QUOTA_ERRORS, 0) + 1)
        editor.apply()
    }

    @Synchronized
    fun usageSnapshot(): CloudAiUsageSnapshot {
        resetUsageForTodayIfNeeded()
        return CloudAiUsageSnapshot(
            day = prefs.getString(KEY_USAGE_DAY, currentDayKey()) ?: currentDayKey(),
            requests = prefs.getInt(KEY_REQUESTS, 0),
            successful = prefs.getInt(KEY_SUCCESSFUL, 0),
            failed = prefs.getInt(KEY_FAILED, 0),
            inputCharacters = prefs.getLong(KEY_INPUT_CHARACTERS, 0L),
            outputCharacters = prefs.getLong(KEY_OUTPUT_CHARACTERS, 0L),
            quotaErrors = prefs.getInt(KEY_QUOTA_ERRORS, 0)
        )
    }

    private fun resetUsageForTodayIfNeeded() {
        val today = currentDayKey()
        if (prefs.getString(KEY_USAGE_DAY, null) != today) {
            prefs.edit()
                .putString(KEY_USAGE_DAY, today)
                .putInt(KEY_REQUESTS, 0)
                .putInt(KEY_SUCCESSFUL, 0)
                .putInt(KEY_FAILED, 0)
                .putLong(KEY_INPUT_CHARACTERS, 0L)
                .putLong(KEY_OUTPUT_CHARACTERS, 0L)
                .putInt(KEY_QUOTA_ERRORS, 0)
                .apply()
        }
    }

    // Cloudflare's documented daily allocation resets at 00:00 UTC.
    private fun currentDayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())

    @Synchronized
    fun clear() {
        credentialFile.delete()
        prefs.edit().clear().apply()
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(keyAlias)) keyStore.deleteEntry(keyAlias)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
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
        private const val KEY_CLOUD_PREFERRED = "cloud_preferred"
        private const val KEY_SHARE_MEMORY = "share_relevant_memory"
        private const val KEY_FALLBACK_TO_LOCAL = "fallback_to_local"
        private const val KEY_USAGE_DAY = "usage_day"
        private const val KEY_REQUESTS = "usage_requests"
        private const val KEY_SUCCESSFUL = "usage_successful"
        private const val KEY_FAILED = "usage_failed"
        private const val KEY_INPUT_CHARACTERS = "usage_input_characters"
        private const val KEY_OUTPUT_CHARACTERS = "usage_output_characters"
        private const val KEY_QUOTA_ERRORS = "usage_quota_errors"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BYTES = 16
        private const val MAX_API_TOKEN_CHARS = 8 * 1024
        private const val MAX_CREDENTIAL_FILE_BYTES = 16L * 1024L
        private val ACCOUNT_ID = Regex("^[a-fA-F0-9]{32}$")
        private val FREE_MODEL_ALLOWLIST = setOf(CloudflareWorkersAiClient.DEFAULT_MODEL)
    }
}
