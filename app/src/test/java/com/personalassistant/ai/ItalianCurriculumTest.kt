package com.personalassistant.ai

import org.junit.Assert.*
import org.junit.Test

class ItalianCurriculumTest {
    @Test fun curriculumHasOrderedLessonsAcrossAllCefrLevels() {
        assertEquals(listOf("A1","A1","A1","A1","A2","A2","A2","A2","B1","B1","B1","B1","B2","B2","B2","B2"), ItalianCurriculum.lessons.map { it.level })
        assertEquals(16, ItalianCurriculum.lessons.size)
        assertTrue(ItalianCurriculum.lessons.all { it.questions.size == 3 && it.questions.all { q -> q.correctIndex in q.options.indices } })
    }

    @Test fun onlyFirstLessonIsUnlockedInitially() {
        val empty = emptyMap<String, ItalianCourseProgress>()
        assertTrue(ItalianCurriculum.isUnlocked("a1_u1", empty))
        assertFalse(ItalianCurriculum.isUnlocked("a1_u2", empty))
        assertFalse(ItalianCurriculum.isUnlocked("a2_u1", empty))
    }

    @Test fun masteringLessonsUnlocksTheNextLessonInSequence() {
        val firstTwo = mapOf(
            "a1_u1" to ItalianCourseProgress("a1_u1", attempts = 1, bestScore = 100, mastered = true),
            "a1_u2" to ItalianCourseProgress("a1_u2", attempts = 1, bestScore = 100, mastered = true)
        )
        assertTrue(ItalianCurriculum.isUnlocked("a1_u3", firstTwo))
        assertFalse(ItalianCurriculum.isUnlocked("a1_u4", firstTwo))
        assertFalse(ItalianCurriculum.isUnlocked("a2_u1", firstTwo))

        val completeA1 = firstTwo +
            ("a1_u3" to ItalianCourseProgress("a1_u3", mastered = true)) +
            ("a1_u4" to ItalianCourseProgress("a1_u4", mastered = true))
        assertTrue(ItalianCurriculum.isUnlocked("a2_u1", completeA1))
        assertFalse(ItalianCurriculum.isUnlocked("a2_u2", completeA1))
    }

    @Test fun progressPercentCountsOnlyMasteredLessons() {
        val progress = mapOf(
            "a1_u1" to ItalianCourseProgress("a1_u1", mastered = true),
            "a1_u2" to ItalianCourseProgress("a1_u2", mastered = true)
        )
        assertEquals(12, ItalianCurriculum.progressPercent(progress))
    }
    @Test fun laterLessonCannotUnlockWhenAnEarlierPrerequisiteIsMissing() {
        val inconsistent = mapOf(
            "a1_u1" to ItalianCourseProgress("a1_u1", mastered = false),
            "a1_u2" to ItalianCourseProgress("a1_u2", mastered = true),
            "a2_u1" to ItalianCourseProgress("a2_u1", mastered = true)
        )
        assertFalse(ItalianCurriculum.isUnlocked("a2_u2", inconsistent))
    }

}
