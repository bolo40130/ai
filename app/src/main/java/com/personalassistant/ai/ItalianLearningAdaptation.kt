package com.personalassistant.ai

/**
 * Derives lightweight, privacy-preserving teaching hints from existing encrypted
 * learning records. It never trains a model or treats a single mistake as mastery data.
 */
object ItalianLearningAdaptation {
    const val MIN_LAPSES_FOR_WEAKNESS = 2
    private const val MAX_WEAK_WORDS = 5
    private const val MAX_RECHECK_ITEMS = 3

    fun buildContext(
        vocabulary: List<VocabularyCard>,
        courseMistakes: List<ItalianCourseQuizMistake>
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

        if (repeatedDifficulties.isEmpty() && unresolved.isEmpty()) return ""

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
            appendLine("教学调整规则：先用一道简短题目确认我现在是否仍有困难；答对后正常推进，不要反复纠缠；涉及多义词时用完整意大利语语境区分词义。")
        }.trim()
    }

    fun appendContext(prompt: String, context: String): String =
        if (context.isBlank()) prompt else "$prompt\n\n$context"
}
