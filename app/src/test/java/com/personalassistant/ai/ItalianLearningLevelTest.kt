package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class ItalianLearningLevelTest {
    @Test fun acceptsEverySupportedCefrLevel() {
        assertEquals("A1", ItalianLearningLevel.normalize("A1"))
        assertEquals("A2", ItalianLearningLevel.normalize("A2"))
        assertEquals("B1", ItalianLearningLevel.normalize("B1"))
        assertEquals("B2", ItalianLearningLevel.normalize("B2"))
    }

    @Test fun normalizesCaseAndWhitespace() {
        assertEquals("B1", ItalianLearningLevel.normalize(" b1 "))
    }

    @Test fun invalidOrMissingLevelsFallBackToA1() {
        assertEquals("A1", ItalianLearningLevel.normalize(null))
        assertEquals("A1", ItalianLearningLevel.normalize("C1"))
        assertEquals("A1", ItalianLearningLevel.normalize(""))
    }
}
