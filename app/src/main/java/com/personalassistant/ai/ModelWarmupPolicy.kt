package com.personalassistant.ai

/**
 * Stage 1 residency, warmup, validation and conversation-reuse decisions.
 *
 * The policy stays Android-free so the rules can be unit tested without an
 * Activity or native engine. Heavyweight acquisition still goes through the
 * existing work gate; this object only decides whether a load or reuse may
 * proceed.
 */
internal object ModelWarmupPolicy {

    /** Integrity check mode for a model file on a later launch. */
    enum class CheckMode {
        /** Read and hash the whole file against the pinned SHA-256. */
        FULL_SHA256,

        /** Marker already valid: check existence and size only, skip full hashing. */
        EXISTS_AND_SIZE,

        /** Cached metadata needs no file check on this path. */
        SKIP
    }

    /** Recent-history character budget sent to the model per turn. */
    const val MAX_HISTORY_CHARS = 1_200

    /** Saved-fact character budget kept ahead of history in the context. */
    const val MAX_FACT_CHARS = 600

    /**
     * Background warmup may run only while the app is foregrounded, memory is
     * not under pressure and the device is cool. A backgrounded or destroyed
     * Activity must not start a native model load.
     */
    fun mayBackgroundWarmup(
        activityDestroyed: Boolean,
        activityForeground: Boolean,
        lowMemory: Boolean,
        thermalStatus: Int
    ): Boolean {
        if (activityDestroyed || !activityForeground || lowMemory) return false
        return thermalStatus < 0 || thermalStatus <= ModelPerformanceAdvisor.THERMAL_LIGHT
    }

    /**
     * Reuse the existing Conversation when the engine is resident, the session
     * is still usable, and learning mode, focus topic and level are unchanged.
     * Any change or a poisoned conversation requires a fresh Conversation.
     */
    fun shouldReuseConversation(
        engineResident: Boolean,
        conversationUsable: Boolean,
        modeUnchanged: Boolean,
        focusUnchanged: Boolean,
        levelUnchanged: Boolean
    ): Boolean = engineResident && conversationUsable &&
        modeUnchanged && focusUnchanged && levelUnchanged

    /**
     * Full SHA-256 runs after download, on a version change or when the file
     * changed; a previously verified, unchanged file only needs existence and
     * size checks on later launches.
     */
    fun validationMode(
        markerVerified: Boolean,
        fileChanged: Boolean,
        versionChanged: Boolean
    ): CheckMode {
        if (versionChanged || fileChanged) return CheckMode.FULL_SHA256
        if (markerVerified) return CheckMode.EXISTS_AND_SIZE
        return CheckMode.FULL_SHA256
    }
}
