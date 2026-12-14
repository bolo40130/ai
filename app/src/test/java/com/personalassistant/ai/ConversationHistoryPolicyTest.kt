package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class ConversationHistoryPolicyTest {
    @Test
    fun excludesOnlyCurrentUserTurnFromHistory() {
        val messages = listOf(
            LocalMemoryStore.Message("user", "Ciao"),
            LocalMemoryStore.Message("assistant", "你好"),
            LocalMemoryStore.Message("user", "Come stai?")
        )

        val prior = conversationHistoryBeforeCurrentTurn(messages, "Come stai?")

        assertEquals(messages.take(2), prior)
    }

    @Test
    fun preservesEarlierIdenticalUserMessages() {
        val messages = listOf(
            LocalMemoryStore.Message("user", "Ciao"),
            LocalMemoryStore.Message("assistant", "你好"),
            LocalMemoryStore.Message("user", "Ciao")
        )

        val prior = conversationHistoryBeforeCurrentTurn(messages, "Ciao")

        assertEquals(messages.take(2), prior)
    }

    @Test
    fun keepsHistoryWhenLastMessageDoesNotMatchCurrentRequest() {
        val messages = listOf(
            LocalMemoryStore.Message("user", "Ciao"),
            LocalMemoryStore.Message("assistant", "你好")
        )

        assertEquals(messages, conversationHistoryBeforeCurrentTurn(messages, "Come stai?"))
    }

    @Test
    fun preservesShortEarlierMessageThatIsPrefixOfCurrentMessage() {
        val messages = listOf(
            LocalMemoryStore.Message("user", "Ciao"),
            LocalMemoryStore.Message("assistant", "你好"),
            LocalMemoryStore.Message("user", "Ciao, come stai?")
        )

        assertEquals(
            messages.take(2),
            conversationHistoryBeforeCurrentTurn(messages, "Ciao, come stai?")
        )
    }

    @Test
    fun excludesTruncatedStoredCurrentTurn() {
        val messages = listOf(
            LocalMemoryStore.Message("user", "这是一条超过存储上限后保留的前缀")
        )

        assertEquals(
            emptyList<LocalMemoryStore.Message>(),
            conversationHistoryBeforeCurrentTurn(
                messages,
                "这是一条超过存储上限后保留的前缀以及未存储的后续内容"
            )
        )
    }

    @Test
    fun blankCurrentRequestDoesNotRemoveHistory() {
        val messages = listOf(LocalMemoryStore.Message("user", "Ciao"))

        assertEquals(messages, conversationHistoryBeforeCurrentTurn(messages, " "))
    }
}
