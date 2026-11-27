package com.personalassistant.ai

import android.content.SharedPreferences
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Portable encrypted backup for memory, vocabulary and all three voice profiles. */
class PortableAppBackup(
    private val cacheDirectory: File,
    private val voiceDirectory: File,
    private val memoryStore: LocalMemoryStore,
    private val voicePreferences: SharedPreferences,
    private val voiceVault: VoiceSampleVault
) {
    fun createEncryptedBackup(destination: File, password: CharArray) {
        val work = File(cacheDirectory, "portable-backup-create").apply { deleteRecursively(); check(mkdirs()) }
        try {
            val archive = File(work, "personal-ai-backup.zip")
            ZipOutputStream(FileOutputStream(archive)).use { zip ->
                putBytes(zip, "memory.json", memoryStore.exportSnapshotForBackup().toByteArray(Charsets.UTF_8))
                val manifest = JSONObject().put("format", FORMAT_VERSION).put("profiles", JSONObject())
                for (language in LANGUAGES) {
                    val profile = JSONObject()
                    val source = importedFile(language)
                    if (source != null) {
                        val plain = File(work, "source-" + language + ".tmp")
                        try {
                            if (voiceVault.isEncrypted(source)) voiceVault.decryptFile(source, plain, language, "source")
                            else source.copyTo(plain, overwrite = true)
                            require(plain.length() in 1..MAX_SOURCE_BYTES)
                            putFile(zip, "voice/" + language + "/source.bin", plain)
                            profile.put("hasSource", true)
                        } finally { plain.delete() }
                    } else profile.put("hasSource", false)

                    val prepared = File(voiceDirectory, "voice_reference_" + language + "_prepared.venc")
                    if (prepared.isFile) {
                        val plain = File(work, "prepared-" + language + ".tmp")
                        try {
                            voiceVault.decryptFile(prepared, plain, language, "prepared")
                            require(plain.length() in 45..MAX_PREPARED_BYTES)
                            putFile(zip, "voice/" + language + "/prepared.wav", plain)
                            profile.put("hasPrepared", true)
                        } finally { plain.delete() }
                    } else profile.put("hasPrepared", false)

                    val embedding = File(voiceDirectory, "voice_embedding_" + language + ".venc")
                    if (embedding.isFile) {
                        val plain = File(work, "embedding-" + language + ".tmp")
                        try {
                            voiceVault.decryptFile(embedding, plain, language, "embedding")
                            validateEmbedding(plain)
                            putFile(zip, "voice/" + language + "/embedding.bin", plain)
                            profile.put("hasEmbedding", true)
                        } finally { plain.delete() }
                    } else profile.put("hasEmbedding", false)

                    profile.put("displayName", voicePreferences.getString("imported_display_name_" + language, "") ?: "")
                    profile.put("mimeType", voicePreferences.getString("imported_mime_type_" + language, "audio/*") ?: "audio/*")
                    profile.put("durationMs", voicePreferences.getLong("imported_duration_ms_" + language, 0L))
                    profile.put("preparedDurationMs", voicePreferences.getLong("prepared_duration_ms_" + language, 0L))
                    profile.put("preparedStartSeconds", voicePreferences.getInt("prepared_start_seconds_" + language, 0))
                    profile.put("preparedVoicedRatio", voicePreferences.getFloat("prepared_voiced_ratio_" + language, 0f).toDouble())
                    manifest.getJSONObject("profiles").put(language, profile)
                }
                putBytes(zip, "manifest.json", manifest.toString().toByteArray(Charsets.UTF_8))
            }
            require(archive.length() in 1..MAX_ARCHIVE_BYTES)
            PortableBackupCrypto.encryptFile(archive, destination, password)
        } finally { work.deleteRecursively() }
    }

    fun restoreEncryptedBackup(source: File, password: CharArray) {
        val work = File(cacheDirectory, "portable-backup-restore").apply { deleteRecursively(); check(mkdirs()) }
        try {
            val archive = File(work, "decrypted.zip")
            PortableBackupCrypto.decryptFile(source, archive, password)
            val staged = File(work, "staged").apply { mkdirs() }
            val entries = extractAllowListed(archive, staged)
            val memoryFile = entries["memory.json"] ?: throw IllegalArgumentException("备份缺少记忆数据。")
            val manifestFile = entries["manifest.json"] ?: throw IllegalArgumentException("备份缺少档案清单。")
            val manifest = JSONObject(manifestFile.readText(Charsets.UTF_8))
            require(manifest.optInt("format", -1) == FORMAT_VERSION)
            val profiles = manifest.optJSONObject("profiles") ?: throw IllegalArgumentException("备份声音档案清单无效。")
            val profileData = LANGUAGES.associateWith { language ->
                profiles.optJSONObject(language) ?: throw IllegalArgumentException("缺少声音档案清单：" + language)
            }
            validateProfileEntries(entries, profileData)
            restoreTransaction(memoryFile, entries, profileData, work)
        } finally { work.deleteRecursively() }
    }

    private fun restoreTransaction(memoryFile: File, entries: Map<String, File>, profiles: Map<String, JSONObject>, work: File) {
        val oldMemory = memoryStore.exportSnapshotForBackup()
        val prefsKeys = LANGUAGES.flatMap { language ->
            listOf("imported_file_name_" + language, "imported_display_name_" + language,
                "imported_mime_type_" + language, "imported_duration_ms_" + language,
                "prepared_duration_ms_" + language, "prepared_start_seconds_" + language, "prepared_voiced_ratio_" + language)
        }
        val oldPrefs = prefsKeys.associateWith { voicePreferences.all[it] }
        val rollback = File(work, "rollback").apply { mkdirs() }
        val finalFiles = linkedMapOf<File, File?>()
        val newPrefs = mutableMapOf<String, Any?>()
        val stageEncrypted = File(voiceDirectory, ".restore-stage").apply { deleteRecursively(); mkdirs() }
        var filesTouched = false
        try {
            for (language in LANGUAGES) {
                val profile = profiles.getValue(language)
                val oldSourceName = voicePreferences.getString("imported_file_name_" + language, null)
                val targets = listOf(
                    File(voiceDirectory, "imported_reference_" + language + "_portable.venc"),
                    File(voiceDirectory, "voice_reference_" + language + "_prepared.venc"),
                    File(voiceDirectory, "voice_embedding_" + language + ".venc")
                )
                val oldSource = oldSourceName?.let { File(voiceDirectory, it) }
                if (oldSource != null && oldSource != targets[0] && oldSource.isFile) finalFiles.putIfAbsent(oldSource, null)
                val stagedAssets = listOf(entries["voice/" + language + "/source.bin"],
                    entries["voice/" + language + "/prepared.wav"], entries["voice/" + language + "/embedding.bin"])
                val kinds = listOf("source", "prepared", "embedding")
                for (index in targets.indices) {
                    val plain = stagedAssets[index]
                    if (plain != null) {
                        val encrypted = File(stageEncrypted, language + "_" + kinds[index] + ".venc")
                        voiceVault.encryptFile(plain, encrypted, language, kinds[index])
                        val verify = File(work, "verify_" + language + "_" + kinds[index] + ".tmp")
                        try { voiceVault.decryptFile(encrypted, verify, language, kinds[index]) }
                        finally { verify.delete() }
                        finalFiles[targets[index]] = encrypted
                    } else finalFiles.putIfAbsent(targets[index], null)
                }
                if (stagedAssets[0] != null) {
                    newPrefs["imported_file_name_" + language] = targets[0].name
                    newPrefs["imported_display_name_" + language] = profile.optString("displayName", "")
                    newPrefs["imported_mime_type_" + language] = profile.optString("mimeType", "audio/*")
                    newPrefs["imported_duration_ms_" + language] = profile.optLong("durationMs", 0L)
                } else {
                    newPrefs["imported_file_name_" + language] = null
                    newPrefs["imported_display_name_" + language] = null
                    newPrefs["imported_mime_type_" + language] = null
                    newPrefs["imported_duration_ms_" + language] = null
                }
                newPrefs["prepared_duration_ms_" + language] = profile.optLong("preparedDurationMs", 0L).takeIf { stagedAssets[1] != null }
                newPrefs["prepared_start_seconds_" + language] = profile.optInt("preparedStartSeconds", 0).takeIf { stagedAssets[1] != null }
                newPrefs["prepared_voiced_ratio_" + language] = profile.optDouble("preparedVoicedRatio", 0.0).toFloat().takeIf { stagedAssets[1] != null }
            }

            finalFiles.keys.forEachIndexed { index, file ->
                if (file.isFile) file.copyTo(File(rollback, "old_" + index + ".bin"), overwrite = true)
            }
            filesTouched = true
            finalFiles.forEach { (target, stagedFile) ->
                if (stagedFile == null) {
                    if (target.exists() && !target.delete()) throw IllegalStateException("无法替换旧声音档案。")
                } else {
                    Files.move(stagedFile.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                }
            }
            val editor = voicePreferences.edit()
            for ((key, value) in newPrefs) putPreference(editor, key, value)
            check(editor.commit()) { "无法保存恢复后的声音档案设置。" }
            memoryStore.restoreSnapshotFromBackup(memoryFile.readText(Charsets.UTF_8))
        } catch (error: Exception) {
            runCatching { memoryStore.restoreSnapshotFromBackup(oldMemory) }
            val editor = voicePreferences.edit()
            for ((key, value) in oldPrefs) putPreference(editor, key, value)
            runCatching { editor.commit() }
            if (filesTouched) {
                finalFiles.keys.forEachIndexed { index, file ->
                    val backup = File(rollback, "old_" + index + ".bin")
                    if (backup.isFile) backup.copyTo(file, overwrite = true) else file.delete()
                }
            }
            throw error
        } finally { stageEncrypted.deleteRecursively() }
    }

    private fun putPreference(editor: SharedPreferences.Editor, key: String, value: Any?) {
        when (value) {
            null -> editor.remove(key)
            is String -> editor.putString(key, value)
            is Long -> editor.putLong(key, value)
            is Int -> editor.putInt(key, value)
            is Float -> editor.putFloat(key, value)
        }
    }

    private fun validateProfileEntries(entries: Map<String, File>, profiles: Map<String, JSONObject>) {
        for (language in LANGUAGES) {
            val profile = profiles.getValue(language)
            val source = entries["voice/" + language + "/source.bin"]
            val prepared = entries["voice/" + language + "/prepared.wav"]
            val embedding = entries["voice/" + language + "/embedding.bin"]
            require(profile.optBoolean("hasSource") == (source != null))
            require(profile.optBoolean("hasPrepared") == (prepared != null))
            require(profile.optBoolean("hasEmbedding") == (embedding != null))
            require(source == null || source.length() in 1..MAX_SOURCE_BYTES)
            require(prepared == null || prepared.length() in 45..MAX_PREPARED_BYTES)
            require(embedding == null || embedding.length() == EMBEDDING_BYTES)
            require(prepared == null || source != null)
            require(embedding == null || prepared != null)
            if (prepared != null) {
                FileInputStream(prepared).use { input ->
                    val header = ByteArray(12)
                    var offset = 0
                    while (offset < header.size) {
                        val count = input.read(header, offset, header.size - offset)
                        if (count < 0) throw IllegalArgumentException("WAV 文件头不完整。")
                        offset += count
                    }
                    require(String(header, 0, 4) == "RIFF" && String(header, 8, 4) == "WAVE")
                }
            }
            if (embedding != null) validateEmbedding(embedding)
        }
    }

    private fun validateEmbedding(file: File) {
        require(file.length() == EMBEDDING_BYTES)
        FileInputStream(file).use { input ->
            val bytes = ByteArray(EMBEDDING_BYTES.toInt())
            var offset = 0
            while (offset < bytes.size) {
                val count = input.read(bytes, offset, bytes.size - offset)
                if (count < 0) throw IllegalArgumentException("说话人特征文件不完整。")
                offset += count
            }
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(192) { require(buffer.float.isFinite()) { "说话人特征包含无效数值。" } }
        }
    }

    private fun extractAllowListed(archive: File, destination: File): Map<String, File> {
        val allowed = buildSet {
            add("memory.json"); add("manifest.json")
            for (language in LANGUAGES) {
                add("voice/" + language + "/source.bin")
                add("voice/" + language + "/prepared.wav")
                add("voice/" + language + "/embedding.bin")
            }
        }
        val limits = buildMap {
            put("memory.json", MAX_MEMORY_BYTES); put("manifest.json", MAX_MANIFEST_BYTES)
            for (language in LANGUAGES) {
                put("voice/" + language + "/source.bin", MAX_SOURCE_BYTES)
                put("voice/" + language + "/prepared.wav", MAX_PREPARED_BYTES)
                put("voice/" + language + "/embedding.bin", EMBEDDING_BYTES)
            }
        }
        val found = linkedMapOf<String, File>()
        var total = 0L
        ZipInputStream(FileInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(!entry.isDirectory && entry.name in allowed) { "备份包含不受支持的文件路径。" }
                require(!found.containsKey(entry.name)) { "备份包含重复文件。" }
                val output = File(destination, "entry_" + found.size + ".bin")
                var countTotal = 0L
                FileOutputStream(output).use { sink ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        countTotal += count; total += count
                        require(countTotal <= limits.getValue(entry.name) && total <= MAX_ARCHIVE_BYTES)
                        sink.write(buffer, 0, count)
                    }
                    sink.fd.sync()
                }
                require(countTotal > 0L)
                found[entry.name] = output
                zip.closeEntry()
            }
        }
        require(found.keys.containsAll(setOf("memory.json", "manifest.json")))
        return found
    }

    private fun importedFile(language: String): File? {
        val name = voicePreferences.getString("imported_file_name_" + language, null) ?: return null
        return File(voiceDirectory, name).takeIf { it.isFile }
    }

    private fun putBytes(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
    }

    private fun putFile(zip: ZipOutputStream, name: String, file: File) {
        zip.putNextEntry(ZipEntry(name))
        FileInputStream(file).use { it.copyTo(zip, 64 * 1024) }
        zip.closeEntry()
    }

    companion object {
        private const val FORMAT_VERSION = 1
        private const val MAX_ARCHIVE_BYTES = 512L * 1024L * 1024L
        private const val MAX_SOURCE_BYTES = 100L * 1024L * 1024L
        private const val MAX_PREPARED_BYTES = 4L * 1024L * 1024L
        private const val MAX_MEMORY_BYTES = 8L * 1024L * 1024L
        private const val MAX_MANIFEST_BYTES = 64L * 1024L
        private const val EMBEDDING_BYTES = 768L
        private val LANGUAGES = listOf("zh", "it", "mix")
    }
}
