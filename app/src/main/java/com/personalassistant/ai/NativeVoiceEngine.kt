package com.personalassistant.ai

import java.util.concurrent.atomic.AtomicLong

/**
 * JNI access to the pinned ZONOS3 MECT-B2 speaker encoder and TTS model lifecycle.
 * The library is packaged only by the native-enabled build workflow.
 */
object NativeVoiceEngine {
    private val speechGenerationSequence = AtomicLong(0L)

    /** Allocate a process-unique token so Activity recreation cannot reuse a cancelled native generation ID. */
    fun nextSpeechGenerationId(): Long = speechGenerationSequence.incrementAndGet()

    @Volatile private var loadError: String? = null
    @Volatile private var loadAttempted = false

    @Synchronized
    fun ensureLibraryLoaded(): Boolean {
        if (loadAttempted) return loadError == null
        loadAttempted = true
        return try {
            System.loadLibrary("personal_ai_voice")
            loadError = null
            true
        } catch (error: LinkageError) {
            loadError = error.message ?: "Native voice library is unavailable"
            false
        } catch (error: SecurityException) {
            loadError = error.message ?: "Native voice library could not be loaded"
            false
        }
    }

    fun errorMessage(): String {
        val detail = loadError ?: return "原生语音库不可用"
        // Android's dlopen error can include a long private /data/app path.
        // Prefer the actionable missing dependency or ABI reason in the UI.
        val missingDependency = Regex("""library "([^"]+)" not found""")
            .find(detail)?.groupValues?.getOrNull(1)
        if (missingDependency != null) return "缺少原生动态依赖：$missingDependency"
        val compact = detail.substringBefore(" in namespace")
        return if (compact.length > 240) compact.take(240) + "…" else compact
    }

    @JvmStatic external fun nativeLoadSpeakerEncoder(modelPath: String): Boolean
    /** Release the MECT-B2 encoder after extracting a profile embedding. */
    @JvmStatic external fun nativeUnloadSpeakerEncoder()
    @JvmStatic external fun nativeExtractSpeakerEmbedding(wavPath: String): FloatArray?

    /** Load the pinned ZONOS3 backbone and keep2 decoder. Invoke off the UI thread. */
    @JvmStatic external fun nativeLoadTtsRuntime(backbonePath: String, decoderPath: String): Boolean

    /** Last native TTS initialization failure, for actionable diagnostics. */
    @JvmStatic external fun nativeGetTtsLoadError(): String

    /** Generate mono float32 PCM at 44.1 kHz; generationId enables frame-boundary cancellation. */
    @JvmStatic external fun nativeGenerateSpeech(
        text: String, speakerEmbedding: FloatArray, languageCode: String, generationId: Long
    ): FloatArray?

    /** Set the serialized Voice Center A/B diagnostic configuration; accepts CFG 1.0 or 1.5. */
    @JvmStatic external fun nativeSetTtsGenerationConfig(cfgScale: Float, seed: Int): Boolean

    /** Request cancellation of one active generation without waiting for the native inference lock. */
    @JvmStatic external fun nativeCancelSpeechGeneration(generationId: Long)

    /** Release decoder and backbone memory. */
    @JvmStatic external fun nativeUnloadTtsRuntime()
}
