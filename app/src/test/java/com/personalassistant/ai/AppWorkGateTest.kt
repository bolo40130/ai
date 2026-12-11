package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppWorkGateTest {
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
        assertTrue(AppWorkGate.activeTaskForTest() == null)
    }

    @Test
    fun closingLeaseTwiceCannotReleaseTheNextOwner() {
        val first = AppWorkGate.tryAcquire(AppWorkGate.Task.CHAT)!!
        first.close()
        val second = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)!!
        first.close()
        assertTrue(AppWorkGate.activeTaskForTest() == AppWorkGate.Task.EXCLUSIVE)
        second.close()
        assertTrue(AppWorkGate.activeTaskForTest() == null)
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
                AppWorkGate.tryAcquire(task)?.let { winners.incrementAndGet(); leases.add(it) }
            }.apply { start() }
        }
        ready.await()
        start.countDown()
        workers.forEach { it.join() }
        assertEquals(1, winners.get())
        leases.forEach { it.close() }
        assertTrue(AppWorkGate.activeTaskForTest() == null)
    }

    @Test
    fun queuedRequestsAreGrantedByPriorityAndThenFifo() {
        val blocker = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)!!
        val order = mutableListOf<String>()
        val handles = listOf(
            AppWorkGate.request(AppWorkGate.Task.OFFLINE_ASR) { order += "asr"; it.close() },
            AppWorkGate.request(AppWorkGate.Task.CHAT) { order += "chat-1"; it.close() },
            AppWorkGate.request(AppWorkGate.Task.MANUAL_TTS) { order += "tts"; it.close() },
            AppWorkGate.request(AppWorkGate.Task.MODEL_LOAD) { order += "model"; it.close() },
            AppWorkGate.request(AppWorkGate.Task.CHAT) { order += "chat-2"; it.close() },
            AppWorkGate.request(AppWorkGate.Task.EXCLUSIVE) { order += "maintenance"; it.close() }
        )
        assertEquals(6, AppWorkGate.pendingCountForTest())
        blocker.close()
        assertEquals(listOf("model", "chat-1", "chat-2", "asr", "tts", "maintenance"), order)
        assertTrue(AppWorkGate.activeTaskForTest() == null)
        handles.forEach { it.close() }
    }

    @Test
    fun cancellingQueuedRequestPreventsCallbackAndFreesQueueSlot() {
        val blocker = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)!!
        var granted = false
        val request = AppWorkGate.request(AppWorkGate.Task.CHAT) { granted = true; it.close() }
        request.cancel()
        assertEquals(0, AppWorkGate.pendingCountForTest())
        blocker.close()
        assertFalse(granted)
        assertTrue(AppWorkGate.activeTaskForTest() == null)
    }

    @Test
    fun fastAcquireCannotBypassAlreadyQueuedInteractiveWork() {
        val blocker = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)!!
        val granted = java.util.concurrent.CountDownLatch(1)
        val queued = AppWorkGate.request(AppWorkGate.Task.CHAT) {
            it.close()
            granted.countDown()
        }
        assertTrue(AppWorkGate.tryAcquire(AppWorkGate.Task.OFFLINE_ASR) == null)
        blocker.close()
        assertTrue(granted.await(2, java.util.concurrent.TimeUnit.SECONDS))
        queued.close()
        assertTrue(AppWorkGate.activeTaskForTest() == null)
    }

    @Test
    fun queueIsBoundedAndRejectedRequestsDoNotLeak() {
        val blocker = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)!!
        val handles = (1..16).map { AppWorkGate.request(AppWorkGate.Task.CHAT) { it.close() } }
        var rejected = false
        AppWorkGate.request(
            task = AppWorkGate.Task.CHAT,
            onGranted = { it.close() },
            onRejected = { rejected = true }
        )
        assertTrue(rejected)
        assertEquals(16, AppWorkGate.pendingCountForTest())
        handles.forEach { it.close() }
        blocker.close()
        assertEquals(0, AppWorkGate.pendingCountForTest())
        assertTrue(AppWorkGate.activeTaskForTest() == null)
    }

    @Test
    fun queuedRequestExpiresAndNotifiesCallerWithoutLeakingGate() {
        val blocker = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)!!
        val expired = java.util.concurrent.CountDownLatch(1)
        val request = AppWorkGate.request(
            task = AppWorkGate.Task.CHAT,
            onGranted = { it.close() },
            onRejected = { expired.countDown() },
            timeoutMs = 20L
        )
        assertTrue(expired.await(2, java.util.concurrent.TimeUnit.SECONDS))
        assertFalse(request.isPending)
        assertEquals(0, AppWorkGate.pendingCountForTest())
        blocker.close()
        assertTrue(AppWorkGate.activeTaskForTest() == null)
    }

    @Test
    fun throwingGrantCallbackCannotStrandTheGate() {
        val blocker = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)!!
        AppWorkGate.request(AppWorkGate.Task.CHAT) { throw IllegalStateException("callback failure") }
        blocker.close()
        assertTrue(AppWorkGate.activeTaskForTest() == null)
    }
    @Test
    fun cancellingHandleAfterGrantDoesNotReleaseOwnedLease() {
        var grantedLease: AppWorkGate.Lease? = null
        val request = AppWorkGate.request(AppWorkGate.Task.CHAT) { grantedLease = it }
        assertTrue(request.isGranted)
        request.cancel()
        assertTrue(AppWorkGate.activeTaskForTest() == AppWorkGate.Task.CHAT)
        grantedLease!!.close()
        assertTrue(AppWorkGate.activeTaskForTest() == null)
    }

    @Test
    fun concurrentCancelAndGrantRaceNeverLeaksTheReservedLease() {
        repeat(100) {
            val blocker = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)!!
            val grantedLease = java.util.concurrent.atomic.AtomicReference<AppWorkGate.Lease?>()
            val request = AppWorkGate.request(AppWorkGate.Task.CHAT) {
                grantedLease.set(it)
            }
            val start = java.util.concurrent.CountDownLatch(1)
            val cancel = Thread {
                start.await()
                request.cancel()
            }
            val release = Thread {
                start.await()
                blocker.close()
            }

            cancel.start()
            release.start()
            start.countDown()
            cancel.join()
            release.join()

            // If grant won the race, the callback owns the lease and must release it.
            grantedLease.get()?.close()
            assertFalse(request.isPending)
            assertEquals(0, AppWorkGate.pendingCountForTest())
            assertEquals(null, AppWorkGate.activeTaskForTest())
        }
    }

    @Test
    fun pendingTaskInspectionDistinguishesAnotherWorkClass() {
        val blocker = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)!!
        val asr = AppWorkGate.request(AppWorkGate.Task.OFFLINE_ASR) { it.close() }
        assertFalse(AppWorkGate.hasPendingTaskOtherThan(AppWorkGate.Task.OFFLINE_ASR))
        val chat = AppWorkGate.request(AppWorkGate.Task.CHAT) { it.close() }
        assertTrue(AppWorkGate.hasPendingTaskOtherThan(AppWorkGate.Task.OFFLINE_ASR))
        asr.cancel()
        chat.cancel()
        blocker.close()
        assertTrue(AppWorkGate.activeTaskForTest() == null)
    }

    @Test
    fun grantedRequestCancelsItsWaitTimeout() {
        val blocker = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)!!
        var rejected = false
        val granted = java.util.concurrent.CountDownLatch(1)
        val request = AppWorkGate.request(
            task = AppWorkGate.Task.CHAT,
            timeoutMs = 20L,
            onRejected = { rejected = true },
            onGranted = { it.close(); granted.countDown() }
        )
        blocker.close()
        assertTrue(granted.await(2, java.util.concurrent.TimeUnit.SECONDS))
        Thread.sleep(60L)
        assertFalse(rejected)
        assertFalse(request.isPending)
        assertTrue(AppWorkGate.activeTaskForTest() == null)
    }

    @Test
    fun priorityAgingPreventsMaintenanceAndAsrStarvation() {
        val freshChat = AppWorkGate.effectivePriorityForTest(AppWorkGate.Task.CHAT, 0L)
        val agedAsr = AppWorkGate.effectivePriorityForTest(AppWorkGate.Task.OFFLINE_ASR, 10_000L)
        val agedMaintenance = AppWorkGate.effectivePriorityForTest(AppWorkGate.Task.EXCLUSIVE, 50_000L)

        assertTrue(agedAsr > freshChat)
        assertTrue(agedMaintenance > freshChat)
    }

    @Test
    fun diagnosticsExposeActiveLeaseAgeAndOldestQueuedWait() {
        val blocker = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)!!
        val request = AppWorkGate.request(AppWorkGate.Task.OFFLINE_ASR) { it.close() }
        val snapshot = AppWorkGate.diagnosticsSnapshot()

        assertEquals(AppWorkGate.Task.EXCLUSIVE, snapshot.activeTask)
        assertTrue(snapshot.activeLeaseAgeMs >= 0L)
        assertEquals(1, snapshot.pendingCount)
        assertEquals(AppWorkGate.Task.OFFLINE_ASR, snapshot.oldestPendingTask)
        assertTrue(snapshot.oldestPendingWaitMs >= 0L)

        request.cancel()
        blocker.close()
        val idle = AppWorkGate.diagnosticsSnapshot()
        assertEquals(null, idle.activeTask)
        assertEquals(0, idle.pendingCount)
    }
    @Test
    fun offlineRecognitionAndManualSpeechNeverOwnTheGateAtTheSameTime() {
        val asrLease = AppWorkGate.tryAcquire(AppWorkGate.Task.OFFLINE_ASR)!!
        var ttsGranted = false
        val ttsRequest = AppWorkGate.request(AppWorkGate.Task.MANUAL_TTS) {
            ttsGranted = true
            it.close()
        }

        assertFalse(ttsGranted)
        assertEquals(AppWorkGate.Task.OFFLINE_ASR, AppWorkGate.activeTaskForTest())
        asrLease.close()

        assertTrue(ttsGranted)
        assertEquals(null, AppWorkGate.activeTaskForTest())
        ttsRequest.close()

        val ttsLease = AppWorkGate.tryAcquire(AppWorkGate.Task.MANUAL_TTS)!!
        var asrGranted = false
        val asrRequest = AppWorkGate.request(AppWorkGate.Task.OFFLINE_ASR) {
            asrGranted = true
            it.close()
        }

        assertFalse(asrGranted)
        assertEquals(AppWorkGate.Task.MANUAL_TTS, AppWorkGate.activeTaskForTest())
        ttsLease.close()

        assertTrue(asrGranted)
        assertEquals(null, AppWorkGate.activeTaskForTest())
        asrRequest.close()
    }


}
