package com.personalassistant.ai

/** Shared eligibility rules for retaining unit-quiz mistakes. */
object ItalianCourseQuizMistakePolicy {
    const val MAX_RETAINED_MISTAKES = 500

    fun isWrongAnswer(question: ItalianCurriculumQuestion, selectedIndex: Int): Boolean =
        selectedIndex in question.options.indices && selectedIndex != question.correctIndex
}
