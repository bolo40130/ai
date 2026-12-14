package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceProfileGenerationPolicyTest {
    @Test
    fun blocksProfileUseUntilRestoreRecoveryCompletes() {
        assertEquals(true, VoiceProfileGenerationPolicy.mayUseProfile(false, false))
        assertEquals(false, VoiceProfileGenerationPolicy.mayUseProfile(true, false))
        assertEquals(false, VoiceProfileGenerationPolicy.mayUseProfile(false, true))
        assertEquals(false, VoiceProfileGenerationPolicy.mayUseProfile(true, true))
        assertEquals(false, VoiceProfileGenerationPolicy.mayUseProfile(false, false, true))
    }

    @Test
    fun legacyMigrationRejectsEmbeddingOlderThanPreparedReference() {
        assertEquals(true, VoiceProfileGenerationPolicy.canMigrateLegacy(100L, 101L))
        assertEquals(true, VoiceProfileGenerationPolicy.canMigrateLegacy(100L, 100L))
        assertEquals(false, VoiceProfileGenerationPolicy.canMigrateLegacy(101L, 100L))
    }

    @Test
    fun acceptsOnlyMatchingPreparedAndEmbeddingGenerations() {
        assertEquals(
            true,
            VoiceProfileGenerationPolicy.isUsable(true, true, false, "g1", "g1")
        )
    }

    @Test
    fun rejectsStaleEmbeddingAfterPreparedReferenceChanges() {
        assertEquals(
            false,
            VoiceProfileGenerationPolicy.isUsable(true, true, false, "g2", "g1")
        )
    }

    @Test
    fun rejectsProfileWhileInvalidationIsPending() {
        assertEquals(
            false,
            VoiceProfileGenerationPolicy.isUsable(true, true, true, "g1", "g1")
        )
    }

    @Test
    fun rejectsBlankOrOneSidedGenerationMetadata() {
        assertEquals(
            false,
            VoiceProfileGenerationPolicy.isUsable(true, true, false, " ", " ")
        )
        assertEquals(
            false,
            VoiceProfileGenerationPolicy.isUsable(true, true, false, "g1", null)
        )
        assertEquals(
            false,
            VoiceProfileGenerationPolicy.isUsable(true, true, false, null, "g1")
        )
    }

    @Test
    fun rejectsMissingAssetsOrMissingGenerationMetadata() {
        assertEquals(
            false,
            VoiceProfileGenerationPolicy.isUsable(false, true, false, "g1", "g1")
        )
        assertEquals(
            false,
            VoiceProfileGenerationPolicy.isUsable(true, false, false, "g1", "g1")
        )
        assertEquals(
            false,
            VoiceProfileGenerationPolicy.isUsable(true, true, false, null, null)
        )
    }
}
