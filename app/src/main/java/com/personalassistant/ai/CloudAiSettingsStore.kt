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
        require(credentials.apiToken.isNotBlank()) { "API Token 不能为空。" }
        require(credentials.modelId.isNotBlank() && credentials.modelId.length <= 160) {
            "模型名称无效。"
        }
        val plain = listOf(credentials.accountId, credentials.apiToken, credentials.modelId)
            .joinToString("\n").toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plain)
        val output = cipher.iv + encrypted
        val temporary = File(credentialFile.parentFile, credentialFile.name + ".tmp")
        try {
            FileOutputStream(temporary).use { stream ->
                stream.write(output)
                stream.fd.sync()
            }
            if (credentialFile.exists() && !credentialFile.delete()) {
                throw IllegalStateException("无法替换旧的加密凭据文件。")
            }
            if (!temporary.renameTo(credentialFile)) {
                throw IllegalStateException("无法安全保存加密凭据。")
            }
        } finally {
            temporary.delete()
            plain.fill(0)
            encrypted.fill(0)
            output.fill(0)
        }
    }

    @Synchronized
    fun load(): CloudAiCredentials? {
        if (!credentialFile.isFile) return null
        val packed = credentialFile.readBytes()
        try {
            require(packed.size > GCM_IV_BYTES + GCM_TAG_BYTES) {
                "联网 AI 凭据文件不完整；请重新配置。"
            }
            val iv = packed.copyOfRange(0, GCM_IV_BYTES)
            val encrypted = packed.copyOfRange(GCM_IV_BYTES, packed.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(encrypted)
            try {
                val parts = String(plain, Charsets.UTF_8).split('\n')
                require(parts.size == 3 && ACCOUNT_ID.matches(parts[0]) &&
                    parts[1].isNotBlank() && parts[2].isNotBlank()
                ) { "联网 AI 凭据内容无效；请重新配置。" }
                return CloudAiCredentials(parts[0], parts[1], parts[2])
            } finally {
                plain.fill(0)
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

    @Synchronized
    fun clear() {
        credentialFile.delete()
        prefs.edit().remove(KEY_CLOUD_PREFERRED).remove(KEY_SHARE_MEMORY).apply()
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
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BYTES = 16
        private val ACCOUNT_ID = Regex("^[a-fA-F0-9]{32}$")
    }
}
