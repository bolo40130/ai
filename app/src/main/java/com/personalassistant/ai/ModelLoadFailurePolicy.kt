package com.personalassistant.ai

/**
 * Separates recoverable backend initialization failures from fatal runtime linkage
 * failures. A broken native runtime must not be retried through another backend.
 */
internal object ModelLoadFailurePolicy {
    fun shouldFallbackToCpu(error: Throwable): Boolean =
        error is Exception && error !is LinkageError

    fun statusMessage(error: LinkageError): String {
        val detail = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        return "模型运行库加载失败：$detail"
    }
}
