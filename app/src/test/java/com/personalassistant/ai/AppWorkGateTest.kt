package com.personalassistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppWorkGateTest {
    private fun canStartAsr(blocked: String? = null): Boolean = AppWorkGate.canStartOfflineAsr(
        modelGenerating = blocked == "model",
        memoryOperationInProgress = blocked == "memory",
        nativeTtsInProgress = blocked == "native-tts",
        backupOrRestoreInProgress = blocked == "backup",
        voiceImportInProgress = blocked == "voice-import",
        voicePrepareInProgress = blocked == "voice-prepare",
        asrModelInstallInProgress = blocked == "asr-install",
        speechPlaybackInProgress = blocked == "playback"
    )

    @Test
    fun asrStartsWhenNoConflictingWorkIsActive() {
        assertTrue(canStartAsr())
    }

    @Test
    fun eachHeavyweightOperationBlocksAsrAdmission() {
        listOf(
            "model", "memory", "native-tts", "backup", "voice-import",
            "voice-prepare", "asr-install", "playback"
        ).forEach { operation ->
            assertFalse("$operation must block ASR admission", canStartAsr(operation))
        }
    }

    @Test
    fun manualTtsWaitsUntilAllInferenceAndPlaybackTasksAreIdle() {
        fun canStart(
            recording: Boolean = false,
            recognizing: Boolean = false,
            model: Boolean = false,
            memory: Boolean = false,
            nativeTts: Boolean = false,
            playback: Boolean = false
        ) = AppWorkGate.canStartManualTts(recording, recognizing, model, memory, nativeTts, playback)

        assertTrue(canStart())
        assertFalse(canStart(recording = true))
        assertFalse(canStart(recognizing = true))
        assertFalse(canStart(model = true))
        assertFalse(canStart(memory = true))
        assertFalse(canStart(nativeTts = true))
        assertFalse(canStart(playback = true))
    }

    @Test
    fun chatWaitsUntilRecordingAndRecognitionHaveBothStopped() {
        fun canStart(
            recording: Boolean = false,
            recognizing: Boolean = false,
            nativeTts: Boolean = false,
            playback: Boolean = false
        ) = AppWorkGate.canStartChat(recording, recognizing, nativeTts, playback)

        assertTrue(canStart())
        assertFalse(canStart(recording = true))
        assertFalse(canStart(recognizing = true))
        assertFalse(canStart(nativeTts = true))
        assertFalse(canStart(playback = true))
        assertFalse(canStart(recording = true, recognizing = true))
    }

    @Test
    fun leaseIsExclusiveAndCanBeReacquiredAfterRelease() {
        val chat = AppWorkGate.tryAcquire(AppWorkGate.Task.CHAT)
        assertTrue(chat != null)
        assertFalse(AppWorkGate.tryAcquire(AppWorkGate.Task.OFFLINE_ASR) != null)
        assertFalse(AppWorkGate.tryAcquire(AppWorkGate.Task.MANUAL_TTS) != null)
        chat!!.close()
        val asr = AppWorkGate.tryAcquire(AppWorkGate.Task.OFFLINE_ASR)
        assertTrue(asr != null)
        asr!!.close()
    }

    @Test
    fun closingLeaseTwiceIsSafeAndCannotReleaseNextOwner() {
        val first = AppWorkGate.tryAcquire(AppWorkGate.Task.CHAT)!!
        first.close()
        val second = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)!!
        first.close()
        assertTrue(AppWorkGate.activeTaskForTest() == AppWorkGate.Task.EXCLUSIVE)
        second.close()
        assertTrue(AppWorkGate.activeTaskForTest() == null)
    }

    @Test
    fun exclusiveLeaseBlocksEveryOtherHeavyweightTask() {
        val exclusive = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)!!
        listOf(
            AppWorkGate.Task.CHAT,
            AppWorkGate.Task.OFFLINE_ASR,
            AppWorkGate.Task.MANUAL_TTS,
            AppWorkGate.Task.EXCLUSIVE
        ).forEach { task ->
            assertTrue("$task must be blocked by EXCLUSIVE", AppWorkGate.tryAcquire(task) == null)
        }
        exclusive.close()
        val chat = AppWorkGate.tryAcquire(AppWorkGate.Task.CHAT)
        assertTrue(chat != null)
        chat?.close()
    }

    @Test
    fun concurrentAcquisitionHasExactlyOneWinner() {
        val ready = java.util.concurrent.CountDownLatch(2)
        val start = java.util.concurrent.CountDownLatch(1)
        val winners = java.util.concurrent.atomic.AtomicInteger(0)
        val leases = java.util.Collections.synchronizedList(mutableListOf<AppWorkGate.Lease>())
        val workers = listOf(AppWorkGate.Task.CHAT, AppWorkGate.Task.OFFLINE_ASR).map { task ->
            Thread {
                ready.countDown()
                start.await()
                AppWorkGate.tryAcquire(task)?.let {
                    winners.incrementAndGet()
                    leases.add(it)
                }
            }.apply { start() }
        }
        ready.await()
        start.countDown()
        workers.forEach { it.join() }
        assertTrue("exactly one task must acquire the gate", winners.get() == 1)
        leases.forEach { it.close() }
        assertTrue(AppWorkGate.activeTaskForTest() == null)
    }

}
