package com.personalassistant.ai

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Converts low-level download failures into actionable, non-sensitive UI guidance. */
internal object AsrDownloadFailureFormatter {
    fun userMessage(error: Throwable): String {
        val chain = generateSequence(error) { it.cause }.take(8).toList()
        val messages = chain.mapNotNull { it.message }.joinToString(" ").lowercase()

        if (chain.any { it is UnknownHostException }) {
            return "无法解析模型服务器域名。请检查网络或 DNS，切换网络后重试。"
        }
        if (chain.any { it is SSLException }) {
            return "与模型服务器建立 TLS 安全连接失败。请检查系统日期、网络代理或证书拦截后重试。"
        }
        if (chain.any { it is SocketTimeoutException }) {
            return "连接或读取模型服务器超时。请保持网络稳定后重试；已下载的有效部分会保留。"
        }
        if (chain.any { it is ConnectException }) {
            return "无法连接模型服务器。请检查网络连接，或稍后重试。"
        }
        if (messages.contains("no space left") || messages.contains("not enough free storage")) {
            return "设备存储空间不足。请释放空间后重新下载；已下载的部分文件会保留。"
        }
        if (messages.contains("api rate limit exceeded") || messages.contains("rate limit")) {
            return "GitHub 下载接口触发访问频率限制。请等待一段时间后重试；不会跳过模型完整性校验。"
        }
        if (messages.contains("http 429")) return "模型服务器暂时限制了请求（HTTP 429）。请稍后重试。"
        if (messages.contains("http 5")) return "模型服务器暂时发生错误。请稍后重试；已下载的有效部分会保留。"
        if (messages.contains("http 403")) return "模型服务器拒绝了请求（HTTP 403）。请检查网络代理或稍后重试。"
        if (messages.contains("http 404")) return "上游模型文件暂时不可用（HTTP 404）。请稍后重试，或等待模型发布源恢复。"
        if (error is InterruptedException) return "离线模型安装已取消。"

        val detail = error.message?.takeIf { it.isNotBlank() }?.take(240)
        return if (detail != null) "离线模型安装失败：" + detail
        else "离线模型安装失败（" + error.javaClass.simpleName + "）。请重试；如持续失败，请记录错误信息。"
    }
}
