package com.personalassistant.ai

import java.nio.file.Files
import org.junit.Assert.assertFalse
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
}
