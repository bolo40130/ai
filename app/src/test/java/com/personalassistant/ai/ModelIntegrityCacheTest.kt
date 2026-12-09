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

    @Test
    fun changedModificationTimeInvalidatesTheMarker() {
        val directory = Files.createTempDirectory("model-integrity-mtime-").toFile()
        try {
            val model = File(directory, "voice-model.bin").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val expectedSha = "c".repeat(64)
            val cache = ModelIntegrityCache(model, expectedSha)

            assertTrue(cache.markVerified(expectedSha))
            assertTrue(cache.isVerified())
            assertTrue(model.setLastModified(model.lastModified() + 5_000L))
            assertFalse(cache.isVerified())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun invalidateRemovesTheVerificationMarkerAndTemporaryFile() {
        val directory = Files.createTempDirectory("model-integrity-invalidate-").toFile()
        try {
            val model = File(directory, "voice-model.bin").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val cache = ModelIntegrityCache(model, "d".repeat(64))
            val marker = File(directory, "voice-model.bin.verified")
            val temporary = File(directory, "voice-model.bin.verified.tmp")

            assertTrue(cache.markVerified("d".repeat(64)))
            assertTrue(marker.isFile)
            temporary.writeText("partial")

            cache.invalidate()

            assertFalse(marker.exists())
            assertFalse(temporary.exists())
            assertFalse(cache.isVerified())
        } finally {
            directory.deleteRecursively()
        }
    }

}
