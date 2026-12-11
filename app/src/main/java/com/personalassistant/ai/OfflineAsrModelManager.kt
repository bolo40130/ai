package com.personalassistant.ai

import android.os.StatFs
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.SSLException
import org.json.JSONObject

internal data class ParsedContentRange(
    val start: Long,
    val endInclusive: Long,
    val total: Long
)

internal data class WhisperReleaseAsset(
    val name: String,
    val sizeBytes: Long,
    val sha256: String,
    val downloadUrl: String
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

/** Restores the last verified model when the process was killed during publication. */
internal object InterruptedModelInstallRecovery {
    fun restorePrevious(
        target: File,
        previous: File,
        verifyTarget: () -> Boolean
    ): Boolean {
        if (!previous.exists()) return false
        when {
            !target.exists() -> {
                require(previous.renameTo(target)) {
                    "Cannot recover the previous ASR model after an interrupted install"
                }
            }
            verifyTarget() -> previous.deleteRecursively()
            else -> {
                target.deleteRecursively()
                require(previous.renameTo(target)) {
                    "Cannot restore the previous ASR model after an interrupted install"
                }
            }
        }
        return true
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
        return archive.isFile && archive.length() in 1L..MAX_ARCHIVE_BYTES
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
        if (previous.exists()) cachedInstalledModel = null
        val recoveredPrevious = InterruptedModelInstallRecovery.restorePrevious(
            target = modelDirectory,
            previous = previous,
            verifyTarget = { installedModel() != null }
        )
        if (recoveredPrevious) {
            cachedInstalledModel = null
            installedModel()?.let {
                onProgress(AsrInstallProgress("Restored verified Whisper model"))
                return it
            }
        }
        // A killed extraction may leave a large staging tree; it is never publishable.
        staging.deleteRecursively()
        onProgress(AsrInstallProgress("正在获取官方模型版本与校验信息"))
        val resolvedAssets = resolveVerifiedReleaseAssets()
        val archiveAsset = resolvedAssets.archive
        val archiveBytes = archiveAsset.sizeBytes
        val archive = File(parent, "$ARCHIVE_NAME.part")
        if (archive.length() > archiveBytes) archive.delete()
        val remainingArchiveBytes =
            (archiveBytes - archive.length().coerceIn(0L, archiveBytes)).coerceAtLeast(0L)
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

        val expectedArchiveSha = archiveAsset.sha256
        try {
            checkNotCancelled()
            downloadAndVerifyArchive(archive, archiveAsset, onProgress)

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
    private data class ResolvedReleaseAssets(
        val archive: WhisperReleaseAsset
    )

    /**
     * Resolve both official assets from the pinned upstream release tag. The
     * GitHub API digest authenticates checksum.txt; its contents authenticate
     * the archive. If GitHub also publishes an archive digest, cross-check it.
     * No APK-pinned checksum or archive size is used at runtime.
     */
    private fun resolveVerifiedReleaseAssets(): ResolvedReleaseAssets {
        var lastMismatch: ManifestDigestMismatchException? = null
        repeat(MANIFEST_FETCH_ATTEMPTS) { attempt ->
            checkNotCancelled()
            val assets = downloadReleaseAssets()
            val checksumAsset = requireUniqueAsset(
                assets, CHECKSUM_ASSET_NAME, MAX_CHECKSUM_BYTES.toLong(), requireDigest = true
            )
            val archiveAsset = requireUniqueAsset(assets, ARCHIVE_NAME, MAX_ARCHIVE_BYTES)
            try {
                val manifest = downloadChecksumManifestWithRetries(checksumAsset)
                val manifestArchiveSha = parseExpectedSha256(manifest, ARCHIVE_NAME)
                if (archiveAsset.sha256.isNotBlank() &&
                    !manifestArchiveSha.equals(archiveAsset.sha256, ignoreCase = true)
                ) {
                    throw ManifestDigestMismatchException(
                        "Official Whisper checksum manifest and Release asset metadata disagree"
                    )
                }
                return ResolvedReleaseAssets(archiveAsset.copy(sha256 = manifestArchiveSha))
            } catch (error: ManifestDigestMismatchException) {
                lastMismatch = error
                if (attempt == MANIFEST_FETCH_ATTEMPTS - 1) throw error
                // Refresh the complete Release asset metadata once. This handles
                // the short interval in which GitHub replaces an asset and its digest.
            }
        }
        throw lastMismatch ?: IllegalStateException("Unable to verify official Whisper release assets")
    }

    private class ManifestDigestMismatchException(message: String) : IllegalStateException(message)

    private fun requireUniqueAsset(
        assets: List<WhisperReleaseAsset>,
        name: String,
        maximumBytes: Long,
        requireDigest: Boolean = false
    ): WhisperReleaseAsset {
        val matches = assets.filter { it.name == name }
        check(matches.size == 1) {
            if (matches.isEmpty()) "GitHub Release is missing required asset: $name"
            else "GitHub Release contains duplicate assets named: $name"
        }
        val asset = matches.single()
        require(asset.sizeBytes in 1L..maximumBytes) {
            "Official asset $name has an invalid or unsupported size"
        }
        if (requireDigest) {
            require(asset.sha256.matches(Regex("[a-fA-F0-9]{64}"))) {
                "GitHub Release does not publish a valid SHA-256 digest for $name"
            }
        }
        val url = URL(asset.downloadUrl)
        require(url.protocol.equals("https", ignoreCase = true) &&
            url.host.equals("github.com", ignoreCase = true) &&
            url.path.startsWith("/k2-fsa/sherpa-onnx/releases/download/")) {
            "Official asset $name has an unexpected download URL"
        }
        return asset
    }

    private fun downloadChecksumManifestWithRetries(asset: WhisperReleaseAsset): String {
        var lastError: Exception? = null
        repeat(MANIFEST_DOWNLOAD_ATTEMPTS) { attempt ->
            checkNotCancelled()
            try {
                return downloadChecksumManifestOnce(asset)
            } catch (error: Exception) {
                lastError = error
                if (error is ManifestDigestMismatchException ||
                    error.message?.contains("HTTP 404", ignoreCase = true) == true
                ) {
                    throw ManifestDigestMismatchException(
                        "Official checksum asset changed while it was being downloaded"
                    )
                }
                if (attempt == MANIFEST_DOWNLOAD_ATTEMPTS - 1 ||
                    !shouldRetryTransientDownload(error)
                ) {
                    throw error
                }
                try {
                    Thread.sleep(MANIFEST_RETRY_BASE_DELAY_MS shl attempt)
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw interrupted
                }
            }
        }
        throw lastError ?: java.io.IOException("Whisper checksum manifest download failed")
    }

    private fun downloadChecksumManifestOnce(asset: WhisperReleaseAsset): String {
        val connection = URL(asset.downloadUrl).openConnection() as HttpURLConnection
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
            if (bytes.size.toLong() != asset.sizeBytes) {
                throw ManifestDigestMismatchException(
                    "Downloaded Whisper checksum manifest size differs from current Release metadata"
                )
            }
            val digest = sha256(bytes)
            if (!digest.equals(asset.sha256, ignoreCase = true)) {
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
     * Reads the official release asset inventory. The release tag and repository
     * are fixed by RELEASE_METADATA_URL; asset name, URL, size and digest are
     * resolved at runtime and validated before any asset is downloaded.
     */
    private fun downloadReleaseAssets(): List<WhisperReleaseAsset> {
        var lastError: Exception? = null
        repeat(METADATA_DOWNLOAD_ATTEMPTS) { attempt ->
            checkNotCancelled()
            try {
                return downloadReleaseAssetsOnce()
            } catch (error: Exception) {
                lastError = error
                if (attempt == METADATA_DOWNLOAD_ATTEMPTS - 1 || !shouldRetryTransientDownload(error)) {
                    throw error
                }
                try {
                    Thread.sleep(METADATA_RETRY_BASE_DELAY_MS shl attempt)
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw interrupted
                }
            }
        }
        throw lastError ?: java.io.IOException("Unable to fetch official Whisper release metadata")
    }

    private fun downloadReleaseAssetsOnce(): List<WhisperReleaseAsset> {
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
            return parseReleaseAssets(bytes.toString(Charsets.UTF_8))
        } finally {
            connectionRegistry.clear(connection)
            connection.disconnect()
        }
    }

    private fun downloadAndVerifyArchive(
        archive: File,
        asset: WhisperReleaseAsset,
        onProgress: (AsrInstallProgress) -> Unit
    ) {
        repeat(ARCHIVE_INTEGRITY_ATTEMPTS) { attempt ->
            downloadArchiveWithRetries(archive, asset, onProgress)
            onProgress(AsrInstallProgress("Verifying downloaded model"))
            val actualSha = sha256(archive)
            if (actualSha.equals(asset.sha256, ignoreCase = true)) return
            if (archive.exists() && !archive.delete()) {
                throw java.io.IOException("Cannot remove an unverified Whisper archive")
            }
            if (attempt == ARCHIVE_INTEGRITY_ATTEMPTS - 1) {
                throw IllegalStateException(
                    "Whisper archive SHA-256 mismatch after a clean redownload. The file was rejected."
                )
            }
            onProgress(AsrInstallProgress("下载文件校验未通过，正在清除缓存并重新下载"))
        }
    }

    private fun downloadArchiveWithRetries(
        destination: File,
        asset: WhisperReleaseAsset,
        onProgress: (AsrInstallProgress) -> Unit
    ) {
        var lastError: Exception? = null
        repeat(ARCHIVE_DOWNLOAD_ATTEMPTS) { attempt ->
            checkNotCancelled()
            try {
                downloadArchive(destination, asset, onProgress)
                return
            } catch (error: Exception) {
                lastError = error
                if (attempt == ARCHIVE_DOWNLOAD_ATTEMPTS - 1 || !shouldRetryTransientDownload(error)) {
                    throw error
                }
                val delayMs = ARCHIVE_RETRY_BASE_DELAY_MS shl attempt
                onProgress(AsrInstallProgress(
                    "网络暂时中断，" + (delayMs / 1000) + " 秒后自动续传",
                    destination.length().coerceAtMost(asset.sizeBytes),
                    asset.sizeBytes
                ))
                try {
                    Thread.sleep(delayMs)
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw interrupted
                }
            }
        }
        throw lastError ?: java.io.IOException("Whisper archive download failed")
    }

    private fun downloadArchive(
        destination: File,
        asset: WhisperReleaseAsset,
        onProgress: (AsrInstallProgress) -> Unit
    ) {
        // Keep resumable bytes only against the currently discovered asset size.
        val expectedBytes = asset.sizeBytes
        if (destination.length() > expectedBytes) destination.delete()
        var offset = destination.length()
        if (offset == expectedBytes) {
            onProgress(AsrInstallProgress("Verifying existing Whisper download", offset, expectedBytes))
            return
        }

        val connection = URL(asset.downloadUrl).openConnection() as HttpURLConnection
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
            if (offset > 0L && response == HttpURLConnection.HTTP_PARTIAL) {
                val range = parseContentRange(connection.getHeaderField("Content-Range"))
                    ?: throw IllegalStateException("Server returned an invalid Content-Range for Whisper resume")
                require(range.start == offset && range.endInclusive == expectedBytes - 1L && range.total == expectedBytes) {
                    "Server returned a mismatched or incomplete Whisper resume range"
                }
            } else if (response == HttpURLConnection.HTTP_OK) {
                // A mirror may ignore Range. Restart from byte zero rather than append.
                offset = 0L
            } else {
                throw httpFailure(connection, "下载 Whisper 模型文件失败")
            }

            val announcedLength = connection.contentLengthLong
            val expectedRemaining = expectedBytes - offset
            if (announcedLength > 0L) {
                require(announcedLength == expectedRemaining) { "Unexpected Whisper archive response size" }
            }
            onProgress(AsrInstallProgress(
                "Downloading Whisper model", offset, expectedBytes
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
                        if (total % (512 * 1024) < count || total == expectedBytes) {
                            val elapsedSeconds = maxOf(1L, (System.nanoTime() - startedAtNanos) / 1_000_000_000L)
                            val speed = received / elapsedSeconds
                            val remaining = if (speed > 0L) (expectedBytes - total) / speed else 0L
                            onProgress(AsrInstallProgress(
                                "Downloading Whisper model", total, expectedBytes, speed, remaining
                            ))
                        }
                    }
                    output.fd.sync()
                    if (received != expectedRemaining) {
                        throw java.io.IOException(
                            "Whisper archive download was incomplete: received " +
                                received + " of " + expectedRemaining + " bytes"
                        )
                    }
                }
            }
            require(destination.length() == expectedBytes) { "Whisper archive has an invalid final size" }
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
        const val ARCHIVE_NAME = "sherpa-onnx-whisper-tiny.tar.bz2"
        private const val MAX_ARCHIVE_BYTES = 2L * 1024L * 1024L * 1024L
        const val RELEASE_METADATA_URL =
            "https://api.github.com/repos/k2-fsa/sherpa-onnx/releases/tags/asr-models"
        const val CHECKSUM_ASSET_NAME = "checksum.txt"
        private const val ARCHIVE_DOWNLOAD_ATTEMPTS = 3
        private const val ARCHIVE_RETRY_BASE_DELAY_MS = 1_500L
        private const val ARCHIVE_INTEGRITY_ATTEMPTS = 2
        private const val MANIFEST_DOWNLOAD_ATTEMPTS = 3
        private const val MANIFEST_RETRY_BASE_DELAY_MS = 1_000L
        private const val METADATA_DOWNLOAD_ATTEMPTS = 3
        private const val METADATA_RETRY_BASE_DELAY_MS = 1_500L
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

        internal fun shouldRetryTransientDownload(error: Throwable): Boolean {
            val chain = generateSequence(error) { it.cause }.take(8).toList()
            if (chain.any { it is InterruptedException || it is SSLException }) return false
            if (chain.any {
                it is SocketTimeoutException ||
                    it is SocketException ||
                    it is ConnectException ||
                    it is UnknownHostException
            }) return true
            val messages = chain.mapNotNull { it.message }.joinToString(" ").lowercase()
            return messages.contains("http 429") ||
                messages.contains("api rate limit exceeded") ||
                Regex("""http 5\d\d""").containsMatchIn(messages) ||
                messages.contains("whisper archive download was incomplete")
        }

        internal fun parseContentRange(header: String?): ParsedContentRange? {
            val match = header?.trim()?.let { CONTENT_RANGE_PATTERN.matchEntire(it) } ?: return null
            val start = match.groupValues[1].toLongOrNull() ?: return null
            val end = match.groupValues[2].toLongOrNull() ?: return null
            val total = match.groupValues[3].toLongOrNull() ?: return null
            if (start < 0L || end < start || total <= end) return null
            return ParsedContentRange(start, end, total)
        }

        internal fun parseReleaseAssets(json: String): List<WhisperReleaseAsset> {
            val release = JSONObject(json)
            require(release.optString("tag_name") == "asr-models") {
                "GitHub returned an unexpected Whisper release tag"
            }
            val assets = release.optJSONArray("assets")
                ?: throw IllegalStateException("GitHub release metadata has no asset list")
            val parsed = (0 until assets.length()).mapNotNull { index ->
                val item = assets.optJSONObject(index) ?: return@mapNotNull null
                val name = item.optString("name", "")
                if (name != CHECKSUM_ASSET_NAME && name != ARCHIVE_NAME) return@mapNotNull null
                require(item.optString("state", "uploaded") == "uploaded") {
                    "GitHub Release asset $name is not fully uploaded"
                }
                val rawDigest = item.opt("digest")
                val digest = if (rawDigest == null || rawDigest == JSONObject.NULL) ""
                    else rawDigest.toString().removePrefix("sha256:")
                val size = item.optLong("size", -1L)
                val downloadUrl = item.optString("browser_download_url", "")
                if (name == CHECKSUM_ASSET_NAME) {
                    require(digest.matches(Regex("[a-fA-F0-9]{64}"))) {
                        "GitHub Release asset $name has no valid SHA-256 digest"
                    }
                } else {
                    require(digest.isEmpty() || digest.matches(Regex("[a-fA-F0-9]{64}"))) {
                        "GitHub Release asset $name has an invalid optional SHA-256 digest"
                    }
                }
                require(size > 0L && downloadUrl.isNotBlank()) {
                    "GitHub Release asset $name has incomplete metadata"
                }
                WhisperReleaseAsset(name, size, digest.lowercase(), downloadUrl)
            }
            listOf(CHECKSUM_ASSET_NAME, ARCHIVE_NAME).forEach { requiredName ->
                val count = parsed.count { it.name == requiredName }
                require(count == 1) {
                    "GitHub Release must contain exactly one $requiredName asset"
                }
            }
            return parsed
        }

        fun parseExpectedSha256(manifest: String, fileName: String): String {
            require(fileName.isNotBlank() && !fileName.contains("/") && !fileName.contains("\\")) {
                "Expected a plain archive filename"
            }
            val digestPattern = Regex("[a-fA-F0-9]{64}")
            val matches = manifest.lineSequence().mapNotNull { rawLine ->
                val line = rawLine.removePrefix("\uFEFF").trim()
                if (line.isEmpty()) return@mapNotNull null

                // The upstream XDcobra/checksum action writes exactly:
                // asset-name<TAB>sha256-hex. Parse this format explicitly.
                val tabFields = line.split('\t', limit = 2)
                val pair = if (tabFields.size == 2 && digestPattern.matches(tabFields[1].trim())) {
                    tabFields[1].trim() to tabFields[0].trim()
                } else {
                    val digestFirst = Regex("""^([a-fA-F0-9]{64})\s+\*?(.+?)$""")
                    val digestLast = Regex("""^(.+?)\s+([a-fA-F0-9]{64})$""")
                    val bsd = Regex("""^SHA256\s*\((.+)\)\s*=\s*([a-fA-F0-9]{64})$""", RegexOption.IGNORE_CASE)
                    digestFirst.matchEntire(line)?.let {
                        it.groupValues[1] to it.groupValues[2]
                    } ?: bsd.matchEntire(line)?.let {
                        it.groupValues[2] to it.groupValues[1]
                    } ?: digestLast.matchEntire(line)?.let {
                        it.groupValues[2] to it.groupValues[1]
                    } ?: return@mapNotNull null
                }

                val listedName = pair.second.trim()
                    .removePrefix("\"").removeSuffix("\"")
                    .removePrefix("'").removeSuffix("'")
                    .removePrefix("*")
                    .replace('\\', '/')
                    .substringAfterLast('/')
                    .trim()
                pair.first.lowercase().takeIf { listedName == fileName }
            }.toList()
            check(matches.size == 1) {
                if (matches.isEmpty()) "No exact checksum found for $fileName"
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
