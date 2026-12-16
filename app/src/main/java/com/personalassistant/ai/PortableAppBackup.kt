package com.personalassistant.ai

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Password-protected portable backup for allow-listed learning progress only. */
internal class RestoreRecoveryRequiredException(message: String, cause: Throwable) : IllegalStateException(message, cause)

class PortableAppBackup(
    private val cacheDirectory: File,
    private val voiceDirectory: File,
    private val memoryStore: LocalMemoryStore,
    private val voicePreferences: SharedPreferences,
    private val voiceVault: VoiceSampleVault,
    private val restoreFaultInjector: ((String) -> Unit)? = null
) {
    /**
     * Portable backup intentionally contains learning progress only.
     * No audio, prepared voice samples, speaker embeddings, conversations or ASR text.
     */
    fun createEncryptedBackup(destination: File, password: CharArray) {
        val work = File(cacheDirectory, "portable-backup-create").apply {
            deleteRecursively()
            check(mkdirs())
        }
        try {
            val archive = File(work, "learning-backup.zip")
            val learning = memoryStore.exportLearningSnapshotForBackup()
            ZipOutputStream(FileOutputStream(archive)).use { zip ->
                putBytes(zip, "learning.json", learning.toByteArray(Charsets.UTF_8))
                val manifest = JSONObject()
                    .put("format", FORMAT_VERSION)
                    .put("content", "learning-only")
                    .put("containsVoiceAssets", false)
                    .put("containsConversationData", false)
                putBytes(zip, "manifest.json", manifest.toString().toByteArray(Charsets.UTF_8))
            }
            require(archive.length() in 1..MAX_LEARNING_ARCHIVE_BYTES)
            PortableBackupCrypto.encryptFile(archive, destination, password)
        } finally {
            work.deleteRecursively()
        }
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

    /**
     * Restore learning progress (vocabulary, course progress, stages, quiz mistakes,
     * and study plan) without replacing destination conversations, private facts,
     * corrections or device-local voice profiles.
     */
    fun restoreEncryptedBackup(source: File, password: CharArray) {
        val work = File(cacheDirectory, "portable-backup-restore").apply {
            deleteRecursively()
            check(mkdirs())
        }
        try {
            val archive = File(work, "decrypted.zip")
            PortableBackupCrypto.decryptFile(source, archive, password)
            val staged = File(work, "staged").apply { mkdirs() }
            val entries = extractAllowListed(archive, staged)
            val learningFile = entries["learning.json"]
                ?: throw IllegalArgumentException("备份缺少学习进度数据。")
            val manifestFile = entries["manifest.json"]
                ?: throw IllegalArgumentException("备份缺少清单。")
            val manifest = JSONObject(manifestFile.readText(Charsets.UTF_8))
            val manifestKeys = manifest.keys()
            val allowedManifestKeys = setOf(
                "format", "content", "containsVoiceAssets", "containsConversationData"
            )
            while (manifestKeys.hasNext()) {
                require(manifestKeys.next() in allowedManifestKeys) {
                    "备份清单包含不允许的字段。"
                }
            }
            require(manifest.optInt("format", -1) == FORMAT_VERSION)
            require(manifest.optString("content") == "learning-only")
            require(!manifest.optBoolean("containsVoiceAssets", true))
            require(!manifest.optBoolean("containsConversationData", true))
            val learningSnapshot = learningFile.readText(Charsets.UTF_8)
            memoryStore.validateLearningSnapshotForBackup(learningSnapshot)
            memoryStore.restoreLearningSnapshotFromBackup(learningSnapshot)
        } finally {
            work.deleteRecursively()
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
                is Boolean -> item.put("type", "boolean").put("value", value)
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
                "boolean" -> item.getBoolean("value")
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
            "prepared_voiced_ratio_" + language,
            "prepared_slot_" + language,
            "prepared_generation_" + language,
            "embedding_generation_" + language,
            "embedding_file_id_" + language,
            "profile_invalidated_" + language,
            "profile_delete_pending_" + language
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
            is Boolean -> editor.putBoolean(key, value)
        }
    }

    private fun extractAllowListed(archive: File, destination: File): Map<String, File> {
        val limits = mapOf(
            "learning.json" to MAX_LEARNING_SNAPSHOT_BYTES,
            "manifest.json" to MAX_MANIFEST_BYTES
        )
        val found = linkedMapOf<String, File>()
        var total = 0L
        ZipInputStream(FileInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(!entry.isDirectory && entry.name in limits) {
                    "备份包含不受支持的文件；旧版含声音或聊天记录的备份不能导入。"
                }
                require(!found.containsKey(entry.name)) { "备份包含重复文件。" }
                val output = File(destination, "entry_" + found.size + ".bin")
                var countTotal = 0L
                FileOutputStream(output).use { sink ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        countTotal += count
                        total += count
                        require(countTotal <= limits.getValue(entry.name) && total <= MAX_LEARNING_ARCHIVE_BYTES)
                        sink.write(buffer, 0, count)
                    }
                    sink.fd.sync()
                }
                require(countTotal > 0L)
                found[entry.name] = output
                zip.closeEntry()
            }
        }
        require(found.keys == setOf("learning.json", "manifest.json")) {
            "学习备份文件不完整或包含额外内容。"
        }
        return found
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

    companion object {
        private const val FORMAT_VERSION = 2
        private const val RESTORE_JOURNAL_VERSION = 1
        private const val RESTORE_JOURNAL_NAME = ".portable-restore-journal.venc"
        private const val RESTORE_ROLLBACK_DIRECTORY = ".portable-restore-rollback"
        private const val MAX_RESTORE_JOURNAL_BYTES = 10L * 1024L * 1024L
        private const val MAX_LEARNING_ARCHIVE_BYTES = 10L * 1024L * 1024L
        private const val MAX_LEARNING_SNAPSHOT_BYTES = 8L * 1024L * 1024L
        private const val MAX_MANIFEST_BYTES = 64L * 1024L
        private val LANGUAGES = listOf("zh", "it", "mix")
    }
}
