package com.personalassistant.ai

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTemporaryFileCleanupTest {
    @Test
    fun cleanupRemovesOnlyAllowlistedInterruptedVoiceArtifacts() {
        val directory = Files.createTempDirectory("voice-temp-cleanup-").toFile()
        try {
            val transientNames = listOf(
                "voice_import_pending_zh.tmp",
                "voice_import_pending_it.tmp",
                "voice_decode_mono.tmp",
                "voice_source_zh.tmp",
                "voice_source_it.tmp",
                "voice_prepared_zh.tmp.wav",
                "voice_prepared_it.tmp.wav",
                "voice_encoder_input_zh.tmp.wav",
                "voice_encoder_input_it.tmp.wav",
                "voice_embedding_zh.tmp",
                "voice_embedding_it.tmp",
                "imported_reference_zh.venc.tmp",
                "imported_reference_it.venc.tmp",
                "voice_reference_zh_prepared.venc.tmp",
                "voice_reference_it_prepared.venc.tmp",
                "voice_reference_zh_prepared_a.venc.tmp",
                "voice_reference_zh_prepared_b.venc.tmp",
                "voice_reference_it_prepared_a.venc.tmp",
                "voice_reference_it_prepared_b.venc.tmp",
                "voice_embedding_zh.venc.tmp",
                "voice_embedding_it.venc.tmp",
                "voice_source_zh.tmp.tmp",
                "voice_source_it.tmp.tmp",
                "voice_prepared_zh.tmp.wav.tmp",
                "voice_prepared_it.tmp.wav.tmp",
                "voice_encoder_input_zh.tmp.wav.tmp",
                "voice_encoder_input_it.tmp.wav.tmp"
            )
            transientNames.forEach { File(directory, it).writeText("temporary plaintext") }

            val permanentAndUnrelatedNames = listOf(
                "imported_reference_zh.venc",
                "voice_reference_it_prepared.venc",
                "voice_embedding_zh.venc",
                "my_voice_reference.wav",
                "portable_backup_restore.tmp",
                "unknown_voice_payload.tmp"
            )
            permanentAndUnrelatedNames.forEach { File(directory, it).writeText("keep") }

            val deleted = VoiceTemporaryFileCleanup.cleanupInterrupted(directory)

            assertEquals(transientNames.size, deleted)
            transientNames.forEach { assertFalse("Expected cleanup of $it", File(directory, it).exists()) }
            permanentAndUnrelatedNames.forEach {
                assertTrue("Unexpected deletion of $it", File(directory, it).isFile)
            }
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
            assertEquals(0, VoiceTemporaryFileCleanup.cleanupInterrupted(missing))
            assertTrue(!missing.exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
