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
        // Release ZONOS3 first; the chat/Whisper coexistence decision is made
        // only after that memory has actually been returned to the system.
        Target.CHAT, Target.ASR -> listOf(Runtime.TTS)
        // Cloned TTS remains the memory-heavy exclusive runtime.
        Target.TTS -> listOf(Runtime.CHAT, Runtime.ASR)
        // Speaker embedding extraction is still an exclusive maintenance task.
        Target.SPEAKER_ENCODER -> listOf(Runtime.CHAT, Runtime.TTS, Runtime.ASR)
    }

    /**
     * Decide whether the peer runtime can remain resident using a fresh Android
     * memory snapshot taken after the initial TTS eviction has completed.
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
