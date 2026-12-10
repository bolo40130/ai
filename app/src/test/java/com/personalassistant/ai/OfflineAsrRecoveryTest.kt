package com.personalassistant.ai

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class OfflineAsrRecoveryTest {
    @Test
    fun restoresPreviousModelWhenProcessStoppedAfterMovingTargetAside() {
        val root = Files.createTempDirectory("asr-recovery-missing-").toFile()
        try {
            val target = File(root, "whisper")
            val previous = File(root, "whisper.previous")
            val staging = File(root, "whisper.staging")
            assertTrue(previous.mkdirs())
            assertTrue(staging.mkdirs())
            File(previous, "verified.marker").writeText("known-good")
            File(staging, "candidate.marker").writeText("incomplete")

            val recovered = InterruptedModelInstallRecovery.restorePrevious(
                target = target,
                previous = previous,
                verifyTarget = { false }
            )

            assertTrue(recovered)
            assertEquals("known-good", File(target, "verified.marker").readText())
            assertFalse(previous.exists())
            // The caller removes staging after recovery; it must never be published.
            assertTrue(staging.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun replacesAnInvalidPublishedTargetWithThePreviousVerifiedModel() {
        val root = Files.createTempDirectory("asr-recovery-invalid-").toFile()
        try {
            val target = File(root, "whisper")
            val previous = File(root, "whisper.previous")
            assertTrue(target.mkdirs())
            assertTrue(previous.mkdirs())
            File(target, "invalid.marker").writeText("partial")
            File(previous, "verified.marker").writeText("known-good")

            val recovered = InterruptedModelInstallRecovery.restorePrevious(
                target = target,
                previous = previous,
                verifyTarget = { false }
            )

            assertTrue(recovered)
            assertFalse(File(target, "invalid.marker").exists())
            assertEquals("known-good", File(target, "verified.marker").readText())
            assertFalse(previous.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun keepsTheNewTargetWhenItIsAlreadyVerified() {
        val root = Files.createTempDirectory("asr-recovery-valid-").toFile()
        try {
            val target = File(root, "whisper")
            val previous = File(root, "whisper.previous")
            assertTrue(target.mkdirs())
            assertTrue(previous.mkdirs())
            File(target, "verified.marker").writeText("new-good")
            File(previous, "verified.marker").writeText("old-good")

            val recovered = InterruptedModelInstallRecovery.restorePrevious(
                target = target,
                previous = previous,
                verifyTarget = { File(target, "verified.marker").readText() == "new-good" }
            )

            assertTrue(recovered)
            assertEquals("new-good", File(target, "verified.marker").readText())
            assertFalse(previous.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun failedPublicationRestoresThePreviousVerifiedDirectory() {
        val root = Files.createTempDirectory("asr-publish-rollback-").toFile()
        try {
            val target = File(root, "whisper")
            val staging = File(root, "whisper.staging")
            val previous = File(root, "whisper.previous")
            assertTrue(target.mkdirs())
            assertTrue(staging.mkdirs())
            File(target, "verified.marker").writeText("old-good")
            File(staging, "candidate.marker").writeText("new-candidate")

            try {
                VerifiedDirectoryPublisher.publish(staging, target, previous) { false }
                fail("A failed final verification must reject the new model.")
            } catch (_: IllegalStateException) {
                // Expected: the old verified model is restored.
            }

            assertEquals("old-good", File(target, "verified.marker").readText())
            assertFalse(File(target, "candidate.marker").exists())
            assertFalse(previous.exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
