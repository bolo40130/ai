package com.personalassistant.ai

import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveHttpConnectionRegistryTest {
    private fun connection(): HttpURLConnection =
        URL("http://127.0.0.1/").openConnection() as HttpURLConnection

    @Test
    fun cancellationBeforeRegistrationRejectsTheConnection() {
        val registry = ActiveHttpConnectionRegistry()
        val candidate = connection()
        try {
            assertNull(registry.cancel())
            assertTrue(registry.isCancelled())

            var rejected = false
            try {
                registry.register(candidate)
            } catch (_: InterruptedException) {
                rejected = true
            }

            assertTrue("A connection must not be published after cancellation", rejected)
            assertSame(null, registry.cancel())
        } finally {
            candidate.disconnect()
        }
    }

    @Test
    fun cancellationAfterRegistrationReturnsTheActiveConnection() {
        val registry = ActiveHttpConnectionRegistry()
        val active = connection()
        try {
            registry.register(active)

            assertSame(active, registry.cancel())
            assertTrue(registry.isCancelled())
        } finally {
            active.disconnect()
        }
    }

    @Test
    fun clearingAnOlderConnectionDoesNotClearTheNewActiveConnection() {
        val registry = ActiveHttpConnectionRegistry()
        val older = connection()
        val current = connection()
        try {
            registry.register(older)
            registry.resetCancellation()
            assertFalse(registry.isCancelled())
            registry.register(current)

            registry.clear(older)

            assertSame(current, registry.cancel())
        } finally {
            older.disconnect()
            current.disconnect()
        }
    }
}
