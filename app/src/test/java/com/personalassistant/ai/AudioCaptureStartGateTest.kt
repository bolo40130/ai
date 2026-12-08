package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class AudioCaptureStartGateTest {
    @Test
    fun cancellationBeforeStartPreventsMicrophoneStart() {
        val gate = AudioCaptureStartGate()
        val active = AtomicBoolean(true)
        var started = false

        gate.cancel { active.set(false) }

        assertFalse(gate.startIfActive({ active.get() }) { started = true })
        assertFalse(started)
    }

    @Test
    fun cancellationWaitsForStartThenStopsTheStartedCapture() {
        val gate = AudioCaptureStartGate()
        val active = AtomicBoolean(true)
        val startEntered = CountDownLatch(1)
        val allowStartToReturn = CountDownLatch(1)
        val cancelFinished = CountDownLatch(1)
        val events = java.util.Collections.synchronizedList(mutableListOf<String>())

        val startThread = Thread {
            assertTrue(gate.startIfActive({ active.get() }) {
                events.add("start")
                startEntered.countDown()
                check(allowStartToReturn.await(2, TimeUnit.SECONDS))
            })
        }
        startThread.start()
        assertTrue(startEntered.await(2, TimeUnit.SECONDS))

        val cancelThread = Thread {
            gate.cancel {
                active.set(false)
                events.add("stop")
            }
            cancelFinished.countDown()
        }
        cancelThread.start()

        allowStartToReturn.countDown()
        assertTrue(cancelFinished.await(2, TimeUnit.SECONDS))
        startThread.join(2000)
        cancelThread.join(2000)

        assertEquals(listOf("start", "stop"), events)
        assertFalse(active.get())
    }
}
