package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class CloudTutorProviderClientTest {
    private class FakeConnection(
        url: URL,
        private val status: Int,
        private val response: String,
        private val error: String = ""
    ) : HttpURLConnection(url) {
        val requestBytes = ByteArrayOutputStream()
        val headers = mutableMapOf<String, String>()
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy(): Boolean = false
        override fun getOutputStream(): OutputStream = requestBytes
        override fun getResponseCode(): Int = status
        override fun getContentType(): String = "text/event-stream; charset=utf-8"
        override fun getInputStream(): InputStream = ByteArrayInputStream(response.toByteArray())
        override fun getErrorStream(): InputStream? =
            if (error.isBlank()) null else ByteArrayInputStream(error.toByteArray())
        override fun setRequestProperty(key: String, value: String) {
            headers[key] = value
        }
    }

    private fun prompt() = TutorPrompt(
        system = "You are an Italian tutor.",
        user = "Translate buongiorno.",
        depth = TutorDepth.FAST
    )

    @Test
    fun groqUsesBearerHeaderAndParsesOpenAiCompatibleSse() {
        val connectionRef = AtomicReference<FakeConnection>()
        val urlRef = AtomicReference<URL>()
        val connection = FakeConnection(
            URL("https://api.groq.com/openai/v1/chat/completions"),
            200,
            "data: {\"choices\":[{\"delta\":{\"content\":\"Buongiorno\"}}]}\n" +
                "data: [DONE]\n"
        )
        val client = CloudTutorProviderClient { url ->
            urlRef.set(url)
            connectionRef.set(connection)
            connection
        }
        val completed = CountDownLatch(1)
        val output = StringBuilder()
        val failed = AtomicReference<CloudProviderFailure?>()
        client.stream(
            CloudTutorProvider.GROQ,
            "test-groq-secret",
            prompt(),
            callbacks = CloudTutorProviderClient.Callbacks(
                onChunk = { output.append(it) },
                onComplete = { completed.countDown() },
                onError = { failed.set(it); completed.countDown() }
            )
        )
        assertTrue("Groq stream did not finish", completed.await(5, TimeUnit.SECONDS))
        assertEquals(null, failed.get())
        assertEquals("Buongiorno", output.toString())
        assertEquals("Bearer test-groq-secret", connectionRef.get().headers["Authorization"])
        assertFalse(urlRef.get().toString().contains("test-groq-secret"))
        val body = connectionRef.get().requestBytes.toString("UTF-8")
        assertTrue(body.contains(CloudTutorProviderClient.GROQ_MODEL))
        assertTrue(body.contains("\"stream\":true"))
        client.close()
    }

    @Test
    fun geminiUsesApiKeyHeaderAndParsesVisibleTextOnly() {
        val connectionRef = AtomicReference<FakeConnection>()
        val urlRef = AtomicReference<URL>()
        val response = "data: {\"candidates\":[{\"content\":{\"parts\":[" +
            "{\"text\":\"hidden\",\"thought\":true}," +
            "{\"text\":\"Ciao!\"}]}}]}\n"
        val connection = FakeConnection(
            URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:streamGenerateContent?alt=sse"),
            200,
            response
        )
        val client = CloudTutorProviderClient { url ->
            urlRef.set(url)
            connectionRef.set(connection)
            connection
        }
        val completed = CountDownLatch(1)
        val output = StringBuilder()
        val failed = AtomicReference<CloudProviderFailure?>()
        client.stream(
            CloudTutorProvider.GEMINI,
            "test-gemini-secret",
            prompt(),
            callbacks = CloudTutorProviderClient.Callbacks(
                onChunk = { output.append(it) },
                onComplete = { completed.countDown() },
                onError = { failed.set(it); completed.countDown() }
            )
        )
        assertTrue("Gemini stream did not finish", completed.await(5, TimeUnit.SECONDS))
        assertEquals(null, failed.get())
        assertEquals("Ciao!", output.toString())
        assertEquals("test-gemini-secret", connectionRef.get().headers["x-goog-api-key"])
        assertFalse(urlRef.get().toString().contains("test-gemini-secret"))
        val body = connectionRef.get().requestBytes.toString("UTF-8")
        assertTrue(body.contains("systemInstruction"))
        assertTrue(body.contains("maxOutputTokens"))
        client.close()
    }

    @Test
    fun onlyQuotaAndTransientServerFailuresAreEligibleForProviderFailover() {
        val cases = listOf(
            Triple(400, "invalid argument", false),
            Triple(401, "invalid API key", false),
            Triple(403, "permission denied", false),
            Triple(404, "model not found", false),
            Triple(408, "request timeout", true),
            Triple(425, "too early; retry later", true),
            Triple(429, "rate limit exceeded", true),
            Triple(500, "internal server error", true),
            Triple(503, "temporarily unavailable", true),
            Triple(400, "RESOURCE_EXHAUSTED quota exceeded", true)
        )
        cases.forEach { (status, detail, expectedFallback) ->
            val client = CloudTutorProviderClient { url ->
                FakeConnection(
                    url, status, "",
                    "{\"error\":{\"message\":\"$detail\"}}"
                )
            }
            val finished = CountDownLatch(1)
            val failure = AtomicReference<CloudProviderFailure?>()
            client.stream(
                CloudTutorProvider.GEMINI,
                "test-key",
                prompt(),
                callbacks = CloudTutorProviderClient.Callbacks(
                    onChunk = {},
                    onComplete = { finished.countDown() },
                    onError = { failure.set(it); finished.countDown() }
                )
            )
            assertTrue("HTTP $status failure was not delivered", finished.await(5, TimeUnit.SECONDS))
            assertEquals("Unexpected fallback classification for HTTP $status ($detail)",
                expectedFallback, failure.get()?.fallbackEligible)
            client.close()
        }
    }

    @Test
    fun transientSocketTimeoutIsEligibleForProviderFailover() {
        val client = CloudTutorProviderClient { url ->
            object : HttpURLConnection(url) {
                override fun connect() {}
                override fun disconnect() {}
                override fun usingProxy(): Boolean = false
                override fun getOutputStream(): OutputStream = ByteArrayOutputStream()
                override fun getResponseCode(): Int {
                    throw SocketTimeoutException("connection timed out")
                }
            }
        }
        val finished = CountDownLatch(1)
        val failure = AtomicReference<CloudProviderFailure?>()
        client.stream(
            CloudTutorProvider.GEMINI,
            "test-key",
            prompt(),
            callbacks = CloudTutorProviderClient.Callbacks(
                onChunk = {},
                onComplete = { finished.countDown() },
                onError = { failure.set(it); finished.countDown() }
            )
        )
        assertTrue("socket timeout was not delivered", finished.await(5, TimeUnit.SECONDS))
        assertTrue("transient network failure should allow guarded failover",
            failure.get()?.fallbackEligible == true)
        client.close()
    }

    @Test
    fun quotaResponseIsReportedAndNotSilentlyRetried() {
        val calls = java.util.concurrent.atomic.AtomicInteger()
        val client = CloudTutorProviderClient { url ->
            calls.incrementAndGet()
            FakeConnection(
                url,
                429,
                "",
                "{\"error\":{\"message\":\"rate limit exceeded\"}}"
            )
        }
        val finished = CountDownLatch(1)
        val failure = AtomicReference<CloudProviderFailure?>()
        client.stream(
            CloudTutorProvider.GROQ,
            "test-key",
            prompt(),
            callbacks = CloudTutorProviderClient.Callbacks(
                onChunk = {},
                onComplete = { finished.countDown() },
                onError = { failure.set(it); finished.countDown() }
            )
        )
        assertTrue("quota response was not delivered", finished.await(5, TimeUnit.SECONDS))
        assertTrue(failure.get()?.quotaLimited == true)
        assertEquals(429, failure.get()?.httpStatus)
        assertEquals(1, calls.get())
        client.close()
    }
    @Test
    fun providerFailoverDoesNotEmitSyntheticCancellationForFailedRequest() {
        val calls = java.util.concurrent.atomic.AtomicInteger()
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        val output = StringBuilder()
        val completed = CountDownLatch(1)
        val client = CloudTutorProviderClient { url ->
            when (calls.incrementAndGet()) {
                1 -> FakeConnection(url, 503, "", "{\"error\":{\"message\":\"temporarily unavailable\"}}")
                else -> FakeConnection(
                    url, 200,
                    "data: {\"choices\":[{\"delta\":{\"content\":\"Ciao\"}}]}\\n" +
                        "data: [DONE]\\n"
                )
            }
        }
        client.stream(
            CloudTutorProvider.GEMINI,
            "test-gemini-key",
            prompt(),
            callbacks = CloudTutorProviderClient.Callbacks(
                onChunk = {},
                onComplete = {
                    // This is the first provider's completion callback; it should not run.
                    completed.countDown()
                },
                onError = {
                    client.stream(
                        provider = CloudTutorProvider.GROQ,
                        apiKey = "test-groq-key",
                        prompt = prompt(),
                        cancelPrevious = false,
                        callbacks = CloudTutorProviderClient.Callbacks(
                            onChunk = { output.append(it) },
                            onComplete = { completed.countDown() },
                            onError = { completed.countDown() },
                            onCancelled = { cancelled.set(true) }
                        )
                    )
                },
                onCancelled = { cancelled.set(true) }
            )
        )
        assertTrue("Groq failover did not finish", completed.await(5, TimeUnit.SECONDS))
        // Let the first request finish its finally block before asserting its terminal callbacks.
        Thread.sleep(50)
        assertEquals(2, calls.get())
        assertEquals("Ciao", output.toString())
        assertFalse("Failover must not look like a user cancellation", cancelled.get())
        client.close()
    }

}
