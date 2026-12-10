package com.personalassistant.ai

import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineAsrDownloadRetryPolicyTest {
    @Test
    fun retriesTransientNetworkAndServerFailures() {
        assertTrue(OfflineAsrModelManager.shouldRetryArchiveDownload(SocketTimeoutException("read timed out")))
        assertTrue(OfflineAsrModelManager.shouldRetryArchiveDownload(SocketException("connection reset")))
        assertTrue(OfflineAsrModelManager.shouldRetryArchiveDownload(IOException("HTTP 429")))
        assertTrue(OfflineAsrModelManager.shouldRetryArchiveDownload(IOException("HTTP 503")))
        assertTrue(
            OfflineAsrModelManager.shouldRetryArchiveDownload(
                IOException("Whisper archive download was incomplete")
            )
        )
    }

    @Test
    fun doesNotRetryPermanentOrSecurityFailures() {
        assertFalse(OfflineAsrModelManager.shouldRetryArchiveDownload(IOException("HTTP 404")))
        assertFalse(OfflineAsrModelManager.shouldRetryArchiveDownload(IOException("HTTP 403")))
        assertFalse(
            OfflineAsrModelManager.shouldRetryArchiveDownload(
                SSLHandshakeException("certificate validation failed")
            )
        )
        assertFalse(
            OfflineAsrModelManager.shouldRetryArchiveDownload(
                InterruptedException("user cancelled")
            )
        )
    }
}
