package com.personalassistant.ai

/**
 * Separates recoverable backend initialization failures from fatal runtime linkage
 * failures. A broken native runtime must not be retried through another backend.
 */
internal object ModelLoadFailurePolicy {
    fun shouldFallbackToCpu(error: Throwable): Boolean = error is Exception

    fun statusMessage(error: LinkageError): String {
        val rawDetail = error.message?.substringBefore(" in namespace")
            ?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        // Android linker messages may contain private /data/app install paths.
        val detail = rawDetail
            .replace(Regex("""/data/app/[^\\s:]+"""), "<app-library>")
            .take(180)
        return "模型运行库加载失败：$detail"
    }
}
