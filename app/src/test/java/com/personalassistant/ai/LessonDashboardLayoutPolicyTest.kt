package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonDashboardLayoutPolicyTest {

    @Test
    fun sectionOrderIsFixedOverviewLessonsMistakes() {
        assertEquals(
            listOf(
                LessonDashboardLayoutPolicy.SECTION_OVERVIEW,
                LessonDashboardLayoutPolicy.SECTION_LESSONS,
                LessonDashboardLayoutPolicy.SECTION_MISTAKES
            ),
            LessonDashboardLayoutPolicy.sectionOrder()
        )
    }

    @Test
    fun emptyLessonListReportsEmptyStateAndNoRows() {
        val layout = LessonDashboardLayoutPolicy.layout(emptyList(), emptyMap(), unresolvedMistakes = 3)

        assertTrue(layout.empty)
        assertTrue(layout.rows.isEmpty())
        assertEquals(LessonDashboardLayoutPolicy.sectionOrder(), layout.sectionOrder)
    }

    @Test
    fun emptyProgressLeavesFirstLessonAvailableAndTheRestLocked() {
        val lessons = ItalianCurriculum.lessons
        val layout = LessonDashboardLayoutPolicy.layout(lessons, emptyMap(), unresolvedMistakes = 0)

        assertFalse(layout.empty)
        assertFalse(layout.showMistakesSection)
        assertEquals(lessons.size, layout.rows.size)
        assertEquals(DashboardLessonBadge.AVAILABLE, layout.rows.first().badge)
        assertTrue(layout.rows.drop(1).all { it.badge == DashboardLessonBadge.LOCKED })
        assertTrue(layout.rows.drop(1).none { it.unlocked })
    }

    @Test
    fun masteredFirstLessonUnlocksSecondAndBadgesReflectState() {
        val lessons = ItalianCurriculum.lessons
        val progress = mapOf(
            lessons[0].id to ItalianCourseProgress(lessons[0].id, mastered = true)
        )

        val layout = LessonDashboardLayoutPolicy.layout(lessons, progress, unresolvedMistakes = 2)

        assertTrue(layout.showMistakesSection)
        assertEquals(DashboardLessonBadge.MASTERED, layout.rows[0].badge)
        assertTrue(layout.rows[0].mastered)
        assertEquals(DashboardLessonBadge.AVAILABLE, layout.rows[1].badge)
        assertTrue(layout.rows[1].unlocked)
        assertTrue(layout.rows.drop(2).all { it.badge == DashboardLessonBadge.LOCKED })
    }
}
