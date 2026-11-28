package com.personalassistant.ai

import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryContextComposerTest {
    @Test
    fun contextNeverExceedsConfiguredCharacterBudget() {
        val history = "相关历史对话：\n" + "用户：这是较早的对话内容。".repeat(100)
        val result = MemoryContextComposer.compose("长期事实：用户正在学习意大利语。", history, 240)
        assertTrue(result.length <= 240)
    }

    @Test
    fun explicitFactsTakePriorityAndHistoryKeepsItsMostRecentTail() {
        val facts = "长期事实：用户正在学习意大利语。"
        val history = "相关历史对话：\n" + "旧对话内容。".repeat(40) + "最新一条"
        val result = MemoryContextComposer.compose(facts, history, 100)
        assertTrue(result.startsWith(facts))
        assertTrue(result.length <= 100)
        assertTrue(result.contains("最新一条"))
    }

    @Test
    fun zeroBudgetReturnsEmptyContext() {
        assertTrue(MemoryContextComposer.compose("事实", "历史", 0).isEmpty())
    }
}
