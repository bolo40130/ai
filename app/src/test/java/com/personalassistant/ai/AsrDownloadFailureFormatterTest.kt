package com.personalassistant.ai

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrDownloadFailureFormatterTest {
    @Test
    fun explainsDnsFailureWithoutLeakingRawHostDetails() {
        val message = AsrDownloadFailureFormatter.userMessage(UnknownHostException("private-host.example"))
        assertTrue(message.contains("DNS"))
        assertTrue(!message.contains("private-host.example"))
    }

    @Test
    fun distinguishesTlsTimeoutAndConnectionFailures() {
        assertTrue(AsrDownloadFailureFormatter.userMessage(SSLHandshakeException("handshake")).contains("TLS"))
        assertTrue(AsrDownloadFailureFormatter.userMessage(SocketTimeoutException("read")).contains("超时"))
        assertTrue(AsrDownloadFailureFormatter.userMessage(ConnectException("refused")).contains("无法连接"))
    }

    @Test
    fun explainsGitHubRateLimitAndHttpFailures() {
        assertTrue(AsrDownloadFailureFormatter.userMessage(java.io.IOException("metadata（HTTP 403）：API rate limit exceeded")).contains("频率限制"))
        assertTrue(AsrDownloadFailureFormatter.userMessage(java.io.IOException("download（HTTP 503）")).contains("暂时发生错误"))
    }

    @Test
    fun preservesIntegrityFailureDetails() {
        val message = AsrDownloadFailureFormatter.userMessage(IllegalStateException("Whisper archive SHA-256 mismatch"))
        assertTrue(message.contains("SHA-256 mismatch"))
    }
}
