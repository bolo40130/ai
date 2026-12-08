package com.personalassistant.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import org.json.JSONObject
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class DeviceSession(val token: String, val expiresAt: Long)

internal class DeviceIdentityStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("managed_device_identity", Context.MODE_PRIVATE)
    private val keyAlias = "personal_ai_device_signing_p256_v1"

    @Synchronized
    fun installId(): String = synchronized(IDENTITY_LOCK) {
        prefs.getString(KEY_INSTALL_ID, null)?.let { return@synchronized it }
        val bytes = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        val id = encodeBase64Url(bytes)
        bytes.fill(0)
        check(prefs.edit().putString(KEY_INSTALL_ID, id).commit()) {
            "Unable to persist the installation identity."
        }
        id
    }

    @Synchronized
    fun keyPair(): KeyPair = synchronized(IDENTITY_LOCK) {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val privateKey = keyStore.getKey(keyAlias, null) as? PrivateKey
        val publicKey = keyStore.getCertificate(keyAlias)?.publicKey
        if (privateKey != null && publicKey != null) return@synchronized KeyPair(publicKey, privateKey)
        require(privateKey == null && publicKey == null) { "Device signing key is incomplete." }
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
        generator.initialize(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            )
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setUserAuthenticationRequired(false)
                .build()
        )
        generator.generateKeyPair()
    }

    @Synchronized
    fun clear() = synchronized(IDENTITY_LOCK) {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(keyAlias)) keyStore.deleteEntry(keyAlias)
        check(prefs.edit().remove(KEY_INSTALL_ID).commit()) {
            "Unable to clear the installation identity."
        }
    }

    private companion object {
        const val KEY_INSTALL_ID = "install_id"
        val IDENTITY_LOCK = Any()
    }
}

internal class DeviceSessionStore(context: Context) {
    private val appContext = context.applicationContext
    private val file = AtomicFile(appContext.getFileStreamPath("managed_device_session.enc"))
    private val keyAlias = "personal_ai_device_session_aes_v1"

    @Synchronized
    fun save(session: DeviceSession) {
        require(session.token.length in 40..128 && session.expiresAt > System.currentTimeMillis())
        val plain = (session.expiresAt.toString() + "\n" + session.token).toByteArray(Charsets.UTF_8)
        var output: FileOutputStream? = null
        var encrypted: ByteArray? = null
        var packed: ByteArray? = null
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val ciphertext = cipher.doFinal(plain)
            encrypted = ciphertext
            packed = cipher.iv + ciphertext
            output = file.startWrite()
            output.write(packed)
            file.finishWrite(output)
            output = null
        } catch (error: Exception) {
            if (output != null) file.failWrite(output)
            throw IllegalStateException("Unable to securely save the device session.", error)
        } finally {
            plain.fill(0)
            encrypted?.fill(0)
            packed?.fill(0)
        }
    }

    @Synchronized
    fun load(): DeviceSession? {
        if (!file.baseFile.exists()) return null
        val packed = file.openRead().use { it.readBytes() }
        try {
            require(packed.size > IV_BYTES + TAG_BYTES && packed.size <= MAX_FILE_BYTES)
            val iv = packed.copyOfRange(0, IV_BYTES)
            val encrypted = packed.copyOfRange(IV_BYTES, packed.size)
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, getExistingKey(), GCMParameterSpec(128, iv))
                val plain = cipher.doFinal(encrypted)
                try {
                    val text = String(plain, Charsets.UTF_8)
                    val split = text.indexOf('\n')
                    require(split > 0 && split < text.lastIndex)
                    val expiry = text.substring(0, split).toLong()
                    val token = text.substring(split + 1)
                    require(token.length in 40..128)
                    return DeviceSession(token, expiry)
                } finally {
                    plain.fill(0)
                }
            } finally {
                iv.fill(0)
                encrypted.fill(0)
            }
        } catch (error: Exception) {
            throw IllegalStateException("Unable to decrypt the managed device session.", error)
        } finally {
            packed.fill(0)
        }
    }

    @Synchronized
    fun clear() {
        file.delete()
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(keyAlias)) keyStore.deleteEntry(keyAlias)
    }

    private fun getExistingKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keyStore.getKey(keyAlias, null) as? SecretKey
            ?: throw IllegalStateException("Device session encryption key is missing.")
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

    private companion object {
        const val IV_BYTES = 12
        const val TAG_BYTES = 16
        const val MAX_FILE_BYTES = 16 * 1024
    }
}

/**
 * Synchronous enrollment API. Call from an IO/background executor only.
 * serviceBaseUrl is supplied by the future pinned service-manifest bootstrap, never by the end user.
 */
internal class DeviceEnrollmentClient(
    context: Context,
    serviceBaseUrl: String
) {
    private val baseUrl = validateBaseUrl(serviceBaseUrl)
    private val identity = DeviceIdentityStore(context)
    private val sessions = DeviceSessionStore(context)

    fun installId(): String = identity.installId()

    fun currentSessionToken(): String? = runCatching { sessions.load()?.token }.getOrNull()

    @Synchronized
    fun ensureSession(): DeviceSession = synchronized(SESSION_LOCK) {
        val existing = sessions.load()
        if (existing != null && existing.expiresAt > System.currentTimeMillis() + REFRESH_SKEW_MS) {
            return@synchronized existing
        }
        if (existing != null) return@synchronized refresh()
        try {
            enroll()
        } catch (error: DeviceEnrollmentException) {
            if (error.code == "installation_key_already_registered") refresh() else throw error
        }
    }

    @Synchronized
    fun enroll(): DeviceSession {
        val pair = identity.keyPair()
        val publicKey = p256PublicJwk(pair.public as java.security.interfaces.ECPublicKey)
        val challenge = request("/v1/device/challenge", JSONObject()
            .put("installId", identity.installId())
            .put("purpose", "enroll")
            .put("publicKeyJwk", publicKey))
        return issue("/v1/device/enroll", challenge, pair.private)
    }

    @Synchronized
    fun refresh(): DeviceSession {
        val pair = identity.keyPair()
        val challenge = request("/v1/device/challenge", JSONObject()
            .put("installId", identity.installId())
            .put("purpose", "refresh"))
        return issue("/v1/device/refresh", challenge, pair.private)
    }

    @Synchronized
    fun revoke() = synchronized(SESSION_LOCK) {
        val pair = identity.keyPair()
        val challenge = request("/v1/device/challenge", JSONObject()
            .put("installId", identity.installId())
            .put("purpose", "revoke"))
        val signed = signedRequest("/v1/device/revoke", challenge, pair.private)
        if (!signed.optBoolean("revoked", false)) throw IllegalStateException("Device session revocation was not confirmed.")
        sessions.clear()
        identity.clear()
    }

    private fun issue(path: String, challenge: JSONObject, privateKey: PrivateKey): DeviceSession {
        val response = signedRequest(path, challenge, privateKey)
        val session = DeviceSession(
            response.getString("sessionToken"),
            response.getLong("expiresAt")
        )
        sessions.save(session)
        return session
    }

    private fun signedRequest(path: String, challenge: JSONObject, privateKey: PrivateKey): JSONObject {
        val message = challenge.getString("message").toByteArray(Charsets.UTF_8)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(privateKey)
        signer.update(message)
        val signature = encodeBase64Url(ecdsaDerToP1363(signer.sign()))
        return request(path, JSONObject()
            .put("installId", identity.installId())
            .put("challengeId", challenge.getString("challengeId"))
            .put("signature", signature))
    }

    private fun request(path: String, body: JSONObject): JSONObject {
        val connection = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            useCaches = false
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
        }
        try {
            val bytes = body.toString().toByteArray(Charsets.UTF_8)
            require(bytes.size <= MAX_REQUEST_BYTES) { "Device enrollment request is too large." }
            connection.outputStream.use { it.write(bytes) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val result = StringBuilder()
                val buffer = CharArray(2048)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (result.length + count > MAX_RESPONSE_CHARS) {
                        throw IllegalStateException("Device enrollment response exceeded the size limit.")
                    }
                    result.append(buffer, 0, count)
                }
                result.toString()
            }.orEmpty()
            val response = runCatching { JSONObject(responseText) }.getOrElse { JSONObject() }
            if (status !in 200..299) {
                val error = response.optString("error", "device_enrollment_failed")
                throw DeviceEnrollmentException(status, error)
            }
            return response
        } finally {
            connection.disconnect()
        }
    }

    private fun validateBaseUrl(value: String): String {
        val normalized = value.trim().trimEnd('/')
        require(normalized.length in 9..2048)
        val parsed = URL(normalized)
        require(parsed.protocol.equals("https", true) && parsed.host.isNotBlank() &&
            parsed.userInfo == null && parsed.query == null && parsed.ref == null)
        return normalized
    }

    private companion object {
        val SESSION_LOCK = Any()
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 15_000
        const val MAX_REQUEST_BYTES = 16 * 1024
        const val MAX_RESPONSE_CHARS = 32 * 1024
        const val REFRESH_SKEW_MS = 2 * 60 * 1000L
    }
}

internal class DeviceEnrollmentException(val status: Int, val code: String) :
    IllegalStateException("Device enrollment failed: $code (HTTP $status).")
