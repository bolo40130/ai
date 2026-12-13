package com.personalassistant.ai

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Direct BYOK transport for Gemini and Groq. Legacy DeepSeek request support remains migration-only.
 * Provider credentials are read only for the lifetime of a request and are never logged.
 */
class CloudProviderClient {
    data class Callbacks(
        val onChunk: (String) -> Unit,
        val onComplete: () -> Unit,
        val onError: (String) -> Unit,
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
        credential: CloudProviderCredential,
        prompt: TutorPrompt,
        image: PreparedTutorImage? = null,
        callbacks: Callbacks,
        retryAttempt: Int = 0
    ): RequestHandle {
        // A scheduled retry replaces the active handle without cancelling the
        // previous attempt (which has already failed and is leaving this worker).
        if (retryAttempt == 0) active?.cancel()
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
                    val endpoint = endpointFor(credential)
                    val request = requestFor(credential, prompt, image)
                    val conn = URL(endpoint).openConnection() as HttpURLConnection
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
                    when (credential.provider) {
                        CloudModelProvider.GEMINI ->
                            conn.setRequestProperty("x-goog-api-key", credential.apiKey)
                        CloudModelProvider.GROQ, CloudModelProvider.DEEPSEEK ->
                            conn.setRequestProperty("Authorization", "Bearer ${credential.apiKey}")
                    }
                    if (cancelled.get()) return@execute
                    val body = request.toString().toByteArray(Charsets.UTF_8)
                    try {
                        require(body.size <= MAX_REQUEST_BYTES) { "教学请求过大，请缩短内容后重试。" }
                        conn.outputStream.use { it.write(body) }
                    } finally {
                        body.fill(0)
                    }
                    if (cancelled.get()) return@execute
                    val status = conn.responseCode
                    if (status !in 200..299) {
                        val detail = readError(conn)
                        throw IllegalStateException(localizeProviderError(status, detail))
                    }
                    val type = conn.contentType.orEmpty()
                    require(type.contains("text/event-stream", true)) {
                        "云端服务返回了无法识别的数据格式，请检查模型名称或稍后重试。"
                    }
                    BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                        var total = 0L
                        while (!cancelled.get()) {
                            val line = readBoundedLine(reader) ?: break
                            total += line.length + 1L
                            if (total > MAX_STREAM_CHARS) throw IOException("云端回复超过安全长度限制。")
                            if (credential.provider == CloudModelProvider.GEMINI) {
                                val payload = line.trim().removePrefix("data:").trim()
                                if (payload.isBlank() || payload.startsWith(":")) continue
                                val json = runCatching { JSONObject(payload) }.getOrNull() ?: continue
                                val text = geminiText(json)
                                if (text.isNotEmpty()) {
                                    receivedContent = true
                                    callbacks.onChunk(text)
                                }
                            } else if (line.startsWith("data:")) {
                                val payload = line.substringAfter("data:").trim()
                                if (payload.isBlank()) continue
                                if (payload == "[DONE]") break
                                val json = runCatching { JSONObject(payload) }.getOrNull() ?: continue
                                val providerError = json.optJSONObject("error")
                                if (providerError != null) {
                                    throw IOException(providerError.optString("message").take(300).ifBlank { "模型生成失败。" })
                                }
                                val delta = json.optJSONArray("choices")?.optJSONObject(0)
                                    ?.optJSONObject("delta")
                                val text = delta?.optString("content").orEmpty()
                                if (text.isNotEmpty()) {
                                    receivedContent = true
                                    callbacks.onChunk(text)
                                }
                            }
                        }
                    }
                    if (!cancelled.get() && terminal.compareAndSet(false, true)) {
                        if (receivedContent) {
                            callbacks.onComplete()
                        } else {
                            // Release the completed handle before notifying the router.
                            // The callback may immediately start the authorized backup route.
                            if (active === handle) active = null
                            isGenerating = active != null
                            callbacks.onError("云端模型没有返回有效内容，请检查模型名称和 API 权限。")
                        }
                    }
                } catch (error: Exception) {
                    if (!cancelled.get() && !receivedContent && retryAttempt < MAX_TRANSIENT_RETRIES &&
                        isTransientFailure(error) && terminal.compareAndSet(false, true)
                    ) {
                        // The failed attempt has not emitted visible content, so retrying
                        // cannot duplicate an answer already shown to the learner.
                        try {
                            Thread.sleep(CloudAiRouter.retryDelayMillis(retryAttempt))
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                        }
                        if (!cancelled.get()) {
                            stream(credential, prompt, image, callbacks, retryAttempt + 1)
                        } else {
                            runCatching { callbacks.onCancelled() }
                        }
                    } else if (!cancelled.get() && terminal.compareAndSet(false, true)) {
                        val safeMessage = if (error is IllegalStateException) error.message
                            else "连接服务商失败，请检查网络、API Key 和模型名称。"
                        // Clear the failed handle before invoking onError so a permitted
                        // Gemini-to-Groq failover is not mistaken for user cancellation.
                        if (active === handle) active = null
                        isGenerating = active != null
                        callbacks.onError(safeMessage?.replace(credential.apiKey, "[已隐藏]")?.take(400)
                            ?: "云端请求失败，请检查网络和 API 配置。")
                    }
                } finally {
                    runCatching { connection?.disconnect() }
                    handle.attach(null)
                    if (cancelled.get() && terminal.compareAndSet(false, true)) runCatching { callbacks.onCancelled() }
                    if (active === handle) active = null
                    isGenerating = active != null
                    runCatching { callbacks.onSettled() }
                }
            }
        } catch (error: Exception) {
            if (active === handle) active = null
            isGenerating = active != null
            callbacks.onError(error.message ?: "无法启动云端请求。")
            runCatching { callbacks.onSettled() }
        }
        return handle
    }

    fun cancelActive() { active?.cancel() }

    fun close() {
        active?.cancel()
        active = null
        isGenerating = false
        executor.shutdown()
    }

    private fun isTransientFailure(error: Exception): Boolean {
        if (error is SocketTimeoutException || error is ConnectException) return true
        val message = error.message.orEmpty()
        val status = Regex("HTTP ([0-9]{3})").find(message)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return status != null && CloudAiRouter.isRetryableHttpStatus(status)
    }

    private fun endpointFor(credential: CloudProviderCredential): String {
        val model = URLEncoder.encode(credential.model, "UTF-8")
        return when (credential.provider) {
            CloudModelProvider.GEMINI ->
                "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse"
            CloudModelProvider.GROQ -> "https://api.groq.com/openai/v1/chat/completions"
            CloudModelProvider.DEEPSEEK -> "https://api.deepseek.com/chat/completions"
        }
    }

    private fun requestFor(
        credential: CloudProviderCredential,
        prompt: TutorPrompt,
        image: PreparedTutorImage?
    ): JSONObject =
        when (credential.provider) {
            CloudModelProvider.GEMINI -> {
                if (image != null) {
                    require(image.mediaType == "image/jpeg" && image.bytes.isNotEmpty() &&
                        image.bytes.size <= TutorImagePreprocessor.MAX_UPLOAD_BYTES
                    ) { "图片格式或大小不符合上传要求，请重新选择。" }
                }
                val parts = JSONArray().put(JSONObject().put("text", prompt.user))
                if (image != null) {
                    parts.put(JSONObject().put("inlineData", JSONObject()
                        .put("mimeType", image.mediaType)
                        .put("data", Base64.getEncoder().encodeToString(image.bytes))))
                }
                JSONObject()
                    .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt.system))))
                    .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
                    .put("generationConfig", JSONObject().put("temperature", 0.4).put("maxOutputTokens", 4096))
            }
            CloudModelProvider.GROQ, CloudModelProvider.DEEPSEEK -> {
                require(image == null) { "当前 Groq 和 DeepSeek 文本模型不支持本次图片直传；请切换 Gemini 或移除图片。" }
                JSONObject().apply {
                    put("model", credential.model)
                    put("stream", true)
                    put("temperature", 0.4)
                    if (credential.provider == CloudModelProvider.GROQ) {
                        put("max_completion_tokens", 4096)
                    } else {
                        put("max_tokens", 4096)
                    }
                    put("messages", JSONArray()
                        .put(JSONObject().put("role", "system").put("content", prompt.system))
                        .put(JSONObject().put("role", "user").put("content", prompt.user)))
                }
            }
        }

    private fun geminiText(json: JSONObject): String {
        val candidates = json.optJSONArray("candidates") ?: return ""
        val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        return buildString {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                // Gemini thinking models may mark internal thought parts explicitly.
                // Render only user-facing text parts in the chat UI.
                if (!part.optBoolean("thought", false)) append(part.optString("text"))
            }
        }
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

    private fun localizeProviderError(status: Int, detail: String): String {
        val lower = detail.lowercase()
        return when {
            status == 401 || status == 403 -> "API Key 无效或没有该模型的访问权限，请检查密钥和服务商权限。"
            status == 404 -> "找不到所选模型，请检查模型名称是否与服务商当前提供的型号一致。"
            status == 429 || lower.contains("quota") || lower.contains("rate limit") ->
                "服务商请求频率或额度已达到限制，请稍后重试；这不代表应用内还有可用免费额度。"
            status >= 500 -> "服务商暂时不可用（HTTP $status），可以稍后重试或切回本地模型。"
            else -> "云端请求失败（HTTP $status），请检查 API 配置。"
        }
    }

    companion object {
        private const val MAX_TRANSIENT_RETRIES = 2
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 90_000
        private const val MAX_REQUEST_BYTES = 4_000_000
        private const val MAX_SSE_LINE_CHARS = 128 * 1024
        private const val MAX_STREAM_CHARS = 2L * 1024L * 1024L
        private const val MAX_ERROR_CHARS = 4 * 1024
    }
}
