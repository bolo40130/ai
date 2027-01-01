package com.personalassistant.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * Retention, sanitization, backup export/validation and merge for the
 * lightweight exercise-attempt history (`italianExerciseAttempts`).
 *
 * The history is remediation telemetry rather than mastery: it stores only the
 * exercise id, correctness and timestamp. It is bounded per lesson so a long
 * study session cannot grow the encrypted memory or a portable backup without
 * limit. The newest entries are retained; equal timestamps keep the later
 * insertion. Restore unions the local and imported histories, de-duplicates the
 * identical row (so repeated imports do not multiply records) and re-applies
 * the same cap.
 */
object ItalianExerciseAttemptHistory {
    /** Max attempts retained for a single lesson after pruning. */
    const val MAX_PER_LESSON = 100

    /** Sanity bound for a raw imported snapshot (the portable backup itself is also byte-capped). */
    const val MAX_BACKUP_TOTAL = 50_000

    const val MAX_EXERCISE_ID_CHARS = 128

    data class Attempt(
        val exerciseId: String,
        val correct: Boolean,
        val answeredAt: Long
    )

    /**
     * Keep the newest [cap] attempts. Sorting ascending by timestamp then
     * insertion index and taking the tail preserves the later row on ties.
     * Returns the original list unchanged when it is already within the cap.
     */
    fun retainNewest(attempts: List<Attempt>, cap: Int = MAX_PER_LESSON): List<Attempt> {
        if (cap < 0) return emptyList()
        if (attempts.size <= cap) return attempts
        return attempts.withIndex()
            .sortedWith(
                compareBy<IndexedValue<Attempt>> { it.value.answeredAt }
                    .thenBy { it.index }
            )
            .takeLast(cap)
            .map { it.value }
    }

    /**
     * Structured, unambiguous identity for exact-duplicate suppression. A naive
     * separator concatenation could collide when an exercise id itself contains
     * the separator, so the id is length-prefixed before the numeric fields.
     */
    private fun identityKey(attempt: Attempt): String =
        "${attempt.exerciseId.length}:${attempt.exerciseId}:${attempt.answeredAt}:${attempt.correct}"

    /** Union two histories, drop exact duplicate rows and retain the newest cap. */
    fun merge(
        current: List<Attempt>,
        incoming: List<Attempt>,
        cap: Int = MAX_PER_LESSON
    ): List<Attempt> {
        val seen = LinkedHashSet<String>()
        val union = ArrayList<Attempt>(current.size + incoming.size)
        (current + incoming).forEach { attempt ->
            if (attempt.exerciseId.isBlank()) return@forEach
            if (seen.add(identityKey(attempt))) union.add(attempt)
        }
        return retainNewest(union, cap)
    }

    /** Lenient read of a stored lesson array: malformed/blank rows are skipped. */
    fun parseLessonArray(array: JSONArray?): List<Attempt> {
        if (array == null) return emptyList()
        val result = ArrayList<Attempt>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val exerciseId = item.optString("exerciseId")
            if (exerciseId.isBlank()) continue
            result += Attempt(
                exerciseId = exerciseId,
                correct = item.optBoolean("correct", false),
                answeredAt = item.optLong("answeredAt", 0L).coerceAtLeast(0L)
            )
        }
        return result
    }

    fun toJson(attempts: List<Attempt>): JSONArray {
        val array = JSONArray()
        attempts.forEach { attempt ->
            array.put(JSONObject()
                .put("exerciseId", attempt.exerciseId)
                .put("correct", attempt.correct)
                .put("answeredAt", attempt.answeredAt))
        }
        return array
    }

    /**
     * Build the bounded, schema-clean object written into a learning backup.
     * Unknown lessons and invalid rows are skipped; each lesson is pruned to
     * [MAX_PER_LESSON]. The input is the raw `italianExerciseAttempts` object.
     */
    fun export(records: JSONObject?): JSONObject {
        val safe = JSONObject()
        if (records == null) return safe
        val keys = records.keys()
        while (keys.hasNext()) {
            val lessonId = keys.next()
            if (ItalianCurriculum.lessons.none { it.id == lessonId }) continue
            val array = records.optJSONArray(lessonId) ?: continue
            val retained = retainNewest(parseLessonArray(array))
            if (retained.isNotEmpty()) safe.put(lessonId, toJson(retained))
        }
        return safe
    }

    /**
     * Strict validation for an imported learning snapshot. The snapshot is
     * not pruned here: a cross-version backup may carry more than the live
     * retention window, and restore applies union + cap after merging.
     * Throws [IllegalArgumentException] on any schema violation.
     */
    fun validateSnapshot(records: JSONObject?) {
        if (records == null) return
        var total = 0
        val keys = records.keys()
        while (keys.hasNext()) {
            val lessonId = keys.next()
            require(ItalianCurriculum.lessons.any { it.id == lessonId }) {
                "练习答题记录包含未知课程。"
            }
            val array = records.optJSONArray(lessonId)
                ?: throw IllegalArgumentException("练习答题记录格式无效。")
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index)
                    ?: throw IllegalArgumentException("练习答题记录第 $index 项格式无效。")
                val exerciseId = item.optString("exerciseId")
                require(
                    exerciseId.isNotBlank() && exerciseId.length <= MAX_EXERCISE_ID_CHARS
                ) { "练习答题记录缺少有效练习标识。" }
                if (item.has("correct")) {
                    require(item.get("correct") is Boolean) { "练习答题结果格式无效。" }
                }
                require(item.optLong("answeredAt", -1L) >= 0L) {
                    "练习答题记录时间戳无效。"
                }
            }
            total += array.length()
        }
        require(total <= MAX_BACKUP_TOTAL) { "练习答题记录总数超出安全上限。" }
    }

    /** Parse every known lesson into `lessonId -> attempts` for restore merging. */
    fun toLessonMap(records: JSONObject?): Map<String, List<Attempt>> {
        if (records == null) return emptyMap()
        val result = LinkedHashMap<String, List<Attempt>>()
        val keys = records.keys()
        while (keys.hasNext()) {
            val lessonId = keys.next()
            if (ItalianCurriculum.lessons.none { it.id == lessonId }) continue
            val attempts = parseLessonArray(records.optJSONArray(lessonId))
            if (attempts.isNotEmpty()) result[lessonId] = attempts
        }
        return result
    }
}
