package com.personalassistant.ai

/**
 * Defines which long-lived inference runtimes must be released before loading
 * another runtime on memory-constrained Android devices.
 *
 * Chat and ZONOS3 are mutually exclusive residents. ASR keeps its existing
 * short idle-eviction policy and may coexist temporarily with either one.
 */
internal object RuntimeResidencyPolicy {
    enum class Runtime { CHAT, TTS, ASR }
    enum class Target { CHAT, TTS, SPEAKER_ENCODER }

    fun evictionsFor(target: Target): List<Runtime> = when (target) {
        Target.CHAT -> listOf(Runtime.TTS)
        Target.TTS -> listOf(Runtime.CHAT)
        Target.SPEAKER_ENCODER -> listOf(Runtime.CHAT, Runtime.TTS, Runtime.ASR)
    }
}
