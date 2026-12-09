package com.personalassistant.ai

import java.nio.file.Files
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStorageCoordinatorAsrManagerTest {
    @Test
    fun managerIsSharedAcrossActivityRecreation() {
        val directory = Files.createTempDirectory("shared-asr-manager-").toFile()
        try {
            val firstActivityManager = AppStorageCoordinator.asrModelManager(directory)
            val recreatedActivityManager = AppStorageCoordinator.asrModelManager(directory)

            firstActivityManager.cancel()

            assertSame(firstActivityManager, recreatedActivityManager)
            assertTrue(recreatedActivityManager.isCancelled())
            recreatedActivityManager.resetCancellation()
        } finally {
            directory.deleteRecursively()
        }
    }
}
