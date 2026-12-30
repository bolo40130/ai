package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderedBoundedQueueTest {
    @Test
    fun pollReturnsEntriesInOfferOrder() {
        val queue = OrderedBoundedQueue<String>(4)
        assertTrue(queue.offer("primo", epoch = 1L))
        assertTrue(queue.offer("secondo", epoch = 1L))
        assertTrue(queue.offer("terzo", epoch = 1L))
        assertEquals("primo", queue.poll(epoch = 1L))
        assertEquals("secondo", queue.poll(epoch = 1L))
        assertEquals("terzo", queue.poll(epoch = 1L))
        assertNull(queue.poll(epoch = 1L))
    }

    @Test
    fun fullQueueRejectsNewOffersToKeepBackpressureBounded() {
        val queue = OrderedBoundedQueue<String>(2)
        assertTrue(queue.offer("a", 1L))
        assertTrue(queue.offer("b", 1L))
        assertEquals(0, queue.remainingCapacity())
        assertFalse(queue.offer("c", 1L))
        assertEquals(2, queue.size())
    }

    @Test
    fun staleEpochHeadEntriesAreDiscardedBeforeMatchingEntryIsReturned() {
        val queue = OrderedBoundedQueue<String>(4)
        assertTrue(queue.offer("old-1", epoch = 1L))
        assertTrue(queue.offer("old-2", epoch = 1L))
        assertTrue(queue.offer("new-1", epoch = 2L))
        assertEquals("new-1", queue.poll(epoch = 2L))
        assertTrue(queue.isEmpty())
    }

    @Test
    fun discardStaleRemovesOnlyOlderEpochEntries() {
        val queue = OrderedBoundedQueue<String>(4)
        queue.offer("old", epoch = 1L)
        queue.offer("current", epoch = 2L)
        queue.discardStale(currentEpoch = 2L)
        assertEquals(listOf("current"), queue.snapshot())
    }

    @Test
    fun clearEmitsAllRetainedWork() {
        val queue = OrderedBoundedQueue<String>(3)
        queue.offer("x", 1L)
        queue.offer("y", 1L)
        queue.clear()
        assertTrue(queue.isEmpty())
        assertEquals(3, queue.remainingCapacity())
    }

    @Test
    fun capacityMustBeAtLeastOne() {
        var thrown = false
        try {
            OrderedBoundedQueue<String>(0)
        } catch (_: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }
}
