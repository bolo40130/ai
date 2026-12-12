package com.personalassistant.ai

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepSeekTutorClientTransportTest {
    @Test
    fun plainTextRequestUsesBoundSessionAndParsesSseChunks() {
        val connection = FakeConnection(
            URL("https://proxy.example/v1/tutor/chat/completions"),
            response = """data: {"choices":[{"delta":{"content":"Ciao "}}]}

data: {"choices":[{"delta":{"content":"mondo!"}}]}

data: [DONE]

"""
        )
        val result = runClient(connection)

        assertEquals(listOf("Ciao ", "mondo!"), result.chunks)
        assertTrue(result.completed)
        assertEquals(1, result.settledCount)
        assertEquals("POST", connection.requestMethod)
        assertEquals("Bearer short-lived-session", connection.requestHeaders["Authorization"])
        assertEquals("install-identity-123456", connection.requestHeaders["X-Install-Id"])
        assertEquals("text/event-stream", connection.requestHeaders["Accept"])
        assertEquals("application/json; charset=utf-8", connection.requestHeaders["Content-Type"])
        assertEquals("no-store", connection.requestHeaders["Cache-Control"])
        assertFalse(connection.instanceFollowRedirects)

        val request = JSONObject(String(connection.requestBody.toByteArray(), Charsets.UTF_8))
        assertEquals("fast", request.getString("mode"))
        assertTrue(request.getBoolean("stream"))
        assertTrue(request.getJSONArray("messages")
            .getJSONObject(1).getString("content").endsWith("Spiegami ciao"))
    }

    @Test
    fun imageRequestSerializesJpegAsBase64MultimodalContent() {
        val connection = FakeConnection(
            URL("https://proxy.example/v1/tutor/chat/completions"),
            response = """data: {"choices":[{"delta":{"content":"È un cartello."}}]}

data: [DONE]

"""
        )
        val imageBytes = byteArrayOf(0, 1, 2, 3, 10, 20, -1)
        val result = runClient(connection, image = PreparedTutorImage(
            mediaType = "image/jpeg",
            bytes = imageBytes.copyOf(),
            width = 2,
            height = 2
        ))

        assertTrue(result.completed)
        val request = JSONObject(String(connection.requestBody.toByteArray(), Charsets.UTF_8))
        val content = request.getJSONArray("messages").getJSONObject(1).getJSONArray("content")
        assertEquals("text", content.getJSONObject(0).getString("type"))
        assertEquals("image_url", content.getJSONObject(1).getString("type"))
        val imageUrl = content.getJSONObject(1).getJSONObject("image_url")
        assertEquals("high", imageUrl.getString("detail"))
        assertEquals(
            "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(imageBytes),
            imageUrl.getString("url")
        )
    }

    @Test
    fun unauthorizedHttpResponseMapsToLocalizedError() {
        val connection = FakeConnection(
            URL("https://proxy.example/v1/tutor/chat/completions"),
            status = 401,
            error = """{"error":{"message":"unauthorized"}}"""
        )
        val result = runClient(connection)

        assertFalse(result.completed)
        assertTrue(result.errors.single().contains("授权已失效"))
        assertEquals(1, result.settledCount)
    }

    @Test
    fun commonProxyFailuresKeepDistinctLocalizedMessages() {
        val cases = listOf(
            403 to "授权已失效",
            413 to "请求过大",
            429 to "请求过于频繁",
            500 to "服务暂时不可用"
        )
        cases.forEach { (status, expected) ->
            val result = runClient(FakeConnection(
                URL("https://proxy.example/v1/tutor/chat/completions"),
                status = status
            ))
            assertFalse("HTTP $status must not complete", result.completed)
            assertTrue("HTTP $status message: ${result.errors}", result.errors.single().contains(expected))
        }
    }

    @Test
    fun providerErrorEventIsSurfacedWithoutMarkingTheStreamComplete() {
        val connection = FakeConnection(
            URL("https://proxy.example/v1/tutor/chat/completions"),
            response = """data: {"error":{"message":"provider failed"}}

"""
        )
        val result = runClient(connection)

        assertFalse(result.completed)
        assertTrue(result.errors.single().contains("provider failed"))
        assertEquals(1, result.settledCount)
    }

    @Test
    fun emptyEventStreamReturnsAnExplicitNoContentError() {
        val result = runClient(FakeConnection(
            URL("https://proxy.example/v1/tutor/chat/completions")
        ))

        assertFalse(result.completed)
        assertTrue(result.errors.single().contains("没有返回有效内容"))
        assertEquals(1, result.settledCount)
    }

    @Test
    fun oversizedImageIsRejectedBeforeOpeningTheHttpConnection() {
        val connection = FakeConnection(
            URL("https://proxy.example/v1/tutor/chat/completions")
        )
        val result = runClient(
            connection,
            image = PreparedTutorImage(
                mediaType = "image/jpeg",
                bytes = ByteArray(TutorImagePreprocessor.MAX_UPLOAD_BYTES + 1),
                width = 1,
                height = 1
            )
        )

        assertFalse(result.completed)
        assertTrue(result.errors.single().contains("图片格式或大小"))
        assertFalse(connection.requestBody.size() > 0)
    }

    @Test
    fun unexpectedContentTypeIsRejectedInsteadOfParsingHtmlAsSse() {
        val connection = FakeConnection(
            URL("https://proxy.example/v1/tutor/chat/completions"),
            contentType = "text/html",
            response = "<html>proxy error</html>"
        )
        val result = runClient(connection)

        assertFalse(result.completed)
        assertTrue(result.errors.single().contains("无法识别的数据格式"))
    }

    @Test
    fun cancellationDuringConnectionCreationDoesNotWriteRequestBody() {
        val connection = FakeConnection(
            URL("https://proxy.example/v1/tutor/chat/completions")
        )
        val factoryEntered = CountDownLatch(1)
        val releaseFactory = CountDownLatch(1)
        val client = newClient(connection) {
            factoryEntered.countDown()
            releaseFactory.await(3, TimeUnit.SECONDS)
            connection
        }
        val cancelled = AtomicBoolean(false)
        val settledCount = AtomicInteger(0)
        val settled = CountDownLatch(1)
        val handle = client.stream(
            DeepSeekTutorPolicy.build("Spiegami ciao", TutorDepth.FAST),
            callbacks = DeepSeekTutorClient.Callbacks(
                onChunk = {},
                onComplete = {},
                onError = { throw AssertionError("Unexpected error: $it") },
                onCancelled = { cancelled.set(true) },
                onSettled = { settledCount.incrementAndGet(); settled.countDown() }
            )
        )

        assertTrue(factoryEntered.await(3, TimeUnit.SECONDS))
        handle.cancel()
        releaseFactory.countDown()

        assertTrue(settled.await(3, TimeUnit.SECONDS))
        assertTrue(connection.disconnected.get())
        assertEquals(0, connection.requestBody.size())
        assertTrue(cancelled.get())
        assertEquals(1, settledCount.get())
        client.close()
    }

    @Test
    fun closingClientDrainsQueuedRequestsAndSettlesTheirCallbacks() {
        val firstConnection = FakeConnection(
            URL("https://proxy.example/v1/tutor/chat/completions")
        )
        val secondConnection = FakeConnection(
            URL("https://proxy.example/v1/tutor/chat/completions")
        )
        val factoryEntered = CountDownLatch(1)
        val releaseFactory = CountDownLatch(1)
        val factoryCalls = AtomicInteger(0)
        val client = DeepSeekTutorClient(
            proxyBaseUrlProvider = { "https://proxy.example" },
            sessionTokenProvider = { "short-lived-session" },
            installIdProvider = { "install-identity-123456" },
            connectionFactory = {
                if (factoryCalls.incrementAndGet() == 1) {
                    factoryEntered.countDown()
                    releaseFactory.await(3, TimeUnit.SECONDS)
                    firstConnection
                } else {
                    secondConnection
                }
            }
        )
        val firstCancelled = AtomicBoolean(false)
        val secondCancelled = AtomicBoolean(false)
        val firstSettledCount = AtomicInteger(0)
        val secondSettledCount = AtomicInteger(0)
        val firstSettled = CountDownLatch(1)
        val secondSettled = CountDownLatch(1)

        fun callbacks(
            cancelled: AtomicBoolean,
            settledCount: AtomicInteger,
            settled: CountDownLatch
        ) = DeepSeekTutorClient.Callbacks(
            onChunk = {},
            onComplete = { throw AssertionError("Closed request must not complete") },
            onError = { throw AssertionError("Closed request must not fail: $it") },
            onCancelled = { cancelled.set(true) },
            onSettled = { settledCount.incrementAndGet(); settled.countDown() }
        )

        client.stream(
            DeepSeekTutorPolicy.build("Prima richiesta", TutorDepth.FAST),
            callbacks = callbacks(firstCancelled, firstSettledCount, firstSettled)
        )
        assertTrue(factoryEntered.await(3, TimeUnit.SECONDS))
        client.stream(
            DeepSeekTutorPolicy.build("Seconda richiesta", TutorDepth.FAST),
            callbacks = callbacks(secondCancelled, secondSettledCount, secondSettled)
        )

        client.close()
        releaseFactory.countDown()

        assertTrue("First request did not settle", firstSettled.await(3, TimeUnit.SECONDS))
        assertTrue("Queued request did not settle", secondSettled.await(3, TimeUnit.SECONDS))
        assertTrue(firstCancelled.get())
        assertTrue(secondCancelled.get())
        assertEquals(1, firstSettledCount.get())
        assertEquals(1, secondSettledCount.get())
        assertEquals(0, firstConnection.requestBody.size())
        assertEquals(0, secondConnection.requestBody.size())
    }

    @Test
    fun cancellingAnOpenStreamDisconnectsAndSettlesAsCancelled() {
        val connection = FakeConnection(
            URL("https://proxy.example/v1/tutor/chat/completions"),
            blockingResponse = true
        )
        val client = newClient(connection)
        val cancelled = AtomicBoolean(false)
        val settledCount = AtomicInteger(0)
        val settled = CountDownLatch(1)
        val handle = client.stream(
            DeepSeekTutorPolicy.build("Spiegami ciao", TutorDepth.FAST),
            callbacks = DeepSeekTutorClient.Callbacks(
                onChunk = {},
                onComplete = {},
                onError = { throw AssertionError("Unexpected error: $it") },
                onCancelled = { cancelled.set(true) },
                onSettled = { settledCount.incrementAndGet(); settled.countDown() }
            )
        )
        assertTrue(connection.inputRequested.await(3, TimeUnit.SECONDS))
        handle.cancel()

        assertTrue(settled.await(3, TimeUnit.SECONDS))
        assertTrue(connection.disconnected.get())
        assertTrue(cancelled.get())
        assertEquals(1, settledCount.get())
        client.close()
    }

    private data class Result(
        val chunks: List<String>,
        val errors: List<String>,
        val completed: Boolean,
        val settledCount: Int
    )

    private fun runClient(
        connection: FakeConnection,
        image: PreparedTutorImage? = null
    ): Result {
        val chunks = mutableListOf<String>()
        val errors = mutableListOf<String>()
        val completed = AtomicBoolean(false)
        val settled = CountDownLatch(1)
        val settledCount = AtomicInteger(0)
        val client = newClient(connection)
        client.stream(
            DeepSeekTutorPolicy.build("Spiegami ciao", TutorDepth.FAST),
            image,
            DeepSeekTutorClient.Callbacks(
                onChunk = { chunks += it },
                onComplete = { completed.set(true) },
                onError = { errors += it },
                onSettled = { settledCount.incrementAndGet(); settled.countDown() }
            )
        )
        assertTrue("Request did not settle", settled.await(5, TimeUnit.SECONDS))
        client.close()
        return Result(chunks, errors, completed.get(), settledCount.get())
    }

    private fun newClient(
        connection: FakeConnection,
        factory: (URL) -> HttpURLConnection = { connection }
    ) = DeepSeekTutorClient(
        proxyBaseUrlProvider = { "https://proxy.example" },
        sessionTokenProvider = { "short-lived-session" },
        installIdProvider = { "install-identity-123456" },
        connectionFactory = factory
    )

    private class FakeConnection(
        url: URL,
        private val status: Int = 200,
        private val contentType: String = "text/event-stream; charset=utf-8",
        private val response: String = "",
        private val error: String = "",
        private val blockingResponse: Boolean = false
    ) : HttpURLConnection(url) {
        val requestBody = ByteArrayOutputStream()
        val requestHeaders = mutableMapOf<String, String>()
        val disconnected = AtomicBoolean(false)
        val inputRequested = CountDownLatch(1)
        private val unblockRead = CountDownLatch(1)

        override fun connect() {}
        override fun disconnect() {
            disconnected.set(true)
            unblockRead.countDown()
        }
        override fun usingProxy(): Boolean = false
        override fun getOutputStream(): OutputStream = requestBody
        override fun getResponseCode(): Int = status
        override fun getContentType(): String = contentType
        override fun setRequestProperty(key: String, value: String) {
            requestHeaders[key] = value
        }
        override fun getInputStream(): InputStream {
            inputRequested.countDown()
            if (!blockingResponse) return ByteArrayInputStream(response.toByteArray(Charsets.UTF_8))
            return object : InputStream() {
                private var emitted = false
                override fun read(): Int {
                    if (emitted) return -1
                    unblockRead.await(5, TimeUnit.SECONDS)
                    emitted = true
                    return -1
                }
            }
        }
        override fun getErrorStream(): InputStream? =
            if (error.isBlank()) null else ByteArrayInputStream(error.toByteArray(Charsets.UTF_8))
    }
}
