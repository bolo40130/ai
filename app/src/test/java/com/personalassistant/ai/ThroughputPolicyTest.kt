package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThroughputPolicyTest {
    @Test
    fun characterThroughputIsReportedAsCharProxyNeverTokenSecond() {
        assertEquals(120.0, ThroughputPolicy.charactersPerSecond(120, 1000L), 1e-9)
        assertEquals(0.0, ThroughputPolicy.charactersPerSecond(120, 0L), 1e-9)
        assertTrue(ThroughputPolicy.basisLabel(ThroughputPolicy.BASIS_CHARACTERS).contains("char/s"))
        assertTrue(ThroughputPolicy.basisLabel(ThroughputPolicy.BASIS_CHARACTERS).contains("not token/s"))
    }

    @Test
    fun tokenThroughputIsNullWithoutTokenUsage() {
        assertNull(ThroughputPolicy.tokensPerSecond(null, 1000L))
        assertNull(ThroughputPolicy.tokensPerSecond(0, 1000L))
        assertNull(ThroughputPolicy.tokensPerSecond(40, 0L))
    }

    @Test
    fun tokenThroughputDerivedOnlyWhenCountExposed() {
        assertEquals(40.0, ThroughputPolicy.tokensPerSecond(40, 1000L)!!, 1e-9)
        assertEquals(80.0, ThroughputPolicy.tokensPerSecond(80, 1000L)!!, 1e-9)
    }

    @Test
    fun basisMustBeKnownToAvoidMislabeling() {
        assertTrue(ThroughputPolicy.isValidBasis(ThroughputPolicy.BASIS_CHARACTERS))
        assertTrue(ThroughputPolicy.isValidBasis(ThroughputPolicy.BASIS_TOKENS))
        assertFalse(ThroughputPolicy.isValidBasis("tok/s"))
    }
}
