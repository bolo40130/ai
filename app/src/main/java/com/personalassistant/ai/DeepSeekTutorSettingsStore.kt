package com.personalassistant.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class DeepSeekTutorCredentials(val proxyBaseUrl: String)

class DeepSeekTutorSettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val atomicFile = AtomicFile(appContext.getFileStreamPath("deepseek_tutor_credentials.enc"))
    private val keyAlias = "personal_ai_deepseek_tutor_v1"
    private val prefs = appContext.getSharedPreferences("deepseek_tutor_settings", Context.MODE_PRIVATE)

    @Synchronized
    fun save(credentials: DeepSeekTutorCredentials) {
        validate(credentials)
        val plain = credentials.proxyBaseUrl.trim().trimEnd('/').toByteArray(Charsets.UTF_8)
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
            output = atomicFile.startWrite()
            output.write(packed)
            atomicFile.finishWrite(output)
            output = null
        } catch (error: Exception) {
            if (output != null) atomicFile.failWrite(output)
            throw IllegalStateException("无法安全保存 DeepSeek 代理配置。", error)
        } finally {
            plain.fill(0)
            encrypted?.fill(0)
            iv?.fill(0)
            packed?.fill(0)
        }
    }

    @Synchronized
    fun load(): DeepSeekTutorCredentials? {
        if (!atomicFile.baseFile.exists()) return null
        val packed = atomicFile.openRead().use { it.readBytes() }
        try {
            require(packed.size > IV_BYTES + TAG_BYTES && packed.size <= MAX_FILE_BYTES) {
                "DeepSeek 配置文件不完整或超过大小限制。"
            }
            val iv = packed.copyOfRange(0, IV_BYTES)
            val encrypted = packed.copyOfRange(IV_BYTES, packed.size)
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, getExistingKey(), GCMParameterSpec(128, iv))
                val plain = cipher.doFinal(encrypted)
                try {
                    val text = String(plain, Charsets.UTF_8)
                    // Older development builds stored "URL\\nowner-token". Rewrite the file
                    // immediately so the retired owner token is no longer retained at rest.
                    val hadLegacyToken = text.indexOf('\n') >= 0
                    val result = DeepSeekTutorCredentials(text.substringBefore('\n'))
                    validate(result)
                    if (hadLegacyToken) save(result)
                    return result
                } finally {
                    plain.fill(0)
                }
            } finally {
                iv.fill(0)
                encrypted.fill(0)
            }
        } catch (error: Exception) {
            throw IllegalStateException("无法解密 DeepSeek 服务地址，请重新配置。", error)
        } finally {
            packed.fill(0)
        }
    }

    fun setPreferred(value: Boolean) {
        prefs.edit().putBoolean(KEY_PREFERRED, value).apply()
    }

    fun isPreferred(): Boolean = prefs.getBoolean(KEY_PREFERRED, false)

    fun setDepth(value: TutorDepth) {
        prefs.edit().putString(KEY_DEPTH, value.name).apply()
    }

    fun depth(): TutorDepth =
        runCatching { TutorDepth.valueOf(prefs.getString(KEY_DEPTH, TutorDepth.FAST.name) ?: TutorDepth.FAST.name) }
            .getOrDefault(TutorDepth.FAST)

    @Synchronized
    fun clearProxyConfiguration() {
        atomicFile.delete()
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(keyAlias)) keyStore.deleteEntry(keyAlias)
    }

    @Synchronized
    fun clear() {
        clearProxyConfiguration()
        prefs.edit().clear().apply()
    }

    private fun validate(credentials: DeepSeekTutorCredentials) {
        val base = credentials.proxyBaseUrl.trim().trimEnd('/')
        require(base.length in 9..2048) { "请输入有效的 HTTPS 代理基础地址。" }
        val url = URL(base)
        require(url.protocol.equals("https", true) && url.host.isNotBlank() &&
            url.userInfo == null && url.query == null && url.ref == null &&
            !base.endsWith("/v1/tutor/chat/completions")
        ) { "代理地址必须是 HTTPS 基础地址，不能包含账号密码、参数或完整 API 路径。" }
    }

    /** Loading must never silently provision a replacement key for existing ciphertext. */
    private fun getExistingKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keyStore.getKey(keyAlias, null) as? SecretKey
            ?: throw IllegalStateException("DeepSeek 配置加密密钥不存在。")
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
        private const val KEY_PREFERRED = "deepseek_preferred"
        private const val KEY_DEPTH = "deepseek_depth"
        private const val IV_BYTES = 12
        private const val TAG_BYTES = 16
        private const val MAX_FILE_BYTES = 16 * 1024
    }
}
