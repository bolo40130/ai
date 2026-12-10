package com.personalassistant.ai

/**
 * Derives lightweight, privacy-preserving teaching hints from existing encrypted
 * learning records. It never trains a model or treats a single mistake as mastery data.
 */
object ItalianLearningAdaptation {
    const val MIN_LAPSES_FOR_WEAKNESS = 2
    const val GRAMMAR_HISTORY_LIMIT = LocalMemoryStore.MAX_ITALIAN_CORRECTIONS
    private const val MAX_WEAK_WORDS = 5
    private const val MAX_RECHECK_ITEMS = 3
    private const val MAX_REPEATED_GRAMMAR_ITEMS = 3
    private const val GRAMMAR_LOOKBACK_MS = 30L * 24L * 60L * 60L * 1000L

    fun buildContext(
        vocabulary: List<VocabularyCard>,
        courseMistakes: List<ItalianCourseQuizMistake>,
        grammarCorrections: List<ItalianGrammarCorrection> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val repeatedDifficulties = vocabulary
            .filter { it.mistakeActive && it.lapses >= MIN_LAPSES_FOR_WEAKNESS }
            .sortedWith(compareByDescending<VocabularyCard> { it.lapses }.thenBy { it.dueAt })
            .take(MAX_WEAK_WORDS)
        val unresolved = courseMistakes
            .filterNot { it.resolved }
            .sortedByDescending { it.timestamp }
            .distinctBy { it.lessonId to it.questionIndex }
            .take(MAX_RECHECK_ITEMS)
        // Grammar history has no explicit "mastered" flag. Only repeated, identical
        // correction pairs from the last 30 days are surfaced, and never as a diagnosis.
        val repeatedGrammar = grammarCorrections
            .filter { it.timestamp in (nowMillis - GRAMMAR_LOOKBACK_MS)..nowMillis }
            .filter { it.original.isNotBlank() && it.corrected.isNotBlank() }
            .groupBy { normalize(it.original) to normalize(it.corrected) }
            .filterValues { it.size >= 2 }
            .values
            .map { it.maxByOrNull(ItalianGrammarCorrection::timestamp)!! to it.size }
            .sortedByDescending { it.first.timestamp }
            .take(MAX_REPEATED_GRAMMAR_ITEMS)

        if (repeatedDifficulties.isEmpty() && unresolved.isEmpty() && repeatedGrammar.isEmpty()) return ""

        return buildString {
            appendLine("本机学习记忆（仅用于调整本次教学，不代表永久能力结论）：")
            if (repeatedDifficulties.isNotEmpty()) {
                appendLine("以下词汇至少出现过两次复习遗忘，请优先安排语境辨析和间隔复习：")
                repeatedDifficulties.forEach { card ->
                    append("- ${card.italian} — ${card.chinese}（遗忘记录：${card.lapses} 次）")
                    if (card.example.isNotBlank()) append("；例句：${card.example}")
                    appendLine()
                }
            }
            if (unresolved.isNotEmpty()) {
                appendLine("以下是尚未确认掌握的课程错题，只作为短暂回顾线索，不要据此认定我长期薄弱：")
                unresolved.forEach { mistake ->
                    appendLine("- ${mistake.prompt}；正确答案：${mistake.correctAnswer}")
                }
            }
            if (repeatedGrammar.isNotEmpty()) {
                appendLine("以下句子修正记录在最近30天内重复出现过相同原句和修正表达，只作为复习线索，不要推断为固定语法缺陷：")
                repeatedGrammar.forEach { (correction, count) ->
                    appendLine("- 原句：${correction.original}；修正：${correction.corrected}（重复记录：${count} 次）")
                    if (correction.explanation.isNotBlank()) appendLine("  说明：${correction.explanation}")
                }
            }
            appendLine("教学调整规则：先用一道简短题目确认我现在是否仍有困难；答对后正常推进，不要反复纠缠；涉及多义词时用完整意大利语语境区分词义。")
        }.trim()
    }

    private fun normalize(value: String): String =
        value.trim().lowercase().replace(Regex("\\s+"), " ")

    fun appendContext(prompt: String, context: String): String =
        if (context.isBlank()) prompt else "$prompt\n\n$context"

    /** Adds the learner profile to the shared tutor context without duplicating
     * hints already embedded by a dedicated lesson/practice entry point. */
    fun mergeWithMemoryContext(memoryContext: String, userMessage: String, adaptation: String): String {
        if (adaptation.isBlank() || userMessage.contains("本机学习记忆（仅用于调整本次教学")) {
            return memoryContext
        }
        return if (memoryContext.isBlank()) adaptation else "$memoryContext\n\n$adaptation"
    }
}
