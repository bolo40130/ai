package com.personalassistant.ai

import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineAsrCancellationTest {
    @Test
    fun cancellationCanBeResetForAUserInitiatedRetry() {
        val directory = Files.createTempDirectory("asr-cancel-").toFile()
        try {
            val manager = OfflineAsrModelManager(directory)
            assertFalse(manager.isCancelled())

            manager.cancel()
            assertTrue(manager.isCancelled())

            manager.resetCancellation()
            assertFalse(manager.isCancelled())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun activeConnectionRegistryRejectsRegistrationAfterCancellationAndAllowsRetryAfterReset() {
        val registry = ActiveHttpConnectionRegistry()
        val connection = URL("http://127.0.0.1/").openConnection() as HttpURLConnection

        assertNull(registry.cancel())
        assertTrue(registry.isCancelled())
        assertThrows(InterruptedException::class.java) {
            registry.register(connection)
        }

        registry.resetCancellation()
        assertFalse(registry.isCancelled())
        registry.register(connection)
        assertTrue(registry.cancel() === connection)
        registry.clear(connection)
        assertNull(registry.cancel())
        connection.disconnect()
    }

    @Test
    fun clearingAnOlderConnectionCannotClearANewerActiveConnection() {
        val registry = ActiveHttpConnectionRegistry()
        val first = URL("http://127.0.0.1/first").openConnection() as HttpURLConnection
        val second = URL("http://127.0.0.1/second").openConnection() as HttpURLConnection
        try {
            registry.register(first)
            registry.register(second)
            registry.clear(first)
            assertTrue(registry.cancel() === second)
        } finally {
            first.disconnect()
            second.disconnect()
        }
    }

    @Test
    fun verifiedDirectoryPublisherKeepsOldModelWhenNewPublicationFailsVerification() {
        val parent = Files.createTempDirectory("asr-publish-rollback-").toFile()
        val target = File(parent, "model")
        val staging = File(parent, "model.staging")
        val previous = File(parent, "model.previous")
        try {
            target.mkdirs()
            staging.mkdirs()
            File(target, "weights.bin").writeText("previous-verified")
            File(staging, "weights.bin").writeText("new-candidate")

            assertThrows(IllegalStateException::class.java) {
                VerifiedDirectoryPublisher.publish(staging, target, previous) {
                    File(target, "weights.bin").readText() == "unexpected"
                }
            }

            assertEquals("previous-verified", File(target, "weights.bin").readText())
            assertFalse(previous.exists())
            assertFalse(staging.exists())
        } finally {
            parent.deleteRecursively()
        }
    }

    @Test
    fun verifiedDirectoryPublisherRemovesFailedFirstInstallCandidate() {
        val parent = Files.createTempDirectory("asr-publish-first-").toFile()
        val target = File(parent, "model")
        val staging = File(parent, "model.staging")
        val previous = File(parent, "model.previous")
        try {
            staging.mkdirs()
            File(staging, "weights.bin").writeText("unverified")
            assertThrows(IllegalStateException::class.java) {
                VerifiedDirectoryPublisher.publish(staging, target, previous) { false }
            }
            assertFalse(target.exists())
            assertFalse(previous.exists())
            assertFalse(staging.exists())
        } finally {
            parent.deleteRecursively()
        }
    }

    @Test
    fun verifiedDirectoryPublisherReplacesOldModelOnlyAfterSuccessfulVerification() {
        val parent = Files.createTempDirectory("asr-publish-success-").toFile()
        val target = File(parent, "model")
        val staging = File(parent, "model.staging")
        val previous = File(parent, "model.previous")
        try {
            target.mkdirs()
            staging.mkdirs()
            File(target, "weights.bin").writeText("previous-verified")
            File(staging, "weights.bin").writeText("new-verified")
            VerifiedDirectoryPublisher.publish(staging, target, previous) {
                File(target, "weights.bin").readText() == "new-verified"
            }
            assertEquals("new-verified", File(target, "weights.bin").readText())
            assertFalse(previous.exists())
            assertFalse(staging.exists())
        } finally {
            parent.deleteRecursively()
        }
    }

}
