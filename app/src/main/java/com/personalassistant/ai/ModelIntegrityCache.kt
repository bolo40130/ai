package com.personalassistant.ai

import java.io.File

/**
 * Persists the successful SHA-256 verification of an app-private model file.
 * The file fingerprint is checked on later launches so a large model does not
 * need to be read and hashed again unless its size or modification time changes.
 */
internal class ModelIntegrityCache(
    private val modelFile: File,
    private val expectedSha256: String
) {
    private val markerFile: File
        get() = File(modelFile.absoluteFile.parentFile, modelFile.name + ".verified")

    fun isVerified(): Boolean {
        if (!modelFile.isFile || !markerFile.isFile) return false
        val metadata = runCatching {
            markerFile.readLines().mapNotNull { line ->
                val separator = line.indexOf('=')
                if (separator <= 0) null
                else line.substring(0, separator) to line.substring(separator + 1)
            }.toMap()
        }.getOrNull() ?: return false
        return metadata["sha256"]?.equals(expectedSha256, ignoreCase = true) == true &&
            metadata["length"] == modelFile.length().toString() &&
            metadata["modified"] == modelFile.lastModified().toString()
    }

    /** Call only after the actual file SHA-256 has been checked against the pin. */
    fun markVerified(actualSha256: String): Boolean {
        if (!modelFile.isFile || !actualSha256.equals(expectedSha256, ignoreCase = true)) return false
        val parent = markerFile.parentFile ?: return false
        if (!parent.exists() && !parent.mkdirs()) return false
        val contents = "sha256=$expectedSha256\n" +
            "length=${modelFile.length()}\n" +
            "modified=${modelFile.lastModified()}\n"
        val temporary = File(parent, markerFile.name + ".tmp")
        val published = runCatching {
            temporary.writeText(contents)
            temporary.renameTo(markerFile)
        }.getOrDefault(false)
        if (!published) temporary.delete()
        return published
    }

    fun invalidate() {
        markerFile.delete()
        File(markerFile.parentFile, markerFile.name + ".tmp").delete()
    }
}
