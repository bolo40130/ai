package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONArray
import org.json.JSONObject

/**
 * Round-3 regression coverage for:
 * - P0-1 legacy course-progress field migration (missing defaults vs wrong types);
 * - P0-2 inferred-mastery state machine across a failed real attempt, a passing
 *   attempt, backup export/validate/restore, cross-device merge and repeat restore;
 * - P1-1 format-1 legacy export filtering of u9/u10-scoped course/stage/mistake data;
 * - P1-4 read-only recovery error classification (no reset/overwrite).
 *
 * Everything runs on the JVM through pure Kotlin/JSON code. The Android Keystore
 * file store and real device backup file handling remain instrumented/device items.
 */
class LegacyCourseProgressCompatibilityTest {

    private val threshold = ItalianCurriculum.MASTERY_THRESHOLD_PERCENT

    private fun lesson(level: String, unit: Int) =
        ItalianCurriculum.lessons.first { it.level == level && it.unit == unit }

    private fun progressJson(
        attempts: Any? = null,
        bestScore: Any? = null,
        mastered: Any? = null,
        masteredAt: Any? = null,
        lastAttemptAt: Any? = null,
        legacyInferred: Any? = null,
        includeAll: Boolean = true
    ): JSONObject {
        val item = JSONObject()
        if (includeAll || attempts != null) item.put("attempts", attempts ?: 0)
        if (includeAll || bestScore != null) item.put("bestScore", bestScore ?: 0)
        if (includeAll || mastered != null) item.put("mastered", mastered ?: false)
        if (includeAll || masteredAt != null) item.put("masteredAt", masteredAt ?: 0L)
        if (includeAll || lastAttemptAt != null) item.put("lastAttemptAt", lastAttemptAt ?: 0L)
        if (legacyInferred != null) item.put("legacyInferred", legacyInferred)
        return item
    }

    private fun root(progress: JSONObject? = null): JSONObject = JSONObject().apply {
        if (progress != null) put("italianCourseProgress", progress)
    }

    // ---- P0-1 missing-field migration ------------------------------------

    @Test
    fun missingProgressFieldsAreFilledWithExplicitDefaults() {
        val id = lesson("A1", 1).id
        val raw = JSONObject().put("mastered", true) // no attempts/bestScore/timestamps

        val normalized = ItalianCourseProgressSchema.normalize(id, raw)

        assertEquals(0, normalized.getInt("attempts"))
        assertEquals(0, normalized.getInt("bestScore"))
        assertTrue(normalized.getBoolean("mastered"))
        assertEquals(0L, normalized.getLong("masteredAt"))
        assertEquals(0L, normalized.getLong("lastAttemptAt"))
        // Mastered without a score witness is inferred, not a real pass.
        assertTrue(normalized.getBoolean("legacyInferred"))
    }

    @Test
    fun missingMasteredAndTimestampsDefaultWithoutErasingKnownScore() {
        val id = lesson("A1", 2).id
        val raw = JSONObject()
            .put("attempts", 3)
            .put("bestScore", 55)

        val normalized = ItalianCourseProgressSchema.normalize(id, raw)

        assertEquals(3, normalized.getInt("attempts"))
        assertEquals(55, normalized.getInt("bestScore"))
        assertFalse(normalized.getBoolean("mastered"))
        assertEquals(0L, normalized.getLong("masteredAt"))
        assertEquals(0L, normalized.getLong("lastAttemptAt"))
        // Not mastered => no inferred-mastery marker.
        assertFalse(normalized.has("legacyInferred") && normalized.getBoolean("legacyInferred"))
    }

    @Test
    fun existingScoresMasteryAndTimestampsArePreserved() {
        val id = lesson("B2", 4).id
        val raw = progressJson(
            attempts = 7,
            bestScore = 90,
            mastered = true,
            masteredAt = 1234L,
            lastAttemptAt = 5678L,
            legacyInferred = false
        )

        val normalized = ItalianCourseProgressSchema.normalize(id, raw)

        assertEquals(7, normalized.getInt("attempts"))
        assertEquals(90, normalized.getInt("bestScore"))
        assertTrue(normalized.getBoolean("mastered"))
        assertEquals(1234L, normalized.getLong("masteredAt"))
        assertEquals(5678L, normalized.getLong("lastAttemptAt"))
        assertFalse(normalized.getBoolean("legacyInferred"))
    }

    @Test
    fun normalizationIsIdempotent() {
        val id = lesson("A2", 3).id
        val first = ItalianCourseProgressSchema.normalize(id, JSONObject().put("mastered", true))
        val firstJson = first.toString()
        val second = ItalianCourseProgressSchema.normalize(id, JSONObject(firstJson))
        assertEquals(firstJson, second.toString())
    }

    @Test
    fun wrongTypedFieldsThrowWithLessonAndFieldInsteadOfCoercing() {
        val id = lesson("A1", 1).id

        listOf(
            JSONObject().put("attempts", "1"),
            JSONObject().put("bestScore", "80"),
            JSONObject().put("mastered", "yes"),
            JSONObject().put("masteredAt", "2026-01-01"),
            JSONObject().put("lastAttemptAt", 1.5)
        ).forEach { bad ->
            val error = assertThrows(IllegalArgumentException::class.java) {
                ItalianCourseProgressSchema.normalize(id, bad)
            }
            assertTrue(
                "Error should name the lesson id, got: ${error.message}",
                error.message?.contains(id) == true
            )
        }
    }

    @Test
    fun codecValidateNormalizesMissingFieldsAndKeepsLegacyRowImportable() {
        val id = lesson("A1", 1).id
        // Old record: mastered=true, score/attempt fields entirely absent.
        val snapshot = root(JSONObject().put(id, JSONObject().put("mastered", true)))

        // validate() must not reject the missing attempts/bestScore; it fills them.
        LearningSnapshotCodec.validate(LearningSnapshotCodec.export(snapshot))
        val restored = LearningSnapshotCodec.restore(JSONObject(), LearningSnapshotCodec.export(snapshot))
        val row = restored.getJSONObject("italianCourseProgress").getJSONObject(id)
        assertEquals(0, row.getInt("attempts"))
        assertEquals(0, row.getInt("bestScore"))
        assertTrue(row.getBoolean("mastered"))
        assertTrue(row.getBoolean("legacyInferred"))
    }

    @Test
    fun codecValidateRejectsWrongTypedFieldEvenAfterNormalization() {
        val id = lesson("A1", 1).id
        val snapshot = root(JSONObject().put(id, JSONObject().put("attempts", "many")))
        assertThrows(IllegalArgumentException::class.java) {
            LearningSnapshotCodec.validate(LearningSnapshotCodec.export(snapshot))
        }
    }

    // ---- P0-2 inferred mastery state machine -----------------------------

    @Test
    fun failedRealAttemptKeepsInferredMasteryAndDoesNotClearMarker() {
        val id = lesson("A1", 1).id
        val previous = progressJson(
            attempts = 0,
            bestScore = 0,
            mastered = true,
            legacyInferred = true,
            masteredAt = 100L,
            lastAttemptAt = 100L
        )

        val updated = ItalianCourseProgressSchema.applyRealAttempt(
            id, previous, score = threshold - 10, now = 200L
        )

        assertTrue("Failed real quiz must keep inferred completion", updated.mastered)
        assertTrue("legacyInferred must survive a non-passing attempt", updated.legacyInferred)
        assertEquals(1, updated.attempts)
        assertEquals(threshold - 10, updated.bestScore)
        assertEquals(200L, updated.lastAttemptAt)
    }

    @Test
    fun passingRealAttemptClearsInferredMarkerAndBecomesRealEvidence() {
        val id = lesson("A1", 1).id
        val previous = progressJson(
            attempts = 2,
            bestScore = 40,
            mastered = true,
            legacyInferred = true
        )

        val updated = ItalianCourseProgressSchema.applyRealAttempt(
            id, previous, score = threshold + 5, now = 300L
        )

        assertTrue(updated.mastered)
        assertFalse("A passing score is real mastery evidence; marker clears", updated.legacyInferred)
        assertEquals(threshold + 5, updated.bestScore)
    }

    @Test
    fun inferredMasteryFailedAttemptExportValidateRestoreRoundTrip() {
        val id = lesson("A1", 1).id
        val previous = progressJson(0, 0, true, legacyInferred = true)
        val updated = ItalianCourseProgressSchema.applyRealAttempt(
            id, previous, score = 40, now = 200L
        )
        val snapshot = root(JSONObject().put(id, ItalianCourseProgressSchema.toJson(updated)))

        LearningSnapshotCodec.validate(LearningSnapshotCodec.export(snapshot))
        val restored = LearningSnapshotCodec.restore(JSONObject(), LearningSnapshotCodec.export(snapshot))
        val row = restored.getJSONObject("italianCourseProgress").getJSONObject(id)

        assertTrue(row.getBoolean("mastered"))
        assertTrue("Export/restore must preserve the inferred marker after a failure",
            row.getBoolean("legacyInferred"))
        assertEquals(40, row.getInt("bestScore"))
        assertEquals(1, row.getInt("attempts"))
    }

    @Test
    fun restoreMergeKeepsInferredWhenMergedBestScoreIsBelowThresholdEvenWithAttempts() {
        val id = lesson("A1", 1).id
        val destination = root(JSONObject().put(
            id, progressJson(0, 0, true, legacyInferred = true)
        ))
        // Incoming device has real failed attempts but no passing score.
        val incoming = root(JSONObject().put(
            id, progressJson(3, 45, true, legacyInferred = true)
        ))

        val merged = LearningSnapshotCodec.restore(
            destination, LearningSnapshotCodec.export(incoming)
        )
        val row = merged.getJSONObject("italianCourseProgress").getJSONObject(id)

        assertTrue("attempts>0 alone must not clear legacyInferred", row.getBoolean("legacyInferred"))
        assertEquals(3, row.getInt("attempts"))
        assertEquals(45, row.getInt("bestScore"))
    }

    @Test
    fun restoreMergeClearsInferredOnlyOnPassingBestScore() {
        val id = lesson("A1", 1).id
        val destination = root(JSONObject().put(
            id, progressJson(2, 45, true, legacyInferred = true)
        ))
        val incoming = root(JSONObject().put(
            id, progressJson(3, threshold + 2, true, legacyInferred = true)
        ))

        val merged = LearningSnapshotCodec.restore(
            destination, LearningSnapshotCodec.export(incoming)
        )
        val row = merged.getJSONObject("italianCourseProgress").getJSONObject(id)

        assertFalse(row.getBoolean("legacyInferred"))
        assertEquals(threshold + 2, row.getInt("bestScore"))
    }

    @Test
    fun twoDevicesInferredAndFailedRecordsDoNotClearMarker() {
        val id = lesson("A2", 5).id
        val deviceA = root(JSONObject().put(
            id, progressJson(1, 50, true, legacyInferred = true)
        ))
        val deviceB = root(JSONObject().put(
            id, progressJson(2, 60, true, legacyInferred = true)
        ))

        val afterFirst = LearningSnapshotCodec.restore(
            JSONObject(), LearningSnapshotCodec.export(deviceA)
        )
        val merged = LearningSnapshotCodec.restore(
            afterFirst, LearningSnapshotCodec.export(deviceB)
        )
        val row = merged.getJSONObject("italianCourseProgress").getJSONObject(id)
        assertTrue(row.getBoolean("legacyInferred"))
        assertEquals(60, row.getInt("bestScore"))
    }

    @Test
    fun repeatedRestoreOfSameBackupDoesNotClearInferredMarker() {
        val id = lesson("A1", 1).id
        val snapshot = LearningSnapshotCodec.export(
            root(JSONObject().put(id, progressJson(1, 40, true, legacyInferred = true)))
        )
        var destination = JSONObject()
        repeat(2) {
            destination = LearningSnapshotCodec.restore(destination, snapshot)
        }
        val row = destination.getJSONObject("italianCourseProgress").getJSONObject(id)
        assertTrue(row.getBoolean("legacyInferred"))
        assertEquals(40, row.getInt("bestScore"))
    }

    // ---- P1-1 legacy compatible export filtering -------------------------

    @Test
    fun legacyExportFiltersAllNewCurriculumScopedCollections() {
        val oldMastered = lesson("A1", 1).id
        val oldStage = lesson("A1", 8).id
        val newId = lesson("A1", 9).id
        val newId10 = lesson("B2", 10).id

        val progress = JSONObject()
            .put(oldMastered, progressJson(1, 80, true, legacyInferred = true))
            .put(newId, progressJson(0, 0, true, legacyInferred = true))
            .put(newId10, progressJson(0, 0, true, legacyInferred = true))

        val stageProgress = JSONObject()
            .put(oldStage, JSONArray().put("ORIENTATION"))
            .put(newId, JSONArray().put("ORIENTATION"))
        val stageStarted = JSONObject()
            .put(oldStage, JSONArray().put("ORIENTATION"))
            .put(newId10, JSONArray().put("ORIENTATION"))
        val oldLesson = lesson("A1", 8)
        val oldQuestion = oldLesson.questions.first()
        val wrongIndex = (oldQuestion.correctIndex + 1) % oldQuestion.options.size
        val mistakes = JSONArray()
            .put(
                JSONObject()
                    .put("id", "m1")
                    .put("lessonId", oldStage)
                    .put("questionIndex", 0)
                    .put("selectedAnswer", oldQuestion.options[wrongIndex])
                    .put("correctAnswer", oldQuestion.options[oldQuestion.correctIndex])
                    .put("explanation", "x")
                    .put("timestamp", 1L)
                    .put("resolved", false)
            )
            .put(JSONObject().put("id", "m2").put("lessonId", newId).put("selectedAnswer", "y"))
            .put(JSONObject().put("id", "m3").put("lessonId", newId10).put("selectedAnswer", "z"))

        val root = root(progress)
            .put("italianLessonStageProgress", stageProgress)
            .put("italianLessonStageStarted", stageStarted)
            .put("italianCourseQuizMistakes", mistakes)
            .put("italianExerciseAttempts", JSONObject().put(newId, JSONArray()))

        // Filtering operates on the already-sanitized export snapshot; exercise
        // mistake row shape is irrelevant to lesson-id scoping.
        LearningSnapshotCodec.filterForLegacyCurriculum(root)
        val legacy = root

        val legacyProgress = legacy.getJSONObject("italianCourseProgress")
        assertTrue(legacyProgress.has(oldMastered))
        assertFalse("u9 is absent from the old curriculum", legacyProgress.has(newId))
        assertFalse("u10 is absent from the old curriculum", legacyProgress.has(newId10))
        assertFalse("legacy marker field must be stripped",
            legacyProgress.getJSONObject(oldMastered).has("legacyInferred"))

        val legacyStages = legacy.getJSONObject("italianLessonStageProgress")
        assertTrue(legacyStages.has(oldStage))
        assertFalse(legacyStages.has(newId))
        val legacyStarted = legacy.getJSONObject("italianLessonStageStarted")
        assertTrue(legacyStarted.has(oldStage))
        assertFalse(legacyStarted.has(newId10))

        val keptMistakes = legacy.getJSONArray("italianCourseQuizMistakes")
        assertEquals(1, keptMistakes.length())
        assertEquals(oldStage, keptMistakes.getJSONObject(0).getString("lessonId"))

        assertFalse("exercise history is a format-2-only collection",
            legacy.has("italianExerciseAttempts"))

        // The filtered legacy payload still validates under current rules.
        legacy.put("format", LearningSnapshotCodec.FORMAT_LEGACY)
        legacy.put("vocabulary", JSONArray())
        LearningSnapshotCodec.validate(legacy.toString())
    }

    @Test
    fun legacyExportKeepsFullPrefixForEveryLevel() {
        val progress = JSONObject()
        ItalianCurriculum.lessons
            .filter { it.unit <= ItalianLegacyProgressMigration.ORIGINAL_UNITS_PER_LEVEL }
            .forEach { lesson ->
                progress.put(
                    lesson.id,
                    progressJson(1, 80, true, legacyInferred = false)
                )
            }
        // New u9/u10 rows must be removed without breaking the prefix check.
        ItalianCurriculum.lessons
            .filter { it.unit > ItalianLegacyProgressMigration.ORIGINAL_UNITS_PER_LEVEL }
            .forEach { lesson ->
                progress.put(lesson.id, progressJson(0, 0, true, legacyInferred = true))
            }

        val legacy = JSONObject(
            LearningSnapshotCodec.exportLegacyCompatible(
                root(progress).put("vocabulary", JSONArray())
            )
        )
        LearningSnapshotCodec.validate(legacy.toString())
        val kept = legacy.getJSONObject("italianCourseProgress")
        assertEquals(
            ItalianCurriculum.lessons.count {
                it.unit <= ItalianLegacyProgressMigration.ORIGINAL_UNITS_PER_LEVEL
            },
            kept.length()
        )
    }

    @Test
    fun legacyExportRejectsNonContiguousPrefixRatherThanShippingInvalidBackup() {
        // u2 mastered while u1 is not: violates continuous mastery.
        val first = lesson("A1", 1).id
        val second = lesson("A1", 2).id
        val progress = JSONObject()
            .put(first, progressJson(0, 0, false))
            .put(second, progressJson(1, 80, true))

        assertThrows(IllegalArgumentException::class.java) {
            LearningSnapshotCodec.exportLegacyCompatible(root(progress))
        }
    }

    // ---- P1-4 recovery diagnostics ---------------------------------------

    @Test
    fun recoveryDiagnosticsClassifyKeyCiphertextJsonAndSchemaFailures() {
        assertEquals(
            MemoryRecoveryDiagnostics.Category.KEY_UNAVAILABLE,
            MemoryRecoveryDiagnostics.classify(
                java.security.KeyStoreException("no such key")
            ).category
        )
        assertEquals(
            MemoryRecoveryDiagnostics.Category.CIPHERTEXT_AUTHENTICATION_FAILED,
            MemoryRecoveryDiagnostics.classify(
                javax.crypto.AEADBadTagException("bad tag")
            ).category
        )
        assertEquals(
            MemoryRecoveryDiagnostics.Category.JSON_CORRUPT,
            MemoryRecoveryDiagnostics.classify(
                org.json.JSONException("unterminated object")
            ).category
        )
        val schema = IllegalArgumentException("课程进度字段 bestScore 类型无效：a1_u1")
        assertEquals(
            MemoryRecoveryDiagnostics.Category.SCHEMA_INVALID,
            MemoryRecoveryDiagnostics.classify(schema).category
        )
        val unknown = MemoryRecoveryDiagnostics.classify(RuntimeException("boom"))
        assertEquals(MemoryRecoveryDiagnostics.Category.UNKNOWN, unknown.category)
        // Diagnostics never claim data was reset.
        assertTrue(unknown.userMessage.contains("原数据已保留"))
    }
}
