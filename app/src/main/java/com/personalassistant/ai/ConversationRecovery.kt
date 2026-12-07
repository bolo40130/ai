package com.personalassistant.ai

/**
 * Serial-worker-only conversation replacement gate.
 *
 * Callers must hold the engine lifecycle lock while reading the close/current flags
 * and while invoking this helper. The helper keeps the safety-critical order explicit:
 * never close or recreate a session after teardown starts, and never replace a session
 * that is no longer the active conversation.
 */
internal object ConversationRecovery {
    fun <T> replaceIfCurrent(
        closeRequested: Boolean,
        isCurrentConversation: Boolean,
        closeCurrent: () -> Unit,
        createReplacement: () -> T,
        publishReplacement: (T) -> Unit
    ): Boolean {
        if (closeRequested || !isCurrentConversation) return false
        closeCurrent()
        val replacement = createReplacement()
        publishReplacement(replacement)
        return true
    }
}
