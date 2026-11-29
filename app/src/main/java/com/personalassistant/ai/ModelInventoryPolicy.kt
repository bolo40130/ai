package com.personalassistant.ai

/** UI state for a model asset; verification takes precedence over transfer progress. */
internal enum class ModelInventoryState(val label: String) {
    TRANSFERRING("下载 / 安装中"),
    VERIFYING("校验中"),
    RESUMABLE_DOWNLOAD("下载数据已保留 · 可继续/安装"),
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
        resumableDownload: Boolean = false
    ): ModelInventoryState = when {
        verificationActive -> ModelInventoryState.VERIFYING
        transferActive -> ModelInventoryState.TRANSFERRING
        !fileExists || bytes <= 0L -> ModelInventoryState.NOT_INSTALLED
        verified -> ModelInventoryState.VERIFIED
        resumableDownload -> ModelInventoryState.RESUMABLE_DOWNLOAD
        else -> ModelInventoryState.PENDING_VERIFICATION
    }
}
