package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelDownloadStoragePolicyTest {
    @Test
    fun acceptsExactRequiredCapacityBoundary() {
        assertTrue(ModelDownloadStoragePolicy.hasEnoughSpace(768L, 640L, 128L))
    }

    @Test
    fun rejectsCapacityOneByteBelowRequiredBoundary() {
        assertFalse(ModelDownloadStoragePolicy.hasEnoughSpace(767L, 640L, 128L))
    }

    @Test
    fun clampsNegativeInputsToZero() {
        assertEquals(128L, ModelDownloadStoragePolicy.requiredBytes(-10L, 128L))
        assertEquals(640L, ModelDownloadStoragePolicy.requiredBytes(640L, -10L))
    }

    @Test
    fun saturatesInsteadOfOverflowingRequiredCapacity() {
        assertEquals(Long.MAX_VALUE, ModelDownloadStoragePolicy.requiredBytes(Long.MAX_VALUE - 1L, 10L))
    }
}
