package com.personalassistant.ai

/**
 * Guards asynchronous OCR completion against image replacement, removal, and
 * Activity teardown. Identity is intentional: two images with identical bytes
 * are still separate user requests.
 */
internal object TutorOcrRequestPolicy {
    fun ownsRequest(
        requestedImage: PreparedTutorImage,
        activeRequestImage: PreparedTutorImage?,
        pendingImage: PreparedTutorImage?,
        activityDestroyed: Boolean
    ): Boolean = !activityDestroyed &&
        activeRequestImage === requestedImage &&
        pendingImage === requestedImage

    fun mayPublish(
        requestedImage: PreparedTutorImage,
        activeRequestImage: PreparedTutorImage?,
        pendingImage: PreparedTutorImage?,
        activityDestroyed: Boolean,
        activityForeground: Boolean = true
    ): Boolean = activityForeground &&
        ownsRequest(requestedImage, activeRequestImage, pendingImage, activityDestroyed)
}
