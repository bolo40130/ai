package com.personalassistant.ai

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.security.KeyStore
import java.security.Signature
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceEnrollmentInstrumentedTest {
    private lateinit var context: Context
    private lateinit var identity: DeviceIdentityStore
    private lateinit var sessions: DeviceSessionStore

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        identity = DeviceIdentityStore(context)
        sessions = DeviceSessionStore(context)
        identity.clear()
        sessions.clear()
    }

    @After
    fun tearDown() {
        identity.clear()
        sessions.clear()
    }

    @Test
    fun installationIdentityIsStableAcrossStoreInstancesAndConcurrentCalls() {
        val workers = 8
        val executor = Executors.newFixedThreadPool(workers)
        val ready = CountDownLatch(workers)
        val start = CountDownLatch(1)
        val results = java.util.Collections.synchronizedList(mutableListOf<String>())
        repeat(workers) {
            executor.execute {
                ready.countDown()
                start.await()
                results += DeviceIdentityStore(context).installId()
            }
        }
        ready.await()
        start.countDown()
        executor.shutdown()
        while (!executor.isTerminated) Thread.sleep(10)

        assertEquals(workers, results.size)
        assertEquals(1, results.toSet().size)
        assertEquals(22, results.first().length)
        assertEquals(results.first(), DeviceIdentityStore(context).installId())
    }

    @Test
    fun keystoreP256KeyPersistsAndSignsCanonicalChallenge() {
        val first = identity.keyPair()
        val second = DeviceIdentityStore(context).keyPair()
        assertArrayEquals(first.public.encoded, second.public.encoded)

        val message = "personal-ai-device-auth-v1\nenroll\ninstall_0123456789abcdef\nchallenge\nnonce\n123456"
            .toByteArray(Charsets.UTF_8)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(first.private)
        signer.update(message)
        val der = signer.sign()
        assertEquals(64, ecdsaDerToP1363(der).size)

        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(second.public)
        verifier.update(message)
        assertTrue(verifier.verify(der))
    }

    @Test
    fun shortLivedSessionIsEncryptedAndRoundTrips() {
        val token = "session_" + "a".repeat(48)
        val session = DeviceSession(token, System.currentTimeMillis() + 60_000)
        sessions.save(session)

        val file = context.getFileStreamPath("managed_device_session.enc")
        assertTrue(file.isFile)
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains(token))
        assertEquals(session, DeviceSessionStore(context).load())
    }
}
