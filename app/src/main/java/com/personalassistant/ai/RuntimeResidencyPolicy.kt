package com.personalassistant.ai

/**
 * Keeps the heavyweight cloned TTS and speaker-encoder runtimes exclusive,
 * while allowing the compact chat model and Whisper-tiny recognizer to remain
 * resident together on the target 16 GB ARM64 device.
 *
 * AppWorkGate still serializes inference: residency does not mean concurrent
 * decoding. This avoids forcing a full chat-model reload after every dictation.
 */
internal object RuntimeResidencyPolicy {
    enum class Runtime { CHAT, TTS, ASR }
    enum class Target { CHAT, TTS, ASR, SPEAKER_ENCODER }

    fun evictionsFor(target: Target): List<Runtime> = when (target) {
        // Chat + Whisper are allowed to coexist; only evict the large cloned TTS.
        Target.CHAT -> listOf(Runtime.TTS)
        // Cloned TTS remains the memory-heavy exclusive runtime.
        Target.TTS -> listOf(Runtime.CHAT, Runtime.ASR)
        // Dictation must not evict the chat model on the target device.
        Target.ASR -> listOf(Runtime.TTS)
        // Speaker embedding extraction is still an exclusive maintenance task.
        Target.SPEAKER_ENCODER -> listOf(Runtime.CHAT, Runtime.TTS, Runtime.ASR)
    }
}
