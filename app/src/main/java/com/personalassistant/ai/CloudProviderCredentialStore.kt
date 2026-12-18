package com.personalassistant.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores personal Gemini/Groq API keys locally using an Android Keystore AES-256-GCM key.
 *
 * Provider enablement, data-processing consent and quota blocks are independent per provider.
 * Both providers are disabled and unconsented by default. This class never performs network
 * requests, fetches provider quota balances, or clears quota blocks based on a guessed reset time.
 */
class CloudProviderCredentialStore(context: Context) {
    private val appContext = context.applicationContext
    private val file = AtomicFile(appContext.getFileStreamPath(FILE_NAME))
    private val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val keyAlias = KEY_ALIAS

    @Synchronized
    fun saveApiKey(provider: CloudTutorProvider, apiKey: String) {
        require(provider != CloudTutorProvider.LOCAL_QWEN) { "本地 Qwen 不需要云端 API Key。" }
        val normalized = apiKey.trim()
        require(normalized.isNotEmpty() && normalized.length <= MAX_API_KEY_CHARS &&
            normalized.none { it.isWhitespace() }) {
            "API Key 不能为空，且不能超过安全长度限制。"
        }
        val values = readAllKeys()
        values[provider.name] = normalized
        writeAllKeys(values)
    }

    @Synchronized
    fun loadApiKey(provider: CloudTutorProvider): String? {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        return readAllKeys()[provider.name]
    }

    @Synchronized
    fun clearApiKey(provider: CloudTutorProvider) {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        val values = readAllKeys()
        values.remove(provider.name)
        if (values.isEmpty()) {
            file.delete()
        } else {
            writeAllKeys(values)
        }
        setEnabled(provider, false)
    }

    fun setEnabled(provider: CloudTutorProvider, enabled: Boolean) {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        if (enabled) {
            require(hasDataConsent(provider)) { "请先单独同意该服务商的数据处理说明。" }
            require(isFreeTierOnlyConfirmed(provider)) { "请先确认该服务商账户处于免费方案；应用不会自动启用付费方案。" }
            require(!loadApiKey(provider).isNullOrBlank()) { "请先保存该服务商的 API Key。" }
            require(!isQuotaExhausted(provider)) { "该服务商已达到限额，等待其实际恢复后再试。" }
        }
        preferences.edit().putBoolean(key(provider, "enabled"), enabled).apply()
    }

    /** Local Qwen fallback preference; independent from retired provider settings. */
    fun setFallbackToLocal(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_FALLBACK_TO_LOCAL, enabled).apply()
    }

    fun shouldFallbackToLocal(): Boolean = preferences.getBoolean(KEY_FALLBACK_TO_LOCAL, false)

    /** User confirmation only; the app cannot inspect the provider's billing tier. */
    fun setFreeTierOnlyConfirmed(provider: CloudTutorProvider, confirmed: Boolean) {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        preferences.edit().putBoolean(key(provider, "free_tier_only"), confirmed).apply()
        if (!confirmed) setEnabled(provider, false)
    }

    fun isFreeTierOnlyConfirmed(provider: CloudTutorProvider): Boolean {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        return preferences.getBoolean(key(provider, "free_tier_only"), false)
    }

    fun isEnabled(provider: CloudTutorProvider): Boolean {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        return preferences.getBoolean(key(provider, "enabled"), false)
    }

    /** Consent is provider-specific; enabling one provider never grants consent to the other. */
    fun setDataConsent(provider: CloudTutorProvider, granted: Boolean) {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        preferences.edit().putBoolean(key(provider, "data_consent"), granted).apply()
        if (!granted) setEnabled(provider, false)
    }

    fun hasDataConsent(provider: CloudTutorProvider): Boolean {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        return preferences.getBoolean(key(provider, "data_consent"), false)
    }

    /** A provider is configured only when a decryptable non-empty key is present. */
    @Synchronized
    fun remoteState(provider: CloudTutorProvider): RemoteProviderState {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        val configured = !loadApiKey(provider).isNullOrBlank()
        return RemoteProviderState(
            enabled = isEnabled(provider),
            consentGranted = hasDataConsent(provider),
            configured = configured,
            freeTierOnlyConfirmed = isFreeTierOnlyConfirmed(provider),
            imageCapable = provider == CloudTutorProvider.GEMINI,
            quotaExhausted = isQuotaExhausted(provider)
        )
    }

    /** Call only after the provider itself reports a quota/rate-limit exhaustion response. */
    fun markQuotaExhausted(provider: CloudTutorProvider) {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        preferences.edit().putBoolean(key(provider, "quota_exhausted"), true).apply()
    }

    fun isQuotaExhausted(provider: CloudTutorProvider): Boolean {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        return preferences.getBoolean(key(provider, "quota_exhausted"), false)
    }

    /**
     * Clear only this app's local pause after the user explicitly confirms that the
     * provider quota may have refreshed. This does not query the provider or send a
     * request; the next normal request is the only real availability check.
     */
    fun clearQuotaBlockAfterUserConfirmation(provider: CloudTutorProvider) {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        preferences.edit().putBoolean(key(provider, "quota_exhausted"), false).apply()
    }

    /**
     * Clear a quota block only after an actual successful request to this same provider.
     * No daily reset is inferred because provider quota windows can differ.
     */
    fun clearQuotaBlockAfterSuccessfulRequest(provider: CloudTutorProvider) {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        preferences.edit().putBoolean(key(provider, "quota_exhausted"), false).apply()
    }

    @Synchronized
    fun clearAll() {
        file.delete()
        preferences.edit().clear().apply()
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(keyAlias)) keyStore.deleteEntry(keyAlias)
    }

    private fun key(provider: CloudTutorProvider, suffix: String) =
        "${provider.name.lowercase()}_$suffix"

    private fun readAllKeys(): MutableMap<String, String> {
        if (!file.baseFile.exists()) return mutableMapOf()
        val packed = file.openRead().use { it.readBytes() }
        try {
            require(packed.size in (IV_BYTES + TAG_BYTES + 1)..MAX_FILE_BYTES) {
                "云端模型凭据文件不完整或超过安全大小限制。"
            }
            val iv = packed.copyOfRange(0, IV_BYTES)
            val encrypted = packed.copyOfRange(IV_BYTES, packed.size)
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, getExistingKey(), GCMParameterSpec(128, iv))
                val plain = cipher.doFinal(encrypted)
                try {
                    val json = JSONObject(String(plain, Charsets.UTF_8))
                    val result = mutableMapOf<String, String>()
                    listOf(CloudTutorProvider.GEMINI, CloudTutorProvider.GROQ).forEach { provider ->
                        val value = json.optString(provider.name, "")
                        require(value.length <= MAX_API_KEY_CHARS) { "云端模型凭据长度无效。" }
                        if (value.isNotBlank()) result[provider.name] = value
                    }
                    return result
                } finally {
                    plain.fill(0)
                }
            } finally {
                iv.fill(0)
                encrypted.fill(0)
            }
        } catch (error: Exception) {
            throw IllegalStateException("无法解密云端模型 API Key。请重新配置；不会自动生成替代密钥。", error)
        } finally {
            packed.fill(0)
        }
    }

    private fun writeAllKeys(values: Map<String, String>) {
        val plain = JSONObject().apply {
            values.forEach { (provider, value) -> put(provider, value) }
        }.toString().toByteArray(Charsets.UTF_8)
        var encrypted: ByteArray? = null
        var iv: ByteArray? = null
        var packed: ByteArray? = null
        var output: java.io.FileOutputStream? = null
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            encrypted = cipher.doFinal(plain)
            iv = cipher.iv
            packed = iv + encrypted
            require(packed.size <= MAX_FILE_BYTES) { "云端模型凭据文件超过安全大小限制。" }
            output = file.startWrite()
            output.write(packed)
            file.finishWrite(output)
            output = null
        } catch (error: Exception) {
            if (output != null) file.failWrite(output)
            throw IllegalStateException("无法安全保存云端模型 API Key。", error)
        } finally {
            plain.fill(0)
            encrypted?.fill(0)
            iv?.fill(0)
            packed?.fill(0)
        }
    }

    /** Never silently replace a missing Keystore key while decrypting existing ciphertext. */
    private fun getExistingKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keyStore.getKey(keyAlias, null) as? SecretKey
            ?: throw IllegalStateException("云端模型凭据加密密钥不存在。")
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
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
        private const val FILE_NAME = "cloud_provider_credentials.enc"
        private const val PREFERENCES = "cloud_provider_preferences"
        private const val KEY_ALIAS = "personal_ai_cloud_provider_keys_v1"
        private const val KEY_FALLBACK_TO_LOCAL = "fallback_to_local"
        private const val IV_BYTES = 12
        private const val TAG_BYTES = 16
        private const val MAX_API_KEY_CHARS = 8192
        private const val MAX_FILE_BYTES = 32 * 1024
    }
}
