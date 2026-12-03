package com.personalassistant.ai
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ItalianStudyPlannerTest {
    @Test fun createsFourTasksThatExactlyMatchTheSelectedDailyTarget() {
        val now=1_798_000_000_000L
        listOf(10,20,30).forEach { target ->
            val tasks=ItalianStudyPlanner.tasks(target,3,60,2,1,now)
            assertEquals(4,tasks.size); assertEquals(target,tasks.sumOf { it.minutes })
            assertEquals(setOf("vocabulary","shadowing","grammar","roleplay"),tasks.map { it.id }.toSet())
        }
    }
    @Test fun dailyExpressionTaskIsTextOnlyAndIgnoresLegacyPronunciationScores() {
        val now=1_798_000_000_000L
        val formerlyWeak=ItalianStudyPlanner.tasks(20,7,12,9,4,now)
        val healthy=ItalianStudyPlanner.tasks(20,0,100,0,0,now)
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

    @Test fun dailyGoalIsBoundedAndDatesAdvanceWithoutAccumulatedMissedTasks() {
        assertEquals(10,ItalianStudyPlanner.normalizeDailyMinutes(5))
        assertEquals(20,ItalianStudyPlanner.normalizeDailyMinutes(20))
        assertEquals(30,ItalianStudyPlanner.normalizeDailyMinutes(60))
        val now=1_798_000_000_000L
        val next=Calendar.getInstance().apply { timeInMillis=now; add(Calendar.DAY_OF_YEAR,1) }.timeInMillis
        assertTrue(ItalianStudyPlanner.dateKey(now)!=ItalianStudyPlanner.dateKey(next))
    }
}