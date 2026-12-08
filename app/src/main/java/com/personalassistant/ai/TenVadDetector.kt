package com.personalassistant.ai

import android.content.Context
import android.os.Build
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Thin JNA binding for the pinned TEN VAD Android arm64 binary.
 * The library is downloaded into app-private storage and verified against
 * its Git blob object id before it is loaded. No audio leaves the device.
 */
class TenVadDetector private constructor(
    private val api: TenVadApi,
    private var handle: Pointer?,
    val version: String,
    private val hopSize: Int = HOP_SIZE
) : AutoCloseable {

    fun probability(samples: ShortArray): Float {
        check(handle != null) { "TEN VAD 已关闭。" }
        require(samples.size == hopSize) { "TEN VAD 需要每帧 $hopSize 个采样点。" }
        val probabilities = floatArrayOf(0f)
        val flags = intArrayOf(0)
        val result = api.ten_vad_process(
            handle!!, samples, NativeLong(samples.size.toLong()), probabilities, flags
        )
        check(result == 0 && probabilities[0].isFinite()) { "TEN VAD 音频分析失败。" }
        return probabilities[0].coerceIn(0f, 1f)
    }

    override fun close() {
        val current = handle ?: return
        val reference = PointerByReference(current)
        api.ten_vad_destroy(reference)
        handle = null
    }

    private interface TenVadApi : Library {
        fun ten_vad_create(handle: PointerByReference, hopSize: NativeLong, threshold: Float): Int
        fun ten_vad_process(
            handle: Pointer,
            audioData: ShortArray,
            audioDataLength: NativeLong,
            outProbability: FloatArray,
            outFlag: IntArray
        ): Int
        fun ten_vad_destroy(handle: PointerByReference): Int
        fun ten_vad_get_version(): String?
    }

    companion object {
        const val HOP_SIZE = 256 // 16 ms at 16 kHz
        const val DEFAULT_THRESHOLD = 0.5f
        private const val PINNED_COMMIT = "b425116336f400f1181a46ba2d58b913cc19d3e5"
        private const val ARM64_GIT_BLOB_SHA1 = "6dd5bccfef07ab011d8b5864f8f6ebfce0e2f0d6"
        private const val ARM64_BINARY_BYTES = 544_440L
        private const val DOWNLOAD_URL =
            "https://raw.githubusercontent.com/TEN-framework/ten-vad/$PINNED_COMMIT/lib/Android/arm64-v8a/libten_vad.so"

        /** Load only a previously verified library; never block offline mic startup on a download. */
        fun createIfInstalled(context: Context): TenVadDetector? {
            if (!Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }) return null
            return try {
                val libraryFile = File(
                    context.applicationContext.filesDir,
                    "native-libs/arm64-v8a/libten_vad.so"
                )
                if (!libraryFile.isFile || libraryFile.length() != ARM64_BINARY_BYTES ||
                    !verifyGitBlob(libraryFile)
                ) return null
                loadVerifiedLibrary(libraryFile)
            } catch (_: Exception) {
                null
            } catch (_: LinkageError) {
                null
            }
        }

        fun createOrNull(context: Context): TenVadDetector? {
            if (!Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }) return null
            return try {
                loadVerifiedLibrary(ensureLibrary(context.applicationContext))
            } catch (_: Exception) {
                null
            } catch (_: LinkageError) {
                null
            }
        }

        private fun loadVerifiedLibrary(libraryFile: File): TenVadDetector {
            val api = Native.load(libraryFile.absolutePath, TenVadApi::class.java)
            val handleRef = PointerByReference()
            check(api.ten_vad_create(handleRef, NativeLong(HOP_SIZE.toLong()), DEFAULT_THRESHOLD) == 0)
            val handle = handleRef.value ?: error("TEN VAD 未返回有效实例。")
            return TenVadDetector(api, handle, api.ten_vad_get_version() ?: "unknown")
        }

        private fun ensureLibrary(context: Context): File {
            val directory = File(context.filesDir, "native-libs/arm64-v8a")
            check(directory.exists() || directory.mkdirs()) { "无法创建 VAD 模型目录。" }
            val target = File(directory, "libten_vad.so")
            if (target.isFile && target.length() == ARM64_BINARY_BYTES && verifyGitBlob(target)) {
                return target
            }
            target.delete()
            val temporary = File(directory, "libten_vad.so.part")
            temporary.delete()
            val connection = (URL(DOWNLOAD_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "PersonalAI-Android")
            }
            try {
                connection.connect()
                check(connection.responseCode in 200..299) { "TEN VAD 下载失败：HTTP ${connection.responseCode}" }
                connection.inputStream.use { input ->
                    temporary.outputStream().buffered().use { output -> input.copyTo(output) }
                }
                check(temporary.length() == ARM64_BINARY_BYTES && verifyGitBlob(temporary)) {
                    "TEN VAD 文件校验失败，已拒绝加载。"
                }
                check(temporary.renameTo(target)) { "无法保存 TEN VAD 动态库。" }
            } finally {
                connection.disconnect()
                temporary.delete()
            }
            return target
        }

        private fun verifyGitBlob(file: File): Boolean {
            val digest = MessageDigest.getInstance("SHA-1")
            digest.update("blob ${file.length()}\u0000".toByteArray(Charsets.US_ASCII))
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) } == ARM64_GIT_BLOB_SHA1
        }
    }
}
