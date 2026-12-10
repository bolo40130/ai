package com.personalassistant.ai

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Deterministic merge rules for portable learning backups.
 * These rules deliberately avoid adding counters from snapshots: the same backup
 * may be imported repeatedly, so cumulative counters use max rather than sum.
 */
object ItalianLearningBackupMergePolicy {
    /** Accept empty legacy values, otherwise require a real ISO calendar date. */
    fun isValidDateKey(value: String): Boolean {
        if (value.isEmpty()) return true
        if (!value.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return false
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }
        val position = ParsePosition(0)
        val parsed = formatter.parse(value, position) ?: return false
        return position.index == value.length && formatter.format(parsed) == value
    }

    fun selectedStudyDate(currentDate: String, importedDate: String): String =
        maxOf(currentDate, importedDate)

    fun mergeCompletedTaskIds(
        currentDate: String,
        currentIds: Set<String>,
        importedDate: String,
        importedIds: Set<String>
    ): Set<String> = when {
        currentDate == importedDate -> currentIds + importedIds
        currentDate > importedDate -> currentIds
        else -> importedIds
    }

    fun useImportedStreak(
        currentLastCompletedDate: String,
        importedLastCompletedDate: String,
        currentStreak: Int = 0,
        importedStreak: Int = 0
    ): Boolean = when {
        importedLastCompletedDate > currentLastCompletedDate -> true
        importedLastCompletedDate < currentLastCompletedDate -> false
        else -> importedStreak > currentStreak
    }

    fun mergeResolved(currentResolved: Boolean, importedResolved: Boolean): Boolean =
        currentResolved || importedResolved

    fun mergeMonotonicCount(current: Int, imported: Int): Int = maxOf(current, imported)

    /**
     * Match cards using the same normalized Italian + Chinese identity used by
     * curriculum collection and backup validation. This prevents whitespace or
     * casing differences from creating duplicate learner cards on restore.
     */
    fun sameVocabularyIdentity(
        existingItalian: String,
        existingChinese: String,
        importedItalian: String,
        importedChinese: String
    ): Boolean = ItalianLessonVocabularyIdentity.matches(
        existingItalian,
        existingChinese,
        importedItalian,
        importedChinese
    )

    fun hasVocabularyIdCollision(existingId: String, importedId: String): Boolean =
        existingId.isNotBlank() && existingId == importedId
}
