package com.personalassistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationPrepPolicyTest {
    @Test
    fun readyDataPrepMayOverlapRemainingAsr() {
        listOf(
            ConversationPrepPolicy.PrepStep.MEMORY_CONTEXT_READ,
            ConversationPrepPolicy.PrepStep.LEVEL_TOPIC_POLICY,
            ConversationPrepPolicy.PrepStep.UI_STATE_FLAGS,
            ConversationPrepPolicy.PrepStep.LEASE_AND_CANCEL_FLAGS,
            ConversationPrepPolicy.PrepStep.READY_DATA_SNAPSHOT
        ).forEach { step ->
            assertTrue("$step may parallelize", ConversationPrepPolicy.mayParallelizeWithAsr(step))
        }
    }

    @Test
    fun transcriptDependentStepsRemainBlockedUntilAsrFinishes() {
        listOf(
            ConversationPrepPolicy.PrepStep.PROMPT_ASSEMBLY,
            ConversationPrepPolicy.PrepStep.MODEL_STREAM_SEND,
            ConversationPrepPolicy.PrepStep.VOCABULARY_CAPTURE
        ).forEach { step ->
            assertFalse("$step must wait", ConversationPrepPolicy.mayParallelizeWithAsr(step))
        }
    }

    @Test
    fun transcriptDependentListContainsEveryBlockingStep() {
        val blocked = ConversationPrepPolicy.transcriptDependentSteps()
        assertTrue(blocked.contains(ConversationPrepPolicy.PrepStep.PROMPT_ASSEMBLY))
        assertTrue(blocked.contains(ConversationPrepPolicy.PrepStep.MODEL_STREAM_SEND))
        assertTrue(blocked.contains(ConversationPrepPolicy.PrepStep.VOCABULARY_CAPTURE))
        assertTrue(blocked.none { ConversationPrepPolicy.mayParallelizeWithAsr(it) })
    }
}
