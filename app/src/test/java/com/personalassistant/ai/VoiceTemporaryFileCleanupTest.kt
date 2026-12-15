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
    @Test
    fun orphanedImportedSourcesAreRemovedButActiveAndUnrelatedFilesRemain() {
        val directory = Files.createTempDirectory("voice-source-cleanup-").toFile()
        try {
            val active = File(directory, "imported_reference_zh_123.venc").apply { writeText("active") }
            val orphan = File(directory, "imported_reference_zh_456.venc").apply { writeText("orphan") }
            val legacy = File(directory, "imported_reference_zh.venc").apply { writeText("legacy orphan") }
            val otherLanguage = File(directory, "imported_reference_it_789.venc").apply { writeText("other language") }
            val unrelated = File(directory, "custom_voice.venc").apply { writeText("keep") }
            val temporary = File(directory, "imported_reference_zh_999.venc.tmp").apply { writeText("keep") }
            val legacyPlaintext = File(directory, "my_voice_reference.wav").apply { writeText("legacy plaintext") }

            val deleted = VoiceTemporaryFileCleanup.cleanupOrphanedImportedSources(
                directory, "zh", active.name
            )

            assertEquals(2, deleted)
            assertTrue(active.isFile)
            assertFalse(orphan.exists())
            assertFalse(legacy.exists())
            assertTrue(otherLanguage.isFile)
            assertTrue(legacyPlaintext.isFile)
            assertTrue(unrelated.isFile)
            assertTrue(temporary.isFile)
        } finally {
            directory.deleteRecursively()
        }
    }
    @Test
    fun legacyItalianPlaintextIsRemovedOnlyAfterAnImportedSourceIsActive() {
        val directory = Files.createTempDirectory("voice-legacy-source-cleanup-").toFile()
        try {
            val legacy = File(directory, "my_voice_reference.wav").apply { writeText("legacy") }
            assertEquals(0, VoiceTemporaryFileCleanup.cleanupOrphanedImportedSources(directory, "it", null))
            assertTrue(legacy.isFile)

            val active = File(directory, "imported_reference_it_new.venc").apply { writeText("encrypted") }
            assertEquals(1, VoiceTemporaryFileCleanup.cleanupOrphanedImportedSources(directory, "it", active.name))
            assertFalse(legacy.exists())
            assertTrue(active.isFile)
        } finally {
            directory.deleteRecursively()
        }
    }


    @Test
    fun orphanedSourceCleanupRejectsUnsupportedLanguageWithoutTouchingFiles() {
        val directory = Files.createTempDirectory("voice-source-invalid-language-").toFile()
        try {
            val protected = File(directory, "imported_reference_en_123.venc").apply {
                writeText("keep")
            }
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                VoiceTemporaryFileCleanup.cleanupOrphanedImportedSources(
                    directory, "en", null
                )
            }
            assertTrue(protected.isFile)
        } finally {
            directory.deleteRecursively()
        }
    }


    @Test
    fun interruptedCleanupIgnoresAPathThatIsNotADirectory() {
        val root = Files.createTempDirectory("voice-cleanup-file-path-").toFile()
        try {
            val notDirectory = File(root, "voice-data").apply { writeText("preserve") }
            assertEquals(0, VoiceTemporaryFileCleanup.cleanupInterrupted(notDirectory))
            assertTrue(notDirectory.isFile)
            assertEquals("preserve", notDirectory.readText())
        } finally {
            root.deleteRecursively()
        }
    }

}
