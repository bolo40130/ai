package com.personalassistant.ai

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import java.io.File

/**
 * Local Whisper multilingual tiny INT8 inference.
 *
 * Call from a dedicated worker thread. The native recognizer is stateful and
 * serial access is enforced by this class. Audio must be mono Float PCM at 16 kHz.
 */
enum class SpeechRecognitionMode(val languageHint: String) {
    AUTO_MIXED(""),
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
                directory = directory,
                encoder = File(directory, "tiny-encoder.int8.onnx"),
                decoder = File(directory, "tiny-decoder.int8.onnx"),
                tokens = File(directory, "tiny-tokens.txt")
            )
            require(files.encoder.isFile && files.encoder.length() > 0L) {
                "Whisper encoder is missing or empty"
            }
            require(files.decoder.isFile && files.decoder.length() > 0L) {
                "Whisper decoder is missing or empty"
            }
            require(files.tokens.isFile && files.tokens.length() > 0L) {
                "Whisper tokens are missing or empty"
            }
            return files
        }
    }
}

data class OfflineTranscript(
    val text: String,
    val detectedLanguage: String,
    val elapsedMs: Long
)

class OfflineWhisperEngine(
    private val files: WhisperModelFiles,
    private val numThreads: Int = 4
) : AutoCloseable {
    private val recognizer: OfflineRecognizer
    @Volatile private var closed = false

    init {
        require(numThreads in 1..8) { "ASR thread count must be between 1 and 8" }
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
    fun transcribe(samples: FloatArray, mode: SpeechRecognitionMode): OfflineTranscript {
        check(!closed) { "ASR engine is closed" }
        require(samples.isNotEmpty()) { "Audio is empty" }
        require(samples.size <= 16000 * 120) { "Audio exceeds the 120-second safety limit" }
        require(samples.all { it.isFinite() }) { "Audio contains invalid samples" }

        val started = System.nanoTime()
        val stream = recognizer.createStream()
        try {
            when (mode) {
                SpeechRecognitionMode.AUTO_MIXED -> stream.setOption("language_candidates", "zh,it")
                SpeechRecognitionMode.CHINESE -> stream.setOption("language", "zh")
                SpeechRecognitionMode.ITALIAN -> stream.setOption("language", "it")
            }
            stream.acceptWaveform(samples, sampleRate = 16000)
            recognizer.decode(stream)
            val result = recognizer.getResult(stream)
            return OfflineTranscript(
                text = result.text.trim(),
                detectedLanguage = result.lang,
                elapsedMs = (System.nanoTime() - started) / 1_000_000L
            )
        } finally {
            stream.release()
        }
    }

    @Synchronized
    override fun close() {
        if (!closed) {
            closed = true
            recognizer.release()
        }
    }
}
