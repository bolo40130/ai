package com.personalassistant.ai

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class CloudProviderFailure(
    val provider: CloudTutorProvider,
    val httpStatus: Int?,
    val quotaLimited: Boolean,
    val message: String,
    /** True only for provider quota/outage or a transient network failure. */
    val fallbackEligible: Boolean = false
)

/**
 * Direct, streaming BYOK transport for Gemini and Groq.
 *
 * It deliberately performs no automatic retries: a timed-out request may already have
 * consumed provider quota. The caller may fail over only to a separately enabled and
 * consented provider. API keys are sent in headers, never query parameters or logs.
 */
class CloudTutorProviderClient(
    private val connectionFactory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
) {
    data class Callbacks(
        val onChunk: (String) -> Unit,
        val onComplete: () -> Unit,
        val onError: (CloudProviderFailure) -> Unit,
        val onCancelled: () -> Unit = {},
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
        provider: CloudTutorProvider,
        apiKey: String,
        prompt: TutorPrompt,
        image: PreparedTutorImage? = null,
        cancelPrevious: Boolean = true,
        callbacks: Callbacks
    ): RequestHandle {
        require(provider != CloudTutorProvider.LOCAL_QWEN)
        require(apiKey.isNotBlank() && apiKey.length <= MAX_API_KEY_CHARS)
        require(image == null || provider == CloudTutorProvider.GEMINI) {
            "图片请求仅发送给已启用的 Gemini；Groq 备用服务不会收到图片。"
        }
        // Failover may enqueue a replacement from the current request's onError
        // callback. In that case the old request is already terminal and must not
        // receive a synthetic user-cancel callback.
        if (cancelPrevious) active?.cancel()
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
                    if (cancelled.get()) return@execute
                    val endpoint = endpoint(provider)
                    val request = requestBody(provider, prompt, image)
                    val conn = connectionFactory(URL(endpoint))
                    connection = conn
                    handle.attach(conn)
                    conn.requestMethod = "POST"
                    conn.connectTimeout = CONNECT_TIMEOUT_MS
                    conn.readTimeout = READ_TIMEOUT_MS
                    conn.instanceFollowRedirects = false
                    conn.useCaches = false
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.setRequestProperty("Accept", "text/event-stream")
                    conn.setRequestProperty("Cache-Control", "no-store")
                    when (provider) {
                        CloudTutorProvider.GEMINI -> conn.setRequestProperty("x-goog-api-key", apiKey)
                        CloudTutorProvider.GROQ -> conn.setRequestProperty("Authorization", "Bearer $apiKey")
                        CloudTutorProvider.LOCAL_QWEN -> error("Local Qwen has no cloud transport")
                    }
                    if (cancelled.get()) return@execute
                    val body = request.toString().toByteArray(Charsets.UTF_8)
                    try {
                        require(body.size <= MAX_REQUEST_BYTES) { "教学请求超过安全大小限制，请缩短内容或图片。" }
                        conn.outputStream.use { it.write(body) }
                    } finally {
                        body.fill(0)
                    }
                    if (cancelled.get()) return@execute
                    val status = conn.responseCode
                    if (status !in 200..299) {
                        val detail = readError(conn)
                        throw ProviderHttpException(
                            status = status,
                            detail = detail,
                            localized = localizeError(provider, status, detail)
                        )
                    }
                    require(conn.contentType.orEmpty().contains("text/event-stream", ignoreCase = true)) {
                        "服务商返回了无法识别的数据格式，请检查模型设置或稍后重试。"
                    }
                    BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                        var totalChars = 0L
                        while (!cancelled.get()) {
                            val line = readBoundedLine(reader) ?: break
                            totalChars += line.length + 1L
                            if (totalChars > MAX_STREAM_CHARS) throw IOException("云端回复超过安全长度限制。")
                            if (!line.startsWith("data:")) continue
                            val payload = line.substringAfter("data:").trim()
                            if (payload.isBlank() || payload == "[DONE]") continue
                            val json = runCatching { JSONObject(payload) }.getOrNull() ?: continue
                            val text = when (provider) {
                                CloudTutorProvider.GEMINI -> extractGeminiText(json)
                                CloudTutorProvider.GROQ -> extractGroqText(json)
                                CloudTutorProvider.LOCAL_QWEN -> ""
                            }
                            if (text.isNotEmpty()) {
                                receivedContent = true
                                callbacks.onChunk(text)
                            }
                        }
                    }
                    if (!cancelled.get() && terminal.compareAndSet(false, true)) {
                        if (receivedContent) callbacks.onComplete()
                        else callbacks.onError(
                            CloudProviderFailure(
                                provider, null, false,
                                "云端模型没有返回有效内容，请检查模型名称和 API 权限。"
                            )
                        )
                    }
                } catch (error: Exception) {
                    if (!cancelled.get() && terminal.compareAndSet(false, true)) {
                        val http = error as? ProviderHttpException
                        val safeMessage = (http?.localized ?: error.message
                            ?: "云端请求失败，请检查网络和 API 配置。")
                            .replace(apiKey, "[已隐藏]")
                            .take(MAX_ERROR_CHARS)
                        callbacks.onError(
                            CloudProviderFailure(
                                provider = provider,
                                httpStatus = http?.status,
                                quotaLimited = http?.status == 429 || http?.detail?.let(::looksQuotaLimited) == true,
                                message = safeMessage,
                                fallbackEligible = http?.let {
                                    it.status == 408 || it.status == 425 || it.status == 429 ||
                                    it.status in 500..599 || looksQuotaLimited(it.detail)
                                } ?: isTransientNetworkFailure(error)
                            )
                        )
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
            callbacks.onError(
                CloudProviderFailure(provider, null, false, error.message ?: "无法启动云端请求。")
            )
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
        executor.shutdown()
    }

    private fun endpoint(provider: CloudTutorProvider): String = when (provider) {
        CloudTutorProvider.GEMINI ->
            "https://generativelanguage.googleapis.com/v1beta/models/$GEMINI_MODEL:streamGenerateContent?alt=sse"
        CloudTutorProvider.GROQ -> "https://api.groq.com/openai/v1/chat/completions"
        CloudTutorProvider.LOCAL_QWEN -> error("Local Qwen has no cloud endpoint")
    }

    private fun requestBody(
        provider: CloudTutorProvider,
        prompt: TutorPrompt,
        image: PreparedTutorImage?
    ): JSONObject = when (provider) {
        CloudTutorProvider.GEMINI -> {
            if (image != null) {
                require(image.mediaType == "image/jpeg" && image.bytes.isNotEmpty() &&
                    image.bytes.size <= TutorImagePreprocessor.MAX_UPLOAD_BYTES
                ) { "图片格式或大小不符合上传要求，请重新选择。" }
            }
            val parts = JSONArray().put(JSONObject().put("text", prompt.user))
            if (image != null) {
                parts.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", image.mediaType)
                            .put("data", Base64.getEncoder().encodeToString(image.bytes))
                    )
                )
            }
            JSONObject()
                .put("systemInstruction", JSONObject().put(
                    "parts", JSONArray().put(JSONObject().put("text", prompt.system))
                ))
                .put("contents", JSONArray().put(
                    JSONObject().put("role", "user").put("parts", parts)
                ))
                .put("generationConfig", JSONObject().put("maxOutputTokens", MAX_OUTPUT_TOKENS))
        }
        CloudTutorProvider.GROQ -> {
            require(image == null) { "Groq 备用模型不接收图片；请使用 Gemini 或移除图片。" }
            JSONObject()
                .put("model", GROQ_MODEL)
                .put("stream", true)
                .put("max_completion_tokens", MAX_OUTPUT_TOKENS)
                .put("messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", prompt.system))
                    .put(JSONObject().put("role", "user").put("content", prompt.user)))
        }
        CloudTutorProvider.LOCAL_QWEN -> error("Local Qwen has no cloud request body")
    }

    private fun extractGeminiText(json: JSONObject): String {
        val candidates = json.optJSONArray("candidates") ?: return ""
        val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        return buildString {
            for (index in 0 until parts.length()) {
                val part = parts.optJSONObject(index) ?: continue
                if (!part.optBoolean("thought", false)) append(part.optString("text"))
            }
        }
    }

    private fun extractGroqText(json: JSONObject): String {
        val error = json.optJSONObject("error")
        if (error != null) throw IOException(error.optString("message").take(MAX_ERROR_CHARS))
        return json.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("delta")
            ?.optString("content")
            .orEmpty()
    }

    private fun localizeError(provider: CloudTutorProvider, status: Int, detail: String): String {
        val lower = detail.lowercase()
        val name = if (provider == CloudTutorProvider.GEMINI) "Gemini" else "Groq"
        return when {
            status == 401 || status == 403 -> "$name API Key 无效或没有访问权限，请检查密钥。"
            status == 404 -> "$name 找不到当前模型，请更新模型配置。"
            status == 429 || looksQuotaLimited(detail) ->
                "$name 已达到当前请求限额或速率限制；本应用会暂停继续请求该服务，避免反复消耗额度。"
            status >= 500 -> "$name 服务暂时不可用（HTTP $status），可以切换备用服务或本地模型。"
            lower.contains("blocked_api_access") -> "$name 账户阻止了 API 请求，请检查账户方案和账单状态。"
            else -> "$name 请求失败（HTTP $status），请检查 API 配置。"
        }
    }

    private fun isTransientNetworkFailure(error: Throwable): Boolean {
        var current: Throwable? = error
        repeat(8) {
            when (current) {
                is SocketTimeoutException, is ConnectException, is UnknownHostException,
                is SocketException -> return true
            }
            current = current?.cause
        }
        return false
    }

    private fun looksQuotaLimited(detail: String): Boolean {
        val lower = detail.lowercase()
        return lower.contains("quota") || lower.contains("rate limit") ||
            lower.contains("resource_exhausted") || lower.contains("requests per") ||
            lower.contains("tokens per")
    }

    private fun readBoundedLine(reader: BufferedReader): String? {
        val line = StringBuilder()
        while (true) {
            val value = reader.read()
            if (value < 0) return if (line.isEmpty()) null else line.toString()
            if (value == 10) return line.toString()
            if (value != 13) line.append(value.toChar())
            if (line.length > MAX_SSE_LINE_CHARS) throw IOException("云端数据行过长。")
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

    private class ProviderHttpException(
        val status: Int,
        val detail: String,
        val localized: String
    ) : IOException(localized)

    companion object {
        const val GEMINI_MODEL = "gemini-3.8-flash"
        const val GROQ_MODEL = "openai/gpt-oss-20b"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 90_000
        private const val MAX_API_KEY_CHARS = 8 * 1024
        private const val MAX_OUTPUT_TOKENS = 4096
        private const val MAX_REQUEST_BYTES = 4_000_000
        private const val MAX_SSE_LINE_CHARS = 128 * 1024
        private const val MAX_STREAM_CHARS = 2L * 1024L * 1024L
        private const val MAX_ERROR_CHARS = 4 * 1024
    }
}
