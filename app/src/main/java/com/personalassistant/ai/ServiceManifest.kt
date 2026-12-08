package com.personalassistant.ai

import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPublicKeySpec

internal data class VerifiedServiceManifest(
    val manifestVersion: String,
    val issuedAt: Long,
    val expiresAt: Long,
    val serviceEnabled: Boolean,
    val tutorBaseUrl: String?,
    val minimumAppVersionCode: Long,
    val payloadDigest: String
)

internal class ServiceManifestException(
    val code: String,
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

internal object ServiceManifestTrust {
    // Public verification key only. The matching private JWK is a deployment secret and is
    // never included in the app, source repository, manifest, or build configuration.
    const val PINNED_PUBLIC_JWK =
        """{"kty":"EC","crv":"P-256","x":"d6GyQKPS79foGV4Fz-U8BqHHNBXouqL4B7WcuopjaNU","y":"KqYRizi9HGcfERe1tfnmZlqlLDKcvz9j7H8DorVrkes"}"""
    const val BOOTSTRAP_URL =
        "https://raw.githubusercontent.com/bolo40130/ai/main/service-manifest.json"
}

internal object ServiceManifestVerifier {
    private const val MAX_ENVELOPE_CHARS = 48 * 1024
    private const val MAX_PAYLOAD_BYTES = 32 * 1024
    private const val MAX_MANIFEST_LIFETIME_MS = 24 * 60 * 60 * 1000L
    private const val CLOCK_SKEW_MS = 5 * 60 * 1000L

    fun verify(
        envelopeText: String,
        pinnedPublicJwk: String,
        nowMillis: Long = System.currentTimeMillis(),
        appVersionCode: Long = Long.MAX_VALUE
    ): VerifiedServiceManifest {
        if (envelopeText.length !in 2..MAX_ENVELOPE_CHARS) {
            throw ServiceManifestException("manifest_size_invalid", "托管服务配置文件大小不符合安全要求。")
        }
        try {
            val envelope = JSONObject(envelopeText)
            val payloadBytes = decodeBase64Url(envelope.getString("payload"))
            val signature = decodeBase64Url(envelope.getString("signature"))
            require(payloadBytes.isNotEmpty() && payloadBytes.size <= MAX_PAYLOAD_BYTES)
            require(signature.size == 64)

            val jwk = JSONObject(pinnedPublicJwk)
            require(jwk.optString("kty") == "EC" && jwk.optString("crv") == "P-256")
            require(!jwk.has("d"))
            val x = decodeBase64Url(jwk.getString("x"))
            val y = decodeBase64Url(jwk.getString("y"))
            require(x.size == 32 && y.size == 32)
            val parameters = AlgorithmParameters.getInstance("EC").apply {
                init(ECGenParameterSpec("secp256r1"))
            }.getParameterSpec(ECParameterSpec::class.java)
            val publicKey = KeyFactory.getInstance("EC").generatePublic(
                ECPublicKeySpec(
                    java.security.spec.ECPoint(java.math.BigInteger(1, x), java.math.BigInteger(1, y)),
                    parameters
                )
            )
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(publicKey)
            verifier.update(payloadBytes)
            require(verifier.verify(ecdsaP1363ToDer(signature))) {
                "Service manifest signature is invalid."
            }

            val payloadDigest = encodeBase64Url(
                java.security.MessageDigest.getInstance("SHA-256").digest(payloadBytes)
            )
            val payload = JSONObject(String(payloadBytes, Charsets.UTF_8))
            require(payload.getInt("schemaVersion") == 1)
            val version = payload.getString("manifestVersion")
            require(version.isNotBlank() && version.length <= 80)
            val issuedAt = payload.getLong("issuedAt")
            val expiresAt = payload.getLong("expiresAt")
            require(issuedAt <= nowMillis + CLOCK_SKEW_MS)
            require(expiresAt > nowMillis)
            require(expiresAt > issuedAt && expiresAt - issuedAt <= MAX_MANIFEST_LIFETIME_MS)
            val minimumVersion = payload.getLong("minimumAppVersionCode")
            require(minimumVersion >= 1)
            if (appVersionCode < minimumVersion) {
                throw ServiceManifestException(
                    "app_update_required",
                    "联网教学服务已升级，请先更新应用后继续使用。"
                )
            }
            val enabled = payload.getBoolean("serviceEnabled")
            val baseUrl = if (payload.isNull("tutorBaseUrl")) null else payload.getString("tutorBaseUrl")
            if (enabled) {
                require(!baseUrl.isNullOrBlank())
                val url = URL(baseUrl)
                require(url.protocol.equals("https", true) && url.host.isNotBlank() &&
                    url.userInfo == null && url.query == null && url.ref == null &&
                    (url.path.isNullOrEmpty() || url.path == "/"))
            } else {
                require(baseUrl == null)
            }
            x.fill(0)
            y.fill(0)
            payloadBytes.fill(0)
            signature.fill(0)
            return VerifiedServiceManifest(version, issuedAt, expiresAt, enabled, baseUrl, minimumVersion, payloadDigest)
        } catch (error: ServiceManifestException) {
            throw error
        } catch (error: Exception) {
            throw ServiceManifestException(
                "manifest_verification_failed",
                "托管服务安全验证未通过，已暂停联网教学。",
                error
            )
        }
    }
}

internal class ServiceManifestClient(
    private val manifestUrl: String = ServiceManifestTrust.BOOTSTRAP_URL,
    private val pinnedPublicJwk: String = ServiceManifestTrust.PINNED_PUBLIC_JWK
) {
    fun fetch(
        nowMillis: Long = System.currentTimeMillis(),
        appVersionCode: Long = Long.MAX_VALUE
    ): VerifiedServiceManifest {
        if (pinnedPublicJwk.isBlank()) {
            throw ServiceManifestException(
                "manifest_key_not_configured",
                "托管服务安全验证尚未配置，联网教学暂不可用。"
            )
        }
        val url = try { URL(manifestUrl) } catch (error: Exception) {
            throw ServiceManifestException("manifest_url_invalid", "托管服务地址无效。", error)
        }
        require(url.protocol.equals("https", true) && url.host.isNotBlank() &&
            url.userInfo == null && url.query == null && url.ref == null) {
            "Service manifest bootstrap URL must use HTTPS."
        }
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                throw ServiceManifestException(
                    "manifest_fetch_failed",
                    "暂时无法取得托管服务配置，联网教学暂不可用（HTTP $status）。"
                )
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val result = StringBuilder()
                val buffer = CharArray(2048)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (result.length + count > MAX_RESPONSE_CHARS) {
                        throw ServiceManifestException(
                            "manifest_size_invalid",
                            "托管服务配置文件超过安全大小限制。"
                        )
                    }
                    result.append(buffer, 0, count)
                }
                result.toString()
            }
            return ServiceManifestVerifier.verify(body, pinnedPublicJwk, nowMillis, appVersionCode)
        } catch (error: ServiceManifestException) {
            throw error
        } catch (error: IOException) {
            throw ServiceManifestException(
                "manifest_network_unavailable",
                "暂时无法连接托管服务配置，离线学习仍可继续。",
                error
            )
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 8_000
        private const val MAX_RESPONSE_CHARS = 48 * 1024
    }
}


internal object ServiceManifestReplayPolicy {
    fun isRollback(lastIssuedAt: Long, lastDigest: String?, candidate: VerifiedServiceManifest): Boolean =
        candidate.issuedAt < lastIssuedAt ||
            (candidate.issuedAt == lastIssuedAt && lastDigest != null && candidate.payloadDigest != lastDigest)
}

internal class ServiceManifestReplayGuard(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "service_manifest_trust",
        Context.MODE_PRIVATE
    )

    @Synchronized
    fun accept(manifest: VerifiedServiceManifest) {
        val lastIssuedAt = prefs.getLong(KEY_ISSUED_AT, 0L)
        val lastDigest = prefs.getString(KEY_DIGEST, null)
        if (ServiceManifestReplayPolicy.isRollback(lastIssuedAt, lastDigest, manifest)) {
            throw ServiceManifestException(
                "manifest_rollback_rejected",
                "托管服务配置版本异常，已阻止回退到旧服务配置。"
            )
        }
        if (manifest.issuedAt > lastIssuedAt || lastDigest == null) {
            check(prefs.edit()
                .putLong(KEY_ISSUED_AT, manifest.issuedAt)
                .putString(KEY_DIGEST, manifest.payloadDigest)
                .commit()) {
                "Unable to persist the trusted service manifest version."
            }
        }
    }

    private companion object {
        const val KEY_ISSUED_AT = "last_issued_at"
        const val KEY_DIGEST = "last_payload_digest"
    }
}

internal class ManagedTutorServiceConnector(
    context: Context,
    private val manifestClient: ServiceManifestClient = ServiceManifestClient()
) {
    private val appContext = context.applicationContext
    private val lock = Any()
    private val replayGuard = ServiceManifestReplayGuard(appContext)
    @Volatile private var cachedManifest: VerifiedServiceManifest? = null
    @Volatile private var enrollmentClient: DeviceEnrollmentClient? = null

    fun resolveBaseUrl(): String = resolveEnrollmentClient().first

    fun ensureSession(): DeviceSession = resolveEnrollmentClient().second.ensureSession()

    fun installId(): String = resolveEnrollmentClient().second.installId()

    private fun resolveEnrollmentClient(): Pair<String, DeviceEnrollmentClient> = synchronized(lock) {
        val now = System.currentTimeMillis()
        val existingManifest = cachedManifest
        val existingClient = enrollmentClient
        if (existingManifest != null &&
            existingManifest.expiresAt > now + MANIFEST_REFRESH_SKEW_MS) {
            if (!existingManifest.serviceEnabled || existingManifest.tutorBaseUrl.isNullOrBlank()) {
                throw serviceUnavailable()
            }
            if (existingClient != null) {
                return@synchronized existingManifest.tutorBaseUrl to existingClient
            }
        }
        if (lastManifestFailure != null && now - lastManifestAttemptAt < FAILURE_RETRY_DELAY_MS) {
            throw lastManifestFailure!!
        }
        val versionCode = appContext.packageManager.getPackageInfo(appContext.packageName, 0).let {
            if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong()
        }
        val manifest = try {
            manifestClient.fetch(appVersionCode = versionCode).also(replayGuard::accept)
        } catch (error: ServiceManifestException) {
            lastManifestAttemptAt = now
            lastManifestFailure = error
            throw error
        }
        lastManifestFailure = null
        lastManifestAttemptAt = now
        cachedManifest = manifest
        if (!manifest.serviceEnabled || manifest.tutorBaseUrl.isNullOrBlank()) {
            enrollmentClient = null
            throw serviceUnavailable()
        }
        val client = DeviceEnrollmentClient(appContext, manifest.tutorBaseUrl)
        enrollmentClient = client
        manifest.tutorBaseUrl to client
    }

    private fun serviceUnavailable() = ServiceManifestException(
        "service_unavailable",
        "托管联网教学服务暂未开放。你仍可继续使用本地词库和离线语音。"
    )

    @Volatile private var lastManifestAttemptAt: Long = 0
    @Volatile private var lastManifestFailure: ServiceManifestException? = null

    private companion object {
        const val MANIFEST_REFRESH_SKEW_MS = 2 * 60 * 1000L
        const val FAILURE_RETRY_DELAY_MS = 30_000L
    }
}
