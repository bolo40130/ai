package com.personalassistant.ai

import android.os.StatFs
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AsrInstallProgress(
    val phase: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L
)

/**
 * Downloads the upstream multilingual Whisper-tiny archive, verifies it against
 * the upstream checksum manifest (whose own SHA-256 is pinned), and atomically
 * publishes only the three model files required by this app.
 */
class OfflineAsrModelManager(private val modelDirectory: File) {
    @Volatile private var cancelled = false

    fun cancel() {
        cancelled = true
    }

    fun isInstalled(): Boolean {
        val marker = File(modelDirectory, ".verified")
        if (!marker.isFile || marker.readText().trim() != ARCHIVE_SHA_MARKER) return false
        return runCatching { WhisperModelFiles.fromDirectory(modelDirectory) }.isSuccess
    }

    fun installedModel(): WhisperModelFiles? =
        if (isInstalled()) WhisperModelFiles.fromDirectory(modelDirectory) else null

    fun install(onProgress: (AsrInstallProgress) -> Unit = {}): WhisperModelFiles {
        cancelled = false
        val parent = modelDirectory.absoluteFile.parentFile
            ?: throw IllegalStateException("ASR model directory has no parent")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IllegalStateException("Cannot create ASR model storage directory")
        }
        val requiredBytes = ARCHIVE_BYTES + MINIMUM_EXTRACTION_SPACE
        val availableBytes = StatFs(parent.absolutePath).availableBytes
        require(availableBytes >= requiredBytes) {
            "Not enough free storage. Need at least ${requiredBytes / (1024 * 1024)} MB."
        }

        val checksumText = downloadChecksumManifest()
        val expectedArchiveSha = parseExpectedSha256(checksumText, ARCHIVE_NAME)
        val archive = File(parent, "$ARCHIVE_NAME.part")
        val staging = File(parent, modelDirectory.name + ".staging")
        val previous = File(parent, modelDirectory.name + ".previous")
        try {
            checkNotCancelled()
            downloadArchive(archive, onProgress)
            onProgress(AsrInstallProgress("Verifying downloaded model"))
            val actualSha = sha256(archive)
            check(actualSha.equals(expectedArchiveSha, ignoreCase = true)) {
                "Whisper archive SHA-256 mismatch. The downloaded file was rejected."
            }

            staging.deleteRecursively()
            if (!staging.mkdirs()) throw IllegalStateException("Cannot create ASR staging directory")
            onProgress(AsrInstallProgress("Extracting verified model"))
            extractRequiredFiles(archive, staging, onProgress)
            val extracted = WhisperModelFiles.fromDirectory(staging)
            check(extracted.encoder.length() in 1..MAX_MODEL_FILE_BYTES)
            check(extracted.decoder.length() in 1..MAX_MODEL_FILE_BYTES)
            check(extracted.tokens.length() in 1..MAX_MODEL_FILE_BYTES)
            File(staging, ".verified").writeText(ARCHIVE_SHA_MARKER)

            checkNotCancelled()
            previous.deleteRecursively()
            if (modelDirectory.exists() && !modelDirectory.renameTo(previous)) {
                throw IllegalStateException("Cannot preserve the previous ASR model")
            }
            if (!staging.renameTo(modelDirectory)) {
                if (previous.exists()) previous.renameTo(modelDirectory)
                throw IllegalStateException("Cannot publish the verified ASR model")
            }
            previous.deleteRecursively()
            onProgress(AsrInstallProgress("Offline Whisper model ready"))
            return WhisperModelFiles.fromDirectory(modelDirectory)
        } catch (error: Exception) {
            staging.deleteRecursively()
            if (!modelDirectory.exists() && previous.exists()) previous.renameTo(modelDirectory)
            throw error
        } finally {
            archive.delete()
        }
    }

    private fun downloadChecksumManifest(): String {
        val connection = URL(CHECKSUM_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "PersonalAI-Offline-ASR")
        try {
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    checkNotCancelled()
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_CHECKSUM_BYTES) { "Upstream checksum manifest is unexpectedly large" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            val digest = sha256(bytes)
            check(digest.equals(CHECKSUM_MANIFEST_SHA256, ignoreCase = true)) {
                "Upstream checksum manifest verification failed"
            }
            return bytes.toString(Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadArchive(
        destination: File,
        onProgress: (AsrInstallProgress) -> Unit
    ) {
        destination.delete()
        val connection = URL(ARCHIVE_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "PersonalAI-Offline-ASR")
        try {
            connection.connect()
            val announcedLength = connection.contentLengthLong
            if (announcedLength > 0L) {
                require(announcedLength == ARCHIVE_BYTES) { "Unexpected Whisper archive size" }
            }
            connection.inputStream.use { input ->
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        checkNotCancelled()
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= ARCHIVE_BYTES) { "Whisper archive exceeded its expected size" }
                        output.write(buffer, 0, count)
                        if (total % (512 * 1024) < count) {
                            onProgress(AsrInstallProgress("Downloading Whisper model", total, ARCHIVE_BYTES))
                        }
                    }
                    output.fd.sync()
                    require(total == ARCHIVE_BYTES) { "Whisper archive download was incomplete" }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun extractRequiredFiles(archive: File, staging: File, onProgress: (AsrInstallProgress) -> Unit) {
        val required = setOf(ENCODER_NAME, DECODER_NAME, TOKENS_NAME)
        val extracted = mutableSetOf<String>()
        TarArchiveInputStream(
            BZip2CompressorInputStream(BufferedInputStream(FileInputStream(archive)), true)
        ).use { tar ->
            while (true) {
                checkNotCancelled()
                val entry = tar.nextTarEntry ?: break
                if (entry.isDirectory) continue
                val name = entry.name.substringAfterLast('/')
                if (name !in required) continue
                check(name !in extracted) { "Duplicate model file in upstream archive" }
                require(entry.size in 1..MAX_MODEL_FILE_BYTES) { "Invalid model file size: $name" }
                val outputFile = File(staging, name)
                FileOutputStream(outputFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    while (true) {
                        checkNotCancelled()
                        val count = tar.read(buffer)
                        if (count < 0) break
                        copied += count
                        require(copied <= entry.size && copied <= MAX_MODEL_FILE_BYTES) {
                            "Model archive entry exceeded its declared size"
                        }
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                    require(copied == entry.size) { "Truncated model file: $name" }
                }
                extracted += name
                onProgress(AsrInstallProgress("Extracted $name", extracted.size.toLong(), required.size.toLong()))
            }
        }
        check(extracted == required) { "Whisper archive is missing one or more required model files" }
    }

    private fun checkNotCancelled() {
        if (cancelled || Thread.currentThread().isInterrupted) {
            throw InterruptedException("Offline ASR model installation cancelled")
        }
    }

    companion object {
        const val ARCHIVE_BYTES = 116_204_861L
        const val ARCHIVE_NAME = "sherpa-onnx-whisper-tiny.tar.bz2"
        const val ARCHIVE_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-tiny.tar.bz2"
        const val CHECKSUM_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/checksum.txt"
        const val CHECKSUM_MANIFEST_SHA256 =
            "c556f72abc2bee69f244a062227e82244c115cff023ffccde78642d0cc99ff57"
        const val ENCODER_NAME = "tiny-encoder.int8.onnx"
        const val DECODER_NAME = "tiny-decoder.int8.onnx"
        const val TOKENS_NAME = "tiny-tokens.txt"
        private const val ARCHIVE_SHA_MARKER = "upstream-checksum-manifest-verified"
        private const val MAX_MODEL_FILE_BYTES = 100L * 1024L * 1024L
        private const val MAX_CHECKSUM_BYTES = 1024 * 1024
        private const val MINIMUM_EXTRACTION_SPACE = 240L * 1024L * 1024L
        private const val CONNECT_TIMEOUT_MS = 30_000
        private const val READ_TIMEOUT_MS = 90_000

        fun parseExpectedSha256(manifest: String, fileName: String): String {
            val line = manifest.lineSequence().firstOrNull { it.contains(fileName) }
                ?: throw IllegalStateException("No checksum found for $fileName")
            val digest = Regex("[a-fA-F0-9]{64}").find(line)?.value
                ?: throw IllegalStateException("Invalid checksum entry for $fileName")
            return digest.lowercase()
        }

        private fun sha256(file: File): String =
            FileInputStream(file).use { input ->
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
                digest.digest().toHex()
            }

        private fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

        private fun ByteArray.toHex(): String =
            joinToString("") { byte -> "%02x".format(byte) }
    }
}
