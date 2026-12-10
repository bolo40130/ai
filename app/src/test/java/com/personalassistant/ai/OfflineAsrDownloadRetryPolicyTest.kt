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
        assertTrue(OfflineAsrModelManager.shouldRetryTransientDownload(SocketTimeoutException("read timed out")))
        assertTrue(OfflineAsrModelManager.shouldRetryTransientDownload(SocketException("connection reset")))
        assertTrue(OfflineAsrModelManager.shouldRetryTransientDownload(IOException("HTTP 429")))
        assertTrue(OfflineAsrModelManager.shouldRetryTransientDownload(IOException("HTTP 503")))
        assertTrue(
            OfflineAsrModelManager.shouldRetryTransientDownload(
                IOException("Whisper archive download was incomplete")
            )
        )
    }

    @Test
    fun doesNotRetryPermanentOrSecurityFailures() {
        assertFalse(OfflineAsrModelManager.shouldRetryTransientDownload(IOException("HTTP 404")))
        assertFalse(OfflineAsrModelManager.shouldRetryTransientDownload(IOException("HTTP 403")))
        assertFalse(
            OfflineAsrModelManager.shouldRetryTransientDownload(
                SSLHandshakeException("certificate validation failed")
            )
        )
        assertFalse(
            OfflineAsrModelManager.shouldRetryTransientDownload(
                InterruptedException("user cancelled")
            )
        )
    }
}
