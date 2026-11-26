package com.personalassistant.ai

/**
 * JNI access to the pinned ZONOS3 MECT-B2 speaker encoder.
 * The library is packaged only by the native-enabled build workflow.
 */
object NativeVoiceEngine {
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
        } catch (error: UnsatisfiedLinkError) {
            loadError = error.message ?: "Native voice library is unavailable"
            false
        } catch (error: SecurityException) {
            loadError = error.message ?: "Native voice library could not be loaded"
            false
        }
    }

    fun errorMessage(): String = loadError ?: "Native voice library is unavailable"

    @JvmStatic external fun nativeLoadSpeakerEncoder(modelPath: String): Boolean
    @JvmStatic external fun nativeExtractSpeakerEmbedding(wavPath: String): FloatArray?\n\n    /** Load the pinned ZONOS3 backbone and keep2 decoder. Invoke off the UI thread. */\n    @JvmStatic external fun nativeLoadTtsRuntime(backbonePath: String, decoderPath: String): Boolean\n    @JvmStatic external fun nativeUnloadTtsRuntime()
}
