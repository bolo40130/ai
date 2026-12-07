package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationRecoveryTest {
    @Test
    fun recoveryClosesOldSessionBeforeCreatingAndPublishingReplacement() {
        val events = mutableListOf<String>()
        val replaced = ConversationRecovery.replaceIfCurrent(
            closeRequested = false,
            isCurrentConversation = true,
            closeCurrent = { events += "close-old" },
            createReplacement = { events += "create-new"; "new-session" },
            publishReplacement = { events += "publish-$it" }
        )

        assertTrue(replaced)
        assertEquals(listOf("close-old", "create-new", "publish-new-session"), events)
    }

    @Test
    fun recoveryDoesNothingOnceEngineTeardownHasStarted() {
        var touched = false
        val replaced = ConversationRecovery.replaceIfCurrent(
            closeRequested = true,
            isCurrentConversation = true,
            closeCurrent = { touched = true },
            createReplacement = { touched = true; "new-session" },
            publishReplacement = { touched = true }
        )

        assertFalse(replaced)
        assertFalse(touched)
    }

    @Test
    fun recoveryDoesNotReplaceAConversationThatIsNoLongerCurrent() {
        var touched = false
        val replaced = ConversationRecovery.replaceIfCurrent(
            closeRequested = false,
            isCurrentConversation = false,
            closeCurrent = { touched = true },
            createReplacement = { touched = true; "new-session" },
            publishReplacement = { touched = true }
        )

        assertFalse(replaced)
        assertFalse(touched)
    }

    @Test
    fun failedReplacementIsNotPublishedAndPropagatesFailure() {
        val events = mutableListOf<String>()
        val failure = IllegalStateException("native session creation failed")

        val thrown = assertThrows(IllegalStateException::class.java) {
            ConversationRecovery.replaceIfCurrent(
                closeRequested = false,
                isCurrentConversation = true,
                closeCurrent = { events += "close-old" },
                createReplacement = { events += "create-new"; throw failure },
                publishReplacement = { events += "publish-$it" }
            )
        }

        assertTrue(thrown === failure)
        assertEquals(listOf("close-old", "create-new"), events)
    }
}
