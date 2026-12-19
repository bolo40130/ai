package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkSampleKitTest {

    @Test
    fun everyFixedCategoryHasARegisteredSample() {
        assertTrue(BenchmarkSampleKit.hasAllCategories())
        assertEquals(
            BenchmarkSampleCategory.values().size,
            BenchmarkSampleKit.categoriesCovered().size
        )
    }

    @Test
    fun sampleIdsAreUniqueAndPromptsAreNonEmpty() {
        val ids = BenchmarkSampleKit.samples.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(BenchmarkSampleKit.samples.all { it.prompt.isNotBlank() && it.note.isNotBlank() })
    }

    @Test
    fun coldSlotIsTaggedColdStartAndResidentSlotsAreWarm() {
        val cold = BenchmarkSampleKit.coldStartSlot()
        assertEquals(TurnResidency.COLD_START, cold.residency)
        assertEquals(0, cold.sequence)

        val resident = BenchmarkSampleKit.residentSlots()
        assertTrue(resident.all { it.residency == TurnResidency.WARM_RESIDENT })
        assertEquals(
            BenchmarkSampleKit.RESIDENT_REPEAT_ROUNDS * BenchmarkSampleKit.samples.size,
            resident.size
        )
    }

    @Test
    fun allSlotSequencesAreContiguousAndSampleLookupRoundTrips() {
        val slots = BenchmarkSampleKit.allSlots()
        assertEquals(slots.size, slots.map { it.sequence }.toSet().size)
        slots.forEachIndexed { index, slot -> assertEquals(index, slot.sequence) }

        val sample = BenchmarkSampleKit.sampleById(slots.first().sample.id)
        assertNotNull(sample)
        assertEquals(slots.first().sample.id, sample?.id)
    }
}
