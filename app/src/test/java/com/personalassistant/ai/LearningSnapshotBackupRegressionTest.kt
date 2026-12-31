package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONArray
import org.json.JSONObject

/**
 * Round-2 regression coverage for learning-data compatibility and backup
 * recovery. Runs entirely on the JVM through [LearningSnapshotCodec] (the
 * Android Keystore-backed file store itself stays an instrumented/device item).
 *
 * Covers:
 * - legacy inferred bridge rows with `attempts=0` surviving export/validate/restore;
 * - full format-2 export vs format-1 legacy-compatible export;
 * - encrypted-field / missing-field / wrong-type / bad-JSON recovery rejection;
 * - clearing `legacyInferred` when a real quiz record is merged on restore;
 * - cross-device exercise-history merge with the per-lesson newest-100 cap.
 */
class LearningSnapshotBackupRegressionTest {

    private val level = "A1"
    private val inferredLessonId: String by lazy {
        ItalianCurriculum.lessons.first { it.level == level && it.unit == 9 }.id
    }

    private fun validCard(id: String = "word-1", italian: String = "ciao", chinese: String = "你好"): JSONObject =
        JSONObject()
            .put("id", id)
            .put("italian", italian)
            .put("chinese", chinese)
            .put("createdAt", 1L)
            .put("dueAt", 1L)
            .put("intervalDays", 0L)
            .put("repetitions", 0L)
            .put("lapses", 0L)
            .put("easeFactor", 2.5)

    private fun progressItem(
        attempts: Int,
        bestScore: Int,
        mastered: Boolean,
        legacyInferred: Boolean? = null,
        masteredAt: Long = 1_000L,
        lastAttemptAt: Long = 1_000L
    ): JSONObject {
        val item = JSONObject()
            .put("attempts", attempts)
            .put("bestScore", bestScore)
            .put("mastered", mastered)
            .put("masteredAt", masteredAt)
            .put("lastAttemptAt", lastAttemptAt)
        if (legacyInferred != null) item.put("legacyInferred", legacyInferred)
        return item
    }

    private fun rootWith(
        progress: JSONObject? = null,
        attempts: JSONObject? = null,
        card: JSONObject? = validCard()
    ): JSONObject = JSONObject().apply {
        if (card != null) put("vocabulary", JSONArray().put(card))
        if (progress != null) put("italianCourseProgress", progress)
        if (attempts != null) put("italianExerciseAttempts", attempts)
    }

    private fun exerciseAttempts(lessonId: String, timestamps: Long, correct: Boolean = false): JSONObject {
        val list = (1..timestamps).map { ts ->
            ItalianExerciseAttemptHistory.Attempt("ex-$ts", correct, ts * 1000L)
        }
        return JSONObject().put(lessonId, ItalianExerciseAttemptHistory.toJson(list))
    }

    /** P0-1: migrated bridge row (legacyInferred=true, attempts=0) round-trips. */
    @Test
    fun legacyInferredBridgeRowSurvivesMigrationExportValidateRestore() {
        val prefix = ItalianCurriculum.lessons
            .filter { it.level == level && it.unit <= ItalianLegacyProgressMigration.ORIGINAL_UNITS_PER_LEVEL }
        val laterLesson = ItalianCurriculum.lessons.first { it.level == level && it.unit == 10 }

        val legacy = LinkedHashMap<String, ItalianCourseProgress>()
        prefix.forEach { lesson ->
            legacy[lesson.id] = ItalianCourseProgress(
                lessonId = lesson.id,
                attempts = 1,
                bestScore = 80,
                mastered = true,
                masteredAt = 1_000L,
                lastAttemptAt = 1_000L
            )
        }
        legacy[laterLesson.id] = ItalianCourseProgress(
            lessonId = laterLesson.id,
            attempts = 1,
            bestScore = 80,
            mastered = true,
            masteredAt = 1_000L,
            lastAttemptAt = 1_000L
        )

        val migration = ItalianLegacyProgressMigration.normalize(legacy)
        assertTrue("Migration should fill inserted bridge lessons", migration.inferredLessonIds.isNotEmpty())

        val progress = JSONObject()
        migration.progress.forEach { (id, p) ->
            progress.put(
                id,
                progressItem(
                    attempts = p.attempts,
                    bestScore = p.bestScore,
                    mastered = p.mastered,
                    legacyInferred = p.legacyInferred
                )
            )
        }

        val snapshot = LearningSnapshotCodec.export(rootWith(progress))
        // Must not throw: the historical attempts>=1 rule must not reject a
        // zero-attempt inferred bridge row.
        LearningSnapshotCodec.validate(snapshot)

        val restored = LearningSnapshotCodec.restore(JSONObject(), snapshot)
        val restoredProgress = restored.getJSONObject("italianCourseProgress")

        migration.inferredLessonIds.forEach { id ->
            val row = restoredProgress.getJSONObject(id)
            assertEquals(0, row.getInt("attempts"))
            assertEquals(0, row.getInt("bestScore"))
            assertTrue(row.getBoolean("mastered"))
            assertTrue(row.getBoolean("legacyInferred"))
        }

        val originalId = prefix.first().id
        assertEquals(80, restoredProgress.getJSONObject(originalId).getInt("bestScore"))
        assertEquals(1, restoredProgress.getJSONObject(originalId).getInt("attempts"))
    }

    @Test
    fun zeroAttemptsWithoutInferredMarkerIsStillRejected() {
        val progress = JSONObject().put(
            inferredLessonId,
            progressItem(attempts = 0, bestScore = 0, mastered = false, legacyInferred = false)
        )
        val snapshot = LearningSnapshotCodec.export(rootWith(progress))
        assertThrows(IllegalArgumentException::class.java) {
            LearningSnapshotCodec.validate(snapshot)
        }
    }

    /** P1-3: format 2 full export vs format 1 legacy-compatible export. */
    @Test
    fun fullExportIsFormat2AndLegacyExportStripsV2OnlyFields() {
        val realLessonId = ItalianCurriculum.lessons.first { it.level == level && it.unit == 1 }.id
        val progress = JSONObject()
            .put(
                inferredLessonId,
                progressItem(0, 0, true, legacyInferred = true)
            )
            .put(
                realLessonId,
                progressItem(1, 80, true, legacyInferred = true)
            )
        val attempts = exerciseAttempts(inferredLessonId, 2)

        val full = JSONObject(LearningSnapshotCodec.export(rootWith(progress, attempts)))
        assertEquals(LearningSnapshotCodec.FORMAT_CURRENT, full.getInt("format"))
        assertTrue(full.has("italianExerciseAttempts"))
        assertTrue(
            full.getJSONObject("italianCourseProgress")
                .getJSONObject(inferredLessonId)
                .has("legacyInferred")
        )

        val legacy = JSONObject(
            LearningSnapshotCodec.exportLegacyCompatible(rootWith(progress, attempts))
        )
        assertEquals(LearningSnapshotCodec.FORMAT_LEGACY, legacy.getInt("format"))
        assertFalse("Old builds cannot import exercise history", legacy.has("italianExerciseAttempts"))
        val legacyProgress = legacy.getJSONObject("italianCourseProgress")
        assertFalse(
            "Synthetic zero-evidence bridge marker is omitted for old-build compatibility",
            legacyProgress.has(inferredLessonId)
        )
        val realRow = legacyProgress.getJSONObject(realLessonId)
        assertFalse(
            "Old builds cannot import the inferred marker field",
            realRow.has("legacyInferred")
        )
        assertEquals(1, realRow.getInt("attempts"))
        assertEquals(80, realRow.getInt("bestScore"))
        // The legacy export must still validate under the current parser.
        LearningSnapshotCodec.validate(legacy.toString())
    }

    @Test
    fun format1SnapshotWithoutV2FieldsValidatesAndFormat3IsRejected() {
        val format1 = JSONObject()
            .put("format", LearningSnapshotCodec.FORMAT_LEGACY)
            .put("vocabulary", JSONArray().put(validCard()))
        LearningSnapshotCodec.validate(format1.toString())

        val future = JSONObject(format1.toString()).put("format", 3)
        assertThrows(IllegalArgumentException::class.java) {
            LearningSnapshotCodec.validate(future.toString())
        }
    }

    /** P1-3: missing fields, wrong types and malformed JSON are rejected. */
    @Test
    fun missingVocabularyWrongTypeAndMalformedPayloadsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            LearningSnapshotCodec.validate(JSONObject().put("format", 2).toString())
        }

        val wrongMasteredType = JSONObject()
            .put("format", 2)
            .put("vocabulary", JSONArray().put(validCard()))
            .put(
                "italianCourseProgress",
                JSONObject().put(inferredLessonId, JSONObject().put("mastered", "yes"))
            )
        assertThrows(IllegalArgumentException::class.java) {
            LearningSnapshotCodec.validate(wrongMasteredType.toString())
        }

        val negativeTimestamp = JSONObject()
            .put("format", 2)
            .put("vocabulary", JSONArray().put(validCard()))
            .put(
                "italianExerciseAttempts",
                JSONObject().put(
                    inferredLessonId,
                    JSONArray().put(
                        JSONObject()
                            .put("exerciseId", "ex")
                            .put("correct", true)
                            .put("answeredAt", -1L)
                    )
                )
            )
        assertThrows(IllegalArgumentException::class.java) {
            LearningSnapshotCodec.validate(negativeTimestamp.toString())
        }

        val unknownLesson = JSONObject()
            .put("format", 2)
            .put("vocabulary", JSONArray().put(validCard()))
            .put(
                "italianCourseProgress",
                JSONObject().put(
                    "not-a-real-lesson",
                    progressItem(1, 80, true, legacyInferred = false)
                )
            )
        assertThrows(IllegalArgumentException::class.java) {
            LearningSnapshotCodec.validate(unknownLesson.toString())
        }

        assertThrows(Exception::class.java) {
            LearningSnapshotCodec.validate("{not valid json")
        }
    }

    /** P1-4: a real quiz record merged across devices clears legacyInferred. */
    @Test
    fun restoreMergeClearsInferredMarkerWhenRealAttemptExists() {
        val destination = JSONObject().put(
            "italianCourseProgress",
            JSONObject().put(
                inferredLessonId,
                progressItem(0, 0, true, legacyInferred = true)
            )
        )
        val incoming = rootWith(
            JSONObject().put(
                inferredLessonId,
                progressItem(2, 80, true, legacyInferred = true)
            )
        )

        val merged = LearningSnapshotCodec.restore(
            destination,
            LearningSnapshotCodec.export(incoming)
        )
        val row = merged.getJSONObject("italianCourseProgress").getJSONObject(inferredLessonId)
        assertFalse("Real quiz evidence must clear the inferred marker", row.getBoolean("legacyInferred"))
        assertEquals(2, row.getInt("attempts"))
        assertEquals(80, row.getInt("bestScore"))
    }

    @Test
    fun restoreMergeKeepsInferredMarkerWhenBothSidesAreBridgeRows() {
        val destination = JSONObject().put(
            "italianCourseProgress",
            JSONObject().put(
                inferredLessonId,
                progressItem(0, 0, true, legacyInferred = true)
            )
        )
        val incoming = rootWith(
            JSONObject().put(
                inferredLessonId,
                progressItem(0, 0, true, legacyInferred = true)
            )
        )

        val merged = LearningSnapshotCodec.restore(
            destination,
            LearningSnapshotCodec.export(incoming)
        )
        val row = merged.getJSONObject("italianCourseProgress").getJSONObject(inferredLessonId)
        assertTrue(row.getBoolean("legacyInferred"))
        assertEquals(0, row.getInt("attempts"))
    }

    /** P2-6: cross-device history merge keeps only the newest 100 per lesson. */
    @Test
    fun crossDeviceExerciseMergeIsCappedToNewest100PerLesson() {
        val lessonId = ItalianCurriculum.lessons.first().id
        val deviceA = (1..60).map { ts ->
            ItalianExerciseAttemptHistory.Attempt("ex", false, ts * 1000L)
        }
        val deviceB = (61..120).map { ts ->
            ItalianExerciseAttemptHistory.Attempt("ex", true, ts * 1000L)
        }

        val destination = JSONObject().put(
            "italianExerciseAttempts",
            JSONObject().put(lessonId, ItalianExerciseAttemptHistory.toJson(deviceA))
        )
        val incoming = rootWith(
            attempts = JSONObject().put(lessonId, ItalianExerciseAttemptHistory.toJson(deviceB))
        )

        val merged = LearningSnapshotCodec.restore(
            destination,
            LearningSnapshotCodec.export(incoming)
        )
        val array = merged.getJSONObject("italianExerciseAttempts").getJSONArray(lessonId)
        val restored = ItalianExerciseAttemptHistory.parseLessonArray(array)

        assertEquals(ItalianExerciseAttemptHistory.MAX_PER_LESSON, restored.size)
        assertTrue("Newest timestamp must be retained", restored.any { it.answeredAt == 120_000L })
        assertFalse("Oldest timestamp must be trimmed by the cap", restored.any { it.answeredAt == 1_000L })
    }
}
