package com.personalassistant.ai

/**
 * Deterministic, local-only provider selection policy for the personal AI tutor.
 *
 * This policy does not perform network requests, estimate provider quotas, or enable
 * providers on the user's behalf. Callers must supply the latest persisted consent,
 * enablement, configuration, and quota-block state.
 */
enum class CloudTutorProvider {
    GEMINI,
    GROQ,
    LOCAL_QWEN
}

data class RemoteProviderState(
    val enabled: Boolean,
    val consentGranted: Boolean,
    val configured: Boolean,
    val freeTierOnlyConfirmed: Boolean = false,
    val imageCapable: Boolean = false,
    val quotaExhausted: Boolean = false,
    val temporarilyUnavailable: Boolean = false
) {
    fun isEligible(imageAttached: Boolean = false): Boolean =
        enabled && consentGranted && configured && freeTierOnlyConfirmed &&
            (!imageAttached || imageCapable) && !quotaExhausted && !temporarilyUnavailable
}

data class CloudTutorRoute(
    val provider: CloudTutorProvider?,
    val reason: String
)

object CloudAiRouterPolicy {
    /**
     * Gemini is the primary provider. Groq is considered only when the user has
     * independently enabled it and granted its data-processing consent. Local Qwen
     * is the final fallback and never transmits conversation data.
     */
    fun select(
        gemini: RemoteProviderState,
        groq: RemoteProviderState,
        localQwenReady: Boolean,
        imageAttached: Boolean = false
    ): CloudTutorRoute {
        if (gemini.isEligible(imageAttached)) {
            return CloudTutorRoute(CloudTutorProvider.GEMINI, "Gemini 主模型可用")
        }
        // Groq is a failover, not an alternate primary. It may be selected at
        // request start only when Gemini is already blocked by a provider-reported
        // quota limit or a recorded temporary outage. A disabled/unconfigured
        // Gemini must not silently make Groq the first recipient.
        if (!imageAttached && (gemini.quotaExhausted || gemini.temporarilyUnavailable) &&
            groq.isEligible()
        ) {
            val reason = if (gemini.quotaExhausted) {
                "Gemini 已达到限额，按你的设置切换到 Groq 备用模型"
            } else {
                "Gemini 暂时不可用，按你的设置切换到 Groq 备用模型"
            }
            return CloudTutorRoute(CloudTutorProvider.GROQ, reason)
        }
        if (localQwenReady && !imageAttached) {
            val reason = when {
                gemini.quotaExhausted || groq.quotaExhausted ->
                    "云端模型已达到限额或不可用，改用本地 Qwen；不会继续请求已限额的服务"
                else -> "没有已授权且可用的云端模型，改用本地 Qwen"
            }
            return CloudTutorRoute(CloudTutorProvider.LOCAL_QWEN, reason)
        }
        return CloudTutorRoute(
            provider = null,
            reason = if (imageAttached) {
                "图片教学需要已授权且可用的 Gemini；图片不会发送给 Groq 或本地文本模型。"
            } else {
                "当前没有已授权且可用的 AI 模型。请检查模型设置，或等待服务额度恢复。"
            }
        )
    }
}
