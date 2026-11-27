package com.personalassistant.ai

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OfflineWhisperEngineTest {
    @Test
    fun recognitionModesKeepLanguageHintsIndependent() {
        assertEquals("zh,it", SpeechRecognitionMode.AUTO_MIXED.languageHint)
        assertEquals("zh", SpeechRecognitionMode.CHINESE.languageHint)
        assertEquals("it", SpeechRecognitionMode.ITALIAN.languageHint)
    }

    @Test
    fun modelCatalogRejectsMissingDirectory() {
        val missing = File(System.getProperty("java.io.tmpdir"), "missing-whisper-model-dir")
        assertThrows(IllegalArgumentException::class.java) {
            WhisperModelFiles.fromDirectory(missing)
        }
    }

    @Test
    fun modelCatalogRejectsPartialModel() {
        val directory = Files.createTempDirectory("whisper-partial-").toFile()
        try {
            File(directory, "tiny-encoder.int8.onnx").writeBytes(byteArrayOf(1))
            assertThrows(IllegalArgumentException::class.java) {
                WhisperModelFiles.fromDirectory(directory)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun modelCatalogAcceptsCompleteModelFiles() {
        val directory = Files.createTempDirectory("whisper-complete-").toFile()
        try {
            listOf("tiny-encoder.int8.onnx", "tiny-decoder.int8.onnx", "tiny-tokens.txt")
                .forEach { File(directory, it).writeBytes(byteArrayOf(1, 2, 3)) }
            assertEquals(directory, WhisperModelFiles.fromDirectory(directory).directory)
        } finally {
            directory.deleteRecursively()
        }
    }
}
