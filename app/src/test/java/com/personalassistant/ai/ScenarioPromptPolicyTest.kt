package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScenarioPromptPolicyTest {

    @Test
    fun outlineInjectedOnlyForEnabledRestaurantLearningTopic() {
        assertTrue(ScenarioPromptPolicy.shouldInjectFlowOutline(true, RestaurantScenarioPack.TOPIC))
        assertFalse(ScenarioPromptPolicy.shouldInjectFlowOutline(false, RestaurantScenarioPack.TOPIC))
        assertFalse(ScenarioPromptPolicy.shouldInjectFlowOutline(true, "日常生活"))
    }

    @Test
    fun fullPackIsNeverInjectedPerTurn() {
        assertFalse(ScenarioPromptPolicy.fullPackInjectedPerTurn())
    }

    @Test
    fun outlineContainsStageLabelsOnlyWithoutPhrasesOrWordLists() {
        val labels = ScenarioPromptPolicy.outlineStageLabels()
        assertEquals(RestaurantScenarioPack.stages.size, labels.size)
        val outline = ScenarioPromptPolicy.boundedOutline()
        assertTrue(outline.length <= ScenarioPromptPolicy.MAX_OUTLINE_CHARS)
        assertTrue(outline.contains(" → "))
        assertFalse(outline.contains("Buonasera"))
        assertFalse(outline.contains("nigiri"))
        assertFalse(outline.contains("Anki"))
    }

    @Test
    fun historyBudgetSubtractsFactsAndClampsToZero() {
        assertEquals(600, ScenarioPromptPolicy.historyBudget(600, 1_200))
        assertEquals(300, ScenarioPromptPolicy.historyBudget(900, 1_200))
        assertEquals(0, ScenarioPromptPolicy.historyBudget(1_500, 1_200))
    }
}
