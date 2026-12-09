package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianLearningBackupMergePolicyTest {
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
    fun streakComesFromTheMostRecentlyCompletedDay() {
        assertTrue(ItalianLearningBackupMergePolicy.useImportedStreak("2026-12-07", "2026-12-08"))
        assertFalse(ItalianLearningBackupMergePolicy.useImportedStreak("2026-12-08", "2026-12-07"))
        assertFalse(ItalianLearningBackupMergePolicy.useImportedStreak("2026-12-08", "2026-12-08"))
    }
}
