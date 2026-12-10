package com.personalassistant.ai

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import java.io.File

enum class SpeechRecognitionMode(val languageHint: String) {
    AUTO_MIXED("zh,it"),
    CHINESE("zh"),
    ITALIAN("it")
}

data class WhisperModelFiles(
    val directory: File,
    val encoder: File,
    val decoder: File,
    val tokens: File
) {
    companion object {
        fun fromDirectory(directory: File): WhisperModelFiles {
            require(directory.isDirectory) { "ASR model directory is missing" }
            val files = WhisperModelFiles(
                directory,
                File(directory, OfflineAsrModelManager.ENCODER_NAME),
                File(directory, OfflineAsrModelManager.DECODER_NAME),
                File(directory, OfflineAsrModelManager.TOKENS_NAME)
            )
            require(files.encoder.isFile && files.encoder.length() > 0L) { "Whisper encoder is missing or empty" }
            require(files.decoder.isFile && files.decoder.length() > 0L) { "Whisper decoder is missing or empty" }
            require(files.tokens.isFile && files.tokens.length() > 0L) { "Whisper tokens are missing or empty" }
            return files
        }
    }
}

data class OfflineTranscript(
    val text: String,
    val detectedLanguage: String,
    val elapsedMs: Long,
    val segmentCount: Int = 1
)

/**
 * Local Whisper multilingual tiny INT8 inference. Native decode is synchronous;
 * cancellation is observed between VAD segments and before/after each decode.
 */
class OfflineWhisperEngine(
    private val files: WhisperModelFiles,
    private val numThreads: Int = 4
) : AutoCloseable {
    private val recognizer: OfflineRecognizer
    @Volatile private var closed = false

    init {
        require(numThreads in 1..8)
        recognizer = OfflineRecognizer(
            config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(
                        encoder = files.encoder.absolutePath,
                        decoder = files.decoder.absolutePath,
                        language = "",
                        task = "transcribe",
                        tailPaddings = 300
                    ),
                    tokens = files.tokens.absolutePath,
                    numThreads = numThreads,
                    debug = false,
                    provider = "cpu",
                    modelType = "whisper"
                ),
                decodingMethod = "greedy_search"
            )
        )
    }

    @Synchronized
    fun transcribe(
        samples: FloatArray,
        mode: SpeechRecognitionMode,
        isCancelled: () -> Boolean = { false }
    ): OfflineTranscript {
        check(!closed) { "ASR engine is closed" }
        require(samples.isNotEmpty()) { "Audio is empty" }
        require(samples.size <= 16000 * OfflineAsrRecorder.MAX_DURATION_SECONDS) {
            "Audio exceeds the 90-second safety limit"
        }
        val started = System.nanoTime()
        // Keep only sample ranges in memory; materialize and wipe one VAD chunk at a time.
        val ranges = OfflineSpeechChunker.splitRanges(samples)

        val transcripts = mutableListOf<String>()
        val languages = linkedSetOf<String>()
        for (range in ranges) {
            check(!isCancelled()) { "Speech recognition cancelled" }
            val segment = samples.copyOfRange(range.first, range.last + 1)
            try {
                val stream = recognizer.createStream()
                try {
                    stream.setOption("language_candidates", mode.languageHint)
                    stream.acceptWaveform(segment, sampleRate = 16000)
                    recognizer.decode(stream)
                    check(!isCancelled()) { "Speech recognition cancelled" }
                    val result = recognizer.getResult(stream)
                    if (result.text.isNotBlank()) transcripts += result.text.trim()
                    if (result.lang.isNotBlank()) languages += result.lang
                } finally {
                    stream.release()
                }
            } finally {
                segment.fill(0.0f)
            }
        }
        // Cancellation can arrive after the final native decode but before the
        // result is handed back to the Activity. Do not publish a completed
        // transcript for a session the user has already cancelled.
        check(!isCancelled()) { "Speech recognition cancelled" }
        return OfflineTranscript(
            text = OfflineSpeechChunker.stitch(transcripts),
            detectedLanguage = languages.joinToString("+"),
            elapsedMs = (System.nanoTime() - started) / 1_000_000L,
            segmentCount = ranges.size
        )
    }

    @Synchronized
    override fun close() {
        if (!closed) {
            closed = true
            recognizer.release()
        }
    }
}
