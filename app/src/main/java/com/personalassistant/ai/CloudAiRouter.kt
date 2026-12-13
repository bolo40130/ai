package com.personalassistant.ai

import android.content.Context

/** In-process routing policy; no Python proxy, external server or localhost service. */
class CloudAiRouter(context: Context, private val settings: CloudProviderSettingsStore) {
    data class Route(
        val primary: CloudProviderCredential,
        val groqFallback: CloudProviderCredential?
    )

    private val metrics = context.applicationContext.getSharedPreferences(
        "cloud_ai_router_metrics_v1", Context.MODE_PRIVATE
    )

    fun resolve(imageAttached: Boolean): Route? {
        val preferred = settings.preferredProvider()
            ?.takeIf { it == CloudModelProvider.GEMINI || it == CloudModelProvider.GROQ }
        val order = (listOfNotNull(preferred) + listOf(CloudModelProvider.GEMINI, CloudModelProvider.GROQ))
            .distinct()
            .filter { !imageAttached || it == CloudModelProvider.GEMINI }
        val primaryProvider = order.firstOrNull { provider ->
            settings.isEnabled(provider) &&
                runCatching { settings.load(provider) != null }.getOrDefault(false)
        } ?: return null
        val primary = settings.load(primaryProvider) ?: return null
        val backup = if (
            !imageAttached &&
            primaryProvider == CloudModelProvider.GEMINI &&
            settings.isGroqFallbackEnabled() &&
            settings.isEnabled(CloudModelProvider.GROQ)
        ) runCatching { settings.load(CloudModelProvider.GROQ) }.getOrNull() else null
        return Route(primary, backup)
    }

    fun recordAttempt(provider: CloudModelProvider) {
        synchronized(metrics) {
            metrics.edit()
                .putInt(key(provider, "attempts"), metrics.getInt(key(provider, "attempts"), 0) + 1)
                .putLong("last_attempt_at", System.currentTimeMillis())
                .apply()
        }
    }

    fun recordResult(provider: CloudModelProvider, success: Boolean) {
        synchronized(metrics) {
            val suffix = if (success) "successes" else "failures"
            metrics.edit()
                .putInt(key(provider, suffix), metrics.getInt(key(provider, suffix), 0) + 1)
                .putLong("last_result_at", System.currentTimeMillis())
                .putString("last_provider", provider.name)
                .putBoolean("last_success", success)
                .apply()
        }
    }

    /** Retry only transient server failures/timeouts; quota responses must not be retried. */
    fun isRetryableHttpStatus(status: Int): Boolean = status == 408 || status in 500..599

    fun retryDelayMillis(attempt: Int): Long =
        (750L * (1L shl attempt.coerceIn(0, 2))).coerceAtMost(3_000L)

    fun diagnostics(): String {
        fun count(provider: CloudModelProvider, kind: String) =
            metrics.getInt(key(provider, kind), 0)
        return "本机路由记录（非服务商剩余额度）：Gemini ${count(CloudModelProvider.GEMINI, "successes")} 成功 / " +
            "${count(CloudModelProvider.GEMINI, "failures")} 失败；Groq " +
            "${count(CloudModelProvider.GROQ, "successes")} 成功 / " +
            "${count(CloudModelProvider.GROQ, "failures")} 失败。"
    }

    private fun key(provider: CloudModelProvider, kind: String) =
        "${provider.name.lowercase()}_$kind"
}
