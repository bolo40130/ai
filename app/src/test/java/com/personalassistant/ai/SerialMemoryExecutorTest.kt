package com.personalassistant.ai

import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SerialMemoryExecutorTest {
    @Test
    fun serializesOperationsInSubmissionOrderOnBackgroundWorker() {
        val queue = SerialMemoryExecutor(callbackExecutor = Executor { it.run() })
        val finished = CountDownLatch(3)
        val order = Collections.synchronizedList(mutableListOf<String>())
        val callerThread = Thread.currentThread()
        val workerThreads = Collections.synchronizedSet(mutableSetOf<Thread>())

        repeat(3) { index ->
            queue.execute({
                workerThreads.add(Thread.currentThread())
                order.add("operation-$index")
                index
            }) { result ->
                assertTrue(result.isSuccess)
                finished.countDown()
            }
        }

        assertTrue("memory operations did not finish", finished.await(3, TimeUnit.SECONDS))
        assertEquals(listOf("operation-0", "operation-1", "operation-2"), order)
        assertEquals(1, workerThreads.size)
        assertNotSame(callerThread, workerThreads.first())
        queue.close()
    }

    @Test
    fun operationFailureDoesNotBreakFollowingQueuedWrites() {
        val queue = SerialMemoryExecutor(callbackExecutor = Executor { it.run() })
        val finished = CountDownLatch(2)
        val outcomes = Collections.synchronizedList(mutableListOf<Boolean>())

        queue.execute<Int>({ throw IllegalStateException("disk unavailable") }) { result ->
            outcomes.add(result.isFailure)
            finished.countDown()
        }
        queue.execute({
            "saved"
        }) { result ->
            outcomes.add(result.getOrNull() == "saved")
            finished.countDown()
        }

        assertTrue("queued callbacks did not finish", finished.await(3, TimeUnit.SECONDS))
        assertEquals(listOf(true, true), outcomes)
        queue.close()
    }
    @Test
    fun processWideQueuePreservesOrderAcrossActivityScopedWrappers() {
        val direct = Executor { it.run() }
        val firstActivityQueue = SerialMemoryExecutor.processWide(direct)
        val recreatedActivityQueue = SerialMemoryExecutor.processWide(direct)
        val finished = CountDownLatch(2)
        val order = Collections.synchronizedList(mutableListOf<String>())

        firstActivityQueue.execute({ order.add("before-recreation") }) { result ->
            assertTrue(result.isSuccess)
            finished.countDown()
        }
        firstActivityQueue.close()
        recreatedActivityQueue.execute({ order.add("after-recreation") }) { result ->
            assertTrue(result.isSuccess)
            finished.countDown()
        }

        assertTrue("process-wide memory queue did not drain", finished.await(3, TimeUnit.SECONDS))
        assertEquals(listOf("before-recreation", "after-recreation"), order)
        recreatedActivityQueue.close()
    }

}
