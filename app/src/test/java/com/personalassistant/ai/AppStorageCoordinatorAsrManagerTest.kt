package com.personalassistant.ai

import java.nio.file.Files
import org.junit.Assert.assertSame
import org.junit.Test

class AppStorageCoordinatorAsrManagerTest {
    @Test
    fun managerIsSharedAcrossActivityRecreation() {
        val directory = Files.createTempDirectory("shared-asr-manager-").toFile()
        try {
            val firstActivityManager = AppStorageCoordinator.asrModelManager(directory)
            val recreatedActivityManager = AppStorageCoordinator.asrModelManager(directory)

            assertSame(firstActivityManager, recreatedActivityManager)
        } finally {
            directory.deleteRecursively()
        }
    }
}
