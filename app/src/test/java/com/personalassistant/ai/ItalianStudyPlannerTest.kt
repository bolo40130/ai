package com.personalassistant.ai
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ItalianStudyPlannerTest {
    @Test fun createsFourTasksThatExactlyMatchTheSelectedDailyTarget() {
        val now=1_798_000_000_000L
        listOf(10,20,30).forEach { target ->
            val tasks=ItalianStudyPlanner.tasks(target,3,1,now)
            assertEquals(4,tasks.size); assertEquals(target,tasks.sumOf { it.minutes })
            assertEquals(setOf("vocabulary","shadowing","grammar","roleplay"),tasks.map { it.id }.toSet())
        }
    }
    @Test fun dailyExpressionTaskIsTextOnlyAndIgnoresLegacyPronunciationScores() {
        val now=1_798_000_000_000L
        val formerlyWeak=ItalianStudyPlanner.tasks(20,7,4,now)
        val healthy=ItalianStudyPlanner.tasks(20,0,0,now)
        assertTrue(formerlyWeak[0].title.contains("复习到期词汇"))
        assertTrue(formerlyWeak[1].title.contains("日常表达"))
        assertTrue(formerlyWeak[1].description.contains("无需录音"))
        assertTrue(formerlyWeak[1].starterPrompt.contains("写 2–3 个简单句子"))
        assertTrue(formerlyWeak[2].title.contains("纠错"))
        assertTrue(healthy[0].title.contains("积累"))
        assertEquals(formerlyWeak[1].title,healthy[1].title)
        assertEquals(formerlyWeak[1].starterPrompt,healthy[1].starterPrompt)
    }
    @Test fun streakRemainsActiveThroughTodayButResetsAfterAMissedDay() {
        val now=1_798_000_000_000L
        val yesterday=ItalianStudyPlanner.previousDateKey(now)
        val today=ItalianStudyPlanner.dateKey(now)
        val calendar=Calendar.getInstance().apply { timeInMillis=now; add(Calendar.DAY_OF_YEAR,-2) }
        val twoDaysAgo=ItalianStudyPlanner.dateKey(calendar.timeInMillis)
        assertEquals(6,ItalianStudyPlanner.effectiveStreakDays(6,today,now))
        assertEquals(6,ItalianStudyPlanner.effectiveStreakDays(6,yesterday,now))
        assertEquals(0,ItalianStudyPlanner.effectiveStreakDays(6,twoDaysAgo,now))
        assertEquals(0,ItalianStudyPlanner.effectiveStreakDays(6,"",now))
    }

    @Test fun dailyTaskPromptsFollowSelectedCefrLevelWithoutChangingTaskProgress() {
        val base = ItalianStudyPlanner.tasks(20, 2, 1, 1_798_000_000_000L)
        val a1 = ItalianStudyPlanner.withLearnerLevel(
            ItalianStudyPlanState(20, "2026-12-09", setOf("vocabulary"), 2, 4, base), "A1"
        )
        val b2 = ItalianStudyPlanner.withLearnerLevel(
            ItalianStudyPlanState(20, "2026-12-09", setOf("vocabulary"), 2, 4, base), "b2"
        )
        assertTrue(a1.tasks.first { it.id == "roleplay" }.starterPrompt.contains("A1 入门"))
        assertTrue(b2.tasks.first { it.id == "roleplay" }.starterPrompt.contains("B2 中高级"))
        assertTrue(b2.tasks.first { it.id == "grammar" }.starterPrompt.contains("不要默认我是 A1 初学者"))
        assertTrue(b2.tasks.first { it.id == "vocabulary" }.starterPrompt.contains("符合该等级"))
        assertEquals(a1.completedTaskIds, b2.completedTaskIds)
        assertEquals(base.map { it.id }, b2.tasks.map { it.id })
        assertEquals(base.map { it.minutes }, b2.tasks.map { it.minutes })
    }

    @Test fun dailyGoalIsBoundedAndDatesAdvanceWithoutAccumulatedMissedTasks() {
        assertEquals(10,ItalianStudyPlanner.normalizeDailyMinutes(5))
        assertEquals(20,ItalianStudyPlanner.normalizeDailyMinutes(20))
        assertEquals(30,ItalianStudyPlanner.normalizeDailyMinutes(60))
        val now=1_798_000_000_000L
        val next=Calendar.getInstance().apply { timeInMillis=now; add(Calendar.DAY_OF_YEAR,1) }.timeInMillis
        assertTrue(ItalianStudyPlanner.dateKey(now)!=ItalianStudyPlanner.dateKey(next))
    }
    @Test fun curriculumLinkedTasksPreserveEverySelectedLearnerLevel() {
        val base = ItalianStudyPlanner.tasks(20, 2, 1, 1_798_000_000_000L)
        val lesson = ItalianCurriculum.lessons.first()
        val plan = ItalianStudyPlanState(20, "2026-12-09", emptySet(), 0, 0, base)
        val labels = mapOf(
            "A1" to "A1 入门",
            "A2" to "A2 初级",
            "B1" to "B1 中级",
            "B2" to "B2 中高级"
        )

        labels.forEach { (level, label) ->
            val linked = ItalianStudyPlanner.withCurriculumLesson(plan, lesson, level)
            linked.tasks.forEach { task ->
                assertTrue("${task.id} must retain the selected $level difficulty",
                    task.starterPrompt.contains(label))
                assertTrue("${task.id} must remain linked to the active lesson",
                    task.starterPrompt.contains(lesson.title))
            }
            assertTrue(linked.tasks.first { it.id == "vocabulary" }.starterPrompt.contains("重点词汇"))
            assertTrue(linked.tasks.first { it.id == "shadowing" }.starterPrompt.contains(lesson.patterns.first()))
            assertTrue(linked.tasks.first { it.id == "grammar" }.starterPrompt.contains(lesson.grammarFocus))
            assertTrue(linked.tasks.first { it.id == "roleplay" }.starterPrompt.contains(lesson.theme))
            assertTrue("Pattern lines should be separated by real line breaks",
                linked.tasks.first { it.id == "shadowing" }.starterPrompt.contains("\n"))
            assertEquals(plan.completedTaskIds, linked.completedTaskIds)
            assertEquals(plan.tasks.map { it.minutes }, linked.tasks.map { it.minutes })
        }
    }

    @Test fun dailyTasksFollowTheNextUnlockedCourseLesson() {
        val base = ItalianStudyPlanner.tasks(20, 2, 1, 1_798_000_000_000L)
        val lesson = ItalianCurriculum.lessons.first()
        val basePlan = ItalianStudyPlanState(20, "2026-12-09", emptySet(), 0, 0, base)
        val linked = ItalianStudyPlanner.withCurriculumLesson(basePlan, lesson)
        assertTrue(linked.tasks.first { it.id == "vocabulary" }.starterPrompt.contains(lesson.title))
        assertTrue(linked.tasks.first { it.id == "shadowing" }.starterPrompt.contains(lesson.patterns.first()))
        assertTrue(linked.tasks.first { it.id == "grammar" }.starterPrompt.contains(lesson.grammarFocus))
        assertTrue(linked.tasks.first { it.id == "roleplay" }.starterPrompt.contains(lesson.theme))
        assertEquals(base.map { it.id }, linked.tasks.map { it.id })
        assertEquals(base.map { it.minutes }, linked.tasks.map { it.minutes })
    }

}