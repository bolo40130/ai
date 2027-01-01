package com.personalassistant.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for exercise-attempt retention, backup sanitization and restore merge.
 * The history is remediation telemetry and must stay bounded and de-duplicated
 * across repeated backup/restore cycles.
 */
class ItalianExerciseAttemptHistoryTest {

    private fun attempt(id: String, at: Long, correct: Boolean = false) =
        ItalianExerciseAttemptHistory.Attempt(id, correct, at)

    @Test
    fun retainNewestKeepsLatestByTimestamp() {
        val attempts = (1L..5L).map { attempt("e$it", it) }

        val retained = ItalianExerciseAttemptHistory.retainNewest(attempts, cap = 3)

        assertEquals(listOf("e3", "e4", "e5"), retained.map { it.exerciseId })
    }

    @Test
    fun retainNewestKeepsLaterInsertionOnEqualTimestamps() {
        val attempts = listOf(
            attempt("first", 100L),
            attempt("second", 100L)
        )

        val retained = ItalianExerciseAttemptHistory.retainNewest(attempts, cap = 1)

        assertEquals(listOf("second"), retained.map { it.exerciseId })
    }

    @Test
    fun mergeDeduplicatesIdenticalRowsAndAppliesCap() {
        val current = listOf(attempt("e1", 1L), attempt("e2", 2L))
        val incoming = listOf(
            attempt("e2", 2L), // exact duplicate of an existing row
            attempt("e3", 3L),
            attempt("e4", 4L)
        )

        val merged = ItalianExerciseAttemptHistory.merge(current, incoming, cap = 3)

        assertEquals(listOf("e2", "e3", "e4"), merged.map { it.exerciseId })
    }

    @Test
    fun mergeKeepsDistinctAttemptsAtSameTimestamp() {
        val current = listOf(attempt("e1", 100L, correct = true))
        val incoming = listOf(attempt("e1", 100L, correct = false))

        // Same exercise and timestamp but different correctness => distinct row.
        val merged = ItalianExerciseAttemptHistory.merge(current, incoming)

        assertEquals(2, merged.size)
        assertTrue(merged.any { it.correct })
        assertTrue(merged.any { !it.correct })
    }

    @Test
    fun exportSanitizesUnknownLessonsBlankIdsAndPrunes() {
        val lessonId = ItalianCurriculum.lessons.first().id
        val array = org.json.JSONArray()
        repeat(ItalianExerciseAttemptHistory.MAX_PER_LESSON + 10) { index ->
            array.put(JSONObject()
                .put("exerciseId", "e$index")
                .put("correct", index % 2 == 0)
                .put("answeredAt", index.toLong()))
        }
        // A malformed blank-id row inside a known lesson is skipped on export.
        array.put(JSONObject().put("exerciseId", "").put("answeredAt", 1L))
        val records = JSONObject()
            .put(lessonId, array)
            .put("unknown-lesson", org.json.JSONArray().put(JSONObject().put("exerciseId", "x")))

        val exported = ItalianExerciseAttemptHistory.export(records)

        assertTrue(exported.has(lessonId))
        assertFalse(exported.has("unknown-lesson"))
        assertEquals(1, exported.length())
        val kept = exported.getJSONArray(lessonId)
        assertEquals(ItalianExerciseAttemptHistory.MAX_PER_LESSON, kept.length())
        // Newest entries survive the prune.
        assertEquals(
            "e${ItalianExerciseAttemptHistory.MAX_PER_LESSON + 9}",
            kept.getJSONObject(kept.length() - 1).getString("exerciseId")
        )
    }

    @Test
    fun exportRoundTripsThroughJson() {
        val lessonId = ItalianCurriculum.lessons.first().id
        val records = JSONObject().put(
            lessonId,
            org.json.JSONArray()
                .put(JSONObject().put("exerciseId", "e1").put("correct", true).put("answeredAt", 42L))
        )

        val exported = ItalianExerciseAttemptHistory.export(records)
        val parsed = ItalianExerciseAttemptHistory.toLessonMap(exported)

        assertEquals(1, parsed[lessonId]?.size)
        val row = parsed.getValue(lessonId).single()
        assertEquals("e1", row.exerciseId)
        assertTrue(row.correct)
        assertEquals(42L, row.answeredAt)
    }

    @Test
    fun validateSnapshotAcceptsWellFormedHistory() {
        val lessonId = ItalianCurriculum.lessons.first().id
        val snapshot = JSONObject().put(
            lessonId,
            org.json.JSONArray()
                .put(JSONObject().put("exerciseId", "e1").put("correct", true).put("answeredAt", 1L))
                .put(JSONObject().put("exerciseId", "e2").put("answeredAt", 2L))
        )

        ItalianExerciseAttemptHistory.validateSnapshot(snapshot)
    }

    @Test
    fun validateSnapshotRejectsUnknownLesson() {
        val snapshot = JSONObject().put(
            "not-a-lesson",
            org.json.JSONArray().put(JSONObject().put("exerciseId", "e1").put("answeredAt", 1L))
        )

        assertThrows(IllegalArgumentException::class.java) {
            ItalianExerciseAttemptHistory.validateSnapshot(snapshot)
        }
    }

    @Test
    fun validateSnapshotRejectsNegativeTimestamp() {
        val lessonId = ItalianCurriculum.lessons.first().id
        val snapshot = JSONObject().put(
            lessonId,
            org.json.JSONArray().put(JSONObject().put("exerciseId", "e1").put("answeredAt", -1L))
        )

        assertThrows(IllegalArgumentException::class.java) {
            ItalianExerciseAttemptHistory.validateSnapshot(snapshot)
        }
    }

    @Test
    fun validateSnapshotRejectsNonBooleanCorrect() {
        val lessonId = ItalianCurriculum.lessons.first().id
        val snapshot = JSONObject().put(
            lessonId,
            org.json.JSONArray().put(
                JSONObject().put("exerciseId", "e1").put("correct", "yes").put("answeredAt", 1L)
            )
        )

        assertThrows(IllegalArgumentException::class.java) {
            ItalianExerciseAttemptHistory.validateSnapshot(snapshot)
        }
    }

    @Test
    fun restoreMergeIsIdempotentAcrossRepeatedImports() {
        val lessonId = ItalianCurriculum.lessons.first().id
        val incoming = JSONObject().put(
            lessonId,
            org.json.JSONArray()
                .put(JSONObject().put("exerciseId", "e1").put("correct", false).put("answeredAt", 1L))
                .put(JSONObject().put("exerciseId", "e2").put("correct", true).put("answeredAt", 2L))
        )

        val first = ItalianExerciseAttemptHistory.toLessonMap(incoming)
        val second = ItalianExerciseAttemptHistory.toLessonMap(incoming)
        val merged = ItalianExerciseAttemptHistory.merge(first[lessonId].orEmpty(), second[lessonId].orEmpty())

        assertEquals(2, merged.size)
    }

    @Test
    fun mergeDedupIsStructuredAndKeepsSameTimestampDifferentCorrectness() {
        // Exercise ids may legitimately contain the legacy separator; the
        // length-prefixed key must not collide across distinct timestamps.
        val tricky = attempt("a|1", 2L, true)
        val otherTime = attempt("a", 1L, true)
        val sameTimeWrong = attempt("e1", 100L, false)
        val sameTimeRight = attempt("e1", 100L, true)
        val exactDuplicate = attempt("e1", 100L, false)

        val merged = ItalianExerciseAttemptHistory.merge(
            listOf(tricky, otherTime, sameTimeWrong),
            listOf(sameTimeRight, exactDuplicate)
        )

        assertEquals(4, merged.size)
        assertTrue(merged.any { it.exerciseId == "a|1" && it.answeredAt == 2L })
        assertTrue(merged.any { it.exerciseId == "a" && it.answeredAt == 1L })
        // Same exercise/timestamp but different result are distinct attempts.
        assertEquals(2, merged.count { it.exerciseId == "e1" && it.answeredAt == 100L })
    }

    @Test
    fun sameTimestampOverflowKeepsLaterInsertedDeviceRow() {
        // 101 rows at the same millisecond; insertion index is the tie-breaker,
        // emulating the later-synced device winning on equal timestamps.
        val rows = (0..100).map { index ->
            attempt("e$index", 500L, correct = index % 2 == 0)
        }
        val retained = ItalianExerciseAttemptHistory.retainNewest(
            rows, ItalianExerciseAttemptHistory.MAX_PER_LESSON
        )
        assertEquals(ItalianExerciseAttemptHistory.MAX_PER_LESSON, retained.size)
        assertEquals("e100", retained.last().exerciseId)
    }
}
