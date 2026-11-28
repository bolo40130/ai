package com.personalassistant.ai

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelIntegrityCacheTest {
    @Test
    fun verifiedMarkerIsReusedOnlyWhileTheModelFingerprintMatches() {
        val directory = Files.createTempDirectory("model-integrity-").toFile()
        try {
            val model = File(directory, "chat-model.bin").apply { writeText("verified-model") }
            val expectedSha = "a".repeat(64)
            val cache = ModelIntegrityCache(model, expectedSha)

            assertFalse(cache.isVerified())
            assertFalse(cache.markVerified("b".repeat(64)))
            assertTrue(cache.markVerified(expectedSha))
            assertTrue(cache.isVerified())

            model.writeText("model-content-changed")
            assertFalse(cache.isVerified())
            cache.invalidate()
            assertFalse(cache.isVerified())
        } finally {
            directory.deleteRecursively()
        }
    }
}
