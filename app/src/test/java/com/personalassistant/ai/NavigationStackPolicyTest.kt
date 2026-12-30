package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavigationStackPolicyTest {

    @Test
    fun openingSamePageTwiceDoesNotLeaveDuplicateResidualEntry() {
        val stack = NavigationStackPolicy()
        stack.open("category/voice")
        stack.open("category/voice")
        assertEquals(1, stack.depth)
        assertEquals("category/voice", stack.current)
    }

    @Test
    fun backPopsExactlyOneLevelAndReturnsPreviousDestination() {
        val stack = NavigationStackPolicy()
        stack.open("home")
        stack.open("category/voice")
        stack.open("feature/encoder")

        assertEquals("category/voice", stack.back())
        assertEquals("category/voice", stack.current)

        assertEquals("home", stack.back())
        assertEquals("home", stack.current)

        assertEquals(null, stack.back())
        assertNull(stack.current)
    }

    @Test
    fun backOnEmptyStackReturnsNullSoCallerUsesDefaultBackHandling() {
        val stack = NavigationStackPolicy()
        assertNull(stack.back())
        assertEquals(0, stack.depth)
    }

    @Test
    fun resetClearsCategoryAndFeatureEntriesAboveHome() {
        val stack = NavigationStackPolicy()
        stack.open("home")
        stack.open("category/ai")
        stack.open("feature/model")
        stack.reset("home")
        assertEquals(1, stack.depth)
        assertEquals("home", stack.current)
    }

    @Test
    fun reOpeningAnExistingKeyMovesItToTopWithoutDuplicatingHistory() {
        val stack = NavigationStackPolicy()
        stack.open("home")
        stack.open("category/voice")
        stack.open("feature/encoder")
        stack.open("category/voice")

        assertEquals(3, stack.depth)
        assertEquals("category/voice", stack.current)
        assertEquals("feature/encoder", stack.back())
    }

    @Test(expected = IllegalArgumentException::class)
    fun blankKeyIsRejected() {
        NavigationStackPolicy().open("   ")
    }
}
