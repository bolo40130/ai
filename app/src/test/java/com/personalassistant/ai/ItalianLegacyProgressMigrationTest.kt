package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the 1.1.3 curriculum insertion migration.
 *
 * A legacy user who already advanced past the newly added lessons 9-10 must keep
 * all mastered records and remain readable; the migration only fills the
 * inserted bridge lessons as inferred-complete and never fabricates a score or
 * erases history.
 */
class ItalianLegacyProgressMigrationTest {

    private fun lesson(level: String, unit: Int) =
        ItalianCurriculum.lessons.first { it.level == level && it.unit == unit }

    private fun mastered(id: String, score: Int = 100, inferred: Boolean = false) =
        ItalianCourseProgress(
            lessonId = id,
            attempts = 1,
            bestScore = score,
            mastered = true,
            masteredAt = 1_000L,
            lastAttemptAt = 1_000L,
            legacyInferred = inferred
        )

    private fun progressOf(vararg ids: String, score: Int = 100): Map<String, ItalianCourseProgress> =
        ids.associateWith { id ->
            ItalianCourseProgress(
                lessonId = id,
                attempts = 1,
                bestScore = score,
                mastered = true,
                masteredAt = 1_000L,
                lastAttemptAt = 1_000L
            )
        }

    @Test
    fun backfillsInsertedBridgeLessonsWhenUserAlreadyAdvanced() {
        val a1u8 = lesson("A1", 8)
        val a1u9 = lesson("A1", 9)
        val a1u10 = lesson("A1", 10)
        val a2u1 = lesson("A2", 1)

        val oldProgress = LinkedHashMap<String, ItalianCourseProgress>()
        (1..8).forEach { unit ->
            val id = lesson("A1", unit).id
            oldProgress[id] = mastered(id)
        }
        oldProgress[a2u1.id] = mastered(a2u1.id)

        val result = ItalianLegacyProgressMigration.normalize(oldProgress)

        assertEquals(setOf(a1u9.id, a1u10.id), result.inferredLessonIds)
        val u9 = result.progress.getValue(a1u9.id)
        val u10 = result.progress.getValue(a1u10.id)
        assertTrue(u9.mastered)
        assertTrue(u10.mastered)
        assertTrue(u9.legacyInferred)
        assertTrue(u10.legacyInferred)
        // No fabricated quiz evidence: attempts and score stay at zero.
        assertEquals(0, u9.attempts)
        assertEquals(0, u9.bestScore)
        assertEquals(0L, u9.masteredAt)

        // Original records are untouched and not marked as inferred.
        val u8 = result.progress.getValue(a1u8.id)
        assertTrue(u8.mastered)
        assertFalse(u8.legacyInferred)
        assertEquals(100, u8.bestScore)
        assertEquals(1_000L, u8.masteredAt)
        assertTrue(result.progress.getValue(a2u1.id).mastered)

        // The normalized map satisfies the strict prefix invariant again.
        assertTrue(ItalianCurriculum.hasConsistentMasteryProgress(result.progress))
    }

    @Test
    fun doesNotInferWhenUserHasNotReachedInsertedLessons() {
        val a1u9 = lesson("A1", 9)
        val a1u10 = lesson("A1", 10)
        val ids = (1..8).map { lesson("A1", it).id }

        val result = ItalianLegacyProgressMigration.normalize(progressOf(*ids.toTypedArray()))

        assertTrue(result.inferredLessonIds.isEmpty())
        assertFalse(result.progress.containsKey(a1u9.id))
        assertFalse(result.progress.containsKey(a1u10.id))
        assertTrue(ItalianCurriculum.hasConsistentMasteryProgress(result.progress))
    }

    @Test
    fun migrationIsIdempotentAndNeverOverwritesRealMastery() {
        val a1u9 = lesson("A1", 9)
        val a1u10 = lesson("A1", 10)
        val a2u1 = lesson("A2", 1)

        val initial = LinkedHashMap<String, ItalianCourseProgress>()
        (1..8).forEach { unit ->
            val id = lesson("A1", unit).id
            initial[id] = mastered(id)
        }
        initial[a1u9.id] = ItalianCourseProgress(
            lessonId = a1u9.id,
            attempts = 2,
            bestScore = 80,
            mastered = true,
            masteredAt = 2_000L,
            lastAttemptAt = 2_000L,
            legacyInferred = false
        )
        initial[a2u1.id] = mastered(a2u1.id)

        val first = ItalianLegacyProgressMigration.normalize(initial)
        // The absent u10 bridge is inferred once; the real u9 record is untouched.
        assertEquals(setOf(a1u10.id), first.inferredLessonIds)
        val u9 = first.progress.getValue(a1u9.id)
        assertFalse(u9.legacyInferred)
        assertEquals(80, u9.bestScore)
        assertEquals(2_000L, u9.masteredAt)
        val u10 = first.progress.getValue(a1u10.id)
        assertTrue(u10.legacyInferred)
        assertEquals(0, u10.bestScore)

        val second = ItalianLegacyProgressMigration.normalize(first.progress)
        assertEquals(first.progress, second.progress)
        assertTrue(second.inferredLessonIds.isEmpty())
    }

    @Test
    fun doesNotMaskAGenuineGapBeforeTheInsertedBoundary() {
        // u8 is an original lesson: a missing prerequisite must remain a real
        // inconsistency rather than being auto-completed by the migration.
        val a1u8 = lesson("A1", 8)
        val a2u1 = lesson("A2", 1)
        val ids = (1..7).map { lesson("A1", it).id } + a2u1.id

        val progress = progressOf(*ids.toTypedArray())
        val result = ItalianLegacyProgressMigration.normalize(progress)

        assertTrue(result.inferredLessonIds.isEmpty())
        assertFalse(result.progress.containsKey(a1u8.id))
        assertFalse(ItalianCurriculum.hasConsistentMasteryProgress(result.progress))
    }

    @Test
    fun scoreConsistencyExemptsOnlyLegacyInferredRows() {
        assertTrue(
            ItalianLegacyProgressMigration.isMasteryScoreConsistent(
                mastered = true, bestScore = 0, legacyInferred = true
            )
        )
        assertTrue(
            ItalianLegacyProgressMigration.isMasteryScoreConsistent(
                mastered = false, bestScore = 0, legacyInferred = false
            )
        )
        assertTrue(
            ItalianLegacyProgressMigration.isMasteryScoreConsistent(
                mastered = true, bestScore = 100, legacyInferred = false
            )
        )
        assertFalse(
            ItalianLegacyProgressMigration.isMasteryScoreConsistent(
                mastered = true, bestScore = 0, legacyInferred = false
            )
        )
        assertFalse(
            ItalianLegacyProgressMigration.isMasteryScoreConsistent(
                mastered = false, bestScore = 80, legacyInferred = false
            )
        )
    }
}
