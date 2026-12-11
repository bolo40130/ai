package com.personalassistant.ai

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterruptedModelInstallRecoveryTest {
    @Test
    fun restoresPreviousModelWhenProcessStoppedBeforePublishingNewDirectory() {
        val root = Files.createTempDirectory("asr-recovery-missing-target-").toFile()
        try {
            val target = root.resolve("model")
            val previous = root.resolve("model.previous").apply {
                mkdirs()
                resolve("weights").writeText("verified-old")
            }

            val restored = InterruptedModelInstallRecovery.restorePrevious(target, previous) {
                false
            }

            assertTrue(restored)
            assertEquals("verified-old", target.resolve("weights").readText())
            assertFalse(previous.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun keepsVerifiedNewModelAndRemovesBackupAfterInterruptedCleanup() {
        val root = Files.createTempDirectory("asr-recovery-valid-target-").toFile()
        try {
            val target = root.resolve("model").apply {
                mkdirs()
                resolve("weights").writeText("verified-new")
            }
            val previous = root.resolve("model.previous").apply {
                mkdirs()
                resolve("weights").writeText("verified-old")
            }

            val restored = InterruptedModelInstallRecovery.restorePrevious(target, previous) {
                target.resolve("weights").readText() == "verified-new"
            }

            assertTrue(restored)
            assertEquals("verified-new", target.resolve("weights").readText())
            assertFalse(previous.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rollsBackInvalidPublishedModelToPreviousVerifiedCopy() {
        val root = Files.createTempDirectory("asr-recovery-invalid-target-").toFile()
        try {
            val target = root.resolve("model").apply {
                mkdirs()
                resolve("weights").writeText("partial-new")
            }
            val previous = root.resolve("model.previous").apply {
                mkdirs()
                resolve("weights").writeText("verified-old")
            }

            val restored = InterruptedModelInstallRecovery.restorePrevious(target, previous) {
                false
            }

            assertTrue(restored)
            assertEquals("verified-old", target.resolve("weights").readText())
            assertFalse(previous.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun reportsNoRecoveryWhenNoPreviousDirectoryExists() {
        val root = Files.createTempDirectory("asr-recovery-no-backup-").toFile()
        try {
            val target = root.resolve("model")
            val previous = root.resolve("model.previous")

            assertFalse(InterruptedModelInstallRecovery.restorePrevious(target, previous) { false })
            assertFalse(target.exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
