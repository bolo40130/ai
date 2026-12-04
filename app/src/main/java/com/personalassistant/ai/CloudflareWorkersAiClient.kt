package com.personalassistant.ai

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Cloudflare Workers AI streaming client.
 *
 * Only stateless chat-completion inference is used. No Cloudflare storage, batches,
 * fine-tuning, provider-side conversation state, or automatic paid-plan upgrade.
 */
class CloudflareWorkersAiClient {
    data class Callbacks(
        val onChunk: (String) -> Unit,
        val onComplete: () -> Unit,
        val onError: (String) -> Unit,
        val onCancelled: () -> Unit = {}
    )

    class RequestHandle internal constructor(
        private val cancelled: AtomicBoolean,
        @Volatile private var connection: HttpURLConnection?
    ) {
        fun cancel() {
            cancelled.set(true)
            try { connection?.disconnect() } catch (_: Throwable) {}
        }

        internal fun attach(value: HttpURLConnection?) {
            connection = value
            if (cancelled.get()) try { value?.disconnect() } catch (_: Throwable) {}
        }
    }

    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var activeHandle: RequestHandle? = null
    @Volatile var isGenerating: Boolean = false
        private set

    fun stream(
        credentials: CloudAiCredentials,
        systemInstruction: String,
        userPrompt: String,
        callbacks: Callbacks
    ): RequestHandle {
        activeHandle?.cancel()
        val cancelled = AtomicBoolean(false)
        val handle = RequestHandle(cancelled, null)
        activeHandle = handle
        isGenerating = true
        try {
            executor.execute {
            var connection: HttpURLConnection? = null
            var receivedText = false
            val terminalCallback = AtomicBoolean(false)
            try {
                require(Regex("^[a-fA-F0-9]{32}$").matches(credentials.accountId)) {
                    "Cloudflare Account ID 格式不正确。"
                }
                require(credentials.apiToken.isNotBlank() && credentials.apiToken.length <= MAX_API_TOKEN_CHARS) {
                    "Cloudflare API Token 为空或超过安全长度上限。"
                }
                // Defense in depth: enforce the free-model allowlist at the request boundary.
                require(credentials.modelId == DEFAULT_MODEL) {
                    "v1.0 仅允许使用已核验的 Cloudflare 免费模型；不会调用其他模型。"
                }
                require(systemInstruction.isNotBlank() && userPrompt.isNotBlank()) {
                    "对话内容为空，无法发送到联网 AI。"
                }
                require(systemInstruction.length <= MAX_SYSTEM_PROMPT_CHARS &&
                    userPrompt.length <= MAX_USER_PROMPT_CHARS
                ) { "联网 AI 请求内容超过 v1.0 安全长度上限。" }
                if (cancelled.get()) return@execute

                val endpoint = "https://api.cloudflare.com/client/v4/accounts/" +
                    credentials.accountId + "/ai/v1/chat/completions"
                val activeConnection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer ${credentials.apiToken}")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "text/event-stream")
                }
                connection = activeConnection
                handle.attach(activeConnection)

                val messages = JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemInstruction))
                    .put(JSONObject().put("role", "user").put("content", userPrompt))
                val body = JSONObject()
                    .put("model", credentials.modelId)
                    .put("messages", messages)
                    .put("stream", true)
                    .put("store", false)
                    .put("temperature", 0.65)
                    .put("reasoning_effort", "low")
                    // Workers AI Chat Completions documents max_tokens; avoid the
                    // newer OpenAI-only max_completion_tokens alias here.
                    .put("max_tokens", MAX_OUTPUT_TOKENS)
                    .put("options", JSONObject().put("rejectIfBusy", true))
                    .toString()
                activeConnection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

                if (cancelled.get()) return@execute
                val code = activeConnection.responseCode
                if (code !in 200..299) {
                    val errorText = try {
                        val errorStream = activeConnection.errorStream
                        if (errorStream == null) "" else {
                            errorStream.bufferedReader(Charsets.UTF_8).use(::readBoundedErrorBody)
                        }
                    } catch (_: Exception) { "" }
                    throw IllegalStateException(localizeHttpError(code, errorText))
                }

                BufferedReader(InputStreamReader(activeConnection.inputStream, Charsets.UTF_8)).use { reader ->
                    var totalResponseChars = 0L
                    while (!cancelled.get()) {
                        val line = readBoundedLine(reader, MAX_SSE_LINE_CHARS) ?: break
                        totalResponseChars += line.length + 1L
                        if (totalResponseChars > MAX_STREAM_RESPONSE_CHARS) {
                            throw IOException("Cloudflare response exceeded the v1.0 size limit")
                        }
                        if (!line.startsWith("data:")) continue
                        val payload = line.substringAfter("data:").trim()
                        if (payload.isEmpty() || payload == "[DONE]") continue
                        val json = try { JSONObject(payload) } catch (_: Exception) { continue }
                        val choices = json.optJSONArray("choices") ?: continue
                        val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: continue
                        val content = delta.optString("content").takeIf { it.isNotBlank() } ?: continue
                        receivedText = true
                        callbacks.onChunk(content)
                    }
                }
                if (!cancelled.get()) {
                    if (terminalCallback.compareAndSet(false, true)) {
                        if (receivedText) callbacks.onComplete()
                        else callbacks.onError("联网模型没有返回有效文字。请稍后重试或切换模型。")
                    }
                }
            } catch (error: Exception) {
                if (!cancelled.get() && terminalCallback.compareAndSet(false, true)) {
                    callbacks.onError(
                        error.message?.take(500) ?: "联网 AI 请求失败，请检查网络和 API 配置。"
                    )
                }
            } finally {
                try { connection?.disconnect() } catch (_: Throwable) {}
                handle.attach(null)
                if (cancelled.get() && terminalCallback.compareAndSet(false, true)) {
                    // Cleanup must complete even if a UI cancellation callback throws.
                    runCatching { callbacks.onCancelled() }
                }
                if (activeHandle === handle) {
                    activeHandle = null
                    isGenerating = false
                }
            }
            }
        } catch (_: RejectedExecutionException) {
            // close() may race with a new request. Never leave the UI in a
            // permanently-generating state when the executor rejects submission.
            if (activeHandle === handle) {
                activeHandle = null
                isGenerating = false
            }
            if (!cancelled.get()) {
                try {
                    callbacks.onError("联网 AI 客户端已关闭，请返回本地模式后重新打开联网功能。")
                } catch (_: Exception) {
                    // A UI callback must not escape the executor-submission path.
                }
            }
        }
        return handle
    }

    private fun readBoundedLine(reader: BufferedReader, maxChars: Int): String? {
        val line = StringBuilder(minOf(maxChars, 256))
        var consumedAny = false
        var rawChars = 0
        while (true) {
            val next = reader.read()
            if (next < 0) return if (consumedAny) line.toString() else null
            consumedAny = true
            if (next == 10) return line.toString()
            rawChars++
            if (rawChars > maxChars) {
                throw IOException("Cloudflare SSE line exceeded the v1.0 size limit")
            }
            if (next != 13) line.append(next.toChar())
        }
    }

    private fun readBoundedErrorBody(reader: BufferedReader): String {
        val result = StringBuilder()
        val buffer = CharArray(2048)
        while (result.length < MAX_ERROR_BODY_CHARS) {
            val count = reader.read(
                buffer, 0, minOf(buffer.size, MAX_ERROR_BODY_CHARS - result.length)
            )
            if (count < 0) break
            result.append(buffer, 0, count)
        }
        if (result.length == MAX_ERROR_BODY_CHARS) result.append("…")
        return result.toString()
    }

    fun cancelActive() {
        activeHandle?.cancel()
    }

    /** Adapter with the same streaming callback shape used by the local engine. */
    fun sendStreaming(
        credentials: CloudAiCredentials,
        text: String,
        memoryContext: String,
        learningModeEnabled: Boolean,
        learningFocus: String,
        onChunk: (String) -> Unit,
        onDone: () -> Unit,
        onError: (Throwable) -> Unit,
        onCancelled: () -> Unit = {},
        onMetrics: (ModelPerformanceMetrics) -> Unit = {},
        requestStartedAtElapsedMs: Long? = null,
        contextReadyAtElapsedMs: Long? = null,
        memoryPreparationStartedAtElapsedMs: Long? = null
    ): RequestHandle {
        // Cloud timing is measured separately in a later telemetry stage. The optional
        // local-engine arguments are accepted to keep the chat pipeline interchangeable.
        @Suppress("UNUSED_VARIABLE")
        val unusedTimings = listOf(
            requestStartedAtElapsedMs, contextReadyAtElapsedMs,
            memoryPreparationStartedAtElapsedMs, onMetrics
        )
        return stream(
            credentials = credentials,
            systemInstruction = ItalianLearningPolicy.systemInstruction(
                learningModeEnabled, learningFocus
            ),
            userPrompt = ItalianLearningPolicy.buildUserPrompt(text, memoryContext),
            callbacks = Callbacks(
                onChunk = onChunk,
                onComplete = onDone,
                onError = { onError(IllegalStateException(it)) },
                onCancelled = onCancelled
            )
        )
    }

    fun close() {
        activeHandle?.cancel()
        executor.shutdownNow()
        // shutdownNow() may discard a queued request before its finally block runs.
        // Clear state here so closing the client cannot leave a permanent spinner.
        activeHandle = null
        isGenerating = false
    }

    private fun localizeHttpError(code: Int, detail: String): String {
        val normalized = detail.lowercase()
        return when {
            code == 403 && (normalized.contains("5035") || normalized.contains("paid plan") ||
                normalized.contains("requires a paid")) ->
                "当前 Cloudflare 账户或模型可能需要付费方案。应用不会引导升级付费；请切换回本地模式或检查免费账户权限。"
            code == 401 || code == 403 ->
                "Cloudflare API Token 无效或权限不足。请确认已授予 Workers AI Read 权限。"
            code == 429 && (normalized.contains("3040") || normalized.contains("capacity")) ->
                "Cloudflare 当前推理容量繁忙。没有自动排队或重试，以免重复消耗额度；请稍后再试。"
            code == 429 || normalized.contains("limit") || normalized.contains("quota") ||
                normalized.contains("neuron") ->
                "已达到 Cloudflare 免费额度或请求频率限制。不会自动切换付费服务；请等待额度重置，或改用本地模型。"
            code == 410 || normalized.contains("5028") ->
                "Cloudflare 当前模型已停用或不再提供。v1.0 不会自动更换模型；请暂时使用本地模式，等待应用更新。"
            code == 404 ->
                "Cloudflare 账户或模型地址不存在。请检查 Account ID 和模型名称。"
            code >= 500 ->
                "Cloudflare 服务暂时不可用（HTTP $code），请稍后重试。"
            else -> "Cloudflare 请求失败（HTTP $code）。请检查账户、模型和网络设置。"
        }
    }

    companion object {
        const val DEFAULT_MODEL = "@cf/qwen/qwen3.8-27b"
        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 120_000
        private const val MAX_OUTPUT_TOKENS = 512
        private const val MAX_API_TOKEN_CHARS = 8 * 1024
        private const val MAX_SYSTEM_PROMPT_CHARS = 16 * 1024
        private const val MAX_USER_PROMPT_CHARS = 64 * 1024
        private const val MAX_SSE_LINE_CHARS = 64 * 1024
        private const val MAX_STREAM_RESPONSE_CHARS = 2L * 1024L * 1024L
        private const val MAX_ERROR_BODY_CHARS = 16 * 1024
    }
}
