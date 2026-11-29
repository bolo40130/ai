package com.personalassistant.ai

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Immutable manifest for the minimum ZONOS3 GGUF runtime bundle.
 * SHA-256 values are published in Zyphra's model conversion metadata.
 */
object TtsModelStore {
    const val SOURCE_REVISION = "d78708d60375ab377501bad854bfe111b0b28d63"

    data class Asset(
        val id: String,
        val fileName: String,
        val url: String,
        val bytes: Long,
        val sha256: String
    )

    val backbone = Asset(
        id = "backbone",
        fileName = "backbone-ptq.gguf",
        url = "https://huggingface.co/Zyphra/ZONOS3-Mini/resolve/d78708d60375ab377501bad854bfe111b0b28d63/gguf/zonos3-ptq.gguf",
        bytes = 663_150_624L,
        sha256 = "66fceb6d73a8c30bde80249e4112bb308380ab7f3384fa11c8e4048115e4ceec"
    )

    val decoder = Asset(
        id = "decoder",
        fileName = "zac-keep2.gguf",
        url = "https://huggingface.co/Zyphra/ZONOS3-Mini/resolve/d78708d60375ab377501bad854bfe111b0b28d63/gguf/zac-keep2.gguf",
        bytes = 452_325_440L,
        sha256 = "834e5b70b88294afc3c702a478487e0664dcc6b574c16fc6167d72444aabeafd"
    )

    fun file(context: Context, asset: Asset): File {
        val directory = context.getExternalFilesDir("voice_models") ?: File(context.filesDir, "voice_models")
        if (!directory.exists()) directory.mkdirs()
        return File(directory, asset.fileName)
    }

    fun isValid(file: File, asset: Asset): Boolean {
        val integrityCache = ModelIntegrityCache(file, asset.sha256)
        if (!file.isFile || file.length() != asset.bytes) {
            integrityCache.invalidate()
            return false
        }
        if (integrityCache.isVerified()) return true
        val actualSha = sha256(file)
        val valid = actualSha.equals(asset.sha256, ignoreCase = true)
        if (valid) integrityCache.markVerified(actualSha) else integrityCache.invalidate()
        return valid
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { stream ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
