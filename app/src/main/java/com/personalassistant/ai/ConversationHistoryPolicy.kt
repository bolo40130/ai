package com.personalassistant.ai

/**
 * Returns only completed/prior conversation context for a request whose current user
 * message is supplied separately to the model. Remove only the final matching user turn;
 * earlier identical messages are legitimate conversation history.
 */
internal fun conversationHistoryBeforeCurrentTurn(
    messages: List<LocalMemoryStore.Message>,
    currentUserMessage: String
): List<LocalMemoryStore.Message> {
    val last = messages.lastOrNull()
    return if (
        currentUserMessage.isNotBlank() &&
        last?.role == "user" &&
        last.content.isNotBlank() &&
        (
            last.content == currentUserMessage ||
                (last.content.length == 3000 && currentUserMessage.startsWith(last.content))
            )
    ) {
        messages.dropLast(1)
    } else {
        messages
    }
}
