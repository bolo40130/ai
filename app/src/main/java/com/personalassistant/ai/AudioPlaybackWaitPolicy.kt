package com.personalassistant.ai

/**
 * Pure policy for waiting on queued PCM playback.
 *
 * The stream epoch changes whenever the user presses Stop. AudioTrack may also
 * leave PLAYSTATE_PLAYING or reset its playback head during pause/flush/stop.
 * Any of those conditions must release the waiting worker.
 */
internal object AudioPlaybackWaitPolicy {
    fun shouldWait(
        playbackEpoch: Long,
        currentEpoch: Long,
        isPlaying: Boolean,
        playbackHeadPosition: Long,
        targetHeadPosition: Long
    ): Boolean =
        playbackEpoch == currentEpoch &&
            isPlaying &&
            playbackHeadPosition < targetHeadPosition

    /** True when this request was not cancelled but AudioTrack stopped before all PCM played. */
    fun stoppedBeforeTarget(
        playbackEpoch: Long,
        currentEpoch: Long,
        playbackHeadPosition: Long,
        targetHeadPosition: Long
    ): Boolean =
        playbackEpoch == currentEpoch && playbackHeadPosition < targetHeadPosition

    /** True when the wait deadline expired while this epoch still has audible PCM queued. */
    fun shouldStopAfterDeadline(
        deadlineReached: Boolean,
        playbackEpoch: Long,
        currentEpoch: Long,
        isPlaying: Boolean,
        playbackHeadPosition: Long,
        targetHeadPosition: Long
    ): Boolean = deadlineReached && shouldWait(
        playbackEpoch,
        currentEpoch,
        isPlaying,
        playbackHeadPosition,
        targetHeadPosition
    )
}

/** Prevent a backgrounded or explicitly cancelled ASR capture from reaching JNI. */
internal object AsrInferenceGate {
    fun shouldEnqueue(
        activityDestroyed: Boolean,
        activityForeground: Boolean,
        cancelled: Boolean
    ): Boolean = !activityDestroyed && activityForeground && !cancelled
}
