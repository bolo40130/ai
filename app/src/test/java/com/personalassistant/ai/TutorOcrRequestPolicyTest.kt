package com.personalassistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorOcrRequestPolicyTest {
    private fun image() = PreparedTutorImage("image/jpeg", byteArrayOf(1, 2, 3), 10, 10)

    @Test
    fun currentImageRequestCanPublish() {
        val requested = image()
        assertTrue(TutorOcrRequestPolicy.mayPublish(requested, requested, requested, false))
    }

    @Test
    fun staleRequestCannotPublishAfterImageReplacement() {
        val requested = image()
        val replacement = image()
        assertFalse(TutorOcrRequestPolicy.mayPublish(requested, replacement, replacement, false))
    }

    @Test
    fun removedImageCannotPublish() {
        val requested = image()
        assertFalse(TutorOcrRequestPolicy.mayPublish(requested, requested, null, false))
    }

    @Test
    fun backgroundCompletionStillOwnsCurrentRequestForSafeResultStorage() {
        val requested = image()
        assertTrue(TutorOcrRequestPolicy.ownsRequest(requested, requested, requested, false))
        assertFalse(TutorOcrRequestPolicy.mayPublish(requested, requested, requested, false, false))
    }

    @Test
    fun stoppedActivityCannotPublish() {
        val requested = image()
        assertFalse(TutorOcrRequestPolicy.mayPublish(requested, requested, requested, false, false))
    }

    @Test
    fun destroyedActivityCannotPublish() {
        val requested = image()
        assertFalse(TutorOcrRequestPolicy.mayPublish(requested, requested, requested, true))
    }

    @Test
    fun supersededActiveRequestCannotPublishEvenWhileImageRemainsSelected() {
        val requested = image()
        val newerRequest = image()
        assertFalse(
            TutorOcrRequestPolicy.ownsRequest(
                requestedImage = requested,
                activeRequestImage = newerRequest,
                pendingImage = requested,
                activityDestroyed = false
            )
        )
    }

    @Test
    fun requestCannotPublishWhenItsActiveRequestSlotWasCleared() {
        val requested = image()
        assertFalse(
            TutorOcrRequestPolicy.ownsRequest(
                requestedImage = requested,
                activeRequestImage = null,
                pendingImage = requested,
                activityDestroyed = false
            )
        )
    }
}
