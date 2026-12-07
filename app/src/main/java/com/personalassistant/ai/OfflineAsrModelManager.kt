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
import org.json.JSONObject

internal data class ParsedContentRange(
    val start: Long,
    val endInclusive: Long,
    val total: Long
)

/** Serializes cancellation with publication of the active HTTP connection. */
internal class ActiveHttpConnectionRegistry {
    private val lock = Any()
    @Volatile private var cancelled = false
    private var activeConnection: HttpURLConnection? = null

    fun cancel(): HttpURLConnection? = synchronized(lock) {
        cancelled = true
        activeConnection
    }

    fun resetCancellation() {
        synchronized(lock) { cancelled = false }
    }

    fun isCancelled(): Boolean = cancelled

    fun register(connection: HttpURLConnection) {
        synchronized(lock) {
            if (cancelled || Thread.currentThread().isInterrupted) {
                throw InterruptedException("Offline ASR model installation cancelled")
            }
            activeConnection = connection
        }
    }

    fun clear(connection: HttpURLConnection) {
        synchronized(lock) {
            if (activeConnection === connection) activeConnection = null
        }
    }
}

/**
 * Publishes a staged model directory while retaining the last verified copy
 * until the new directory passes its final on-disk verification.
 */
internal object VerifiedDirectoryPublisher {
    fun publish(
        staging: File,
        target: File,
        previous: File,
        verifyPublished: () -> Boolean
    ) {
        previous.deleteRecursively()
        if (target.exists() && !target.renameTo(previous)) {
            throw IllegalStateException("Cannot preserve the previous verified model")
        }
        try {
            if (!staging.renameTo(target)) {
                throw IllegalStateException("Cannot publish the verified model")
            }
            check(verifyPublished()) { "Published model failed its final integrity check" }
            previous.deleteRecursively()
        } catch (error: Throwable) {
            if (previous.exists()) {
                if (target.exists() && !target.deleteRecursively()) {
                    throw IllegalStateException(
                        "Model publication failed and the unverified directory could not be removed",
                        error
                    )
                }
                if (!previous.renameTo(target)) {
                    throw IllegalStateException(
                        "Model publication failed and the previous verified model could not be restored",
                        error
                    )
                }
            } else {
                // A first install has no previous directory to restore; never leave
                // a failed candidate looking like an installed model.
                if (target.exists() && !target.deleteRecursively()) {
                    throw IllegalStateException(
                        "Failed first-install candidate could not be removed",
                        error
                    )
                }
            }
            throw error
        }
    }
}

data class AsrInstallProgress(
    val phase: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSecond: Long = 0L,
    val estimatedRemainingSeconds: Long = 0L
)

/**
 * Downloads the upstream multilingual Whisper-tiny archive, resolves the current
 * checksum-manifest digest from the exact GitHub Release asset metadata, verifies
 * the manifest and archive independently, then atomically publishes only the
 * three model files required by this app.
 */
class OfflineAsrModelManager(private val modelDirectory: File) {
    private data class FileStamp(val length: Long, val modifiedAt: Long)
    private data class InstalledCache(
        val files: WhisperModelFiles,
        val marker: FileStamp,
        val encoder: FileStamp,
        val decoder: FileStamp,
        val tokens: FileStamp
    )

    @Volatile private var cachedInstalledModel: InstalledCache? = null
    private val connectionRegistry = ActiveHttpConnectionRegistry()

    fun cancel() {
        // Disconnect outside the registry lock. Registration and cancellation are
        // serialized, so no connection can be published after cancellation wins.
        runCatching { connectionRegistry.cancel()?.disconnect() }
    }

    fun isCancelled(): Boolean = connectionRegistry.isCancelled()

    /** Clear a previous cancellation before a new worker task is enqueued. */
    fun resetCancellation() = connectionRegistry.resetCancellation()

    fun invalidateInstalledCache() {
        cachedInstalledModel = null
    }

    /** True when a complete or partial archive can be verified/resumed after process death. */
    fun hasPendingArchive(): Boolean {
        val parent = modelDirectory.absoluteFile.parentFile ?: return false
        val archive = File(parent, "$ARCHIVE_NAME.part")
        return archive.isFile && archive.length() in 1L..ARCHIVE_BYTES
    }

    fun isInstalled(): Boolean {
        val marker = File(modelDirectory, ".verified")
        if (!marker.isFile) return false
        val metadata = marker.readLines().mapNotNull { line ->
            val separator = line.indexOf('=')
            if (separator <= 0) null else line.substring(0, separator) to line.substring(separator + 1)
        }.toMap()
        if (metadata["archive"]?.matches(Regex("[a-fA-F0-9]{64}")) != true) return false
        val files = runCatching { WhisperModelFiles.fromDirectory(modelDirectory) }.getOrNull() ?: return false
        return metadata["encoder"]?.substringBefore(':') == files.encoder.length().toString() &&
            metadata["decoder"]?.substringBefore(':') == files.decoder.length().toString() &&
            metadata["tokens"]?.substringBefore(':') == files.tokens.length().toString()
    }

    @Synchronized
    fun installedModel(): WhisperModelFiles? {
        if (!isInstalled()) {
            cachedInstalledModel = null
            return null
        }
        val marker = File(modelDirectory, ".verified")
        val files = WhisperModelFiles.fromDirectory(modelDirectory)
        var markerStamp = marker.toStamp()
        val encoderStamp = files.encoder.toStamp()
        val decoderStamp = files.decoder.toStamp()
        val tokensStamp = files.tokens.toStamp()
        val metadata = marker.readLines().mapNotNull { line ->
            val separator = line.indexOf('=')
            if (separator <= 0) null else line.substring(0, separator) to line.substring(separator + 1)
        }.toMap()
        val cached = cachedInstalledModel
        if (cached != null &&
            cached.marker == markerStamp &&
            cached.encoder == encoderStamp &&
            cached.decoder == decoderStamp &&
            cached.tokens == tokensStamp
        ) {
            return cached.files
        }

        // Newer installs persist these stamps after checksum verification. They
        // survive process restarts, so a valid 116 MB model is not re-hashed at
        // the start of every app session.
        val persistedStampsMatch =
            metadata["encoder_mtime"] == encoderStamp.modifiedAt.toString() &&
                metadata["decoder_mtime"] == decoderStamp.modifiedAt.toString() &&
                metadata["tokens_mtime"] == tokensStamp.modifiedAt.toString()
        if (persistedStampsMatch) {
            cachedInstalledModel = InstalledCache(
                files, markerStamp, encoderStamp, decoderStamp, tokensStamp
            )
            return files
        }

        val valid = listOf(
            "encoder" to files.encoder,
            "decoder" to files.decoder,
            "tokens" to files.tokens
        ).all { (key, file) ->
            metadata[key]?.substringAfter(':')?.equals(sha256(file), ignoreCase = true) == true
        }
        if (!valid) {
            cachedInstalledModel = null
            marker.delete()
            return null
        }

        val updatedMarker = buildString {
            append("archive=").append(metadata["archive"]).append('\n')
            append("encoder=").append(files.encoder.length()).append(':')
                .append(metadata["encoder"]?.substringAfter(':')).append('\n')
            append("decoder=").append(files.decoder.length()).append(':')
                .append(metadata["decoder"]?.substringAfter(':')).append('\n')
            append("tokens=").append(files.tokens.length()).append(':')
                .append(metadata["tokens"]?.substringAfter(':')).append('\n')
            append("encoder_mtime=").append(encoderStamp.modifiedAt).append('\n')
            append("decoder_mtime=").append(decoderStamp.modifiedAt).append('\n')
            append("tokens_mtime=").append(tokensStamp.modifiedAt).append('\n')
        }
        // Keep the old marker intact if atomic replacement is unavailable.
        val markerTemp = File(modelDirectory, ".verified.tmp")
        val markerUpdated = runCatching {
            markerTemp.writeText(updatedMarker)
            markerTemp.renameTo(marker)
        }.getOrDefault(false)
        if (markerUpdated) markerStamp = marker.toStamp() else markerTemp.delete()

        cachedInstalledModel = InstalledCache(
            files, markerStamp, encoderStamp, decoderStamp, tokensStamp
        )
        return files
    }

    private fun File.toStamp() = FileStamp(length(), lastModified())

    fun install(onProgress: (AsrInstallProgress) -> Unit = {}): WhisperModelFiles {
        // Cancellation is reset by the caller before enqueueing work. Do not reset
        // here: Activity destruction may cancel a task before this worker starts.
        checkNotCancelled()
        val parent = modelDirectory.absoluteFile.parentFile
            ?: throw IllegalStateException("ASR model directory has no parent")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IllegalStateException("Cannot create ASR model storage directory")
        }
        val staging = File(parent, modelDirectory.name + ".staging")
        val previous = File(parent, modelDirectory.name + ".previous")
        var recoveredPrevious = false
        if (previous.exists()) {
            cachedInstalledModel = null
            when {
                !modelDirectory.exists() -> {
                    require(previous.renameTo(modelDirectory)) {
                        "Cannot recover the previous ASR model after an interrupted install"
                    }
                    recoveredPrevious = true
                }
                installedModel() != null -> {
                    previous.deleteRecursively()
                    recoveredPrevious = true
                }
                else -> {
                    modelDirectory.deleteRecursively()
                    require(previous.renameTo(modelDirectory)) {
                        "Cannot restore the previous ASR model after an interrupted install"
                    }
                    recoveredPrevious = true
                }
            }
        }
        if (recoveredPrevious) {
            cachedInstalledModel = null
            installedModel()?.let {
                onProgress(AsrInstallProgress("Restored verified Whisper model"))
                return it
            }
        }
        // A killed extraction may leave a large staging tree; it is never publishable.
        staging.deleteRecursively()
        val archive = File(parent, "$ARCHIVE_NAME.part")
        if (archive.length() > ARCHIVE_BYTES) archive.delete()
        val remainingArchiveBytes = (ARCHIVE_BYTES - archive.length().coerceIn(0L, ARCHIVE_BYTES)).coerceAtLeast(0L)
        val requiredBytes = ModelDownloadStoragePolicy.requiredBytes(
            remainingArchiveBytes, MINIMUM_EXTRACTION_SPACE
        )
        val availableBytes = StatFs(parent.absolutePath).availableBytes
        require(ModelDownloadStoragePolicy.hasEnoughSpace(
            availableBytes, remainingArchiveBytes, MINIMUM_EXTRACTION_SPACE
        )) {
            "Not enough free storage for offline speech recognition. " +
                "Available: ${availableBytes / (1024 * 1024)} MB; " +
                "required: ${(requiredBytes + 1024 * 1024 - 1) / (1024 * 1024)} MB " +
                "(remaining download plus extraction space)."
        }

        onProgress(AsrInstallProgress("正在连接并校验模型清单"))
        val checksumText = downloadChecksumManifest()
        val expectedArchiveSha = parseExpectedSha256(checksumText, ARCHIVE_NAME)
        try {
            checkNotCancelled()
            downloadArchive(archive, onProgress)
            onProgress(AsrInstallProgress("Verifying downloaded model"))
            val actualSha = sha256(archive)
            if (!actualSha.equals(expectedArchiveSha, ignoreCase = true)) {
                archive.delete()
                throw IllegalStateException("Whisper archive SHA-256 mismatch. The downloaded file was rejected.")
            }

            staging.deleteRecursively()
            if (!staging.mkdirs()) throw IllegalStateException("Cannot create ASR staging directory")
            onProgress(AsrInstallProgress("Extracting verified model"))
            extractRequiredFiles(archive, staging, onProgress)
            val extracted = WhisperModelFiles.fromDirectory(staging)
            check(extracted.encoder.length() in 1..MAX_MODEL_FILE_BYTES)
            check(extracted.decoder.length() in 1..MAX_MODEL_FILE_BYTES)
            check(extracted.tokens.length() in 1..MAX_MODEL_FILE_BYTES)
            File(staging, ".verified").writeText(
                "archive=" + expectedArchiveSha + "\n" +
                    "encoder=" + extracted.encoder.length() + ":" + sha256(extracted.encoder) + "\n" +
                    "decoder=" + extracted.decoder.length() + ":" + sha256(extracted.decoder) + "\n" +
                    "tokens=" + extracted.tokens.length() + ":" + sha256(extracted.tokens) + "\n" +
                    "encoder_mtime=" + extracted.encoder.lastModified() + "\n" +
                    "decoder_mtime=" + extracted.decoder.lastModified() + "\n" +
                    "tokens_mtime=" + extracted.tokens.lastModified() + "\n"
            )

            checkNotCancelled()
            onProgress(AsrInstallProgress("Publishing verified Whisper model"))
            onProgress(AsrInstallProgress("Checking installed Whisper model"))
            var installed: WhisperModelFiles? = null
            VerifiedDirectoryPublisher.publish(staging, modelDirectory, previous) {
                // Cancellation may arrive after extraction but before publication.
                // Make the publish transaction roll back rather than install anyway.
                checkNotCancelled()
                cachedInstalledModel = null
                installed = installedModel()
                checkNotCancelled()
                installed != null
            }
            val verifiedInstalled = installed
                ?: throw IllegalStateException("Installed ASR model failed its final integrity check")
            archive.delete()
            onProgress(AsrInstallProgress("Offline Whisper model ready"))
            return verifiedInstalled
        } catch (error: Exception) {
            staging.deleteRecursively()
            // If publication or the final verification failed, restore the previous
            // verified model even when a broken new directory already exists.
            if (previous.exists()) {
                if (modelDirectory.exists()) modelDirectory.deleteRecursively()
                if (!previous.renameTo(modelDirectory)) {
                    throw IllegalStateException(
                        "Whisper installation failed and the previous model could not be restored",
                        error
                    )
                }
                cachedInstalledModel = null
            }
            throw error
        }
    }

    private fun httpFailure(connection: HttpURLConnection, operation: String): java.io.IOException {
        val status = runCatching { connection.responseCode }.getOrDefault(-1)
        val snippet = runCatching {
            val stream = connection.errorStream ?: return@runCatching ""
            stream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(256)
                var remaining = 1024
                while (remaining > 0) {
                    val count = input.read(buffer, 0, minOf(buffer.size, remaining))
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    remaining -= count
                }
                output.toString(Charsets.UTF_8.name())
                    .replace(Regex("<[^>]*>"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(240)
            }
        }.getOrDefault("")
        val detail = if (snippet.isBlank()) "" else ": $snippet"
        return java.io.IOException("$operation（HTTP $status）$detail")
    }

    /**
     * Resolve and verify the checksum manifest. Release metadata and the asset can
     * briefly disagree while upstream replaces an asset, so refresh metadata and
     * retry the manifest fetch once on a digest mismatch. Never bypass verification.
     */
    private fun downloadChecksumManifest(): String {
        var lastMismatch: ManifestDigestMismatchException? = null
        repeat(MANIFEST_FETCH_ATTEMPTS) { attempt ->
            val expectedManifestSha = downloadManifestAssetDigest()
            try {
                return downloadChecksumManifestOnce(expectedManifestSha)
            } catch (error: ManifestDigestMismatchException) {
                lastMismatch = error
                if (attempt == MANIFEST_FETCH_ATTEMPTS - 1) throw error
            }
        }
        throw lastMismatch ?: IllegalStateException("Unable to verify upstream checksum manifest")
    }

    private class ManifestDigestMismatchException(message: String) : IllegalStateException(message)

    private fun downloadChecksumManifestOnce(expectedManifestSha: String): String {
        val connection = URL(CHECKSUM_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "PersonalAI-Offline-ASR")
        connection.setRequestProperty("Accept-Encoding", "identity")
        connection.setRequestProperty("Cache-Control", "no-cache")
        try {
            connectionRegistry.register(connection)
            checkNotCancelled()
            connection.connect()
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw httpFailure(connection, "无法下载 Whisper 校验清单")
            }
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
            if (!digest.equals(expectedManifestSha, ignoreCase = true)) {
                throw ManifestDigestMismatchException(
                    "Upstream checksum manifest verification failed: GitHub release metadata and downloaded checksum.txt do not match"
                )
            }
            return bytes.toString(Charsets.UTF_8)
        } finally {
            connectionRegistry.clear(connection)
            connection.disconnect()
        }
    }

    /**
     * Reads the SHA-256 digest GitHub publishes for the exact checksum.txt
     * release asset. TLS-authenticated GitHub metadata is the trust anchor;
     * if metadata is unavailable or ambiguous, installation fails closed.
     */
    private fun downloadManifestAssetDigest(): String {
        val connection = URL(RELEASE_METADATA_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "PersonalAI-Offline-ASR")
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        connection.setRequestProperty("Accept-Encoding", "identity")
        connection.setRequestProperty("Cache-Control", "no-cache")
        try {
            connectionRegistry.register(connection)
            checkNotCancelled()
            connection.connect()
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw httpFailure(connection, "无法获取 Whisper 发布版本的校验信息")
            }
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    checkNotCancelled()
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_RELEASE_METADATA_BYTES) {
                        "GitHub release metadata is unexpectedly large"
                    }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            val release = JSONObject(bytes.toString(Charsets.UTF_8))
            val assets = release.optJSONArray("assets")
                ?: throw IllegalStateException("GitHub release metadata has no asset list")
            val assetDigests = (0 until assets.length()).mapNotNull { index ->
                val asset = assets.optJSONObject(index) ?: return@mapNotNull null
                asset.optString("name") to asset.optString("digest")
            }
            return parseManifestAssetDigest(assetDigests)
        } finally {
            connectionRegistry.clear(connection)
            connection.disconnect()
        }
    }

    private fun downloadArchive(
        destination: File,
        onProgress: (AsrInstallProgress) -> Unit
    ) {
        // Preserve partial data after network failure or cancellation; the archive
        // SHA-256 from the freshly verified upstream manifest remains authoritative.
        if (destination.length() > ARCHIVE_BYTES) destination.delete()
        var offset = destination.length()
        if (offset == ARCHIVE_BYTES) {
            onProgress(AsrInstallProgress("Verifying existing Whisper download", offset, ARCHIVE_BYTES))
            return
        }

        val connection = URL(ARCHIVE_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "PersonalAI-Offline-ASR")
        connection.setRequestProperty("Accept-Encoding", "identity")
        if (offset > 0L) connection.setRequestProperty("Range", "bytes=$offset-")
        try {
            connectionRegistry.register(connection)
            checkNotCancelled()
            connection.connect()
            val response = connection.responseCode
            // A mirror may ignore Range and return 200; restart from byte zero rather than append.
            offset = resolveArchiveResumeOffset(
                offset,
                response,
                connection.getHeaderField("Content-Range"),
                ARCHIVE_BYTES
            ) ?: throw httpFailure(connection, "下载 Whisper 模型文件失败")

            val announcedLength = connection.contentLengthLong
            val expectedRemaining = ARCHIVE_BYTES - offset
            if (announcedLength > 0L) {
                require(announcedLength == expectedRemaining) { "Unexpected Whisper archive response size" }
            }
            onProgress(AsrInstallProgress(
                "Downloading Whisper model", offset, ARCHIVE_BYTES
            ))
            connection.inputStream.use { input ->
                FileOutputStream(destination, offset > 0L).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var received = 0L
                    val startedAtNanos = System.nanoTime()
                    while (true) {
                        checkNotCancelled()
                        val count = input.read(buffer)
                        if (count < 0) break
                        received += count
                        require(received <= expectedRemaining) { "Whisper archive exceeded its expected size" }
                        output.write(buffer, 0, count)
                        val total = offset + received
                        if (total % (512 * 1024) < count || total == ARCHIVE_BYTES) {
                            val elapsedSeconds = maxOf(1L, (System.nanoTime() - startedAtNanos) / 1_000_000_000L)
                            val speed = received / elapsedSeconds
                            val remaining = if (speed > 0L) (ARCHIVE_BYTES - total) / speed else 0L
                            onProgress(AsrInstallProgress(
                                "Downloading Whisper model", total, ARCHIVE_BYTES, speed, remaining
                            ))
                        }
                    }
                    output.fd.sync()
                    require(received == expectedRemaining) { "Whisper archive download was incomplete" }
                }
            }
            require(destination.length() == ARCHIVE_BYTES) { "Whisper archive has an invalid final size" }
        } finally {
            connectionRegistry.clear(connection)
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
                // Only regular files may be extracted; never follow tar symlinks or special entries.
                if (!entry.isFile) continue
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
        if (connectionRegistry.isCancelled() || Thread.currentThread().isInterrupted) {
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
        const val RELEASE_METADATA_URL =
            "https://api.github.com/repos/k2-fsa/sherpa-onnx/releases/tags/asr-models"
        const val CHECKSUM_ASSET_NAME = "checksum.txt"
        const val ENCODER_NAME = "tiny-encoder.int8.onnx"
        const val DECODER_NAME = "tiny-decoder.int8.onnx"
        const val TOKENS_NAME = "tiny-tokens.txt"
        private const val MAX_MODEL_FILE_BYTES = 100L * 1024L * 1024L
        private const val MAX_CHECKSUM_BYTES = 1024 * 1024
        private const val MAX_RELEASE_METADATA_BYTES = 2 * 1024 * 1024
        private const val MANIFEST_FETCH_ATTEMPTS = 2
        private const val MINIMUM_EXTRACTION_SPACE = 240L * 1024L * 1024L
        private const val CONNECT_TIMEOUT_MS = 30_000
        private const val READ_TIMEOUT_MS = 90_000
        private val CONTENT_RANGE_PATTERN = Regex("""bytes\s+(\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE)

        internal fun parseContentRange(header: String?): ParsedContentRange? {
            val match = header?.trim()?.let { CONTENT_RANGE_PATTERN.matchEntire(it) } ?: return null
            val start = match.groupValues[1].toLongOrNull() ?: return null
            val end = match.groupValues[2].toLongOrNull() ?: return null
            val total = match.groupValues[3].toLongOrNull() ?: return null
            if (start < 0L || end < start || total <= end) return null
            return ParsedContentRange(start, end, total)
        }

        /** Returns the safe file offset to use, or null for an HTTP status that must be reported. */
        internal fun resolveArchiveResumeOffset(
            offset: Long,
            responseCode: Int,
            contentRangeHeader: String?,
            archiveBytes: Long
        ): Long? {
            require(archiveBytes > 0L && offset in 0 until archiveBytes) {
                "Invalid partial Whisper archive offset"
            }
            return when {
                offset > 0L && responseCode == HttpURLConnection.HTTP_PARTIAL -> {
                    val range = parseContentRange(contentRangeHeader)
                        ?: throw IllegalStateException("Server returned an invalid Content-Range for Whisper resume")
                    require(
                        range.start == offset &&
                            range.endInclusive == archiveBytes - 1L &&
                            range.total == archiveBytes
                    ) { "Server returned a mismatched or incomplete Whisper resume range" }
                    offset
                }
                responseCode == HttpURLConnection.HTTP_OK -> 0L
                else -> null
            }
        }

        internal fun parseManifestAssetDigest(assets: List<Pair<String, String>>): String {
            val matches = assets.filter { it.first == CHECKSUM_ASSET_NAME }.mapNotNull { (_, digest) ->
                digest.takeIf { it.startsWith("sha256:") }
                    ?.removePrefix("sha256:")
                    ?.takeIf { it.matches(Regex("[a-fA-F0-9]{64}")) }
                    ?.lowercase()
            }
            check(matches.size == 1) {
                if (matches.isEmpty()) {
                    "GitHub release does not publish a valid SHA-256 digest for checksum.txt"
                } else {
                    "GitHub release contains ambiguous checksum.txt assets"
                }
            }
            return matches.single()
        }

        fun parseExpectedSha256(manifest: String, fileName: String): String {
            require(fileName.isNotBlank() && !fileName.contains("/") && !fileName.contains("\\")) {
                "Expected a plain archive filename"
            }
            // Upstream manifests may use sha256sum, BSD, or filename-first records.
            // Match the exact basename and require one SHA-256 token on one line.
            // Never infer a digest from ordering or accept ambiguous entries.
            val escapedName = Regex.escape(fileName)
            val exactNamePattern = Regex(
                """(?<![A-Za-z0-9._-])(?:.*/)?$escapedName(?![A-Za-z0-9._-)\\])"""
            )
            val sha256Pattern = Regex("""(?i)(?<![A-Fa-f0-9])[A-Fa-f0-9]{64}(?![A-Fa-f0-9])""")
            val matches = manifest.lineSequence().mapNotNull { rawLine ->
                val line = rawLine.removePrefix("\uFEFF").trim()
                if (line.isEmpty() || !exactNamePattern.containsMatchIn(line)) return@mapNotNull null
                val hashes = sha256Pattern.findAll(line).map { it.value.lowercase() }.toList()
                hashes.singleOrNull()
            }.toList()
            check(matches.size == 1) {
                if (matches.isEmpty()) "No exact SHA-256 checksum entry found for $fileName"
                else "Multiple checksum entries found for $fileName"
            }
            return matches.single()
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
