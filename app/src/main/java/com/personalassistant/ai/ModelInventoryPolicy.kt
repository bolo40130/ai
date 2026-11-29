package com.personalassistant.ai

/** UI state for a model asset; verification takes precedence over transfer progress. */
internal enum class ModelInventoryState(val label: String) {
    TRANSFERRING("下载 / 安装中"),
    VERIFYING("校验中"),
    PARTIAL_DOWNLOAD("部分下载 · 可续传"),
    VERIFIED("已校验"),
    PENDING_VERIFICATION("待校验"),
    NOT_INSTALLED("未安装")
}

internal object ModelInventoryPolicy {
    fun state(
        fileExists: Boolean,
        bytes: Long,
        transferActive: Boolean,
        verificationActive: Boolean,
        verified: Boolean,
        partialDownload: Boolean = false
    ): ModelInventoryState = when {
        verificationActive -> ModelInventoryState.VERIFYING
        transferActive -> ModelInventoryState.TRANSFERRING
        partialDownload -> ModelInventoryState.PARTIAL_DOWNLOAD
        !fileExists || bytes <= 0L -> ModelInventoryState.NOT_INSTALLED
        verified -> ModelInventoryState.VERIFIED
        else -> ModelInventoryState.PENDING_VERIFICATION
    }
}
