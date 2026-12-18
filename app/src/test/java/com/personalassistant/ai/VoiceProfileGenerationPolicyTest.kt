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
    fun rejectsProfileWhileDeletionIsPendingEvenIfInvalidationMarkerIsMissing() {
        assertEquals(
            false,
            VoiceProfileGenerationPolicy.isUsable(
                preparedExists = true,
                embeddingExists = true,
                invalidationPending = false,
                preparedGeneration = "g1",
                embeddingGeneration = "g1",
                deletionPending = true
            )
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

    @Test
    fun playbackChecksEveryConfiguredLanguageInDeterministicOrder() {
        assertEquals(
            listOf("it", "zh"),
            VoiceProfileGenerationPolicy.playbackLanguages(
                configuredLanguages = listOf("zh", "it"),
                usableLanguages = setOf("zh", "it")
            )
        )
        assertEquals(
            listOf("it"),
            VoiceProfileGenerationPolicy.playbackLanguages(
                configuredLanguages = listOf("it"),
                usableLanguages = setOf("it")
            )
        )
    }

    @Test
    fun playbackDoesNotHideAnIncompleteConfiguredLanguageProfile() {
        assertEquals(
            null,
            VoiceProfileGenerationPolicy.playbackLanguages(
                configuredLanguages = listOf("it", "zh"),
                usableLanguages = setOf("it")
            )
        )
        assertEquals(
            emptyList<String>(),
            VoiceProfileGenerationPolicy.playbackLanguages(
                configuredLanguages = emptyList(),
                usableLanguages = emptySet()
            )
        )
    }

    @Test
    fun cloneOnlyOutputRequiresNativeRuntimeAndEveryMatchingLanguageProfile() {
        assertEquals(true, VoiceProfileGenerationPolicy.canUseClonedOutput(true, listOf("it"), setOf("it")))
        assertEquals(true, VoiceProfileGenerationPolicy.canUseClonedOutput(true, listOf("zh", "it"), setOf("zh", "it")))
        assertEquals(false, VoiceProfileGenerationPolicy.canUseClonedOutput(false, listOf("it"), setOf("it")))
        assertEquals(false, VoiceProfileGenerationPolicy.canUseClonedOutput(true, listOf("zh", "it"), setOf("it")))
        assertEquals(false, VoiceProfileGenerationPolicy.canUseClonedOutput(true, listOf("it"), emptySet()))
        assertEquals(false, VoiceProfileGenerationPolicy.canUseClonedOutput(true, emptyList(), emptySet()))
        assertEquals(false, VoiceProfileGenerationPolicy.canUseClonedOutput(true, listOf("en"), setOf("en")))
    }

    @Test
    fun importedSourceNamesAreRestrictedToKnownGenerationFormats() {
        assertEquals(true, VoiceProfileGenerationPolicy.isAllowedImportedSourceName("zh", "imported_reference_zh.venc"))
        assertEquals(true, VoiceProfileGenerationPolicy.isAllowedImportedSourceName(
            "it", "imported_reference_it_123e4567-e89b-12d3-a456-426614174000.venc"
        ))
        assertEquals(false, VoiceProfileGenerationPolicy.isAllowedImportedSourceName(
            "it", "../shared_prefs/voice.xml"
        ))
        assertEquals(false, VoiceProfileGenerationPolicy.isAllowedImportedSourceName("en", "imported_reference_en.venc"))
        assertEquals(false, VoiceProfileGenerationPolicy.isAllowedImportedSourceName("zh", "voice.wav"))
        assertEquals(false, VoiceProfileGenerationPolicy.isAllowedImportedSourceName("zh", null))
    }

    @Test
    fun onlyResumesSourceDeletionWhenBothDurableMarkersArePresent() {
        assertEquals(false, VoiceProfileGenerationPolicy.shouldResumeProfileDeletion(false, false))
        assertEquals(false, VoiceProfileGenerationPolicy.shouldResumeProfileDeletion(true, false))
        assertEquals(false, VoiceProfileGenerationPolicy.shouldResumeProfileDeletion(false, true))
        assertEquals(true, VoiceProfileGenerationPolicy.shouldResumeProfileDeletion(true, true))
    }

}
