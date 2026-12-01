package com.personalassistant.ai

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyStore
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PortableAppBackupInstrumentedTest {
    private lateinit var context: Context
    private lateinit var directory: File
    private lateinit var cache: File
    private lateinit var voice: File
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var store: LocalMemoryStore
    private lateinit var vault: VoiceSampleVault

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        File(context.filesDir, "private_memory_v3.enc").delete()
        File(context.filesDir, "private_memory_v2.json").delete()
        directory = File(context.filesDir, "portable-backup-instrumented").apply {
            deleteRecursively()
            mkdirs()
        }
        cache = File(directory, "cache").apply { mkdirs() }
        voice = File(directory, "voice").apply { mkdirs() }
        prefs = context.getSharedPreferences("portable-backup-test", Context.MODE_PRIVATE).also {
            it.edit().clear().commit()
        }
        store = LocalMemoryStore(context)
        store.clear()
        vault = VoiceSampleVault(context)
    }

    @After
    fun tearDown() {
        store.clear()
        File(context.filesDir, "private_memory_v3.enc").delete()
        File(context.filesDir, "private_memory_v2.json").delete()
        directory.deleteRecursively()
        prefs.edit().clear().commit()
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        listOf("personal_ai_memory_aes_gcm_v1", "personal_ai_voice_samples_aes_gcm_v1").forEach {
            if (keyStore.containsAlias(it)) keyStore.deleteEntry(it)
        }
    }

    @Test
    fun roundTripsMemoryVocabularyAndAllEncryptedVoiceAssetKinds() {
        store.remember("我正在学习意大利语")
        store.addVocabulary("Buongiorno", "早上好", "Buongiorno, vorrei un tavolo.")
        store.recordItalianShadowing("Buongiorno, vorrei un tavolo.", "Buongiorno, vorrei tavolo.", 90)
        val sourceBytes = ByteArray(4096) { (it * 7).toByte() }
        val sourcePlain = File(directory, "source.wav").apply { writeBytes(sourceBytes) }
        val sourceEncrypted = File(voice, "original-zh.venc")
        vault.encryptFile(sourcePlain, sourceEncrypted, "zh", "source")
        val preparedBytes = wavBytes(16_000)
        val preparedPlain = File(directory, "prepared.wav").apply { writeBytes(preparedBytes) }
        val preparedEncrypted = File(voice, "voice_reference_zh_prepared.venc")
        vault.encryptFile(preparedPlain, preparedEncrypted, "zh", "prepared")
        val embeddingBytes = ByteBuffer.allocate(192 * 4).order(ByteOrder.LITTLE_ENDIAN).apply {
            repeat(192) { putFloat((it + 1) / 192f) }
        }.array()
        val embeddingPlain = File(directory, "embedding.bin").apply { writeBytes(embeddingBytes) }
        val embeddingEncrypted = File(voice, "voice_embedding_zh.venc")
        vault.encryptFile(embeddingPlain, embeddingEncrypted, "zh", "embedding")
        prefs.edit()
            .putString("imported_file_name_zh", sourceEncrypted.name)
            .putString("imported_display_name_zh", "中文声音")
            .putString("imported_mime_type_zh", "audio/wav")
            .putLong("imported_duration_ms_zh", 12000L)
            .putLong("prepared_duration_ms_zh", 8000L)
            .putInt("prepared_start_seconds_zh", 2)
            .putFloat("prepared_voiced_ratio_zh", 0.8f)
            .commit()

        val backupFile = File(cache, "snapshot.paib")
        val backup = PortableAppBackup(cache, voice, store, prefs, vault)
        val password = "strong personal backup password".toCharArray()
        backup.createEncryptedBackup(backupFile, password)
        assertTrue(backupFile.isFile)
        assertArrayEquals(byteArrayOf(0x50, 0x41, 0x49, 0x42), backupFile.readBytes().copyOfRange(0, 4))

        store.clear()
        voice.deleteRecursively()
        voice.mkdirs()
        prefs.edit().clear().commit()

        backup.restoreEncryptedBackup(backupFile, password)

        assertTrue(store.facts().contains("我正在学习意大利语"))
        assertEquals("Buongiorno", store.vocabulary().single().italian)
        val learning = store.italianLearningSnapshot()
        assertEquals(1, learning.sessions)
        assertEquals(90, learning.lastAccuracyPercent)
        assertEquals(1, learning.errors.size)
        val restoredSource = File(voice, prefs.getString("imported_file_name_zh", null)!!)
        val restoredPrepared = File(voice, "voice_reference_zh_prepared.venc")
        val restoredEmbedding = File(voice, "voice_embedding_zh.venc")
        assertTrue(vault.isEncrypted(restoredSource))
        assertTrue(vault.isEncrypted(restoredPrepared))
        assertTrue(vault.isEncrypted(restoredEmbedding))
        val decodedSource = File(directory, "decoded-source.wav")
        val decodedPrepared = File(directory, "decoded-prepared.wav")
        val decodedEmbedding = File(directory, "decoded-embedding.bin")
        vault.decryptFile(restoredSource, decodedSource, "zh", "source")
        vault.decryptFile(restoredPrepared, decodedPrepared, "zh", "prepared")
        vault.decryptFile(restoredEmbedding, decodedEmbedding, "zh", "embedding")
        assertArrayEquals(sourceBytes, decodedSource.readBytes())
        assertArrayEquals(preparedBytes, decodedPrepared.readBytes())
        assertArrayEquals(embeddingBytes, decodedEmbedding.readBytes())
    }

    @Test
    fun wrongPasswordDoesNotChangeExistingMemory() {
        store.remember("当前设备上的数据")
        val backupFile = File(cache, "snapshot.paib")
        val backup = PortableAppBackup(cache, voice, store, prefs, vault)
        backup.createEncryptedBackup(backupFile, "correct backup password".toCharArray())
        store.remember("恢复前新增的数据")

        try {
            backup.restoreEncryptedBackup(backupFile, "incorrect backup password".toCharArray())
            throw AssertionError("Wrong password must fail")
        } catch (_: Exception) {
            // Expected: decryption must fail before archive parsing or mutation.
        }

        assertTrue(store.facts().contains("当前设备上的数据"))
        assertTrue(store.facts().contains("恢复前新增的数据"))
    }

    @Test
    fun malformedMemorySnapshotDoesNotMutateVoiceFilesOrPreferences() {
        store.remember("恢复前保留的数据")
        val sourceBytes = ByteArray(2048) { (it * 13).toByte() }
        val sourcePlain = File(directory, "rollback-source.wav").apply { writeBytes(sourceBytes) }
        val oldSource = File(voice, "existing-zh-source.venc")
        vault.encryptFile(sourcePlain, oldSource, "zh", "source")
        prefs.edit()
            .putString("imported_file_name_zh", oldSource.name)
            .putString("imported_display_name_zh", "原始中文声音")
            .commit()

        val malformedZip = File(cache, "malformed.zip")
        ZipOutputStream(FileOutputStream(malformedZip)).use { zip ->
            zip.putNextEntry(ZipEntry("memory.json"))
            zip.write("{not valid json".toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            val profiles = JSONObject()
            for (language in listOf("zh", "it", "mix")) {
                profiles.put(language, JSONObject()
                    .put("hasSource", false)
                    .put("hasPrepared", false)
                    .put("hasEmbedding", false))
            }
            val manifest = JSONObject().put("format", 1).put("profiles", profiles)
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        val encryptedBackup = File(cache, "malformed.paib")
        val password = "rollback backup password".toCharArray()
        PortableBackupCrypto.encryptFile(malformedZip, encryptedBackup, password)
        val backup = PortableAppBackup(cache, voice, store, prefs, vault)

        try {
            backup.restoreEncryptedBackup(encryptedBackup, password)
            throw AssertionError("Invalid memory JSON must abort the restore transaction")
        } catch (_: Exception) {
            // Expected: files, preferences and encrypted memory must be rolled back.
        }

        assertTrue(store.facts().contains("恢复前保留的数据"))
        assertEquals(oldSource.name, prefs.getString("imported_file_name_zh", null))
        assertEquals("原始中文声音", prefs.getString("imported_display_name_zh", null))
        assertTrue(oldSource.isFile && vault.isEncrypted(oldSource))
        val decoded = File(directory, "rollback-decoded.wav")
        vault.decryptFile(oldSource, decoded, "zh", "source")
        assertArrayEquals(sourceBytes, decoded.readBytes())
    }

    @Test
    fun injectedMidCommitFailureRollsBackFilesPreferencesAndMemory() {
        store.remember("恢复前已有记忆")
        val sourceBytes = ByteArray(3072) { (it * 11).toByte() }
        val sourcePlain = File(directory, "fault-source.wav").apply { writeBytes(sourceBytes) }
        val oldSource = File(voice, "fault-existing-zh-source.venc")
        vault.encryptFile(sourcePlain, oldSource, "zh", "source")
        prefs.edit()
            .putString("imported_file_name_zh", oldSource.name)
            .putString("imported_display_name_zh", "故障注入前的声音")
            .putString("imported_mime_type_zh", "audio/wav")
            .putLong("imported_duration_ms_zh", 9000L)
            .commit()

        val backupFile = File(cache, "fault-injection.paib")
        val creator = PortableAppBackup(cache, voice, store, prefs, vault)
        creator.createEncryptedBackup(backupFile, "fault injection backup password".toCharArray())
        store.remember("恢复开始前新增的记忆")

        val failingRestore = PortableAppBackup(
            cache, voice, store, prefs, vault,
            restoreFaultInjector = { step ->
                if (step == "after-file-1") throw IllegalStateException("injected mid-commit failure")
            }
        )
        try {
            failingRestore.restoreEncryptedBackup(
                backupFile, "fault injection backup password".toCharArray()
            )
            throw AssertionError("Injected restore failure must abort")
        } catch (error: IllegalStateException) {
            assertTrue(error.message?.contains("injected") == true)
        }

        assertTrue(store.facts().contains("恢复前已有记忆"))
        assertTrue(store.facts().contains("恢复开始前新增的记忆"))
        assertEquals(oldSource.name, prefs.getString("imported_file_name_zh", null))
        assertEquals("故障注入前的声音", prefs.getString("imported_display_name_zh", null))
        assertTrue(oldSource.isFile && vault.isEncrypted(oldSource))
        val decoded = File(directory, "fault-recovered.wav")
        vault.decryptFile(oldSource, decoded, "zh", "source")
        assertArrayEquals(sourceBytes, decoded.readBytes())
    }

    @Test
    fun interruptedRestoreJournalRollsBackFilesPreferencesAndMemory() {
        store.remember("恢复前的记忆")
        val oldMemory = store.exportSnapshotForBackup()
        val sourceBytes = ByteArray(1024) { (it * 5).toByte() }
        val sourcePlain = File(directory, "journal-source.wav").apply { writeBytes(sourceBytes) }
        val oldSource = File(voice, "existing-zh-source.venc")
        vault.encryptFile(sourcePlain, oldSource, "zh", "source")
        prefs.edit()
            .putString("imported_file_name_zh", oldSource.name)
            .putString("imported_display_name_zh", "回滚前声音")
            .commit()

        val rollback = File(voice, ".portable-restore-rollback").apply { mkdirs() }
        oldSource.copyTo(File(rollback, "old_0.bin"), overwrite = true)
        val fileMappings = org.json.JSONArray().put(
            JSONObject()
                .put("target", oldSource.name)
                .put("hadOld", true)
                .put("backup", "old_0.bin")
        )
        val oldPreferences = JSONObject()
            .put("imported_file_name_zh", JSONObject().put("type", "string").put("value", oldSource.name))
            .put("imported_display_name_zh", JSONObject().put("type", "string").put("value", "回滚前声音"))
        val journal = JSONObject()
            .put("format", 1)
            .put("committed", false)
            .put("memorySnapshot", oldMemory)
            .put("preferences", oldPreferences)
            .put("files", fileMappings)

        oldSource.delete()
        oldSource.writeBytes(byteArrayOf(1, 2, 3, 4))
        prefs.edit().putString("imported_file_name_zh", "partial.venc").commit()
        store.remember("恢复过程中新增的记忆")
        val journalFile = File(voice, ".portable-restore-journal.venc")
        journalFile.writeBytes(vault.encryptBytes(journal.toString().toByteArray(Charsets.UTF_8), "mix", "source"))

        val backup = PortableAppBackup(cache, voice, store, prefs, vault)
        assertTrue(backup.recoverInterruptedRestore())
        assertTrue(store.facts().contains("恢复前的记忆"))
        assertTrue(!store.facts().contains("恢复过程中新增的记忆"))
        assertEquals(oldSource.name, prefs.getString("imported_file_name_zh", null))
        assertEquals("回滚前声音", prefs.getString("imported_display_name_zh", null))
        assertTrue(oldSource.isFile && vault.isEncrypted(oldSource))
        val decoded = File(directory, "journal-recovered.wav")
        vault.decryptFile(oldSource, decoded, "zh", "source")
        assertArrayEquals(sourceBytes, decoded.readBytes())
        assertTrue(!journalFile.exists())
        assertTrue(!rollback.exists())
    }

    private fun wavBytes(sampleCount: Int): ByteArray {
        val pcm = ByteArray(sampleCount * 2)
        val output = ByteArrayOutputStream()
        DataOutputStream(output).use { data ->
            data.writeBytes("RIFF")
            writeLeInt(data, 36 + pcm.size)
            data.writeBytes("WAVEfmt ")
            writeLeInt(data, 16)
            writeLeShort(data, 1)
            writeLeShort(data, 1)
            writeLeInt(data, 16000)
            writeLeInt(data, 32000)
            writeLeShort(data, 2)
            writeLeShort(data, 16)
            data.writeBytes("data")
            writeLeInt(data, pcm.size)
            data.write(pcm)
        }
        return output.toByteArray()
    }

    private fun writeLeInt(output: DataOutputStream, value: Int) {
        output.writeByte(value and 0xff)
        output.writeByte((value ushr 8) and 0xff)
        output.writeByte((value ushr 16) and 0xff)
        output.writeByte((value ushr 24) and 0xff)
    }

    private fun writeLeShort(output: DataOutputStream, value: Int) {
        output.writeByte(value and 0xff)
        output.writeByte((value ushr 8) and 0xff)
    }
}
