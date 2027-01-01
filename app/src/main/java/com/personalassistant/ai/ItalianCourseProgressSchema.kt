package com.personalassistant.ai

import org.json.JSONObject

/**
 * Versioned normalization for persisted `italianCourseProgress` rows.
 *
 * Pre-1.1.3 builds may omit fields that later versions always write
 * (`attempts`, `bestScore`, timestamps, `mastered`). Missing fields are filled
 * with explicit legacy defaults so validation/backup restore does not reject a
 * whole encrypted memory. A present-but-wrong-typed value is NOT coerced: it is
 * a real schema corruption and throws a recoverable [IllegalArgumentException]
 * carrying the lesson id and field, leaving the original encrypted file
 * untouched (write/restore validation fails before persistence).
 *
 * A mastered row without a passing-score witness (`bestScore < threshold`) and
 * without an explicit marker is treated as legacy-inferred completion: the
 * old build could record mastery before the numeric quiz score existed. This
 * never fabricates a score and never clears mastered/unlock state; the marker
 * is cleared only by a later real passing quiz ([ItalianCourseMastery]).
 */
object ItalianCourseProgressSchema {
    const val F_ATTEMPTS = "attempts"
    const val F_BEST_SCORE = "bestScore"
    const val F_MASTERED = "mastered"
    const val F_MASTERED_AT = "masteredAt"
    const val F_LAST_ATTEMPT_AT = "lastAttemptAt"
    const val F_LEGACY_INFERRED = "legacyInferred"

    /** Fields accepted on a course-progress object. */
    val allowedFields: Set<String> = setOf(
        F_ATTEMPTS, F_BEST_SCORE, F_MASTERED,
        F_MASTERED_AT, F_LAST_ATTEMPT_AT, F_LEGACY_INFERRED
    )

    /**
     * Normalize one progress object in place. Returns the same [item] for
     * convenience. Throws on a present field of the wrong type or a non-integral
     * numeric value.
     */
    @Throws(IllegalArgumentException::class)
    fun normalize(lessonId: String, item: JSONObject): JSONObject {
        requireInteger(lessonId, item, F_ATTEMPTS)
        requireInteger(lessonId, item, F_BEST_SCORE)
        requireInteger(lessonId, item, F_MASTERED_AT)
        requireInteger(lessonId, item, F_LAST_ATTEMPT_AT)
        requireBoolean(lessonId, item, F_MASTERED)
        requireBoolean(lessonId, item, F_LEGACY_INFERRED)

        if (!item.has(F_ATTEMPTS)) item.put(F_ATTEMPTS, 0)
        if (!item.has(F_BEST_SCORE)) item.put(F_BEST_SCORE, 0)
        if (!item.has(F_MASTERED)) item.put(F_MASTERED, false)
        if (!item.has(F_MASTERED_AT)) item.put(F_MASTERED_AT, 0L)
        if (!item.has(F_LAST_ATTEMPT_AT)) item.put(F_LAST_ATTEMPT_AT, 0L)

        // Legacy mastery without a passing score is inferred, not a real quiz pass.
        if (!item.has(F_LEGACY_INFERRED)) {
            val mastered = item.optBoolean(F_MASTERED, false)
            val bestScore = item.optInt(F_BEST_SCORE, 0)
            if (mastered && bestScore < ItalianCurriculum.MASTERY_THRESHOLD_PERCENT) {
                item.put(F_LEGACY_INFERRED, true)
            }
        }
        return item
    }

    private fun requireInteger(lessonId: String, item: JSONObject, key: String) {
        if (!item.has(key)) return
        val value = item.get(key)
        val integral = value is Number &&
            value.toDouble().isFinite() &&
            value.toDouble() == value.toLong().toDouble()
        require(integral) {
            "课程进度字段 $key 类型无效（应为整数）：$lessonId"
        }
    }

    private fun requireBoolean(lessonId: String, item: JSONObject, key: String) {
        if (!item.has(key)) return
        require(item.get(key) is Boolean) {
            "课程进度字段 $key 类型无效（应为布尔值）：$lessonId"
        }
    }

    /**
     * Apply one real quiz/attempt result to a persisted row. The score is
     * expected in 0..100. Existing mastery, best score and timestamps are
     * preserved; a failed attempt keeps a legacy-inferred completion and its
     * unlock, and only a passing score clears the marker.
     */
    fun applyRealAttempt(
        lessonId: String,
        previous: JSONObject,
        score: Int,
        now: Long
    ): ItalianCourseProgress {
        normalize(lessonId, previous)
        val boundedScore = score.coerceIn(0, 100)
        val wasMastered = previous.optBoolean(F_MASTERED, false)
        val mastered = wasMastered || boundedScore >= ItalianCurriculum.MASTERY_THRESHOLD_PERCENT
        val masteredAt = when {
            wasMastered -> previous.optLong(F_MASTERED_AT, now)
            mastered -> now
            else -> 0L
        }
        val keepInferred = ItalianCourseMastery.nextLegacyInferred(
            previous.optBoolean(F_LEGACY_INFERRED, false), boundedScore
        )
        return ItalianCourseProgress(
            lessonId = lessonId,
            attempts = (previous.optInt(F_ATTEMPTS, 0) + 1).coerceAtMost(100000),
            bestScore = maxOf(previous.optInt(F_BEST_SCORE, 0), boundedScore).coerceIn(0, 100),
            mastered = mastered,
            masteredAt = masteredAt,
            lastAttemptAt = now,
            legacyInferred = keepInferred
        )
    }

    fun toJson(progress: ItalianCourseProgress): JSONObject = JSONObject()
        .put(F_ATTEMPTS, progress.attempts)
        .put(F_BEST_SCORE, progress.bestScore)
        .put(F_MASTERED, progress.mastered)
        .put(F_MASTERED_AT, progress.masteredAt)
        .put(F_LAST_ATTEMPT_AT, progress.lastAttemptAt)
        .apply { if (progress.legacyInferred) put(F_LEGACY_INFERRED, true) }
}

/**
 * State machine for a real quiz result against a possibly inferred mastery row.
 *
 * A failed real attempt must not revoke an inferred completion or its unlock;
 * the inferred marker is retained until a quiz actually reaches the mastery
 * threshold. A passing score clears the marker and becomes real mastery
 * evidence. This is the single rule used by live writes and backup restore.
 */
object ItalianCourseMastery {
    /**
     * @param previousInferred whether the merged/persisted row was inferred.
     * @param score the just-recorded quiz score (0..100).
     * @return the marker to persist after this attempt.
     */
    fun nextLegacyInferred(previousInferred: Boolean, score: Int): Boolean =
        previousInferred && score < ItalianCurriculum.MASTERY_THRESHOLD_PERCENT

    /**
     * Merge-time evidence rule: only a real passing score clears the inferred
     * marker. A failed attempt (`attempts > 0` but low score) is not evidence of
     * mastery and must not clear it.
     */
    fun mergeLegacyInferred(currentInferred: Boolean, incomingInferred: Boolean, mergedBestScore: Int): Boolean {
        val stillInferred = currentInferred || incomingInferred
        return stillInferred && mergedBestScore < ItalianCurriculum.MASTERY_THRESHOLD_PERCENT
    }
}
