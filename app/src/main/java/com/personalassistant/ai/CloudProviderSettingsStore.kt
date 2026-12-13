package com.personalassistant.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.system.Os
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Supported direct-to-provider BYOK integrations. No provider key is bundled in the APK. */
enum class CloudModelProvider(val displayName: String, val defaultModel: String) {
    GEMINI("Google Gemini", "gemini-3.5-flash-lite"),
    GROQ("Groq", "openai/gpt-oss-120b"),
    DEEPSEEK("DeepSeek", "deepseek-flash")
}

data class CloudProviderCredential(
    val provider: CloudModelProvider,
    val apiKey: String,
    val model: String = provider.defaultModel
)

/**
 * Stores personal provider keys encrypted at rest with an Android Keystore AES-256-GCM key.
 * This is a BYOK store: it never provisions keys, contacts a proxy, or implies free quota.
 */
class CloudProviderSettingsStore(context: Context) {
    private val app = context.applicationContext
    private val file = File(app.filesDir, "cloud_provider_credentials.enc")
    private val keyAlias = "personal_ai_cloud_provider_keys_v1"
    private val prefs = app.getSharedPreferences("cloud_provider_preferences_v1", Context.MODE_PRIVATE)

    @Synchronized
    fun save(credential: CloudProviderCredential) {
        validate(credential)
        val all = readAll()
        all[credential.provider] = credential
        writeAll(all)
    }

    @Synchronized
    fun load(provider: CloudModelProvider): CloudProviderCredential? = readAll()[provider]

    @Synchronized
    fun configuredProviders(): Set<CloudModelProvider> = readAll().keys

    @Synchronized
    fun remove(provider: CloudModelProvider) {
        setEnabled(provider, false)
        val all = readAll()
        all.remove(provider)
        if (all.isEmpty()) {
            file.delete()
            deleteKeyIfPresent()
        } else {
            writeAll(all)
        }
        if (preferredProvider() == provider) {
            prefs.edit().remove(KEY_PREFERRED_PROVIDER).apply()
        }
    }

    fun setEnabled(provider: CloudModelProvider, enabled: Boolean) {
        prefs.edit().putBoolean(enabledKey(provider), enabled).apply()
    }

    fun isEnabled(provider: CloudModelProvider): Boolean =
        prefs.getBoolean(enabledKey(provider), false)

    fun setPreferredProvider(provider: CloudModelProvider) {
        prefs.edit().putString(KEY_PREFERRED_PROVIDER, provider.name).apply()
    }

    fun preferredProvider(): CloudModelProvider? =
        runCatching {
            prefs.getString(KEY_PREFERRED_PROVIDER, null)?.let(CloudModelProvider::valueOf)
        }.getOrNull()

    fun setGroqFallbackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GROQ_FALLBACK, enabled).apply()
    }

    fun isGroqFallbackEnabled(): Boolean = prefs.getBoolean(KEY_GROQ_FALLBACK, false)

    fun setLocalFallbackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCAL_FALLBACK, enabled).apply()
    }

    fun isLocalFallbackEnabled(): Boolean = prefs.getBoolean(KEY_LOCAL_FALLBACK, true)

    /** Long-term personal memory is never shared with a provider unless explicitly enabled. */
    fun setShareMemory(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHARE_MEMORY, enabled).apply()
    }

    fun shouldShareMemory(): Boolean = prefs.getBoolean(KEY_SHARE_MEMORY, false)

    @Synchronized
    fun clearAll() {
        file.delete()
        deleteKeyIfPresent()
        prefs.edit().clear().apply()
    }

    private fun readAll(): MutableMap<CloudModelProvider, CloudProviderCredential> {
        if (!file.isFile) return mutableMapOf()
        require(file.length() in (IV_BYTES + TAG_BYTES + 1).toLong()..MAX_FILE_BYTES) {
            "云端 API 凭据文件大小异常；原文件已保留。"
        }
        val packed = file.readBytes()
        try {
            val iv = packed.copyOfRange(0, IV_BYTES)
            val encrypted = packed.copyOfRange(IV_BYTES, packed.size)
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, existingKey(), GCMParameterSpec(128, iv))
                val plain = cipher.doFinal(encrypted)
                try {
                    val root = JSONObject(String(plain, Charsets.UTF_8))
                    val result = mutableMapOf<CloudModelProvider, CloudProviderCredential>()
                    CloudModelProvider.values().forEach { provider ->
                        val item = root.optJSONObject(provider.name) ?: return@forEach
                        val credential = CloudProviderCredential(
                            provider = provider,
                            apiKey = item.optString("apiKey"),
                            model = item.optString("model", provider.defaultModel)
                        )
                        validate(credential)
                        result[provider] = credential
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
            throw IllegalStateException("无法解密云端 API 配置。请重新保存密钥；本地聊天数据不受影响。", error)
        } finally {
            packed.fill(0)
        }
    }

    private fun writeAll(credentials: Map<CloudModelProvider, CloudProviderCredential>) {
        val root = JSONObject()
        credentials.forEach { (provider, credential) ->
            validate(credential)
            root.put(provider.name, JSONObject()
                .put("apiKey", credential.apiKey)
                .put("model", credential.model))
        }
        val plain = root.toString().toByteArray(Charsets.UTF_8)
        var encrypted: ByteArray? = null
        var iv: ByteArray? = null
        var packed: ByteArray? = null
        val temporary = File(file.parentFile, file.name + ".tmp")
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            encrypted = cipher.doFinal(plain)
            iv = cipher.iv
            packed = iv + encrypted
            require(packed.size <= MAX_FILE_BYTES) { "云端 API 配置超过安全大小限制。" }
            FileOutputStream(temporary).use { output ->
                output.write(packed)
                output.fd.sync()
            }
            Os.rename(temporary.absolutePath, file.absolutePath)
        } finally {
            temporary.delete()
            plain.fill(0)
            encrypted?.fill(0)
            iv?.fill(0)
            packed?.fill(0)
        }
    }

    private fun validate(credential: CloudProviderCredential) {
        require(credential.apiKey.isNotBlank() && credential.apiKey.length <= MAX_KEY_CHARS &&
            credential.apiKey.none { it.isWhitespace() }) {
            "API Key 不能为空、不能包含空白字符，且不能超过 8192 个字符。"
        }
        require(credential.model.isNotBlank() && credential.model.length <= MAX_MODEL_CHARS &&
            credential.model.none { it.isWhitespace() }) {
            "模型名称格式不正确。"
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(
            keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build())
        return generator.generateKey()
    }

    private fun existingKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return store.getKey(keyAlias, null) as? SecretKey
            ?: throw IllegalStateException("云端 API 加密密钥不存在。")
    }

    private fun deleteKeyIfPresent() {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (store.containsAlias(keyAlias)) store.deleteEntry(keyAlias)
    }

    private fun enabledKey(provider: CloudModelProvider) = "enabled_${provider.name.lowercase()}"

    companion object {
        private const val KEY_PREFERRED_PROVIDER = "preferred_provider"
        private const val KEY_LOCAL_FALLBACK = "local_fallback_enabled"
        private const val KEY_GROQ_FALLBACK = "groq_fallback_enabled"
        private const val KEY_SHARE_MEMORY = "share_long_term_memory"
        private const val IV_BYTES = 12
        private const val TAG_BYTES = 16
        private const val MAX_KEY_CHARS = 8192
        private const val MAX_MODEL_CHARS = 160
        private const val MAX_FILE_BYTES = 32 * 1024
    }
}
