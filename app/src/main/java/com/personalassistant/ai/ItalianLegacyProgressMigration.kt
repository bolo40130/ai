package com.personalassistant.ai

/**
 * Versioned compatibility migration for course mastery progress.
 *
 * The 1.1.3 curriculum inserted lessons 9 and 10 into every CEFR level
 * ([ItalianCurriculum] originally shipped 8 units per level). A learner who had
 * already advanced into a later level while running the old build therefore has
 * mastered records after the newly inserted, absent bridge lessons. The strict
 * prefix consistency check would reject that whole encrypted memory store.
 *
 * This migration only fills the inserted bridge lessons as *legacy-inferred*
 * complete: it never erases a real attempt, score or timestamp, never resets
 * history, and never fabricates a quiz score. A real attempt on the bridge
 * lesson clears the marker through the normal write path. The rule is applied
 * only to lessons beyond the original 8-per-level boundary and only when a later
 * lesson is already mastered, so a genuine skip of a newly added lesson is not
 * auto-completed.
 */
object ItalianLegacyProgressMigration {
    /** Number of units each CEFR level had before lessons 9-10 were added. */
    const val ORIGINAL_UNITS_PER_LEVEL = 8

    data class Result(
        val progress: Map<String, ItalianCourseProgress>,
        val inferredLessonIds: Set<String>
    )

    fun normalize(progress: Map<String, ItalianCourseProgress>): Result {
        val inferred = LinkedHashSet<String>()
        val normalized = LinkedHashMap(progress)
        val lessons = ItalianCurriculum.lessons

        // Only fill inserted bridge lessons when that level's original prefix
        // (units 1..8) is genuinely complete. A missing original prerequisite is
        // a real gap and must not be masked by the migration; the strict prefix
        // check keeps rejecting it and no data is deleted.
        val originalPrefixCompleteByLevel = lessons
            .filter { it.unit <= ORIGINAL_UNITS_PER_LEVEL }
            .groupBy { it.level }
            .mapValues { (_, units) ->
                units.all { normalized[it.id]?.mastered == true }
            }

        lessons.forEachIndexed { index, lesson ->
            // Only lessons inserted after the original curriculum boundary.
            if (lesson.unit <= ORIGINAL_UNITS_PER_LEVEL) return@forEachIndexed
            if (originalPrefixCompleteByLevel[lesson.level] != true) return@forEachIndexed
            val current = normalized[lesson.id]
            // Already has a real or previously inferred mastery state: idempotent.
            if (current?.mastered == true) return@forEachIndexed

            val advancedLater = lessons.drop(index + 1)
                .any { normalized[it.id]?.mastered == true }
            if (!advancedLater) return@forEachIndexed

            val base = current ?: ItalianCourseProgress(lessonId = lesson.id)
            normalized[lesson.id] = base.copy(
                mastered = true,
                legacyInferred = true
            )
            inferred += lesson.id
        }

        return Result(normalized, inferred)
    }

    /**
     * A legacy-inferred bridge lesson is marked complete without a quiz score,
     * so the usual `mastered == (bestScore >= threshold)` consistency rule is
     * exempt for it. Real quiz records keep the strict rule.
     */
    fun isMasteryScoreConsistent(mastered: Boolean, bestScore: Int, legacyInferred: Boolean): Boolean =
        legacyInferred ||
            mastered == (bestScore >= ItalianCurriculum.MASTERY_THRESHOLD_PERCENT)
}
