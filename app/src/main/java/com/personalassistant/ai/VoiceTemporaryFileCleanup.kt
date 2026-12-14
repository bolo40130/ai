package com.personalassistant.ai

import java.io.File

/**
 * Removes only known transient voice-processing paths left by process death.
 * Permanent encrypted .venc profiles and legacy user files are never targeted.
 */
internal object VoiceTemporaryFileCleanup {
    private val languages = listOf("zh", "it")

    fun cleanupInterrupted(directory: File): Int {
        if (!directory.isDirectory) return 0
        val names = languages.flatMap { language ->
            listOf(
                "voice_import_pending_$language.tmp",
                "voice_decode_mono.tmp",
                "voice_source_$language.tmp",
                "voice_prepared_$language.tmp.wav",
                "voice_encoder_input_$language.tmp.wav",
                "voice_embedding_$language.tmp",
                "imported_reference_$language.venc.tmp",
                "voice_reference_${language}_prepared.venc.tmp",
                "voice_reference_${language}_prepared_a.venc.tmp",
                "voice_reference_${language}_prepared_b.venc.tmp",
                "voice_embedding_${language}.venc.tmp",
                "voice_source_$language.tmp.tmp",
                "voice_prepared_$language.tmp.wav.tmp",
                "voice_encoder_input_$language.tmp.wav.tmp"
            )
        }.distinct()
        var deleted = 0
        names.forEach { name ->
            val file = File(directory, name)
            if (file.isFile && runCatching { file.delete() }.getOrDefault(false)) {
                deleted++
            }
        }
        return deleted
    }
}
