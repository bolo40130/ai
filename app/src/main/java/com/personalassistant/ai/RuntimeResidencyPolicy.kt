package com.personalassistant.ai

/**
 * Selects model residency from a live memory/thermal snapshot.
 *
 * Chat and TTS are the preferred foreground pair. When there is not enough
 * headroom for all three inference runtimes, Whisper is evicted first; chat is
 * not sacrificed merely to load TTS. Starting ASR may still evict TTS under
 * measured memory or thermal pressure.
 */
internal object RuntimeResidencyPolicy {
    enum class Runtime { CHAT, TTS, ASR }
    enum class Target { CHAT, TTS, ASR, SPEAKER_ENCODER }

    /** Chat-model initialization is foreground work; never start it from a stale queued grant. */
    fun mayContinueChatLoad(activityDestroyed: Boolean, activityForeground: Boolean): Boolean =
        !activityDestroyed && activityForeground

    /** Stop TTS preparation when its load request loses foreground ownership. */
    fun mayContinueTtsPreparation(activityDestroyed: Boolean, activityForeground: Boolean): Boolean =
        !activityDestroyed && activityForeground

    /** Stop ASR preparation when its capture request is cancelled or the Activity backgrounds. */
    fun mayContinueAsrPreparation(
        activityDestroyed: Boolean,
        activityForeground: Boolean,
        asrCancelled: Boolean
    ): Boolean = !activityDestroyed && activityForeground && !asrCancelled

    /** Speaker preparation may evict peer models only while the Activity is foregrounded. */
    fun mayContinueSpeakerPreparation(activityDestroyed: Boolean, activityForeground: Boolean): Boolean =
        !activityDestroyed && activityForeground

    fun evictionsFor(target: Target, snapshot: ModelDeviceSnapshot): List<Runtime> = when (target) {
        Target.CHAT, Target.ASR -> {
            if (snapshot.ttsResident && !ModelPerformanceAdvisor.canKeepChatAndAsrResident(snapshot)) {
                listOf(Runtime.TTS)
            } else {
                emptyList()
            }
        }
        Target.TTS -> {
            if (ModelPerformanceAdvisor.canProbeTts(snapshot)) {
                emptyList()
            } else {
                // Preserve the interactive chat runtime; release Whisper first.
                // If chat + TTS still lack the required load headroom, the TTS
                // preflight fails without unloading chat.
                if (snapshot.asrResident) listOf(Runtime.ASR) else emptyList()
            }
        }
        Target.SPEAKER_ENCODER -> listOf(Runtime.CHAT, Runtime.TTS, Runtime.ASR)
    }

    /**
     * Re-check after any initial TTS eviction. The remaining chat/Whisper pair
     * is retained only when current memory and thermal headroom allow it.
     */
    fun memoryPressureEvictionsFor(target: Target, snapshot: ModelDeviceSnapshot): List<Runtime> {
        if (target != Target.CHAT && target != Target.ASR) return emptyList()
        if (ModelPerformanceAdvisor.canKeepChatAndAsrResident(snapshot)) return emptyList()
        return when (target) {
            Target.CHAT -> listOf(Runtime.ASR)
            Target.ASR -> listOf(Runtime.CHAT)
            else -> emptyList()
        }
    }
}
