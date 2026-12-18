package com.personalassistant.ai

import android.content.Context
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import java.security.KeyStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PortableAppBackupInstrumentedTest {
    private companion object {
        const val TEST_KEY_ALIAS = "personal_ai_portable_backup_test_aes_gcm_v1"
    }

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
        KeyStore.getInstance("AndroidKeyStore").apply {
            load(null)
            if (containsAlias(TEST_KEY_ALIAS)) deleteEntry(TEST_KEY_ALIAS)
        }
        vault = VoiceSampleVault(context, TEST_KEY_ALIAS, voice)
    }

    @After
    fun tearDown() {
        store.clear()
        File(context.filesDir, "private_memory_v3.enc").delete()
        File(context.filesDir, "private_memory_v2.json").delete()
        directory.deleteRecursively()
        prefs.edit().clear().commit()
        KeyStore.getInstance("AndroidKeyStore").apply {
            load(null)
            if (containsAlias(TEST_KEY_ALIAS)) deleteEntry(TEST_KEY_ALIAS)
        }
    }

    @Test
    fun backupContainsOnlyAllowListedLearningProgressAndNoConversationOrVoiceData() {
        store.add("user", "ASR_PRIVATE_TRANSCRIPT_DO_NOT_EXPORT")
        store.add("assistant", "PRIVATE_CHAT_DO_NOT_EXPORT")
        store.remember("PRIVATE_FACT_DO_NOT_EXPORT")
        store.addVocabulary("Buongiorno", "早上好", "Buongiorno, vorrei un tavolo.")
        store.completeItalianStudyTask("vocabulary")

        val sourceBytes = ByteArray(4096) { (it * 7).toByte() }
        val sourcePlain = File(directory, "source.wav").apply { writeBytes(sourceBytes) }
        val sourceEncrypted = File(voice, "original-zh.venc")
        vault.encryptFile(sourcePlain, sourceEncrypted, "zh", "source")
        prefs.edit().putString("imported_file_name_zh", sourceEncrypted.name).commit()

        val backupFile = File(cache, "snapshot.paib")
        val backup = PortableAppBackup(cache, voice, store, prefs, vault)
        val password = "strong personal backup password".toCharArray()
        backup.createEncryptedBackup(backupFile, password)
        assertTrue(backupFile.isFile)

        val archive = File(cache, "decrypted.zip")
        PortableBackupCrypto.decryptFile(backupFile, archive, password)
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(FileInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val output = java.io.ByteArrayOutputStream()
                zip.copyTo(output)
                entries[entry.name] = output.toByteArray()
                zip.closeEntry()
            }
        }
        assertEquals(setOf("learning.json", "manifest.json"), entries.keys)
        val learningJson = entries.getValue("learning.json").toString(Charsets.UTF_8)
        val manifestJson = entries.getValue("manifest.json").toString(Charsets.UTF_8)
        assertTrue(learningJson.contains("Buongiorno"))
        assertTrue(learningJson.contains("italianStudyPlan"))
        assertTrue(learningJson.contains("completedTaskIds"))
        assertFalse(learningJson.contains("ASR_PRIVATE_TRANSCRIPT_DO_NOT_EXPORT"))
        assertFalse(learningJson.contains("PRIVATE_CHAT_DO_NOT_EXPORT"))
        assertFalse(learningJson.contains("PRIVATE_FACT_DO_NOT_EXPORT"))
        assertFalse(manifestJson.contains("voice/"))
        assertFalse(entries.values.any { bytes -> bytes.contentEquals(sourceBytes) })
        assertTrue(manifestJson.contains("\"containsVoiceAssets\":false"))
        assertTrue(manifestJson.contains("\"containsConversationData\":false"))
    }

    @Test
    fun restoreMergesVocabularyAndPreservesDestinationConversationFactsAndVoiceProfile() {
        store.add("user", "SOURCE_DEVICE_CHAT")
        store.remember("SOURCE_DEVICE_PRIVATE_FACT")
        store.addVocabulary("Buongiorno", "早上好", "Buongiorno, vorrei un tavolo.")

        val backupFile = File(cache, "snapshot.paib")
        val backup = PortableAppBackup(cache, voice, store, prefs, vault)
        val password = "correct backup password".toCharArray()
        backup.createEncryptedBackup(backupFile, password)

        // These are destination-device assets and learning cards; they must survive/merge.
        store.addVocabulary("Grazie", "谢谢", "Grazie mille.")
        store.add("user", "DESTINATION_LOCAL_CHAT")
        store.remember("DESTINATION_LOCAL_PRIVATE_FACT")
        val voiceBytes = ByteArray(2048) { (it * 13).toByte() }
        val voicePlain = File(directory, "destination.wav").apply { writeBytes(voiceBytes) }
        val localVoice = File(voice, "destination-local-voice.venc")
        vault.encryptFile(voicePlain, localVoice, "zh", "source")
        prefs.edit()
            .putString("imported_file_name_zh", localVoice.name)
            .putString("imported_display_name_zh", "目标设备本地声音")
            .commit()

        backup.restoreEncryptedBackup(backupFile, password)

        val restoredWords = store.vocabulary().map { it.italian }.toSet()
        assertTrue(restoredWords.contains("Buongiorno"))
        assertTrue(restoredWords.contains("Grazie"))
        assertTrue(store.history().any { it.content == "SOURCE_DEVICE_CHAT" })
        assertTrue(store.history().any { it.content == "DESTINATION_LOCAL_CHAT" })
        assertTrue(store.facts().contains("SOURCE_DEVICE_PRIVATE_FACT"))
        assertTrue(store.facts().contains("DESTINATION_LOCAL_PRIVATE_FACT"))
        assertTrue(localVoice.isFile && vault.isEncrypted(localVoice))
        assertEquals(localVoice.name, prefs.getString("imported_file_name_zh", null))
        assertEquals("目标设备本地声音", prefs.getString("imported_display_name_zh", null))
    }

    @Test
    fun rejectsUnknownNestedFieldsInsideLearningBackup() {
        val unsafeStudyPlan = """{"format":1,"vocabulary":[],"italianStudyPlan":{"dailyMinutes":20,"dateKey":"2026-12-01","completedTaskIds":[],"privateTranscript":"must not be imported"}}"""
        try {
            store.validateLearningSnapshotForBackup(unsafeStudyPlan)
            throw AssertionError("Unknown study-plan fields must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: nested data must follow the strict learning allowlist.
        }

        val unsafeVocabulary = """{"format":1,"vocabulary":[{"id":"1","italian":"Ciao","chinese":"你好","example":"","createdAt":1,"dueAt":1,"intervalDays":0,"repetitions":0,"lapses":0,"easeFactor":2.5,"privateNote":"must not be imported"}]}"""
        try {
            store.validateLearningSnapshotForBackup(unsafeVocabulary)
            throw AssertionError("Unknown vocabulary fields must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }

    @Test
    fun backupIncludesCourseMasteryStageProgressAndCourseQuizMistakes() {
        val lesson = ItalianCurriculum.lessons.first()
        val question = lesson.questions.first()
        val wrongIndex = (question.correctIndex + 1) % question.options.size
        val now = 1_900_000_000_000L

        val quizResult = store.recordItalianCourseQuizResult(
            lessonId = lesson.id,
            correctAnswers = lesson.questions.size - 1,
            totalQuestions = lesson.questions.size,
            wrongAnswers = listOf(0 to wrongIndex),
            now = now
        )
        assertTrue(quizResult != null)
        store.startItalianLessonStage(lesson.id, ItalianLessonStage.ORIENTATION)
        store.completeItalianLessonStage(lesson.id, ItalianLessonStage.ORIENTATION)
        store.startItalianLessonStage(lesson.id, ItalianLessonStage.DIALOGUE)

        val backupFile = File(cache, "learning-progress.paib")
        val archive = File(cache, "learning-progress.zip")
        val password = "course backup verification password".toCharArray()
        val backup = PortableAppBackup(cache, voice, store, prefs, vault)
        backup.createEncryptedBackup(backupFile, password)
        PortableBackupCrypto.decryptFile(backupFile, archive, password)

        val learningJson = ZipInputStream(FileInputStream(archive)).use { zip ->
            var found: String? = null
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == "learning.json") {
                    found = zip.readBytes().toString(Charsets.UTF_8)
                    break
                }
                zip.closeEntry()
            }
            found
        }
        assertTrue(learningJson != null)
        val snapshot = org.json.JSONObject(learningJson!!)
        val progress = snapshot.getJSONObject("italianCourseProgress").getJSONObject(lesson.id)
        assertEquals(1, progress.getInt("attempts"))
        assertTrue(progress.getBoolean("mastered"))

        val completedStages = snapshot.getJSONObject("italianLessonStageProgress").getJSONArray(lesson.id)
        assertEquals(1, completedStages.length())
        assertEquals(ItalianLessonStage.ORIENTATION.name, completedStages.getString(0))
        val startedStages = snapshot.getJSONObject("italianLessonStageStarted").getJSONArray(lesson.id)
        assertTrue((0 until startedStages.length()).map { startedStages.getString(it) }
            .containsAll(listOf(ItalianLessonStage.ORIENTATION.name, ItalianLessonStage.DIALOGUE.name)))

        val mistakes = snapshot.getJSONArray("italianCourseQuizMistakes")
        assertEquals(1, mistakes.length())
        assertEquals(lesson.id, mistakes.getJSONObject(0).getString("lessonId"))
        assertEquals(question.options[wrongIndex], mistakes.getJSONObject(0).getString("selectedAnswer"))
        password.fill(0.toChar())
        archive.delete()
    }

    @Test
    fun restoreRoundTripsCourseProgressStagesAndMistakesWithoutReplacingDestinationData() {
        val lesson = ItalianCurriculum.lessons.first()
        val question = lesson.questions.first()
        val wrongIndex = (question.correctIndex + 1) % question.options.size
        val now = 1_900_000_000_000L
        assertTrue(store.recordItalianCourseQuizResult(
            lesson.id,
            lesson.questions.size - 1,
            lesson.questions.size,
            listOf(0 to wrongIndex),
            now
        ) != null)
        store.startItalianLessonStage(lesson.id, ItalianLessonStage.ORIENTATION)
        store.completeItalianLessonStage(lesson.id, ItalianLessonStage.ORIENTATION)
        store.startItalianLessonStage(lesson.id, ItalianLessonStage.DIALOGUE)

        val backupFile = File(cache, "course-roundtrip.paib")
        val password = "course roundtrip backup password".toCharArray()
        val backup = PortableAppBackup(cache, voice, store, prefs, vault)
        backup.createEncryptedBackup(backupFile, password)

        // Simulate restoring onto a destination that already has its own local data.
        store.clear()
        store.add("user", "DESTINATION_CHAT_MUST_SURVIVE")
        store.remember("DESTINATION_FACT_MUST_SURVIVE")
        store.addVocabulary("Grazie", "谢谢", "Grazie mille.")
        backup.restoreEncryptedBackup(backupFile, password)

        val restoredProgress = store.italianCourseProgress().getValue(lesson.id)
        assertEquals(1, restoredProgress.attempts)
        assertTrue(restoredProgress.mastered)
        assertEquals(setOf(ItalianLessonStage.ORIENTATION),
            store.italianLessonStageProgress(lesson.id))
        assertTrue(store.italianLessonStageStarted(lesson.id).containsAll(
            setOf(ItalianLessonStage.ORIENTATION, ItalianLessonStage.DIALOGUE)
        ))
        val restoredMistake = store.italianCourseQuizMistakes().single()
        assertEquals(question.options[wrongIndex], restoredMistake.selectedAnswer)
        assertEquals(question.options[question.correctIndex], restoredMistake.correctAnswer)
        assertTrue(store.history().any { it.content == "DESTINATION_CHAT_MUST_SURVIVE" })
        assertTrue(store.facts().contains("DESTINATION_FACT_MUST_SURVIVE"))
        assertTrue(store.vocabulary().any { it.italian == "Grazie" })
        password.fill(0.toChar())
    }

    @Test
    fun wrongPasswordDoesNotChangeExistingLearningOrLocalData() {
        Log.i("BackupInstrumentedTest", "wrong-password: begin")
        store.remember("当前设备上的数据")
        Log.i("BackupInstrumentedTest", "wrong-password: first remember complete")
        store.addVocabulary("Grazie", "谢谢", "Grazie mille.")
        Log.i("BackupInstrumentedTest", "wrong-password: vocabulary complete")
        val backupFile = File(cache, "snapshot.paib")
        val backup = PortableAppBackup(cache, voice, store, prefs, vault)
        Log.i("BackupInstrumentedTest", "wrong-password: before create backup")
        backup.createEncryptedBackup(backupFile, "correct backup password".toCharArray())
        Log.i("BackupInstrumentedTest", "wrong-password: create backup complete")
        store.remember("恢复前新增的数据")
        Log.i("BackupInstrumentedTest", "wrong-password: second remember complete")

        try {
            Log.i("BackupInstrumentedTest", "wrong-password: before restore")
            backup.restoreEncryptedBackup(backupFile, "incorrect backup password".toCharArray())
            throw AssertionError("Wrong password must fail")
        } catch (_: Exception) {
            Log.i("BackupInstrumentedTest", "wrong-password: restore rejected")
        }

        Log.i("BackupInstrumentedTest", "wrong-password: before assertions")
        assertTrue(store.facts().contains("当前设备上的数据"))
        assertTrue(store.facts().contains("恢复前新增的数据"))
        assertEquals("Grazie", store.vocabulary().single().italian)
        Log.i("BackupInstrumentedTest", "wrong-password: complete")
    }

    @Test
    fun restoringOlderLessonBackupPreservesNewerDestinationStageProgressIdempotently() {
        val lesson = ItalianCurriculum.lessons.first()
        val backupFile = File(cache, "older-stage-progress.paib")
        val password = "stage progress merge password".toCharArray()
        val backup = PortableAppBackup(cache, voice, store, prefs, vault)

        // The imported device has completed orientation and begun dialogue.
        store.startItalianLessonStage(lesson.id, ItalianLessonStage.ORIENTATION)
        store.completeItalianLessonStage(lesson.id, ItalianLessonStage.ORIENTATION)
        store.startItalianLessonStage(lesson.id, ItalianLessonStage.DIALOGUE)
        backup.createEncryptedBackup(backupFile, password)

        // The destination has progressed further since that backup was created.
        store.completeItalianLessonStage(lesson.id, ItalianLessonStage.DIALOGUE)
        store.startItalianLessonStage(lesson.id, ItalianLessonStage.GRAMMAR)
        val expectedCompleted = setOf(
            ItalianLessonStage.ORIENTATION,
            ItalianLessonStage.DIALOGUE
        )
        val expectedStarted = expectedCompleted + ItalianLessonStage.GRAMMAR

        backup.restoreEncryptedBackup(backupFile, password)
        assertEquals(expectedCompleted, store.italianLessonStageProgress(lesson.id))
        assertEquals(expectedStarted, store.italianLessonStageStarted(lesson.id))

        // Importing the same older backup again must not regress or duplicate progress.
        backup.restoreEncryptedBackup(backupFile, password)
        assertEquals(expectedCompleted, store.italianLessonStageProgress(lesson.id))
        assertEquals(expectedStarted, store.italianLessonStageStarted(lesson.id))
        password.fill('\u0000')
    }

}
