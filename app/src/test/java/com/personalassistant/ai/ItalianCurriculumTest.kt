package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianCurriculumTest {
    private val v11LevelOrder = listOf("A1", "A2", "B1", "B2")

    @Test
    fun curriculumLessonsAreOrderedAndStayWithinTheV11CourseScope() {
        val lessons = ItalianCurriculum.lessons
        assertTrue("Curriculum must contain lessons", lessons.isNotEmpty())
        assertEquals(lessons.size, lessons.map { it.id }.toSet().size)
        assertTrue(
            "1.1 courses must stay within A1-B2; C1/C2 courses are reserved for 1.2+",
            lessons.all { it.level in v11LevelOrder }
        )
        assertEquals(v11LevelOrder.toSet(), lessons.map { it.level }.toSet())

        val levelIndexes = lessons.map { v11LevelOrder.indexOf(it.level) }
        assertTrue("Lessons must progress from lower to higher CEFR levels", levelIndexes.zipWithNext().all { (a, b) -> a <= b })

        lessons.groupBy { it.level }.forEach { (level, levelLessons) ->
            assertEquals(
                "Units for $level must be sequential",
                (1..levelLessons.size).toList(),
                levelLessons.map { it.unit }
            )
        }

        lessons.forEach { lesson ->
            assertTrue("Missing title for ${lesson.id}", lesson.title.isNotBlank())
            assertTrue("Missing theme for ${lesson.id}", lesson.theme.isNotBlank())
            assertTrue("Missing objectives for ${lesson.id}", lesson.objectives.isNotEmpty())
            assertTrue("Missing grammar focus for ${lesson.id}", lesson.grammarFocus.isNotBlank())
            assertTrue("Missing vocabulary for ${lesson.id}", lesson.vocabulary.isNotEmpty())
            assertTrue("Missing patterns for ${lesson.id}", lesson.patterns.isNotEmpty())
            assertTrue("Missing teaching prompt for ${lesson.id}", lesson.lessonPrompt.isNotBlank())
            assertTrue("Missing assessment for ${lesson.id}", lesson.questions.isNotEmpty())
            lesson.questions.forEach { question ->
                assertTrue("Question has no prompt in ${lesson.id}", question.prompt.isNotBlank())
                assertTrue("Question has too few options in ${lesson.id}", question.options.size >= 2)
                assertTrue("Invalid answer index in ${lesson.id}", question.correctIndex in question.options.indices)
                assertTrue("Question has no explanation in ${lesson.id}", question.explanation.isNotBlank())
            }
        }
    }

    @Test
    fun masteryThresholdMatchesTwoOfThreeQuizRule() {
        val twoOfThree = (2 * 100 + 3 / 2) / 3
        val oneOfThree = (1 * 100 + 3 / 2) / 3
        assertEquals(67, ItalianCurriculum.MASTERY_THRESHOLD_PERCENT)
        assertTrue(twoOfThree >= ItalianCurriculum.MASTERY_THRESHOLD_PERCENT)
        assertTrue(oneOfThree < ItalianCurriculum.MASTERY_THRESHOLD_PERCENT)
    }

    @Test
    fun onlyTheFirstLessonIsUnlockedInitially() {
        val lessons = ItalianCurriculum.lessons
        val empty = emptyMap<String, ItalianCourseProgress>()
        assertTrue(ItalianCurriculum.isUnlocked(lessons.first().id, empty))
        lessons.drop(1).forEach { lesson ->
            assertFalse("Unexpectedly unlocked: ${lesson.id}", ItalianCurriculum.isUnlocked(lesson.id, empty))
        }
    }

    @Test
    fun masteringLessonsUnlocksTheNextLessonInSequence() {
        val lessons = ItalianCurriculum.lessons
        assertTrue("At least two lessons are required to test progression", lessons.size >= 2)
        val first = lessons[0]
        val second = lessons[1]
        val firstMastered = mapOf(first.id to ItalianCourseProgress(first.id, attempts = 1, bestScore = 100, mastered = true))

        assertTrue(ItalianCurriculum.isUnlocked(second.id, firstMastered))
        if (lessons.size > 2) {
            assertFalse(ItalianCurriculum.isUnlocked(lessons[2].id, firstMastered))
            val firstTwoMastered = firstMastered +
                (second.id to ItalianCourseProgress(second.id, attempts = 1, bestScore = 100, mastered = true))
            assertTrue(ItalianCurriculum.isUnlocked(lessons[2].id, firstTwoMastered))
        }
    }

    @Test
    fun progressPercentIsCalculatedFromTheCurrentLessonCollection() {
        val lessons = ItalianCurriculum.lessons
        assertTrue("At least one lesson is required", lessons.isNotEmpty())
        val masteredCount = minOf(2, lessons.size)
        val progress = lessons.take(masteredCount).associate { lesson ->
            lesson.id to ItalianCourseProgress(lesson.id, mastered = true)
        }
        val expected = (masteredCount * 100) / lessons.size
        assertEquals(expected, ItalianCurriculum.progressPercent(progress))
    }

    @Test
    fun laterLessonCannotUnlockWhenAnEarlierPrerequisiteIsMissing() {
        val lessons = ItalianCurriculum.lessons
        if (lessons.size < 3) return

        val inconsistent = mapOf(
            lessons[0].id to ItalianCourseProgress(lessons[0].id, mastered = false),
            lessons[1].id to ItalianCourseProgress(lessons[1].id, mastered = true),
            lessons[2].id to ItalianCourseProgress(lessons[2].id, mastered = true)
        )
        assertFalse(ItalianCurriculum.isUnlocked(lessons[2].id, inconsistent))
    }

    @Test
    fun laterMasteryCannotCountPastAnUnmasteredPrerequisite() {
        val lessons = ItalianCurriculum.lessons
        if (lessons.size < 3) return
        val inconsistent = mapOf(
            lessons[0].id to ItalianCourseProgress(lessons[0].id, mastered = true),
            lessons[2].id to ItalianCourseProgress(lessons[2].id, mastered = true)
        )
        assertFalse(ItalianCurriculum.hasConsistentMasteryProgress(inconsistent))
        assertEquals(1, ItalianCurriculum.masteredPrefixLength(inconsistent))
        assertEquals(100 / lessons.size, ItalianCurriculum.progressPercent(inconsistent))
    }

    @Test
    fun currentLessonAdvancesToTheFirstUnlockedUnmasteredLesson() {
        val lessons = ItalianCurriculum.lessons
        assertTrue(lessons.isNotEmpty())
        assertEquals(lessons.first().id, ItalianCurriculum.currentLesson(emptyMap())?.id)

        val first = lessons.first()
        val progress = mapOf(first.id to ItalianCourseProgress(first.id, mastered = true))
        assertEquals(lessons.getOrNull(1)?.id, ItalianCurriculum.currentLesson(progress)?.id)
    }
}
