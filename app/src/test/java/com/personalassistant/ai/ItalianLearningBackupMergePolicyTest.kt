package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianLearningBackupMergePolicyTest {
    @Test
    fun studyDateValidationRejectsImpossibleCalendarDates() {
        assertTrue(ItalianLearningBackupMergePolicy.isValidDateKey(""))
        assertTrue(ItalianLearningBackupMergePolicy.isValidDateKey("2024-02-29"))
        assertTrue(ItalianLearningBackupMergePolicy.isValidDateKey("2026-12-09"))
        assertFalse(ItalianLearningBackupMergePolicy.isValidDateKey("2026-02-29"))
        assertFalse(ItalianLearningBackupMergePolicy.isValidDateKey("2026-13-01"))
        assertFalse(ItalianLearningBackupMergePolicy.isValidDateKey("2026-04-31"))
        assertFalse(ItalianLearningBackupMergePolicy.isValidDateKey("2026-2-09"))
    }

    @Test
    fun repeatedBackupDoesNotInflateMonotonicCounters() {
        assertEquals(7, ItalianLearningBackupMergePolicy.mergeMonotonicCount(7, 4))
        assertEquals(7, ItalianLearningBackupMergePolicy.mergeMonotonicCount(4, 7))
        assertEquals(7, ItalianLearningBackupMergePolicy.mergeMonotonicCount(7, 7))
    }

    @Test
    fun sameDayTaskCompletionIsUnionedButOlderDayCannotReplaceNewerDay() {
        assertEquals(
            setOf("vocabulary", "grammar"),
            ItalianLearningBackupMergePolicy.mergeCompletedTaskIds(
                "2026-12-09", setOf("vocabulary"),
                "2026-12-09", setOf("grammar")
            )
        )
        assertEquals(
            setOf("roleplay"),
            ItalianLearningBackupMergePolicy.mergeCompletedTaskIds(
                "2026-12-09", setOf("roleplay"),
                "2026-12-08", setOf("vocabulary")
            )
        )
    }

    @Test
    fun resolvedMistakeCannotBeReopenedByOlderBackup() {
        assertTrue(ItalianLearningBackupMergePolicy.mergeResolved(true, false))
        assertTrue(ItalianLearningBackupMergePolicy.mergeResolved(false, true))
        assertFalse(ItalianLearningBackupMergePolicy.mergeResolved(false, false))
    }

    @Test
    fun vocabularyIdentityUsesNormalizedWordAndMeaningRatherThanIdAlone() {
        assertTrue(ItalianLearningBackupMergePolicy.sameVocabularyIdentity("  Ciao ", "你好", "ciao", "你好"))
        assertTrue(
            ItalianLearningBackupMergePolicy.sameVocabularyIdentity(
                "andare   a casa",
                "回家",
                "ANDARE a casa",
                "回家"
            )
        )
        assertFalse(ItalianLearningBackupMergePolicy.sameVocabularyIdentity("ciao", "你好", "ciao", "再见"))
        assertFalse(ItalianLearningBackupMergePolicy.sameVocabularyIdentity("casa", "房子", "caso", "房子"))
    }

    @Test
    fun sameIdWithDifferentVocabularyMustBeTreatedAsCollision() {
        assertTrue(ItalianLearningBackupMergePolicy.hasVocabularyIdCollision("shared-id", "shared-id"))
        assertFalse(ItalianLearningBackupMergePolicy.hasVocabularyIdCollision("local-id", "backup-id"))
        assertFalse(ItalianLearningBackupMergePolicy.hasVocabularyIdCollision("", ""))
    }

    @Test
    fun streakComesFromTheMostRecentlyCompletedDay() {
        assertTrue(ItalianLearningBackupMergePolicy.useImportedStreak("2026-12-07", "2026-12-08", 12, 3))
        assertFalse(ItalianLearningBackupMergePolicy.useImportedStreak("2026-12-08", "2026-12-07", 3, 12))
        assertFalse(ItalianLearningBackupMergePolicy.useImportedStreak("2026-12-08", "2026-12-08", 8, 8))
    }

    @Test
    fun higherStreakWinsWhenBothBackupsEndOnTheSameDay() {
        assertTrue(ItalianLearningBackupMergePolicy.useImportedStreak("2026-12-08", "2026-12-08", 4, 9))
        assertFalse(ItalianLearningBackupMergePolicy.useImportedStreak("2026-12-08", "2026-12-08", 9, 4))
    }
}
