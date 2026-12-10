package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class ItalianCourseDashboardTest {
    @Test
    fun emptyCourseHasZeroProgressAndNoAttempts() {
        val stats = ItalianCourseDashboard.calculate(emptyMap(), 0, emptyMap())
        assertEquals(0, stats.masteredLessons)
        assertEquals(ItalianCurriculum.lessons.size, stats.totalLessons)
        assertEquals(0, stats.progressPercent)
        assertEquals(0, stats.totalAttempts)
        assertEquals(0, stats.averageBestScore)
        assertEquals(0, stats.unresolvedMistakes)
        assertEquals(0, stats.completedStages)
        assertEquals(ItalianCurriculum.lessons.size * ItalianLessonStage.values().size, stats.totalStages)
    }

    @Test
    fun dashboardAggregatesOnlyKnownLessonsAndClampsStageCounts() {
        val lessons = ItalianCurriculum.lessons
        val progress = mapOf(
            lessons[0].id to ItalianCourseProgress(lessons[0].id, attempts = 2, bestScore = 100, mastered = true),
            lessons[1].id to ItalianCourseProgress(lessons[1].id, attempts = 1, bestScore = 67, mastered = false),
            "unknown-lesson" to ItalianCourseProgress("unknown-lesson", attempts = 50, bestScore = 100, mastered = true)
        )
        val stages = mapOf(
            lessons[0].id to ItalianLessonStage.values().toSet() + ItalianLessonStage.ORIENTATION
        )
        val stats = ItalianCourseDashboard.calculate(progress, 4, stages)
        assertEquals(1, stats.masteredLessons)
        assertEquals(3, stats.totalAttempts)
        assertEquals(83, stats.averageBestScore)
        assertEquals(4, stats.unresolvedMistakes)
        assertEquals(ItalianLessonStage.values().size, stats.completedStages)
    }

    @Test
    fun dashboardDoesNotCountMasteryBeyondAnUnfinishedPrerequisite() {
        val lessons = ItalianCurriculum.lessons
        if (lessons.size < 3) return
        val progress = mapOf(
            lessons[0].id to ItalianCourseProgress(lessons[0].id, mastered = true),
            lessons[2].id to ItalianCourseProgress(lessons[2].id, mastered = true)
        )
        val stats = ItalianCourseDashboard.calculate(progress, 0, emptyMap())
        assertEquals(1, stats.masteredLessons)
        assertEquals(100 / lessons.size, stats.progressPercent)
    }

    @Test
    fun averageScoreUsesOnlyLessonsWithAtLeastOneAttempt() {
        val lessons = ItalianCurriculum.lessons
        val progress = mapOf(
            lessons[0].id to ItalianCourseProgress(lessons[0].id, attempts = 1, bestScore = 80),
            lessons[1].id to ItalianCourseProgress(lessons[1].id, attempts = 0, bestScore = 100)
        )
        assertEquals(80, ItalianCourseDashboard.calculate(progress, -3, emptyMap()).averageBestScore)
        assertEquals(0, ItalianCourseDashboard.calculate(progress, -3, emptyMap()).unresolvedMistakes)
    }
}
