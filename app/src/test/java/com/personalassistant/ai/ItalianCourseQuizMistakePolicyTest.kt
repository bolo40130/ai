package com.personalassistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianCourseQuizMistakePolicyTest {
    @Test
    fun correctAndOutOfRangeAnswersAreNotMistakes() {
        ItalianCurriculum.lessons.forEach { lesson ->
            lesson.questions.forEach { question ->
                assertFalse(ItalianCourseQuizMistakePolicy.isWrongAnswer(question, question.correctIndex))
                assertFalse(ItalianCourseQuizMistakePolicy.isWrongAnswer(question, -1))
                assertFalse(ItalianCourseQuizMistakePolicy.isWrongAnswer(question, question.options.size))
            }
        }
    }

    @Test
    fun everyIncorrectOptionIsEligibleForMistakeReview() {
        ItalianCurriculum.lessons.forEach { lesson ->
            lesson.questions.forEach { question ->
                question.options.indices
                    .filter { it != question.correctIndex }
                    .forEach { selected ->
                        assertTrue(ItalianCourseQuizMistakePolicy.isWrongAnswer(question, selected))
                    }
            }
        }
    }

    @Test
    fun mistakeRetentionHasAnExplicitSafetyBound() {
        assertTrue(ItalianCourseQuizMistakePolicy.MAX_RETAINED_MISTAKES >= 100)
    }
}
