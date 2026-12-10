package com.personalassistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioPlaybackWaitPolicyTest {
    @Test
    fun deadlineStopsAudioWhenCurrentEpochStillHasUnplayedFrames() {
        assertTrue(
            AudioPlaybackWaitPolicy.shouldStopAfterDeadline(
                deadlineReached = true,
                playbackEpoch = 4L,
                currentEpoch = 4L,
                isPlaying = true,
                playbackHeadPosition = 12_000L,
                targetHeadPosition = 20_000L
            )
        )
    }

    @Test
    fun deadlineDoesNotStopWhenAllFramesHavePlayed() {
        assertFalse(
            AudioPlaybackWaitPolicy.shouldStopAfterDeadline(
                deadlineReached = true,
                playbackEpoch = 4L,
                currentEpoch = 4L,
                isPlaying = true,
                playbackHeadPosition = 20_000L,
                targetHeadPosition = 20_000L
            )
        )
    }

    @Test
    fun deadlineDoesNotStopWhenPlaybackWasAlreadyCancelled() {
        assertFalse(
            AudioPlaybackWaitPolicy.shouldStopAfterDeadline(
                deadlineReached = true,
                playbackEpoch = 4L,
                currentEpoch = 5L,
                isPlaying = true,
                playbackHeadPosition = 12_000L,
                targetHeadPosition = 20_000L
            )
        )
    }

    @Test
    fun deadlineDoesNotStopAnAlreadyPausedTrack() {
        assertFalse(
            AudioPlaybackWaitPolicy.shouldStopAfterDeadline(
                deadlineReached = true,
                playbackEpoch = 4L,
                currentEpoch = 4L,
                isPlaying = false,
                playbackHeadPosition = 12_000L,
                targetHeadPosition = 20_000L
            )
        )
    }

    @Test
    fun beforeDeadlineKeepsTheTrackRunning() {
        assertFalse(
            AudioPlaybackWaitPolicy.shouldStopAfterDeadline(
                deadlineReached = false,
                playbackEpoch = 4L,
                currentEpoch = 4L,
                isPlaying = true,
                playbackHeadPosition = 12_000L,
                targetHeadPosition = 20_000L
            )
        )
    }
}
