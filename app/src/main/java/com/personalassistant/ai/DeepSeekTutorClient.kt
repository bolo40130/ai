package com.personalassistant.ai

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean

internal fun localizeDeepSeekTutorError(status: Int, detail: String): String {
    val normalized = detail.lowercase()
    return when {
        normalized.contains("budget_exhausted") ->
            "云端学习额度已达到当前限额。你仍可继续使用本地词库和离线语音，额度恢复后可继续使用云端教学。"
        status == 401 || status == 403 -> "联网教学授权已失效或权限不足，请重新连接服务。"
        status == 413 -> "图片或文本请求过大，请缩小图片或分段发送。"
        status == 429 -> "联网教学请求过于频繁，请稍后再试。"
        status >= 500 -> "联网教学服务暂时不可用（HTTP $status），本地词库和语音仍可使用。"
        normalized.contains("quota") -> "联网教学额度暂时不可用，请稍后重试。"
        else -> "联网教学请求失败（HTTP $status），请检查服务配置。"
    }
}

/**
 * Android client for the Personal AI tutor proxy.
 *
 * The DeepSeek provider key exists only on the server. The app obtains a short-lived,
 * installation-bound session through a signed Android Keystore challenge; no shared
 * permanent owner token or provider secret is embedded in the APK.
 *
 * Proxy contract:
 * POST /v1/tutor/chat/completions
 * Authorization: Bearer <short-lived device session>
 * X-Install-Id: <random installation identity>
 * JSON: { "mode":"fast|deep", "stream":true, "messages":[...] }
 * Response: server-sent events with content deltas and optional safe URL citations.
 */
class DeepSeekTutorClient internal constructor(
    private val proxyBaseUrlProvider: () -> String,
    private val sessionTokenProvider: (String) -> String?,
    private val installIdProvider: (String) -> String?,
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    }
) {
    data class TutorCitation(
        val title: String,
        val url: String,
        val startIndex: Int,
        val endIndex: Int
    )

    data class Callbacks(
        val onChunk: (String) -> Unit,
        val onComplete: () -> Unit,
        val onError: (String) -> Unit,
        val onCancelled: () -> Unit = {},
        val onCitation: (TutorCitation) -> Unit = {},
        val onSettled: () -> Unit = {}
    )

    class RequestHandle internal constructor(
        private val cancelled: AtomicBoolean,
        @Volatile private var connection: HttpURLConnection?
    ) {
        fun cancel() {
            cancelled.set(true)
            runCatching { connection?.disconnect() }
        }

        internal fun attach(value: HttpURLConnection?) {
            connection = value
            if (cancelled.get()) runCatching { value?.disconnect() }
        }
    }

    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var active: RequestHandle? = null
    @Volatile var isGenerating: Boolean = false
        private set

    fun stream(
        prompt: TutorPrompt,
        image: PreparedTutorImage? = null,
        callbacks: Callbacks
    ): RequestHandle {
        active?.cancel()
        val cancelled = AtomicBoolean(false)
        val handle = RequestHandle(cancelled, null)
        active = handle
        isGenerating = true
        try {
            executor.execute {
                var connection: HttpURLConnection? = null
                var receivedContent = false
                val terminal = AtomicBoolean(false)
                try {
                    // A superseded or closed request may have been queued behind an
                    // active stream. Settle it without resolving credentials or opening
                    // a connection.
                    if (cancelled.get()) return@execute
                    val proxyBaseUrl = proxyBaseUrlProvider()
                    val endpoint = buildEndpoint(proxyBaseUrl)
                    val token = sessionTokenProvider(proxyBaseUrl)?.trim().orEmpty()
                    val installId = installIdProvider(proxyBaseUrl)?.trim().orEmpty()
                    require(installId.length in 16..64 && installId.all { it.isLetterOrDigit() || it == '-' || it == '_' }) {
                        "设备安装身份不可用，请重新启动应用。"
                    }
                    require(token.isNotBlank() && token.length <= MAX_ACCESS_TOKEN_CHARS) {
                        "安全会话已过期，请重新连接联网教学服务。"
                    }
                    if (cancelled.get()) return@execute

                    if (image != null) {
                        require(image.mediaType == "image/jpeg" &&
                            image.bytes.isNotEmpty() &&
                            image.bytes.size <= TutorImagePreprocessor.MAX_UPLOAD_BYTES
                        ) { "图片格式或大小不符合上传要求，请重新选择。" }
                    }
                    val userContent: Any = if (image == null) {
                        prompt.user
                    } else {
                        val dataUrl = "data:image/jpeg;base64," +
                            Base64.getEncoder().encodeToString(image.bytes)
                        JSONArray()
                            .put(JSONObject().put("type", "text").put("text", prompt.user))
                            .put(JSONObject().put("type", "image_url").put(
                                "image_url",
                                JSONObject().put("url", dataUrl).put("detail", "high")
                            ))
                    }
                    val request = JSONObject()
                        .put("mode", if (prompt.depth == TutorDepth.DEEP) "deep" else "fast")
                        .put("stream", true)
                        .put("messages", JSONArray()
                            .put(JSONObject().put("role", "system").put("content", prompt.system))
                            .put(JSONObject().put("role", "user").put("content", userContent)))
                    val activeConnection = connectionFactory(URL(endpoint)).apply {
                        requestMethod = "POST"
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        instanceFollowRedirects = false
                        useCaches = false
                        doOutput = true
                        setRequestProperty("Authorization", "Bearer $token")
                        setRequestProperty("X-Install-Id", installId)
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                        setRequestProperty("Accept", "text/event-stream")
                        setRequestProperty("Cache-Control", "no-store")
                    }
                    connection = activeConnection
                    handle.attach(activeConnection)
                    // Cancellation can race with connection creation while the handle
                    // has no connection to disconnect. Re-check after attach so a
                    // cancelled request never writes its body to the new connection.
                    if (cancelled.get()) return@execute
                    val body = request.toString().toByteArray(Charsets.UTF_8)
                    try {
                        require(body.size <= MAX_REQUEST_BYTES) { "教学请求超过安全大小限制，请缩短内容。" }
                        activeConnection.outputStream.use { it.write(body) }
                    } finally {
                        body.fill(0)
                    }

                    if (cancelled.get()) return@execute
                    val status = activeConnection.responseCode
                    if (status !in 200..299) {
                        val detail = readError(activeConnection)
                        throw IllegalStateException(localizeError(status, detail))
                    }
                    val contentType = activeConnection.contentType.orEmpty()
                    require(contentType.contains("text/event-stream", ignoreCase = true)) {
                        "教学服务返回了无法识别的数据格式，请稍后重试。"
                    }
                    BufferedReader(InputStreamReader(activeConnection.inputStream, Charsets.UTF_8)).use { reader ->
                        var totalChars = 0L
                        while (!cancelled.get()) {
                            val line = readBoundedLine(reader) ?: break
                            totalChars += line.length + 1L
                            if (totalChars > MAX_STREAM_CHARS) {
                                throw IOException("教学回复超过安全长度限制。")
                            }
                            if (!line.startsWith("data:")) continue
                            val payload = line.substringAfter("data:").trim()
                            if (payload.isBlank() || payload == "[DONE]") continue
                            val json = try { JSONObject(payload) } catch (_: Exception) { continue }
                            val providerError = json.optJSONObject("error")
                            if (providerError != null) {
                                throw IOException(
                                    providerError.optString("message").take(400)
                                        .ifBlank { "模型生成未完整完成，请重试。" }
                                )
                            }
                            val choices = json.optJSONArray("choices") ?: continue
                            val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: continue
                            val content = delta.optString("content").takeIf { it.isNotEmpty() }
                            if (content != null) {
                                receivedContent = true
                                callbacks.onChunk(content)
                            }
                            val annotations = delta.optJSONArray("annotations")
                            if (annotations != null) {
                                for (index in 0 until annotations.length()) {
                                    val citation = annotations.optJSONObject(index)?.optJSONObject("url_citation") ?: continue
                                    val url = citation.optString("url")
                                    if (!url.startsWith("https://", true) && !url.startsWith("http://", true)) continue
                                    callbacks.onCitation(
                                        TutorCitation(
                                            title = citation.optString("title").take(300),
                                            url = url.take(2048),
                                            startIndex = citation.optInt("start_index", 0).coerceAtLeast(0),
                                            endIndex = citation.optInt("end_index", 0).coerceAtLeast(0)
                                        )
                                    )
                                }
                            }
                        }
                    }
                    if (!cancelled.get() && terminal.compareAndSet(false, true)) {
                        if (receivedContent) callbacks.onComplete()
                        else callbacks.onError("教学服务没有返回有效内容，请重试。")
                    }
                } catch (error: Exception) {
                    if (!cancelled.get() && terminal.compareAndSet(false, true)) {
                        callbacks.onError(error.message?.take(400) ?: "联网教学请求失败，请检查网络。")
                    }
                } finally {
                    runCatching { connection?.disconnect() }
                    handle.attach(null)
                    if (cancelled.get() && terminal.compareAndSet(false, true)) {
                        runCatching { callbacks.onCancelled() }
                    }
                    if (active === handle) active = null
                    isGenerating = active != null
                    runCatching { callbacks.onSettled() }
                }
            }
        } catch (error: Exception) {
            if (active === handle) active = null
            isGenerating = active != null
            callbacks.onError(error.message ?: "无法启动联网教学请求。")
            runCatching { callbacks.onSettled() }
        }
        return handle
    }

    fun cancelActive() {
        active?.cancel()
    }

    fun close() {
        active?.cancel()
        active = null
        isGenerating = false
        // Drain queued requests instead of dropping their Runnables. Each queued
        // handle has already been cancelled when it was superseded; allowing the
        // executor to drain guarantees its cancellation and settled callbacks run.
        executor.shutdown()
    }

    private fun buildEndpoint(base: String): String {
        val normalized = base.trim().trimEnd('/')
        val parsed = URL(normalized)
        require(parsed.protocol.equals("https", ignoreCase = true)) {
            "联网教学代理必须使用 HTTPS。"
        }
        require(parsed.host.isNotBlank() && parsed.userInfo == null && parsed.query == null && parsed.ref == null) {
            "联网教学代理地址无效。"
        }
        require(!normalized.endsWith("/v1/tutor/chat/completions")) {
            "请配置代理基础地址，不要重复填写 API 路径。"
        }
        return "$normalized/v1/tutor/chat/completions"
    }

    private fun readBoundedLine(reader: BufferedReader): String? {
        val line = StringBuilder()
        while (true) {
            val value = reader.read()
            if (value < 0) return if (line.isEmpty()) null else line.toString()
            if (value == 10) return line.toString()
            if (value != 13) line.append(value.toChar())
            if (line.length > MAX_SSE_LINE_CHARS) throw IOException("教学服务数据行过长。")
        }
    }

    private fun readError(connection: HttpURLConnection): String {
        val stream = connection.errorStream ?: return ""
        return stream.bufferedReader(Charsets.UTF_8).use { reader ->
            val output = StringBuilder()
            val buffer = CharArray(512)
            while (output.length < MAX_ERROR_CHARS) {
                val count = reader.read(buffer, 0, minOf(buffer.size, MAX_ERROR_CHARS - output.length))
                if (count < 0) break
                output.append(buffer, 0, count)
            }
            output.toString()
        }
    }

    private fun localizeError(status: Int, detail: String): String =
        localizeDeepSeekTutorError(status, detail)

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 90_000
        private const val MAX_ACCESS_TOKEN_CHARS = 4 * 1024
        private const val MAX_REQUEST_BYTES = 4_000_000
        private const val MAX_SSE_LINE_CHARS = 64 * 1024
        private const val MAX_STREAM_CHARS = 2L * 1024L * 1024L
        private const val MAX_ERROR_CHARS = 4 * 1024
    }
}
