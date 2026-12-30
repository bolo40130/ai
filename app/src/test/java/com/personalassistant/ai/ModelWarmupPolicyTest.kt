package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelWarmupPolicyTest {

    @Test
    fun backgroundWarmupRequiresForegroundCoolMemoryHeadroom() {
        assertTrue(
            ModelWarmupPolicy.mayBackgroundWarmup(
                activityDestroyed = false, activityForeground = true,
                lowMemory = false, thermalStatus = ModelPerformanceAdvisor.THERMAL_NONE
            )
        )
        assertFalse(
            ModelWarmupPolicy.mayBackgroundWarmup(
                activityDestroyed = true, activityForeground = false,
                lowMemory = false, thermalStatus = ModelPerformanceAdvisor.THERMAL_NONE
            )
        )
        assertFalse(
            ModelWarmupPolicy.mayBackgroundWarmup(
                activityDestroyed = false, activityForeground = false,
                lowMemory = false, thermalStatus = ModelPerformanceAdvisor.THERMAL_NONE
            )
        )
        assertFalse(
            ModelWarmupPolicy.mayBackgroundWarmup(
                activityDestroyed = false, activityForeground = true,
                lowMemory = true, thermalStatus = ModelPerformanceAdvisor.THERMAL_NONE
            )
        )
        assertFalse(
            ModelWarmupPolicy.mayBackgroundWarmup(
                activityDestroyed = false, activityForeground = true,
                lowMemory = false, thermalStatus = ModelPerformanceAdvisor.THERMAL_MODERATE
            )
        )
    }

    @Test
    fun conversationIsReusedOnlyWhenResidentUsableAndSettingsUnchanged() {
        assertTrue(
            ModelWarmupPolicy.shouldReuseConversation(
                engineResident = true, conversationUsable = true,
                modeUnchanged = true, focusUnchanged = true, levelUnchanged = true
            )
        )
        assertFalse(
            ModelWarmupPolicy.shouldReuseConversation(
                engineResident = false, conversationUsable = true,
                modeUnchanged = true, focusUnchanged = true, levelUnchanged = true
            )
        )
        assertFalse(
            ModelWarmupPolicy.shouldReuseConversation(
                engineResident = true, conversationUsable = false,
                modeUnchanged = true, focusUnchanged = true, levelUnchanged = true
            )
        )
        assertFalse(
            ModelWarmupPolicy.shouldReuseConversation(
                engineResident = true, conversationUsable = true,
                modeUnchanged = true, focusUnchanged = false, levelUnchanged = true
            )
        )
    }

    @Test
    fun validationModeSkipsFullHashOnlyForVerifiedUnchangedFiles() {
        assertEquals(
            ModelWarmupPolicy.CheckMode.FULL_SHA256,
            ModelWarmupPolicy.validationMode(markerVerified = false, fileChanged = false, versionChanged = true)
        )
        assertEquals(
            ModelWarmupPolicy.CheckMode.FULL_SHA256,
            ModelWarmupPolicy.validationMode(markerVerified = false, fileChanged = true, versionChanged = false)
        )
        assertEquals(
            ModelWarmupPolicy.CheckMode.EXISTS_AND_SIZE,
            ModelWarmupPolicy.validationMode(markerVerified = true, fileChanged = false, versionChanged = false)
        )
        assertEquals(
            ModelWarmupPolicy.CheckMode.FULL_SHA256,
            ModelWarmupPolicy.validationMode(markerVerified = false, fileChanged = false, versionChanged = false)
        )
    }
}
