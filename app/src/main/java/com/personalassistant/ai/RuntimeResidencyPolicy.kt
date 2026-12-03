package com.personalassistant.ai

/**
 * Keeps heavyweight inference runtimes mutually exclusive on memory-constrained
 * devices. The app may keep downloaded model files on disk, but only one native
 * inference runtime (chat, ZONOS3, or Whisper) remains resident at a time.
 */
internal object RuntimeResidencyPolicy {
    enum class Runtime { CHAT, TTS, ASR }
    enum class Target { CHAT, TTS, ASR, SPEAKER_ENCODER }

    fun evictionsFor(target: Target): List<Runtime> = when (target) {
        Target.CHAT -> listOf(Runtime.TTS, Runtime.ASR)
        Target.TTS -> listOf(Runtime.CHAT, Runtime.ASR)
        Target.ASR -> listOf(Runtime.CHAT, Runtime.TTS)
        Target.SPEAKER_ENCODER -> listOf(Runtime.CHAT, Runtime.TTS, Runtime.ASR)
    }
}
