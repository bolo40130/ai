package com.personalassistant.ai

import org.junit.Assert.assertTrue
import org.junit.Test

class DeepSeekTutorClientErrorTest {
    @Test
    fun budgetExhaustionExplainsThatOfflineLearningRemainsAvailable() {
        val message = localizeDeepSeekTutorError(
            429,
            """{"error":{"code":"budget_exhausted","message":"limit reached"}}"""
        )
        assertTrue(message.contains("云端学习额度已达到当前限额"))
        assertTrue(message.contains("本地词库"))
        assertTrue(message.contains("离线语音"))
    }

    @Test
    fun ordinaryRateLimitKeepsItsOwnMessage() {
        val message = localizeDeepSeekTutorError(
            429,
            """{"error":{"code":"rate_limited","message":"slow down"}}"""
        )
        assertTrue(message.contains("请求过于频繁"))
        assertTrue(!message.contains("额度已达到当前限额"))
    }
}
