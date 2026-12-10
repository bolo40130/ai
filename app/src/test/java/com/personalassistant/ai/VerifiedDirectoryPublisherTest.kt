package com.personalassistant.ai

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerifiedDirectoryPublisherTest {
    @Test
    fun failedReplacementRestoresPreviousVerifiedDirectory() {
        val root = Files.createTempDirectory("asr-publish-rollback-").toFile()
        try {
            val target = root.resolve("model").apply { mkdirs(); resolve("weights").writeText("old") }
            val staging = root.resolve("model.staging").apply { mkdirs(); resolve("weights").writeText("new") }
            val previous = root.resolve("model.previous")

            org.junit.Assert.assertThrows(IllegalStateException::class.java) {
                VerifiedDirectoryPublisher.publish(staging, target, previous) { false }
            }

            assertEquals("old", target.resolve("weights").readText())
            assertFalse(staging.exists())
            assertFalse(previous.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun failedFirstInstallDoesNotLeaveCandidateAsInstalled() {
        val root = Files.createTempDirectory("asr-publish-first-").toFile()
        try {
            val target = root.resolve("model")
            val staging = root.resolve("model.staging").apply { mkdirs(); resolve("weights").writeText("candidate") }
            val previous = root.resolve("model.previous")

            org.junit.Assert.assertThrows(IllegalStateException::class.java) {
                VerifiedDirectoryPublisher.publish(staging, target, previous) { false }
            }

            assertFalse(target.exists())
            assertFalse(staging.exists())
            assertFalse(previous.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun successfulReplacementPublishesCandidateAndRemovesPreviousCopy() {
        val root = Files.createTempDirectory("asr-publish-success-").toFile()
        try {
            val target = root.resolve("model").apply { mkdirs(); resolve("weights").writeText("old") }
            val staging = root.resolve("model.staging").apply { mkdirs(); resolve("weights").writeText("new") }
            val previous = root.resolve("model.previous")

            VerifiedDirectoryPublisher.publish(staging, target, previous) {
                target.resolve("weights").readText() == "new"
            }

            assertTrue(target.isDirectory)
            assertEquals("new", target.resolve("weights").readText())
            assertFalse(staging.exists())
            assertFalse(previous.exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
