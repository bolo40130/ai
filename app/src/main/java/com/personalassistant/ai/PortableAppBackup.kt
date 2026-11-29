package com.personalassistant.ai

import android.content.SharedPreferences
import org.json.JSONArray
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
internal class RestoreRecoveryRequiredException(message: String, cause: Throwable) : IllegalStateException(message, cause)

class PortableAppBackup(
    private val cacheDirectory: File,
    private val voiceDirectory: File,
    private val memoryStore: LocalMemoryStore,
    private val voicePreferences: SharedPreferences,
    private val voiceVault: VoiceSampleVault,
    private val restoreFaultInjector: ((String) -> Unit)? = null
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
                            validatePreparedWav(plain)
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
                    validateProfileMetadata(profile)
                    manifest.getJSONObject("profiles").put(language, profile)
                }
                putBytes(zip, "manifest.json", manifest.toString().toByteArray(Charsets.UTF_8))
            }
            require(archive.length() in 1..MAX_ARCHIVE_BYTES)
            PortableBackupCrypto.encryptFile(archive, destination, password)
        } finally { work.deleteRecursively() }
    }


    /**
     * Recover a restore transaction interrupted by process death.
     * The journal is encrypted with the device Keystore key; voice rollback assets are
     * already encrypted files. Re-running rollback is safe and idempotent.
     */
    fun recoverInterruptedRestore(): Boolean {
        voiceDirectory.mkdirs()
        val journal = File(voiceDirectory, RESTORE_JOURNAL_NAME)
        val rollback = File(voiceDirectory, RESTORE_ROLLBACK_DIRECTORY)
        val stage = File(voiceDirectory, ".restore-stage")
        val journalTemp = File(voiceDirectory, RESTORE_JOURNAL_NAME + ".tmp")
        if (!journal.isFile) {
            rollback.deleteRecursively()
            stage.deleteRecursively()
            journalTemp.delete()
            return false
        }
        require(journal.length() in 1L..MAX_RESTORE_JOURNAL_BYTES) { "恢复日志大小无效。" }
        val journalPlaintext = voiceVault.decryptBytes(journal.readBytes(), "mix", "source")
        val journalData = try {
            JSONObject(journalPlaintext.toString(Charsets.UTF_8))
        } finally {
            journalPlaintext.fill(0)
        }
        require(journalData.optInt("format", -1) == RESTORE_JOURNAL_VERSION)
        if (!journalData.optBoolean("committed", false)) {
            rollbackFromJournal(journalData, rollback)
        }
        cleanupRestoreJournal()
        return true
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
            val memorySnapshot = memoryFile.readText(Charsets.UTF_8)
            memoryStore.validateSnapshotForBackup(memorySnapshot)
            validateProfileEntries(entries, profileData)
            restoreTransaction(memorySnapshot, entries, profileData, work)
        } finally { work.deleteRecursively() }
    }

    private fun restoreTransaction(memorySnapshot: String, entries: Map<String, File>, profiles: Map<String, JSONObject>, work: File) {
        val oldMemory = memoryStore.exportSnapshotForBackup()
        val prefsKeys = profilePreferenceKeys()
        val oldPrefs = prefsKeys.associateWith { voicePreferences.all[it] }
        val rollback = File(voiceDirectory, RESTORE_ROLLBACK_DIRECTORY)
        rollback.deleteRecursively()
        check(rollback.mkdirs()) { "无法创建恢复回滚目录。" }
        val finalFiles = linkedMapOf<File, File?>()
        val newPrefs = mutableMapOf<String, Any?>()
        val stageEncrypted = File(voiceDirectory, ".restore-stage").apply { deleteRecursively(); mkdirs() }
        var journalWritten = false
        var journalData: JSONObject? = null
        try {
            for (language in LANGUAGES) {
                val profile = profiles.getValue(language)
                val oldSourceName = voicePreferences.getString("imported_file_name_" + language, null)
                val targets = listOf(
                    File(voiceDirectory, "imported_reference_" + language + "_portable.venc"),
                    File(voiceDirectory, "voice_reference_" + language + "_prepared.venc"),
                    File(voiceDirectory, "voice_embedding_" + language + ".venc")
                )
                val oldSource = oldSourceName?.let(::safeVoiceFile)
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

            val fileJournal = JSONArray()
            finalFiles.keys.forEachIndexed { index, target ->
                val backupName = "old_" + index + ".bin"
                val hadOld = target.isFile
                if (hadOld) copyFileAndSync(target, File(rollback, backupName))
                fileJournal.put(
                    JSONObject()
                        .put("target", target.name)
                        .put("hadOld", hadOld)
                        .put("backup", if (hadOld) backupName else "")
                )
            }
            val snapshot = JSONObject()
                .put("format", RESTORE_JOURNAL_VERSION)
                .put("committed", false)
                .put("memorySnapshot", oldMemory)
                .put("preferences", encodePreferences(oldPrefs))
                .put("files", fileJournal)
            writeRestoreJournal(snapshot)
            journalData = snapshot
            journalWritten = true

            finalFiles.entries.forEachIndexed { index, entry ->
                val (target, stagedFile) = entry
                if (stagedFile == null) {
                    if (target.exists() && !target.delete()) throw IllegalStateException("无法替换旧声音档案。")
                } else {
                    Files.move(stagedFile.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                }
                // A deterministic fault seam lets instrumentation prove that a
                // failure after a partial multi-file commit restores the old state.
                restoreFaultInjector?.invoke("after-file-${index + 1}")
            }
            val editor = voicePreferences.edit()
            for ((key, value) in newPrefs) putPreference(editor, key, value)
            check(editor.commit()) { "无法保存恢复后的声音档案设置。" }
            memoryStore.restoreSnapshotFromBackup(memorySnapshot)

            snapshot.put("committed", true)
            writeRestoreJournal(snapshot)
            cleanupRestoreJournal()
        } catch (error: Exception) {
            if (journalWritten && journalData != null) {
                try {
                    rollbackFromJournal(journalData, rollback)
                    cleanupRestoreJournal()
                } catch (rollbackError: Exception) {
                    rollbackError.addSuppressed(error)
                    throw RestoreRecoveryRequiredException(
                        "恢复中断，自动回滚未能完成。请勿修改声音档案；下次启动会再次尝试恢复。",
                        rollbackError
                    )
                }
            } else {
                rollback.deleteRecursively()
            }
            throw error
        } finally {
            stageEncrypted.deleteRecursively()
        }
    }

    private fun writeRestoreJournal(data: JSONObject) {
        val journal = File(voiceDirectory, RESTORE_JOURNAL_NAME)
        val temporary = File(voiceDirectory, RESTORE_JOURNAL_NAME + ".tmp")
        val encrypted = voiceVault.encryptBytes(
            data.toString().toByteArray(Charsets.UTF_8),
            "mix",
            "source"
        )
        FileOutputStream(temporary).use { output ->
            output.write(encrypted)
            output.fd.sync()
        }
        Files.move(temporary.toPath(), journal.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    private fun rollbackFromJournal(data: JSONObject, rollback: File) {
        val memorySnapshot = data.getString("memorySnapshot")
        memoryStore.validateSnapshotForBackup(memorySnapshot)
        val files = data.optJSONArray("files") ?: throw IllegalStateException("恢复日志缺少文件清单。")
        require(files.length() in 1..12) { "恢复日志中的文件数量无效。" }
        val seenTargets = mutableSetOf<String>()
        for (index in 0 until files.length()) {
            val item = files.getJSONObject(index)
            val targetName = item.getString("target")
            require(seenTargets.add(targetName)) { "恢复日志包含重复目标文件。" }
            val target = safeVoiceFile(targetName)
            if (item.optBoolean("hadOld", false)) {
                val backupName = item.getString("backup")
                require(backupName == "old_" + index + ".bin") { "恢复日志中的回滚文件名无效。" }
                val backup = File(rollback, backupName)
                require(backup.isFile) { "恢复日志缺少原始声音文件备份：" + backupName }
                atomicCopy(backup, target)
            } else if (target.exists() && !target.delete()) {
                throw IllegalStateException("无法删除恢复过程中产生的声音文件：" + target.name)
            }
        }
        restorePreferences(data.optJSONObject("preferences") ?: JSONObject())
        memoryStore.restoreSnapshotFromBackup(memorySnapshot)
    }

    private fun encodePreferences(values: Map<String, Any?>): JSONObject {
        val encoded = JSONObject()
        for ((key, value) in values) {
            if (value == null) continue
            val item = JSONObject()
            when (value) {
                is String -> item.put("type", "string").put("value", value)
                is Long -> item.put("type", "long").put("value", value)
                is Int -> item.put("type", "int").put("value", value)
                is Float -> item.put("type", "float").put("value", value.toDouble())
                else -> throw IllegalArgumentException("声音档案偏好数据类型不受支持。")
            }
            encoded.put(key, item)
        }
        return encoded
    }

    private fun restorePreferences(encoded: JSONObject) {
        val editor = voicePreferences.edit()
        profilePreferenceKeys().forEach { editor.remove(it) }
        val keys = encoded.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            require(key in profilePreferenceKeys()) { "恢复日志包含未知的声音档案设置。" }
            val item = encoded.getJSONObject(key)
            val value: Any = when (item.getString("type")) {
                "string" -> item.getString("value")
                "long" -> item.getLong("value")
                "int" -> item.getInt("value")
                "float" -> item.getDouble("value").toFloat()
                else -> throw IllegalArgumentException("恢复日志中的偏好数据类型无效。")
            }
            putPreference(editor, key, value)
        }
        check(editor.commit()) { "无法恢复声音档案设置。" }
    }

    private fun profilePreferenceKeys(): List<String> = LANGUAGES.flatMap { language ->
        listOf(
            "imported_file_name_" + language,
            "imported_display_name_" + language,
            "imported_mime_type_" + language,
            "imported_duration_ms_" + language,
            "prepared_duration_ms_" + language,
            "prepared_start_seconds_" + language,
            "prepared_voiced_ratio_" + language
        )
    }

    private fun copyFileAndSync(source: File, target: File) {
        FileInputStream(source).use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output, 64 * 1024)
                output.fd.sync()
            }
        }
    }

    private fun atomicCopy(source: File, target: File) {
        val temporary = File(voiceDirectory, ".rollback-" + target.name + ".tmp")
        try {
            copyFileAndSync(source, temporary)
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temporary.delete()
        }
    }

    private fun cleanupRestoreJournal() {
        val journal = File(voiceDirectory, RESTORE_JOURNAL_NAME)
        if (journal.exists() && !journal.delete()) return
        File(voiceDirectory, RESTORE_JOURNAL_NAME + ".tmp").delete()
        File(voiceDirectory, RESTORE_ROLLBACK_DIRECTORY).deleteRecursively()
        File(voiceDirectory, ".restore-stage").deleteRecursively()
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
            validateProfileMetadata(profile)
            if (prepared != null) validatePreparedWav(prepared)
            if (embedding != null) validateEmbedding(embedding)
        }
    }

    private fun validateProfileMetadata(profile: JSONObject) {
        require(profile.optString("displayName", "").length <= 256) { "声音档案名称过长。" }
        require(profile.optString("mimeType", "audio/*").length <= 128) { "声音档案 MIME 类型过长。" }
        require(profile.optLong("durationMs", 0L) in 0L..300_000L) { "原始声音时长元数据无效。" }
        require(profile.optLong("preparedDurationMs", 0L) in 0L..60_000L) { "准备声音时长元数据无效。" }
        require(profile.optInt("preparedStartSeconds", 0) in 0..300) { "声音片段起点元数据无效。" }
        require(profile.optDouble("preparedVoicedRatio", 0.0) in 0.0..1.0) { "声音有效片段比例无效。" }
    }

    private fun validatePreparedWav(file: File) {
        val header = ByteArray(44)
        FileInputStream(file).use { input ->
            var offset = 0
            while (offset < header.size) {
                val count = input.read(header, offset, header.size - offset)
                if (count < 0) throw IllegalArgumentException("WAV 文件头不完整。")
                offset += count
            }
        }
        fun intAt(offset: Int): Int =
            (header[offset].toInt() and 0xff) or
                ((header[offset + 1].toInt() and 0xff) shl 8) or
                ((header[offset + 2].toInt() and 0xff) shl 16) or
                ((header[offset + 3].toInt() and 0xff) shl 24)
        fun shortAt(offset: Int): Int =
            (header[offset].toInt() and 0xff) or ((header[offset + 1].toInt() and 0xff) shl 8)
        require(String(header, 0, 4) == "RIFF" && String(header, 8, 4) == "WAVE")
        require(String(header, 12, 4) == "fmt " && intAt(16) == 16)
        require(shortAt(20) == 1 && shortAt(22) == 1 && intAt(24) == 16000)
        require(intAt(28) == 32000 && shortAt(32) == 2 && shortAt(34) == 16)
        require(String(header, 36, 4) == "data")
        val dataBytes = intAt(40).toLong() and 0xffffffffL
        require(dataBytes in 2L..(16000L * 60L * 2L) && file.length() == 44L + dataBytes) {
            "WAV 必须是完整的 16 kHz、单声道、16-bit PCM，且不超过 60 秒。"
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
        return safeVoiceFile(name).takeIf { it.isFile }
    }

    private fun safeVoiceFile(name: String): File {
        require(name.isNotBlank() && name != "." && name != ".." &&
            !name.contains("/") && !name.contains(92.toChar())) { "声音档案文件名无效。" }
        val root = voiceDirectory.canonicalFile
        val candidate = File(root, name).canonicalFile
        require(candidate.parentFile == root) { "声音档案路径超出本地档案目录。" }
        return candidate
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
        private const val RESTORE_JOURNAL_VERSION = 1
        private const val RESTORE_JOURNAL_NAME = ".portable-restore-journal.venc"
        private const val RESTORE_ROLLBACK_DIRECTORY = ".portable-restore-rollback"
        private const val MAX_RESTORE_JOURNAL_BYTES = 10L * 1024L * 1024L
        private const val MAX_ARCHIVE_BYTES = 512L * 1024L * 1024L
        private const val MAX_SOURCE_BYTES = 100L * 1024L * 1024L
        private const val MAX_PREPARED_BYTES = 4L * 1024L * 1024L
        private const val MAX_MEMORY_BYTES = 8L * 1024L * 1024L
        private const val MAX_MANIFEST_BYTES = 64L * 1024L
        private const val EMBEDDING_BYTES = 768L
        private val LANGUAGES = listOf("zh", "it", "mix")
    }
}
