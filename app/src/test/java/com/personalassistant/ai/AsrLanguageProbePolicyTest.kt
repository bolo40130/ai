package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrLanguageProbePolicyTest {
    @Test
    fun italianPhrasePassesWhenAllRequiredWordsAreRecognized() {
        val result = AsrLanguageProbePolicy.evaluate("it", "Buongiorno! Oggi vado al supermercato dopo il lavoro.")
        assertTrue(result.passed)
        assertTrue(result.missingTerms.isEmpty())
    }

    @Test
    fun italianPhraseFailsWhenARequiredWordIsMissing() {
        val result = AsrLanguageProbePolicy.evaluate("it", "Buongiorno, oggi vado al supermercato.")
        assertFalse(result.passed)
        assertEquals(listOf("lavoro"), result.missingTerms)
    }

    @Test
    fun chinesePhrasePassesWhenAllRequiredTermsAreRecognized() {
        val result = AsrLanguageProbePolicy.evaluate("zh", "你好，我今天下班后要去超市。")
        assertTrue(result.passed)
        assertTrue(result.missingTerms.isEmpty())
    }

    @Test
    fun emptyOrUnrelatedTranscriptCannotPass() {
        assertFalse(AsrLanguageProbePolicy.evaluate("it", "").passed)
        val result = AsrLanguageProbePolicy.evaluate("zh", "你好，今天天气不错。")
        assertFalse(result.passed)
        assertEquals(listOf("下班", "超市"), result.missingTerms)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsupportedLanguageIsRejected() {
        AsrLanguageProbePolicy.evaluate("en", "hello")
    }
}
