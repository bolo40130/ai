package com.personalassistant.ai

/**
 * Deterministic merge rules for portable learning backups.
 * These rules deliberately avoid adding counters from snapshots: the same backup
 * may be imported repeatedly, so cumulative counters use max rather than sum.
 */
object ItalianLearningBackupMergePolicy {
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

    fun useImportedStreak(currentLastCompletedDate: String, importedLastCompletedDate: String): Boolean =
        importedLastCompletedDate > currentLastCompletedDate

    fun mergeResolved(currentResolved: Boolean, importedResolved: Boolean): Boolean =
        currentResolved || importedResolved

    fun mergeMonotonicCount(current: Int, imported: Int): Int = maxOf(current, imported)
}
