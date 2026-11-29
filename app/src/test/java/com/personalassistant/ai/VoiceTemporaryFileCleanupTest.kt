package com.personalassistant.ai

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTemporaryFileCleanupTest {
    @Test
    fun cleanupRemovesInterruptedPlaintextAndVaultTempFilesButKeepsProfiles() {
        val directory = Files.createTempDirectory("voice-temp-cleanup-").toFile()
        try {
            val transientNames = listOf(
                "voice_import_pending_zh.tmp",
                "voice_decode_mono.tmp",
                "voice_source_it.tmp",
                "voice_prepared_zh.tmp.wav",
                "voice_encoder_input_it.tmp.wav",
                "voice_embedding_zh.tmp",
                "imported_reference_zh.venc.tmp",
                "voice_reference_it_prepared.venc.tmp",
                "voice_embedding_zh.venc.tmp",
                "voice_source_it.tmp.tmp"
            )
            transientNames.forEach { File(directory, it).writeText("temporary plaintext") }

            val permanentNames = listOf(
                "imported_reference_zh.venc",
                "voice_reference_it_prepared.venc",
                "voice_embedding_zh.venc",
                "my_voice_reference.wav",
                "portable_backup_restore.tmp"
            )
            permanentNames.forEach { File(directory, it).writeText("keep") }

            val deleted = VoiceTemporaryFileCleanup.cleanupInterrupted(directory)

            assertTrue(deleted >= transientNames.size)
            transientNames.forEach { assertFalse(File(directory, it).exists()) }
            permanentNames.forEach { assertTrue(File(directory, it).isFile) }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun cleanupDoesNotCreateMissingVoiceDirectory() {
        val root = Files.createTempDirectory("voice-temp-missing-").toFile()
        try {
            val missing = File(root, "voice")
            assertTrue(!missing.exists())
            assertTrue(VoiceTemporaryFileCleanup.cleanupInterrupted(missing) == 0)
            assertTrue(!missing.exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
