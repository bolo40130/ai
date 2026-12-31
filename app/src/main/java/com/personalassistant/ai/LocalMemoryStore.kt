package com.personalassistant.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import java.util.UUID

/**
 * Private, encrypted, file-backed memory. Conversation content and explicit facts are
 * encrypted at rest with an AES-256-GCM key held by Android Keystore.
 *
 * Migration is intentionally one-way only after the encrypted file has been written
 * and read back successfully. If decryption fails, reads/writes fail closed rather
 * than silently replacing the user's existing encrypted data with an empty store.
 */
data class ItalianLearningError(
    val expected: String,
    val recognized: String,
    val accuracyPercent: Int,
    val timestamp: Long
)

data class ItalianLearningSnapshot(
    val sessions: Int,
    val averageAccuracyPercent: Int,
    val lastAccuracyPercent: Int?,
    val lastPracticedAt: Long,
    val errors: List<ItalianLearningError>
)

data class ItalianCourseQuizMistake(
    val id: String,
    val lessonId: String,
    val questionIndex: Int,
    val prompt: String,
    val selectedAnswer: String,
    val correctAnswer: String,
    val explanation: String,
    val timestamp: Long,
    val resolved: Boolean = false
)

data class ItalianGrammarCorrection(
    val original: String,
    val corrected: String,
    val explanation: String,
    val timestamp: Long
)

/** A compact, independently retained checkpoint for a project or learning phase. */
data class LocalStageSummary(
    val id: String,
    val title: String,
    val content: String,
    val tags: List<String>,
    val createdAt: Long,
    val updatedAt: Long
)

data class ConversationCompactionBatch(
    val messages: List<LocalMemoryStore.Message>,
    val throughMessageId: String,
    val previousSummary: String
)

class LocalMemoryStore(context: Context) {
    data class Message(val role: String, val content: String, val timestamp: Long = 0L, val id: String = "")

    private val appContext = context.applicationContext
    private val storeFile = File(appContext.filesDir, "private_memory_v3.enc")
    private val legacyJsonFile = File(appContext.filesDir, "private_memory_v2.json")
    private val legacyPreferences = appContext.getSharedPreferences(
        "private_conversation_memory", Context.MODE_PRIVATE
    )
    // Ephemeral plaintext cache: never persisted, and invalidated after clear().
    private var cachedRootJson: String? = null
    private var cacheLoaded = false

    /** Export a validated snapshot for password-protected portable backup. */
    @Synchronized
    fun exportSnapshotForBackup(): String {
        val snapshot = readRoot().toString()
        require(snapshot.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_SNAPSHOT_BYTES) {
            "本机记忆数据超过备份大小限制。"
        }
        return snapshot
    }

    /**
     * Export only explicitly allow-listed learning progress for portable backup.
     * Conversation messages, facts, rolling summaries, corrections, ASR text and voice
     * material are deliberately excluded. Keep this schema narrow and versioned.
     */
    @Synchronized
    fun exportLearningSnapshotForBackup(): String {
        val root = readRoot()
        val sourceCards = root.optJSONArray("vocabulary") ?: JSONArray()
        val safeCards = JSONArray()
        for (index in 0 until sourceCards.length()) {
            val item = sourceCards.optJSONObject(index)
                ?: throw IllegalStateException("词汇卡片第 $index 项格式无效")
            // Re-serialize through the typed vocabulary model so unknown nested fields
            // from older app versions can never leak into a portable backup.
            safeCards.put(vocabularyJson(parseVocabularyCard(item)))
        }
        val snapshot = JSONObject()
            .put("format", 1)
            .put("vocabulary", safeCards)
        root.optJSONArray("italianCourseQuizMistakes")?.let { mistakes ->
            val safeMistakes = JSONArray()
            for (index in 0 until mistakes.length()) {
                val item = mistakes.optJSONObject(index) ?: continue
                val lessonId = item.optString("lessonId")
                val questionIndex = item.optInt("questionIndex", -1)
                val lesson = ItalianCurriculum.lessons.firstOrNull { it.id == lessonId } ?: continue
                val question = lesson.questions.getOrNull(questionIndex) ?: continue
                safeMistakes.put(JSONObject()
                    .put("id", item.optString("id"))
                    .put("lessonId", lessonId)
                    .put("questionIndex", questionIndex)
                    .put("prompt", question.prompt)
                    .put("selectedAnswer", item.optString("selectedAnswer"))
                    .put("correctAnswer", question.options.getOrNull(question.correctIndex).orEmpty())
                    .put("explanation", question.explanation)
                    .put("timestamp", item.optLong("timestamp", 0L))
                    .put("resolved", item.optBoolean("resolved", false)))
            }
            snapshot.put("italianCourseQuizMistakes", safeMistakes)
        }
        root.optJSONObject("italianLessonStageProgress")?.let { records ->
            val safeRecords = JSONObject()
            val keys = records.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                if (ItalianCurriculum.lessons.none { it.id == id }) continue
                val stages = records.optJSONArray(id) ?: continue
                val safeStages = JSONArray()
                val seenStages = mutableSetOf<String>()
                for (index in 0 until stages.length()) {
                    val stage = stages.optString(index)
                    if (ItalianLessonStage.values().any { it.name == stage } && seenStages.add(stage)) safeStages.put(stage)
                }
                safeRecords.put(id, safeStages)
            }
            snapshot.put("italianLessonStageProgress", safeRecords)
        }
        root.optJSONObject("italianLessonStageStarted")?.let { records ->
            val safeRecords = JSONObject()
            val keys = records.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                if (ItalianCurriculum.lessons.none { it.id == id }) continue
                val stages = records.optJSONArray(id) ?: continue
                val safeStages = JSONArray()
                val seenStages = mutableSetOf<String>()
                for (index in 0 until stages.length()) {
                    val stage = stages.optString(index)
                    if (ItalianLessonStage.values().any { it.name == stage } && seenStages.add(stage)) safeStages.put(stage)
                }
                safeRecords.put(id, safeStages)
            }
            snapshot.put("italianLessonStageStarted", safeRecords)
        }
        root.optJSONObject("italianCourseProgress")?.let { records ->
            val safeRecords = JSONObject()
            val keys = records.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                if (ItalianCurriculum.lessons.none { it.id == id }) continue
                val item = records.optJSONObject(id) ?: continue
                val safeItem = JSONObject()
                    .put("attempts", item.optInt("attempts", 0).coerceIn(0, 100000))
                    .put("bestScore", item.optInt("bestScore", 0).coerceIn(0, 100))
                    .put("mastered", item.optBoolean("mastered", false))
                    .put("masteredAt", item.optLong("masteredAt", 0L).coerceAtLeast(0L))
                    .put("lastAttemptAt", item.optLong("lastAttemptAt", 0L).coerceAtLeast(0L))
                // Only emit the migration marker when set; normal records keep their exact shape.
                if (item.optBoolean("legacyInferred", false)) safeItem.put("legacyInferred", true)
                safeRecords.put(id, safeItem)
            }
            snapshot.put("italianCourseProgress", safeRecords)
        }
        root.optJSONObject("italianExerciseAttempts")?.let { records ->
            // Sanitized and per-lesson capped so the portable learning backup stays bounded.
            snapshot.put("italianExerciseAttempts", ItalianExerciseAttemptHistory.export(records))
        }
        root.optJSONObject("italianStudyPlan")?.let { plan ->
            val safePlan = JSONObject()
            listOf(
                "dailyMinutes", "dateKey", "completedTaskIds",
                "streakDays", "totalCompletedDays", "lastCompletedDate"
            ).forEach { key -> if (plan.has(key)) safePlan.put(key, plan.get(key)) }
            snapshot.put("italianStudyPlan", safePlan)
        }
        val encoded = snapshot.toString()
        require(encoded.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_SNAPSHOT_BYTES) {
            "学习进度超过备份大小限制。"
        }
        return encoded
    }

    /** Validate the strict learning-only schema without mutating local data. */
    @Synchronized
    fun validateLearningSnapshotForBackup(snapshot: String) {
        require(snapshot.toByteArray(Charsets.UTF_8).size in 1..MAX_BACKUP_SNAPSHOT_BYTES) {
            "备份中的学习进度为空或超过大小限制。"
        }
        val payload = JSONObject(snapshot)
        require(payload.optInt("format", -1) == 1) { "不支持的学习备份版本。" }
        val keys = payload.keys()
        while (keys.hasNext()) {
            require(keys.next() in setOf("format", "vocabulary", "italianStudyPlan", "italianCourseProgress", "italianLessonStageProgress", "italianLessonStageStarted", "italianCourseQuizMistakes", "italianExerciseAttempts")) {
                "学习备份包含不允许的数据字段。"
            }
        }
        val vocabulary = payload.optJSONArray("vocabulary")
            ?: throw IllegalArgumentException("学习备份缺少词汇数据。")
        val allowedCardKeys = setOf(
            "id", "italian", "chinese", "example", "createdAt", "dueAt",
            "intervalDays", "repetitions", "lapses", "easeFactor",
            "level", "category", "partOfSpeech", "frequencyRank",
            "isCatalogEntry", "mistakeActive", "correctStreak"
        )
        val vocabularyIds = mutableSetOf<String>()
        val vocabularyIdentities = mutableSetOf<String>()
        for (index in 0 until vocabulary.length()) {
            val card = vocabulary.optJSONObject(index)
                ?: throw IllegalArgumentException("学习备份中的词汇卡片格式无效。")
            val cardKeys = card.keys()
            while (cardKeys.hasNext()) {
                require(cardKeys.next() in allowedCardKeys) {
                    "词汇卡片包含不允许的备份字段。"
                }
            }
            fun requireString(key: String, min: Int, max: Int, optional: Boolean = false): String {
                if (!card.has(key) && optional) return ""
                val value = card.opt(key)
                require(value is String && value.length in min..max) {
                    "词汇卡片的 $key 字段格式无效。"
                }
                return value
            }
            fun requireInteger(key: String, min: Long, max: Long, optional: Boolean = false): Long {
                if (!card.has(key) && optional) return 0L
                val value = card.opt(key)
                require(value is Number && value.toDouble().isFinite() &&
                    value.toDouble() == value.toLong().toDouble() && value.toLong() in min..max) {
                    "词汇卡片的 $key 字段格式无效。"
                }
                return (value as Number).toLong()
            }
            val id = requireString("id", 1, 128)
            val italian = requireString("italian", 2, MAX_VOCAB_WORD_CHARS)
            val chinese = requireString("chinese", 1, MAX_VOCAB_MEANING_CHARS)
            requireString("example", 0, MAX_VOCAB_EXAMPLE_CHARS, optional = true)
            requireInteger("createdAt", 0L, Long.MAX_VALUE)
            requireInteger("dueAt", 0L, Long.MAX_VALUE)
            requireInteger("intervalDays", 0L, 1_000_000L)
            requireInteger("repetitions", 0L, 1_000_000L)
            requireInteger("lapses", 0L, 1_000_000L)
            requireInteger("frequencyRank", 0L, 1_000_000L, optional = true)
            val ease = card.opt("easeFactor")
            require(ease is Number && ease.toDouble().isFinite() && ease.toDouble() in 1.3..3.0) {
                "词汇卡片的 easeFactor 字段格式无效。"
            }
            val level = requireString("level", 2, 2, optional = true)
            require(level.isEmpty() || VocabularyLevel.values().any { it.name == level }) {
                "词汇卡片的 CEFR 等级无效。"
            }
            val category = requireString("category", 1, 24, optional = true)
            require(category.isEmpty() || VocabularyCategory.values().any { it.name == category }) {
                "词汇卡片的分类无效。"
            }
            requireString("partOfSpeech", 0, 40, optional = true)
            listOf("isCatalogEntry", "mistakeActive").forEach { key ->
                if (card.has(key)) require(card.get(key) is Boolean) { "词汇卡片的 $key 字段格式无效。" }
            }
            val correctStreak = requireInteger("correctStreak", 0L, VocabularyReview.CORRECT_STREAK_TO_CLEAR_MISTAKE.toLong(), optional = true)
            require(correctStreak <= requireInteger("repetitions", 0L, 1_000_000L)) {
                "词汇卡片的连续答对次数不能超过复习次数。"
            }
            require(vocabularyIds.add(id)) { "学习备份中的词汇卡片 ID 重复。" }
            val identity = ItalianLessonVocabularyIdentity.key(italian, chinese)
            require(vocabularyIdentities.add(identity)) { "学习备份包含重复的意大利语词汇义项。" }
        }
        if (payload.has("italianStudyPlan") && payload.optJSONObject("italianStudyPlan") == null) {
            throw IllegalArgumentException("学习计划备份格式无效。")
        }
        if (payload.has("italianCourseProgress") && payload.optJSONObject("italianCourseProgress") == null) {
            throw IllegalArgumentException("课程进度备份格式无效。")
        }
        payload.optJSONObject("italianStudyPlan")?.let { plan ->
            val allowedPlanKeys = setOf(
                "dailyMinutes", "dateKey", "completedTaskIds",
                "streakDays", "totalCompletedDays", "lastCompletedDate"
            )
            val planKeys = plan.keys()
            while (planKeys.hasNext()) {
                require(planKeys.next() in allowedPlanKeys) {
                    "学习计划包含不允许的备份字段。"
                }
            }
        }
        payload.optJSONObject("italianStudyPlan")?.let(::validateStudyPlanSnapshot)
        if (payload.has("italianCourseQuizMistakes") && payload.optJSONArray("italianCourseQuizMistakes") == null) {
            throw IllegalArgumentException("课程错题备份格式无效。")
        }
        payload.optJSONArray("italianCourseQuizMistakes")?.let { mistakes ->
            require(mistakes.length() <= ItalianCourseQuizMistakePolicy.MAX_RETAINED_MISTAKES) { "课程错题数量超出上限。" }
            val allowedMistakeKeys = setOf("id", "lessonId", "questionIndex", "prompt", "selectedAnswer", "correctAnswer", "explanation", "timestamp", "resolved")
            val ids = mutableSetOf<String>()
            for (index in 0 until mistakes.length()) {
                val item = mistakes.optJSONObject(index) ?: throw IllegalArgumentException("课程错题格式无效。")
                val mistakeKeys = item.keys()
                while (mistakeKeys.hasNext()) {
                    require(mistakeKeys.next() in allowedMistakeKeys) { "课程错题包含不允许的字段。" }
                }
                require(item.opt("id") is String && item.opt("lessonId") is String &&
                    item.opt("selectedAnswer") is String) { "课程错题关键字段类型无效。" }
                if (item.has("questionIndex")) {
                    val value = item.get("questionIndex")
                    require(value is Number && value.toDouble() == value.toInt().toDouble()) { "课程错题题目编号格式无效。" }
                }
                if (item.has("timestamp")) {
                    val value = item.get("timestamp")
                    require(value is Number && value.toDouble() == value.toLong().toDouble() && value.toLong() >= 0L) { "课程错题时间格式无效。" }
                }
                if (item.has("resolved")) require(item.get("resolved") is Boolean) { "课程错题掌握状态格式无效。" }
                val id = item.optString("id")
                val lesson = ItalianCurriculum.lessons.firstOrNull { it.id == item.optString("lessonId") }
                    ?: throw IllegalArgumentException("课程错题引用了未知课程。")
                val questionIndex = item.optInt("questionIndex", -1)
                val question = lesson.questions.getOrNull(questionIndex)
                    ?: throw IllegalArgumentException("课程错题题目编号无效。")
                require(id.isNotBlank() && ids.add(id)) { "课程错题 ID 无效或重复。" }
                val selectedAnswer = item.optString("selectedAnswer")
                val selectedIndex = question.options.indexOf(selectedAnswer)
                require(selectedIndex >= 0 && ItalianCourseQuizMistakePolicy.isWrongAnswer(question, selectedIndex)) {
                    "课程错题必须引用该题的有效错误选项。"
                }
                require(item.optLong("timestamp", -1L) >= 0L)
            }
        }
        if (payload.has("italianLessonStageStarted") && payload.optJSONObject("italianLessonStageStarted") == null) {
            throw IllegalArgumentException("课程阶段开始记录格式无效。")
        }
        payload.optJSONObject("italianLessonStageStarted")?.let { records ->
            val keys = records.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                require(ItalianCurriculum.lessons.any { it.id == id }) { "阶段开始记录包含未知课程。" }
                val stages = records.optJSONArray(id) ?: throw IllegalArgumentException("课程阶段开始记录格式无效。")
                require(stages.length() <= ItalianLessonStage.values().size) { "课程阶段开始记录数量无效。" }
                val seen = mutableSetOf<String>()
                for (index in 0 until stages.length()) {
                    val stage = stages.optString(index)
                    require(ItalianLessonStage.values().any { it.name == stage } && seen.add(stage)) { "课程阶段开始标识无效或重复。" }
                    require(ItalianLessonStage.values().take(ItalianLessonStage.values().indexOfFirst { it.name == stage }).all { it.name in seen }) { "课程阶段开始记录不能跳过前置环节。" }
                }
            }
        }
        if (payload.has("italianLessonStageProgress") && payload.optJSONObject("italianLessonStageProgress") == null) {
            throw IllegalArgumentException("课程阶段进度格式无效。")
        }
        payload.optJSONObject("italianLessonStageProgress")?.let { records ->
            val keys = records.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                require(ItalianCurriculum.lessons.any { it.id == id }) { "阶段进度包含未知课程。" }
                val stages = records.optJSONArray(id) ?: throw IllegalArgumentException("课程阶段进度格式无效。")
                require(stages.length() <= ItalianLessonStage.values().size) { "课程阶段进度数量无效。" }
                val seen = mutableSetOf<String>()
                for (index in 0 until stages.length()) {
                    val stage = stages.optString(index)
                    require(ItalianLessonStage.values().any { it.name == stage } && seen.add(stage)) { "课程阶段标识无效或重复。" }
                    require(ItalianLessonStage.values().take(ItalianLessonStage.values().indexOfFirst { it.name == stage }).all { it.name in seen }) { "课程阶段不能跳过前置环节。" }
                }
            }
        }
        val startedByLesson = payload.optJSONObject("italianLessonStageStarted")
        val completedByLesson = payload.optJSONObject("italianLessonStageProgress")
        (ItalianCurriculum.lessons.map { it.id }).forEach { lessonId ->
            fun readStages(records: JSONObject?): Set<ItalianLessonStage> {
                val array = records?.optJSONArray(lessonId) ?: return emptySet()
                return (0 until array.length()).mapNotNull { index ->
                    ItalianLessonStage.values().firstOrNull { it.name == array.optString(index) }
                }.toSet()
            }
            require(ItalianLessonStageProgress.isConsistent(
                readStages(completedByLesson),
                readStages(startedByLesson)
            )) { "课程阶段开始记录与完成记录不一致，请检查备份后重试。" }
        }
        payload.optJSONObject("italianCourseProgress")?.let { records ->
            val allowedProgressKeys = setOf("attempts", "bestScore", "mastered", "masteredAt", "lastAttemptAt", "legacyInferred")
            val keys = records.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                require(ItalianCurriculum.lessons.any { it.id == id }) { "课程进度包含未知课程。" }
                val item = records.optJSONObject(id) ?: throw IllegalArgumentException("课程进度格式无效。")
                val itemKeys = item.keys()
                while (itemKeys.hasNext()) {
                    require(itemKeys.next() in allowedProgressKeys) { "课程进度包含不允许的字段。" }
                }
                listOf("attempts", "bestScore").forEach { key ->
                    val value = item.opt(key)
                    require(value is Number && value.toDouble() == value.toInt().toDouble()) { "课程测验数值格式无效。" }
                }
                val attempts = item.optInt("attempts", -1)
                val bestScore = item.optInt("bestScore", -1)
                require(attempts in 1..100000) { "课程测验次数无效。" }
                require(bestScore in 0..100) { "课程测验分数无效。" }
                if (item.has("mastered")) {
                    require(item.get("mastered") is Boolean) { "课程掌握状态格式无效。" }
                }
                val legacyInferred = if (item.has("legacyInferred")) {
                    require(item.get("legacyInferred") is Boolean) { "课程掌握迁移标记格式无效。" }
                    item.getBoolean("legacyInferred")
                } else {
                    false
                }
                val mastered = item.optBoolean("mastered", false)
                // A legacy-inferred bridge lesson is marked complete without a quiz
                // score; it must not be rejected by the score/mastery consistency rule.
                require(
                    ItalianLegacyProgressMigration.isMasteryScoreConsistent(
                        mastered, bestScore, legacyInferred
                    )
                ) {
                    "课程掌握状态与最佳测验成绩不一致。"
                }
                listOf("masteredAt", "lastAttemptAt").forEach { key ->
                    if (item.has(key)) {
                        val value = item.get(key)
                        require(value is Number && value.toDouble() == value.toLong().toDouble() && value.toLong() >= 0L) {
                            "课程测验时间格式无效。"
                        }
                    }
                }
                require(item.optLong("masteredAt", 0L) >= 0L && item.optLong("lastAttemptAt", 0L) >= 0L) {
                    "课程测验时间无效。"
                }
            }
        }
        if (payload.has("italianExerciseAttempts") && payload.optJSONObject("italianExerciseAttempts") == null) {
            throw IllegalArgumentException("练习答题记录备份格式无效。")
        }
        ItalianExerciseAttemptHistory.validateSnapshot(payload.optJSONObject("italianExerciseAttempts"))
        val merged = readRoot()
        merged.put("vocabulary", payload.getJSONArray("vocabulary"))
        payload.optJSONObject("italianStudyPlan")?.let { merged.put("italianStudyPlan", it) }
        validateRoot(merged)
    }

    /**
     * Merge only learning progress into the destination. Existing conversations,
     * private facts, summaries, corrections and device-local voice profiles remain untouched.
     */
    @Synchronized
    fun restoreLearningSnapshotFromBackup(snapshot: String) {
        validateLearningSnapshotForBackup(snapshot)
        val payload = JSONObject(snapshot)
        val root = readRoot()
        val mergedCards = mutableListOf<JSONObject>()
        val destinationCards = root.optJSONArray("vocabulary") ?: JSONArray()
        val importedCards = payload.getJSONArray("vocabulary")

        fun upsertCard(card: JSONObject) {
            val id = card.optString("id")
            val italian = card.optString("italian").trim()
            val chinese = card.optString("chinese").trim()
            // The learner-visible word + meaning define identity. A matching UUID by
            // itself is not enough: never attach one card's review history to another word.
            val existingIndex = mergedCards.indexOfFirst { existing ->
                ItalianLearningBackupMergePolicy.sameVocabularyIdentity(
                    existing.optString("italian"), existing.optString("chinese"), italian, chinese
                )
            }
            if (existingIndex >= 0) {
                val current = mergedCards[existingIndex]
                val combined = JSONObject(card.toString())
                // Imported content may refresh definitions, but local spaced-repetition
                // state and the card's origin marker remain device-local.
                listOf("id", "createdAt", "dueAt", "intervalDays", "repetitions", "lapses",
                    "easeFactor", "mistakeActive", "correctStreak", "isCatalogEntry").forEach { key ->
                    if (current.has(key)) combined.put(key, current.get(key))
                }
                mergedCards[existingIndex] = combined
            } else {
                val imported = JSONObject(card.toString())
                val idCollision = mergedCards.any { existing ->
                    ItalianLearningBackupMergePolicy.hasVocabularyIdCollision(
                        existing.optString("id"), id
                    )
                }
                if (idCollision) imported.put("id", UUID.randomUUID().toString())
                mergedCards.add(imported)
            }
        }

        for (index in 0 until destinationCards.length()) {
            destinationCards.optJSONObject(index)?.let(::upsertCard)
        }
        for (index in 0 until importedCards.length()) {
            importedCards.optJSONObject(index)?.let(::upsertCard)
        }
        // Never silently discard a learner's existing cards during restore.
        // Reject the whole merge before writing so the destination remains unchanged.
        require(mergedCards.size <= MAX_VOCABULARY_CARDS) {
            "合并后的词库超过 $MAX_VOCABULARY_CARDS 张卡片上限；本次恢复已取消，原有词库未更改。"
        }
        val boundedCards = JSONArray()
        mergedCards.forEach { boundedCards.put(it) }
        root.put("vocabulary", boundedCards)
        payload.optJSONObject("italianStudyPlan")?.let { imported ->
            val current = root.optJSONObject("italianStudyPlan")
            if (current == null) {
                root.put("italianStudyPlan", JSONObject(imported.toString()))
            } else {
                val currentDate = current.optString("dateKey")
                val importedDate = imported.optString("dateKey")
                val selectedDate = ItalianLearningBackupMergePolicy.selectedStudyDate(currentDate, importedDate)
                val selectedTasks = ItalianLearningBackupMergePolicy.mergeCompletedTaskIds(
                    currentDate, current.optJSONArray("completedTaskIds").toStringSet(),
                    importedDate, imported.optJSONArray("completedTaskIds").toStringSet()
                )
                val currentLast = current.optString("lastCompletedDate")
                val importedLast = imported.optString("lastCompletedDate")
                val useImportedStreak = ItalianLearningBackupMergePolicy.useImportedStreak(
                    currentLast, importedLast,
                    current.optInt("streakDays", 0), imported.optInt("streakDays", 0)
                )
                val mergedPlan = JSONObject(current.toString())
                    // Daily target is a local preference; importing another device must not change it.
                    .put("dateKey", selectedDate)
                    .put("completedTaskIds", JSONArray().also { array -> selectedTasks.forEach(array::put) })
                    .put("totalCompletedDays", ItalianLearningBackupMergePolicy.mergeMonotonicCount(current.optInt("totalCompletedDays", 0), imported.optInt("totalCompletedDays", 0)))
                    .put("lastCompletedDate", maxOf(currentLast, importedLast))
                    .put("streakDays", if (useImportedStreak) imported.optInt("streakDays", 0) else current.optInt("streakDays", 0))
                root.put("italianStudyPlan", mergedPlan)
            }
        }
        payload.optJSONObject("italianLessonStageStarted")?.let { imported ->
            val existing = root.optJSONObject("italianLessonStageStarted") ?: JSONObject()
            val keys = imported.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val combined = LinkedHashSet<String>()
                listOfNotNull(existing.optJSONArray(id), imported.optJSONArray(id)).forEach { array ->
                    for (index in 0 until array.length()) combined.add(array.optString(index))
                }
                existing.put(id, JSONArray().also { array -> combined.forEach(array::put) })
            }
            root.put("italianLessonStageStarted", existing)
        }
        payload.optJSONObject("italianLessonStageProgress")?.let { imported ->
            val existing = root.optJSONObject("italianLessonStageProgress") ?: JSONObject()
            val keys = imported.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val combined = LinkedHashSet<String>()
                val current = existing.optJSONArray(id)
                val incoming = imported.optJSONArray(id)
                listOfNotNull(current, incoming).forEach { array ->
                    for (index in 0 until array.length()) combined.add(array.optString(index))
                }
                existing.put(id, JSONArray().also { array -> combined.forEach(array::put) })
            }
            root.put("italianLessonStageProgress", existing)
        }
        payload.optJSONArray("italianCourseQuizMistakes")?.let { imported ->
            val existing = root.optJSONArray("italianCourseQuizMistakes") ?: JSONArray()
            val merged = LinkedHashMap<String, JSONObject>()
            for (index in 0 until existing.length()) {
                existing.optJSONObject(index)?.let { merged[it.optString("id")] = JSONObject(it.toString()) }
            }
            for (index in 0 until imported.length()) {
                imported.optJSONObject(index)?.let { incoming ->
                    val id = incoming.optString("id")
                    val current = merged[id]
                    if (current == null) {
                        merged[id] = JSONObject(incoming.toString())
                    } else if (
                        current.optString("lessonId") != incoming.optString("lessonId") ||
                        current.optInt("questionIndex", -1) != incoming.optInt("questionIndex", -1)
                    ) {
                        // A backup may contain a colliding/corrupted ID. Never let it
                        // replace a different lesson question or attach its resolution
                        // state to the wrong mistake; preserve both under distinct IDs.
                        var replacementId: String
                        do {
                            replacementId = UUID.randomUUID().toString()
                        } while (merged.containsKey(replacementId))
                        merged[replacementId] = JSONObject(incoming.toString()).put("id", replacementId)
                    } else {
                        val keepIncoming = incoming.optLong("timestamp", 0L) >= current.optLong("timestamp", 0L)
                        val combined = JSONObject(if (keepIncoming) incoming.toString() else current.toString())
                        // Once a learner resolves an item, an older backup cannot reopen it.
                        combined.put("resolved", ItalianLearningBackupMergePolicy.mergeResolved(current.optBoolean("resolved", false), incoming.optBoolean("resolved", false)))
                        merged[id] = combined
                    }
                }
            }
            require(merged.size <= ItalianCourseQuizMistakePolicy.MAX_RETAINED_MISTAKES) { "恢复后的课程错题数量超过上限；本次恢复已取消。" }
            root.put("italianCourseQuizMistakes", JSONArray().also { array -> merged.values.forEach(array::put) })
        }
        // Validate the union, not only each incoming snapshot: two individually valid
        // backups can still produce an invalid cross-device stage history.
        ItalianCurriculum.lessons.forEach { lesson ->
            fun stages(records: JSONObject?): Set<ItalianLessonStage> {
                val array = records?.optJSONArray(lesson.id) ?: return emptySet()
                return (0 until array.length()).mapNotNull { index ->
                    ItalianLessonStage.values().firstOrNull { it.name == array.optString(index) }
                }.toSet()
            }
            require(ItalianLessonStageProgress.isConsistent(
                stages(root.optJSONObject("italianLessonStageProgress")),
                stages(root.optJSONObject("italianLessonStageStarted"))
            )) { "合并后的课程阶段记录不一致；本次恢复已取消，原有学习数据未更改。" }
        }
        payload.optJSONObject("italianCourseProgress")?.let { imported ->
            val existing = root.optJSONObject("italianCourseProgress") ?: JSONObject()
            val keys = imported.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val incoming = imported.optJSONObject(id) ?: continue
                val current = existing.optJSONObject(id) ?: JSONObject()
                val mastered = current.optBoolean("mastered", false) || incoming.optBoolean("mastered", false)
                val masteredTimes = listOf(current.optLong("masteredAt", 0L), incoming.optLong("masteredAt", 0L)).filter { it > 0L }
                existing.put(id, JSONObject()
                    .put("attempts", ItalianLearningBackupMergePolicy.mergeMonotonicCount(current.optInt("attempts", 0), incoming.optInt("attempts", 0)))
                    .put("bestScore", ItalianLearningBackupMergePolicy.mergeMonotonicCount(current.optInt("bestScore", 0), incoming.optInt("bestScore", 0)))
                    .put("mastered", mastered)
                    .put("legacyInferred", current.optBoolean("legacyInferred", false) || incoming.optBoolean("legacyInferred", false))
                    .put("masteredAt", masteredTimes.minOrNull() ?: 0L)
                    .put("lastAttemptAt", maxOf(current.optLong("lastAttemptAt", 0L), incoming.optLong("lastAttemptAt", 0L))))
            }
            root.put("italianCourseProgress", existing)
        }
        payload.optJSONObject("italianExerciseAttempts")?.let { imported ->
            val existing = root.optJSONObject("italianExerciseAttempts") ?: JSONObject()
            val merged = JSONObject()
            ItalianCurriculum.lessons.forEach { lesson ->
                val current = ItalianExerciseAttemptHistory.parseLessonArray(existing.optJSONArray(lesson.id))
                val incoming = ItalianExerciseAttemptHistory.parseLessonArray(imported.optJSONArray(lesson.id))
                val combined = ItalianExerciseAttemptHistory.merge(current, incoming)
                if (combined.isNotEmpty()) {
                    merged.put(lesson.id, ItalianExerciseAttemptHistory.toJson(combined))
                }
            }
            root.put("italianExerciseAttempts", merged)
        }
        writeRoot(validateRoot(root))
    }

    /** Reject malformed portable or local daily-plan state before any merge/write. */
    private fun validateStudyPlanSnapshot(plan: JSONObject) {
        if (plan.has("dailyMinutes")) {
            val value = plan.get("dailyMinutes")
            require(value is Number && value.toDouble() == value.toInt().toDouble() && value.toInt() in setOf(10, 20, 30)) {
                "每日学习目标必须是 10、20 或 30 分钟。"
            }
        }
        fun validateDate(key: String) {
            if (!plan.has(key)) return
            val value = plan.get(key)
            require(value is String && ItalianLearningBackupMergePolicy.isValidDateKey(value)) {
                "学习计划日期无效，必须是实际存在的 yyyy-MM-dd 日期。"
            }
        }
        validateDate("dateKey")
        validateDate("lastCompletedDate")
        listOf("streakDays", "totalCompletedDays").forEach { key ->
            if (plan.has(key)) {
                val value = plan.get(key)
                require(value is Number && value.toDouble() == value.toLong().toDouble() && value.toLong() in 0L..1_000_000L) {
                    "学习计划累计数据无效。"
                }
            }
        }
        if (plan.has("completedTaskIds")) {
            val tasks = plan.optJSONArray("completedTaskIds")
                ?: throw IllegalArgumentException("每日学习任务记录格式无效。")
            val allowed = setOf("vocabulary", "shadowing", "grammar", "roleplay")
            require(tasks.length() <= allowed.size) { "每日学习任务数量无效。" }
            val seen = mutableSetOf<String>()
            for (index in 0 until tasks.length()) {
                val value = tasks.get(index)
                require(value is String && value in allowed && seen.add(value)) {
                    "每日学习任务标识无效或重复。"
                }
            }
        }
    }

    private fun JSONArray?.toStringSet(): Set<String> {
        val array = this ?: return emptySet()
        return (0 until array.length()).map { array.optString(it) }.toSet()
    }

    /** Validate a portable or recovery snapshot without mutating the encrypted local store. */
    @Synchronized
    fun validateSnapshotForBackup(snapshot: String) {
        require(snapshot.toByteArray(Charsets.UTF_8).size in 1..MAX_BACKUP_SNAPSHOT_BYTES) {
            "备份中的记忆数据为空或超过大小限制。"
        }
        validateRoot(JSONObject(snapshot))
    }

    /** Restore through the normal authenticated local-store writer and destination Keystore key. */
    @Synchronized
    fun restoreSnapshotFromBackup(snapshot: String) {
        require(snapshot.toByteArray(Charsets.UTF_8).size in 1..MAX_BACKUP_SNAPSHOT_BYTES) {
            "备份中的记忆数据为空或超过大小限制。"
        }
        val root = validateRoot(JSONObject(snapshot))
        writeRoot(root)
        cleanupLegacySources()
    }

    @Synchronized
    fun add(role: String, content: String) {
        if (content.isBlank() || (role != "user" && role != "assistant")) return
        val root = readRoot()
        if (appendMessage(root, role, content)) {
            writeRoot(root)
            AppStorageCoordinator.notifyConversationChanged()
        }
    }

    /**
     * Append a user turn unless the same user message is already the unfinished tail.
     * This makes retrying a request cancelled before its first assistant token idempotent,
     * while still allowing the same text again after an assistant reply.
     */
    @Synchronized
    fun addUserMessageForTurn(content: String) {
        if (content.isBlank()) return
        val root = readRoot()
        val appended = appendUserMessageIfUnanswered(root, content)
        val draft = content.take(MAX_MESSAGE_CHARS)
        val existingDraft = root.optString("pendingChatDraft")
        // A newer draft may be typed after Send but before this serialized write runs.
        // Preserve that newer text instead of replacing it with the message just sent.
        val mayStoreSentDraft = existingDraft.isBlank() || existingDraft.trim() == draft
        val draftChanged = mayStoreSentDraft && existingDraft != draft
        if (mayStoreSentDraft) root.put("pendingChatDraft", draft)
        if (appended || draftChanged) writeRoot(root)
        if (appended) AppStorageCoordinator.notifyConversationChanged()
    }

    @Synchronized
    fun pendingChatDraft(): String = readRoot().optString("pendingChatDraft", "")

    @Synchronized
    fun setPendingChatDraft(content: String) {
        val root = readRoot()
        val clean = content.take(MAX_MESSAGE_CHARS)
        if (clean.isBlank()) root.remove("pendingChatDraft") else root.put("pendingChatDraft", clean)
        writeRoot(root)
    }

    /** Atomically persist a completed assistant turn and clear only its matching draft. */
    @Synchronized
    fun completeChatTurn(
        assistantContent: String,
        expectedUserMessage: String,
        clearPendingDraft: Boolean = true
    ) {
        if (assistantContent.isBlank()) return
        val root = readRoot()
        if (!appendMessage(root, "assistant", assistantContent)) return
        if (clearPendingDraft && root.optString("pendingChatDraft").trim() == expectedUserMessage.trim()) {
            root.remove("pendingChatDraft")
        }
        writeRoot(root)
        AppStorageCoordinator.notifyConversationChanged()
    }

    /**
     * Persist a successful tutor reply and its lesson-stage start marker in one encrypted
     * store replacement. A storage failure therefore cannot leave a stage marked started
     * when the corresponding assistant turn was not saved.
     *
     * The chat reply is retained even if a stale lesson draft no longer meets its
     * prerequisites; in that case the method returns false and does not unlock the stage.
     */
    @Synchronized
    fun completeChatTurnAndStartItalianLessonStage(
        assistantContent: String,
        expectedUserMessage: String,
        lessonId: String,
        stage: ItalianLessonStage,
        clearPendingDraft: Boolean = true
    ): Boolean {
        if (assistantContent.isBlank()) return false
        val root = readRoot()
        if (!appendMessage(root, "assistant", assistantContent)) return false
        if (clearPendingDraft && root.optString("pendingChatDraft").trim() == expectedUserMessage.trim()) {
            root.remove("pendingChatDraft")
        }

        var stageStarted = false
        if (ItalianCurriculum.lessons.any { it.id == lessonId }) {
            val completedArray = root.optJSONObject("italianLessonStageProgress")?.optJSONArray(lessonId)
                ?: JSONArray()
            val completed = (0 until completedArray.length()).mapNotNull { index ->
                ItalianLessonStage.values().firstOrNull { it.name == completedArray.optString(index) }
            }.toSet()
            if (ItalianLessonStageProgress.canStart(completed, stage)) {
                val records = root.optJSONObject("italianLessonStageStarted") ?: JSONObject()
                val stages = records.optJSONArray(lessonId) ?: JSONArray()
                val started = (0 until stages.length()).map { stages.optString(it) }.toMutableSet()
                started.add(stage.name)
                records.put(lessonId, JSONArray().also { array -> started.forEach(array::put) })
                root.put("italianLessonStageStarted", records)
                stageStarted = true
            }
        }

        writeRoot(root)
        AppStorageCoordinator.notifyConversationChanged()
        return stageStarted
    }

    private fun appendUserMessageIfUnanswered(root: JSONObject, content: String): Boolean {
        val clean = content.take(MAX_MESSAGE_CHARS)
        if (clean.isBlank()) return false
        val messages = root.optJSONArray("messages") ?: JSONArray()
        val last = messages.optJSONObject(messages.length() - 1)
        if (last != null && last.optString("role") == "user" && last.optString("content") == clean) {
            return false
        }
        return appendMessage(root, "user", clean)
    }

    /** Store a fact only when the user explicitly asks the app to remember it. */
    @Synchronized
    fun remember(fact: String): Boolean {
        val clean = fact.trim().take(MAX_FACT_CHARS)
        if (clean.length < 2) return false
        val root = readRoot()
        val changed = rememberInRoot(root, clean)
        if (changed) writeRoot(root)
        return changed
    }

    /** Persist the explicit fact and its command in one encrypted file replacement. */
    @Synchronized
    fun rememberAndAdd(fact: String, commandMessage: String): Boolean {
        val clean = fact.trim().take(MAX_FACT_CHARS)
        if (clean.length < 2) return false
        val root = readRoot()
        val added = rememberInRoot(root, clean)
        val appended = appendUserMessageIfUnanswered(root, commandMessage)
        if (root.optString("pendingChatDraft").trim() == commandMessage.trim()) {
            root.remove("pendingChatDraft")
        }
        writeRoot(root)
        if (appended) AppStorageCoordinator.notifyConversationChanged()
        return added
    }

    @Synchronized
    fun forget(query: String): Int {
        val root = readRoot()
        val previousMessageCount = root.optJSONArray("messages")?.length() ?: 0
        val removed = forgetInRoot(root, query)
        writeRoot(root)
        if ((root.optJSONArray("messages")?.length() ?: 0) != previousMessageCount) {
            AppStorageCoordinator.notifyConversationChanged()
        }
        return removed
    }

    /** Remove matching memory and persist the forget command atomically. */
    @Synchronized
    fun forgetAndAdd(query: String, commandMessage: String): Int {
        val root = readRoot()
        val previousMessageCount = root.optJSONArray("messages")?.length() ?: 0
        val removed = forgetInRoot(root, query)
        val appended = appendUserMessageIfUnanswered(root, commandMessage)
        if (root.optString("pendingChatDraft").trim() == commandMessage.trim()) {
            root.remove("pendingChatDraft")
        }
        writeRoot(root)
        val messagesChanged = appended ||
            (root.optJSONArray("messages")?.length() ?: 0) != previousMessageCount
        if (messagesChanged) AppStorageCoordinator.notifyConversationChanged()
        return removed
    }

    private fun rememberInRoot(root: JSONObject, clean: String): Boolean {
        val facts = root.optJSONArray("facts") ?: JSONArray()
        if ((0 until facts.length()).any { facts.optString(it).equals(clean, ignoreCase = true) }) {
            return false
        }
        facts.put(clean)
        while (facts.length() > MAX_FACTS) facts.remove(0)
        root.put("facts", facts)
        return true
    }

    private fun appendMessage(root: JSONObject, role: String, content: String): Boolean {
        if (content.isBlank() || (role != "user" && role != "assistant")) return false
        val messages = root.optJSONArray("messages") ?: JSONArray()
        val previousTime = messages.optJSONObject(messages.length() - 1)?.optLong("time", 0L) ?: 0L
        val timestamp = maxOf(System.currentTimeMillis(), previousTime + 1L)
        messages.put(
            JSONObject()
                .put("id", UUID.randomUUID().toString())
                .put("role", role)
                .put("content", content.take(MAX_MESSAGE_CHARS))
                .put("time", timestamp)
        )
        while (messages.length() > MAX_MESSAGES) messages.remove(0)
        root.put("messages", messages)
        return true
    }

    private fun forgetInRoot(root: JSONObject, query: String): Int {
        val facts = root.optJSONArray("facts") ?: JSONArray()
        val keptFacts = JSONArray()
        var removed = 0
        for (i in 0 until facts.length()) {
            val fact = facts.optString(i)
            if (query.isBlank() || fact.contains(query, ignoreCase = true)) removed++ else keptFacts.put(fact)
        }
        val messages = root.optJSONArray("messages") ?: JSONArray()
        val keptMessages = JSONArray()
        var removedConversationMessage = false
        for (i in 0 until messages.length()) {
            val item = messages.optJSONObject(i) ?: continue
            val content = item.optString("content")
            if (query.isNotBlank() && content.contains(query, ignoreCase = true)) {
                removed++
                removedConversationMessage = true
            } else keptMessages.put(item)
        }
        root.put("facts", keptFacts)
        root.put("messages", keptMessages)

        // A summary can paraphrase a deleted turn without repeating the search phrase.
        // If any source message was forgotten, discard the derived rolling summary and cursor.
        if (removedConversationMessage) {
            invalidateAutomaticCompaction(root)
        }
        val summaries = root.optJSONArray("stageSummaries") ?: JSONArray()
        val keptSummaries = JSONArray()
        var removedAutomaticSummary = false
        for (index in 0 until summaries.length()) {
            val item = summaries.optJSONObject(index) ?: continue
            val tags = item.optJSONArray("tags") ?: JSONArray()
            val searchable = buildString {
                append(item.optString("title")).append('\n').append(item.optString("content"))
                for (tagIndex in 0 until tags.length()) append('\n').append(tags.optString(tagIndex))
            }
            if (query.isBlank() || searchable.contains(query, ignoreCase = true)) {
                removed++
                if (item.optString("title") == AUTO_COMPACTION_SUMMARY_TITLE) {
                    removedAutomaticSummary = true
                }
            } else keptSummaries.put(item)
        }
        root.put("stageSummaries", keptSummaries)
        if (removedAutomaticSummary) root.remove("conversationCompaction")
        return removed
    }

    private fun invalidateAutomaticCompaction(root: JSONObject) {
        val summaries = root.optJSONArray("stageSummaries") ?: JSONArray()
        val kept = JSONArray()
        for (index in 0 until summaries.length()) {
            val item = summaries.optJSONObject(index) ?: continue
            if (item.optString("title") != AUTO_COMPACTION_SUMMARY_TITLE) kept.put(item)
        }
        root.put("stageSummaries", kept)
        root.remove("conversationCompaction")
    }

    @Synchronized
    fun facts(): List<String> {
        val facts = readRoot().optJSONArray("facts") ?: return emptyList()
        return (0 until facts.length()).map { facts.optString(it) }.filter { it.isNotBlank() }
    }

    /** Save or update a named checkpoint without creating duplicate titles. */
    @Synchronized
    fun saveStageSummary(title: String, content: String, tags: List<String> = emptyList()): LocalStageSummary {
        val cleanTitle = title.trim().take(MAX_STAGE_SUMMARY_TITLE_CHARS)
        val cleanContent = content.trim().take(MAX_STAGE_SUMMARY_CHARS)
        require(cleanTitle.length >= 2 && cleanContent.length >= 20) {
            "阶段总结标题至少 2 个字符，内容至少 20 个字符。"
        }
        val cleanTags = tags.asSequence().map { it.trim().take(MAX_STAGE_SUMMARY_TAG_CHARS) }
            .filter { it.isNotBlank() }.distinctBy { it.lowercase() }
            .take(MAX_STAGE_SUMMARY_TAGS).toList()
        val root = readRoot()
        val summaries = root.optJSONArray("stageSummaries") ?: JSONArray()
        val now = System.currentTimeMillis()
        val existingIndex = (0 until summaries.length()).firstOrNull { index ->
            summaries.optJSONObject(index)?.optString("title")?.equals(cleanTitle, ignoreCase = true) == true
        }
        val existing = existingIndex?.let { summaries.optJSONObject(it) }
        val summary = JSONObject()
            .put("id", existing?.optString("id")?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString())
            .put("title", cleanTitle)
            .put("content", cleanContent)
            .put("tags", JSONArray(cleanTags))
            .put("createdAt", existing?.optLong("createdAt", now) ?: now)
            .put("updatedAt", now)
        if (existingIndex != null) summaries.put(existingIndex, summary) else summaries.put(summary)
        while (summaries.length() > MAX_STAGE_SUMMARIES) summaries.remove(0)
        root.put("stageSummaries", summaries)
        writeRoot(root)
        return parseStageSummary(summary)
    }

    @Synchronized
    fun stageSummaries(): List<LocalStageSummary> {
        val summaries = readRoot().optJSONArray("stageSummaries") ?: return emptyList()
        return (0 until summaries.length()).mapNotNull { summaries.optJSONObject(it)?.let(::parseStageSummary) }
            .sortedByDescending { it.updatedAt }
    }

    @Synchronized
    fun deleteStageSummary(id: String): Boolean {
        val root = readRoot()
        val summaries = root.optJSONArray("stageSummaries") ?: return false
        val index = (0 until summaries.length()).firstOrNull {
            summaries.optJSONObject(it)?.optString("id") == id
        } ?: return false
        summaries.remove(index)
        root.put("stageSummaries", summaries)
        writeRoot(root)
        return true
    }

    private fun parseStageSummary(item: JSONObject): LocalStageSummary {
        val tags = item.optJSONArray("tags") ?: JSONArray()
        return LocalStageSummary(
            id = item.optString("id"),
            title = item.optString("title"),
            content = item.optString("content"),
            tags = (0 until tags.length()).map { tags.optString(it) }.filter { it.isNotBlank() },
            createdAt = item.optLong("createdAt", 0L),
            updatedAt = item.optLong("updatedAt", 0L)
        )
    }

    /** Store shadowing progress and low-match examples in the encrypted memory snapshot. */
    @Synchronized
    fun recordItalianShadowing(expected: String, recognized: String, accuracyPercent: Int) {
        val target = expected.trim().take(MAX_ITALIAN_TEXT_CHARS)
        val actual = recognized.trim().take(MAX_ITALIAN_TEXT_CHARS)
        require(target.isNotBlank() && accuracyPercent in 0..100) { "跟读练习记录无效。" }
        val root = readRoot()
        val progress = root.optJSONObject("italianLearning") ?: JSONObject()
        val previousSessions = progress.optInt("sessions", 0).coerceIn(0, MAX_LEARNING_SESSIONS)
        val previousTotal = progress.optDouble("totalAccuracy", 0.0).coerceAtLeast(0.0)
        val sessions = (previousSessions + 1).coerceAtMost(MAX_LEARNING_SESSIONS)
        val totalAccuracy = if (previousSessions < MAX_LEARNING_SESSIONS) {
            previousTotal + accuracyPercent
        } else {
            (previousTotal - previousTotal / previousSessions + accuracyPercent).coerceIn(0.0, MAX_LEARNING_SESSIONS * 100.0)
        }
        progress.put("sessions", sessions)
            .put("totalAccuracy", totalAccuracy)
            .put("lastAccuracy", accuracyPercent)
            .put("lastPracticedAt", System.currentTimeMillis())
        root.put("italianLearning", progress)

        val errors = root.optJSONArray("italianErrors") ?: JSONArray()
        if (accuracyPercent < 100) {
            errors.put(JSONObject()
                .put("expected", target)
                .put("recognized", actual)
                .put("accuracy", accuracyPercent)
                .put("time", System.currentTimeMillis()))
            while (errors.length() > MAX_ITALIAN_ERRORS) errors.remove(0)
        }
        root.put("italianErrors", errors)
        writeRoot(root)
    }

    @Synchronized
    fun italianLearningSnapshot(): ItalianLearningSnapshot {
        val root = readRoot()
        val progress = root.optJSONObject("italianLearning") ?: JSONObject()
        val sessions = progress.optInt("sessions", 0).coerceAtLeast(0)
        val totalAccuracy = progress.optDouble("totalAccuracy", 0.0).coerceAtLeast(0.0)
        val errors = root.optJSONArray("italianErrors") ?: JSONArray()
        val parsedErrors = (0 until errors.length()).mapNotNull { index ->
            val item = errors.optJSONObject(index) ?: return@mapNotNull null
            ItalianLearningError(
                expected = item.optString("expected"),
                recognized = item.optString("recognized"),
                accuracyPercent = item.optInt("accuracy", 0),
                timestamp = item.optLong("time", 0L)
            )
        }.takeLast(10).asReversed()
        return ItalianLearningSnapshot(
            sessions = sessions,
            averageAccuracyPercent = if (sessions == 0) 0 else (totalAccuracy / sessions).toInt().coerceIn(0, 100),
            lastAccuracyPercent = if (progress.has("lastAccuracy")) progress.optInt("lastAccuracy") else null,
            lastPracticedAt = progress.optLong("lastPracticedAt", 0L),
            errors = parsedErrors
        )
    }

    /** Store a learner-confirmed correction in the encrypted memory snapshot. */
    @Synchronized
    fun italianStudyPlan(now: Long = System.currentTimeMillis()): ItalianStudyPlanState {
        val root = readRoot()
        val date = ItalianStudyPlanner.dateKey(now)
        val stored = root.optJSONObject("italianStudyPlan") ?: JSONObject()
        val storedDate = stored.optString("dateKey")
        val completed = if (storedDate == date) stored.optJSONArray("completedTaskIds") ?: JSONArray() else JSONArray()
        val dailyMinutes = ItalianStudyPlanner.normalizeDailyMinutes(stored.optInt("dailyMinutes", 20))
        if (storedDate != date || !root.has("italianStudyPlan")) {
            stored.put("dailyMinutes", dailyMinutes).put("dateKey", date).put("completedTaskIds", completed)
            root.put("italianStudyPlan", stored)
            writeRoot(root)
        }
        return buildItalianStudyPlanState(root, stored, completed, now, dailyMinutes)
    }

    @Synchronized
    fun setItalianStudyDailyMinutes(minutes: Int, now: Long = System.currentTimeMillis()): ItalianStudyPlanState {
        require(minutes in setOf(10,20,30)) { "每日学习目标只能选择 10、20 或 30 分钟。" }
        val root=readRoot()
        val date=ItalianStudyPlanner.dateKey(now)
        val stored=root.optJSONObject("italianStudyPlan") ?: JSONObject()
        val completed=if(stored.optString("dateKey")==date) stored.optJSONArray("completedTaskIds") ?: JSONArray() else JSONArray()
        stored.put("dailyMinutes",minutes).put("dateKey",date).put("completedTaskIds",completed)
        root.put("italianStudyPlan",stored); writeRoot(root)
        return buildItalianStudyPlanState(root,stored,completed,now,minutes)
    }

    @Synchronized
    fun completeItalianStudyTask(taskId:String,now:Long=System.currentTimeMillis()):ItalianStudyPlanState {
        val state=italianStudyPlan(now)
        require(state.tasks.any { it.id==taskId }) { "今日学习任务不存在。" }
        if(taskId in state.completedTaskIds) return state
        val root=readRoot()
        val stored=root.optJSONObject("italianStudyPlan") ?: JSONObject()
        val completed=stored.optJSONArray("completedTaskIds") ?: JSONArray()
        completed.put(taskId); stored.put("completedTaskIds",completed)
        val ids=(0 until completed.length()).map { completed.optString(it) }.toSet()
        if(state.tasks.all { it.id in ids } && stored.optString("lastCompletedDate")!=state.dateKey) {
            val previous=stored.optString("lastCompletedDate")
            val streak=if(previous==ItalianStudyPlanner.previousDateKey(now)) stored.optInt("streakDays",0)+1 else 1
            stored.put("streakDays",streak).put("totalCompletedDays",stored.optInt("totalCompletedDays",0)+1).put("lastCompletedDate",state.dateKey)
        }
        root.put("italianStudyPlan",stored); writeRoot(root)
        return buildItalianStudyPlanState(root,stored,completed,now,state.dailyMinutes)
    }

    private fun buildItalianStudyPlanState(root:JSONObject,stored:JSONObject,completed:JSONArray,now:Long,dailyMinutes:Int):ItalianStudyPlanState {
        val vocabulary=root.optJSONArray("vocabulary") ?: JSONArray()
        val due=(0 until vocabulary.length()).count { n ->
            vocabulary.optJSONObject(n)?.let(::parseVocabularyCard)
                ?.let { VocabularyReview.isDueForReview(it, now) } == true
        }
        val corrections=root.optJSONArray("italianCorrections") ?: JSONArray()
        val ids=(0 until completed.length()).map { completed.optString(it) }.toSet()
        return ItalianStudyPlanState(dailyMinutes,ItalianStudyPlanner.dateKey(now),ids,
            ItalianStudyPlanner.effectiveStreakDays(stored.optInt("streakDays",0),stored.optString("lastCompletedDate"),now),
            stored.optInt("totalCompletedDays",0).coerceAtLeast(0),
            ItalianStudyPlanner.tasks(dailyMinutes,due,corrections.length(),now))
    }

    @Synchronized
    fun recordItalianGrammarCorrection(
        original: String,
        corrected: String,
        explanation: String = ""
    ) {
        val before = original.trim().take(MAX_ITALIAN_TEXT_CHARS)
        val after = corrected.trim().take(MAX_ITALIAN_TEXT_CHARS)
        val note = explanation.trim().take(MAX_ITALIAN_EXPLANATION_CHARS)
        require(before.isNotBlank() && after.isNotBlank()) { "请同时填写原句和正确表达。" }
        val root = readRoot()
        val corrections = root.optJSONArray("italianCorrections") ?: JSONArray()
        corrections.put(JSONObject()
            .put("original", before)
            .put("corrected", after)
            .put("explanation", note)
            .put("time", System.currentTimeMillis()))
        while (corrections.length() > MAX_ITALIAN_CORRECTIONS) corrections.remove(0)
        root.put("italianCorrections", corrections)
        writeRoot(root)
    }

    @Synchronized
    fun italianGrammarCorrections(limit: Int = 20): List<ItalianGrammarCorrection> {
        val corrections = readRoot().optJSONArray("italianCorrections") ?: return emptyList()
        return (0 until corrections.length()).mapNotNull { index ->
            val item = corrections.optJSONObject(index) ?: return@mapNotNull null
            ItalianGrammarCorrection(
                original = item.optString("original"),
                corrected = item.optString("corrected"),
                explanation = item.optString("explanation"),
                timestamp = item.optLong("time", 0L)
            )
        }.takeLast(limit.coerceIn(1, MAX_ITALIAN_CORRECTIONS)).asReversed()
    }

    @Synchronized
    fun clearItalianGrammarCorrections() {
        val root = readRoot()
        root.put("italianCorrections", JSONArray())
        writeRoot(root)
    }

    @Synchronized
    fun clearItalianLearningErrors() {
        val root = readRoot()
        root.put("italianErrors", JSONArray())
        writeRoot(root)
    }

    /** Read CEFR course mastery records from the encrypted local memory store. */
    @Synchronized
    fun italianCourseProgress(): Map<String, ItalianCourseProgress> {
        val records = readRoot().optJSONObject("italianCourseProgress") ?: return emptyMap()
        val result = LinkedHashMap<String, ItalianCourseProgress>()
        val keys = records.keys()
        while (keys.hasNext()) {
            val id = keys.next()
            val item = records.optJSONObject(id) ?: continue
            if (ItalianCurriculum.lessons.none { it.id == id }) continue
            result[id] = ItalianCourseProgress(
                lessonId = id,
                attempts = item.optInt("attempts", 0).coerceAtLeast(0),
                bestScore = item.optInt("bestScore", 0).coerceIn(0, 100),
                mastered = item.optBoolean("mastered", false),
                masteredAt = item.optLong("masteredAt", 0L).coerceAtLeast(0L),
                lastAttemptAt = item.optLong("lastAttemptAt", 0L).coerceAtLeast(0L),
                legacyInferred = item.optBoolean("legacyInferred", false)
            )
        }
        return result
    }

    /**
     * Idempotent legacy-data migration for lessons 9-10 inserted in 1.1.3.
     *
     * A pre-1.1.3 store can already have a later level mastered while the newly
     * inserted bridge lessons are absent. Without this fill the strict prefix
     * consistency check in [validateRoot] would fail and block reading the whole
     * encrypted memory. Only the inferred bridge rows are written, marked
     * [ItalianCourseProgress.legacyInferred]; existing attempts, best scores,
     * timestamps and mastery are preserved, and no data is deleted or reset.
     */
    private fun migrateLegacyCourseProgress(records: JSONObject) {
        val parsed = ItalianCurriculum.lessons.associate { lesson ->
            val item = records.optJSONObject(lesson.id)
            lesson.id to if (item == null) {
                ItalianCourseProgress(lessonId = lesson.id)
            } else {
                ItalianCourseProgress(
                    lessonId = lesson.id,
                    attempts = item.optInt("attempts", 0).coerceAtLeast(0),
                    bestScore = item.optInt("bestScore", 0).coerceIn(0, 100),
                    mastered = item.optBoolean("mastered", false),
                    masteredAt = item.optLong("masteredAt", 0L).coerceAtLeast(0L),
                    lastAttemptAt = item.optLong("lastAttemptAt", 0L).coerceAtLeast(0L),
                    legacyInferred = item.optBoolean("legacyInferred", false)
                )
            }
        }
        val migration = ItalianLegacyProgressMigration.normalize(parsed)
        migration.inferredLessonIds.forEach { id ->
            val item = records.optJSONObject(id) ?: JSONObject()
            item.put("mastered", true)
            item.put("legacyInferred", true)
            records.put(id, item)
        }
    }

    /**
     * Persist a local lesson quiz result. A lesson is mastered at the curriculum threshold;
     * later failed attempts never revoke previously earned mastery.
     */
    @Synchronized
    fun recordItalianCourseAttempt(
        lessonId: String,
        correctAnswers: Int,
        totalQuestions: Int,
        now: Long = System.currentTimeMillis()
    ): ItalianCourseProgress? {
        val lesson = ItalianCurriculum.lessons.firstOrNull { it.id == lessonId } ?: return null
        if (totalQuestions != lesson.questions.size || totalQuestions <= 0) return null
        if (!ItalianCurriculum.isUnlocked(lessonId, italianCourseProgress())) return null
        val root = readRoot()
        val records = root.optJSONObject("italianCourseProgress") ?: JSONObject()
        val previous = records.optJSONObject(lessonId) ?: JSONObject()
        val correct = correctAnswers.coerceIn(0, totalQuestions)
        val score = (correct * 100 + totalQuestions / 2) / totalQuestions
        val wasMastered = previous.optBoolean("mastered", false)
        val mastered = wasMastered || score >= ItalianCurriculum.MASTERY_THRESHOLD_PERCENT
        val masteredAt = if (wasMastered) previous.optLong("masteredAt", now) else if (mastered) now else 0L
        val updated = ItalianCourseProgress(
            lessonId = lessonId,
            attempts = (previous.optInt("attempts", 0) + 1).coerceAtMost(100000),
            bestScore = maxOf(previous.optInt("bestScore", 0), score).coerceIn(0, 100),
            mastered = mastered,
            masteredAt = masteredAt,
            lastAttemptAt = now
        )
        records.put(lessonId, JSONObject()
            .put("attempts", updated.attempts)
            .put("bestScore", updated.bestScore)
            .put("mastered", updated.mastered)
            .put("masteredAt", updated.masteredAt)
            .put("lastAttemptAt", updated.lastAttemptAt))
        root.put("italianCourseProgress", records)
        writeRoot(root)
        return updated
    }

    /**
     * Atomically persist a finished quiz score and its wrong answers in one encrypted
     * root replacement. A storage failure cannot leave score progress without its mistakes.
     */
    @Synchronized
    fun recordItalianCourseQuizResult(
        lessonId: String,
        correctAnswers: Int,
        totalQuestions: Int,
        wrongAnswers: List<Pair<Int, Int>>,
        now: Long = System.currentTimeMillis()
    ): Pair<ItalianCourseProgress, Int>? {
        val lesson = ItalianCurriculum.lessons.firstOrNull { it.id == lessonId } ?: return null
        if (totalQuestions != lesson.questions.size || totalQuestions <= 0) return null
        val root = readRoot()
        val progressRecords = root.optJSONObject("italianCourseProgress") ?: JSONObject()
        val previous = progressRecords.optJSONObject(lessonId) ?: JSONObject()
        if (!ItalianCurriculum.isUnlocked(lessonId, italianCourseProgress())) return null

        val correct = correctAnswers.coerceIn(0, totalQuestions)
        val score = (correct * 100 + totalQuestions / 2) / totalQuestions
        val wasMastered = previous.optBoolean("mastered", false)
        val mastered = wasMastered || score >= ItalianCurriculum.MASTERY_THRESHOLD_PERCENT
        val updated = ItalianCourseProgress(
            lessonId = lessonId,
            attempts = (previous.optInt("attempts", 0) + 1).coerceAtMost(100000),
            bestScore = maxOf(previous.optInt("bestScore", 0), score).coerceIn(0, 100),
            mastered = mastered,
            masteredAt = if (wasMastered) previous.optLong("masteredAt", now) else if (mastered) now else 0L,
            lastAttemptAt = now
        )
        progressRecords.put(lessonId, JSONObject()
            .put("attempts", updated.attempts)
            .put("bestScore", updated.bestScore)
            .put("mastered", updated.mastered)
            .put("masteredAt", updated.masteredAt)
            .put("lastAttemptAt", updated.lastAttemptAt))
        root.put("italianCourseProgress", progressRecords)

        val mistakes = root.optJSONArray("italianCourseQuizMistakes") ?: JSONArray()
        var saved = 0
        var changed = false
        wrongAnswers.forEach { (questionIndex, selectedIndex) ->
            val question = lesson.questions.getOrNull(questionIndex) ?: return@forEach
            if (!ItalianCourseQuizMistakePolicy.isWrongAnswer(question, selectedIndex)) return@forEach
            val selectedAnswer = question.options[selectedIndex]
            val existingIndex = (0 until mistakes.length()).firstOrNull { index ->
                val item = mistakes.optJSONObject(index) ?: return@firstOrNull false
                item.optString("lessonId") == lessonId &&
                    item.optInt("questionIndex", -1) == questionIndex &&
                    item.optString("selectedAnswer") == selectedAnswer &&
                    !item.optBoolean("resolved", false)
            }
            if (existingIndex != null) {
                mistakes.optJSONObject(existingIndex)?.put("timestamp", now.coerceAtLeast(0L))
                changed = true
                return@forEach
            }
            if (mistakes.length() >= ItalianCourseQuizMistakePolicy.MAX_RETAINED_MISTAKES) return@forEach
            mistakes.put(JSONObject()
                .put("id", UUID.randomUUID().toString())
                .put("lessonId", lessonId)
                .put("questionIndex", questionIndex)
                .put("prompt", question.prompt.take(MAX_ITALIAN_TEXT_CHARS))
                .put("selectedAnswer", selectedAnswer.take(MAX_ITALIAN_TEXT_CHARS))
                .put("correctAnswer", question.options[question.correctIndex].take(MAX_ITALIAN_TEXT_CHARS))
                .put("explanation", question.explanation.take(MAX_ITALIAN_EXPLANATION_CHARS))
                .put("timestamp", now.coerceAtLeast(0L))
                .put("resolved", false))
            saved++
            changed = true
        }
        if (changed) root.put("italianCourseQuizMistakes", mistakes)
        writeRoot(root)
        return updated to saved
    }

    /** Save wrong answers from a finished unit quiz for later targeted review. */
    @Synchronized
    fun recordItalianCourseQuizMistakes(
        lessonId: String,
        wrongAnswers: List<Pair<Int, Int>>,
        now: Long = System.currentTimeMillis()
    ): Int {
        val lesson = ItalianCurriculum.lessons.firstOrNull { it.id == lessonId } ?: return 0
        if (wrongAnswers.isEmpty()) return 0
        val root = readRoot()
        val mistakes = root.optJSONArray("italianCourseQuizMistakes") ?: JSONArray()
        var saved = 0
        var changed = false
        wrongAnswers.forEach { (questionIndex, selectedIndex) ->
            val question = lesson.questions.getOrNull(questionIndex) ?: return@forEach
            if (!ItalianCourseQuizMistakePolicy.isWrongAnswer(question, selectedIndex)) return@forEach
            val selectedAnswer = question.options[selectedIndex]
            val existingIndex = (0 until mistakes.length()).firstOrNull { index ->
                val item = mistakes.optJSONObject(index) ?: return@firstOrNull false
                item.optString("lessonId") == lessonId &&
                    item.optInt("questionIndex", -1) == questionIndex &&
                    item.optString("selectedAnswer") == selectedAnswer &&
                    !item.optBoolean("resolved", false)
            }
            if (existingIndex != null) {
                mistakes.optJSONObject(existingIndex)?.put("timestamp", now.coerceAtLeast(0L))
                changed = true
                return@forEach
            }
            if (mistakes.length() >= ItalianCourseQuizMistakePolicy.MAX_RETAINED_MISTAKES) return@forEach
            mistakes.put(JSONObject()
                .put("id", UUID.randomUUID().toString())
                .put("lessonId", lessonId)
                .put("questionIndex", questionIndex)
                .put("prompt", question.prompt.take(MAX_ITALIAN_TEXT_CHARS))
                .put("selectedAnswer", selectedAnswer.take(MAX_ITALIAN_TEXT_CHARS))
                .put("correctAnswer", question.options[question.correctIndex].take(MAX_ITALIAN_TEXT_CHARS))
                .put("explanation", question.explanation.take(MAX_ITALIAN_EXPLANATION_CHARS))
                .put("timestamp", now.coerceAtLeast(0L))
                .put("resolved", false))
            saved++
            changed = true
        }
        if (changed) {
            root.put("italianCourseQuizMistakes", mistakes)
            writeRoot(root)
        }
        return saved
    }

    /** Return unresolved unit-quiz mistakes, newest first. */
    @Synchronized
    fun italianCourseQuizMistakes(): List<ItalianCourseQuizMistake> {
        val mistakes = readRoot().optJSONArray("italianCourseQuizMistakes") ?: return emptyList()
        return (0 until mistakes.length()).mapNotNull { index ->
            val item = mistakes.optJSONObject(index) ?: return@mapNotNull null
            val lessonId = item.optString("lessonId")
            val lesson = ItalianCurriculum.lessons.firstOrNull { it.id == lessonId } ?: return@mapNotNull null
            val questionIndex = item.optInt("questionIndex", -1)
            val question = lesson.questions.getOrNull(questionIndex) ?: return@mapNotNull null
            ItalianCourseQuizMistake(
                id = item.optString("id"),
                lessonId = lessonId,
                questionIndex = questionIndex,
                prompt = question.prompt,
                selectedAnswer = item.optString("selectedAnswer"),
                correctAnswer = question.options.getOrNull(question.correctIndex).orEmpty(),
                explanation = question.explanation,
                timestamp = item.optLong("timestamp", 0L),
                resolved = item.optBoolean("resolved", false)
            )
        }.filterNot { it.resolved }.sortedByDescending { it.timestamp }
    }

    /** Mark a course quiz mistake as understood without deleting its history. */
    @Synchronized
    fun resolveItalianCourseQuizMistake(id: String): Boolean {
        if (id.isBlank()) return false
        val root = readRoot()
        val mistakes = root.optJSONArray("italianCourseQuizMistakes") ?: return false
        for (index in 0 until mistakes.length()) {
            val item = mistakes.optJSONObject(index) ?: continue
            if (item.optString("id") != id || item.optBoolean("resolved", false)) continue
            item.put("resolved", true)
            mistakes.put(index, item)
            root.put("italianCourseQuizMistakes", mistakes)
            writeRoot(root)
            return true
        }
        return false
    }

    /**
     * Mark several course quiz mistakes resolved in one write (used after a
     * remediation recheck passes the previously missed questions). Only flips
     * the `resolved` flag; history, timestamps and question data are untouched.
     * Returns the number of mistakes actually flipped.
     */
    @Synchronized
    fun resolveItalianCourseQuizMistakes(ids: List<String>): Int {
        if (ids.isEmpty()) return 0
        val idSet = ids.toSet()
        val root = readRoot()
        val mistakes = root.optJSONArray("italianCourseQuizMistakes") ?: return 0
        var changed = 0
        for (index in 0 until mistakes.length()) {
            val item = mistakes.optJSONObject(index) ?: continue
            if (item.optString("id") in idSet && !item.optBoolean("resolved", false)) {
                item.put("resolved", true)
                mistakes.put(index, item)
                changed++
            }
        }
        if (changed > 0) {
            root.put("italianCourseQuizMistakes", mistakes)
            writeRoot(root)
        }
        return changed
    }

    /** Read explicitly completed teaching stages for one curriculum lesson. */
    @Synchronized
    fun italianLessonStageProgress(lessonId: String): Set<ItalianLessonStage> {
        if (ItalianCurriculum.lessons.none { it.id == lessonId }) return emptySet()
        val stages = readRoot().optJSONObject("italianLessonStageProgress")?.optJSONArray(lessonId)
            ?: return emptySet()
        return (0 until stages.length()).mapNotNull { index ->
            ItalianLessonStage.values().firstOrNull { it.name == stages.optString(index) }
        }.toSet()
    }

    /** Read stages the learner has actually opened for a lesson. */
    @Synchronized
    fun italianLessonStageStarted(lessonId: String): Set<ItalianLessonStage> {
        if (ItalianCurriculum.lessons.none { it.id == lessonId }) return emptySet()
        val stages = readRoot().optJSONObject("italianLessonStageStarted")?.optJSONArray(lessonId)
            ?: return emptySet()
        return (0 until stages.length()).mapNotNull { index ->
            ItalianLessonStage.values().firstOrNull { it.name == stages.optString(index) }
        }.toSet()
    }

    /** Persist stage entry only when its prerequisites are complete. */
    @Synchronized
    fun startItalianLessonStage(lessonId: String, stage: ItalianLessonStage): Set<ItalianLessonStage> {
        if (ItalianCurriculum.lessons.none { it.id == lessonId }) return emptySet()
        val root = readRoot()
        val completed = italianLessonStageProgress(lessonId)
        if (!ItalianLessonStageProgress.canStart(completed, stage)) return italianLessonStageStarted(lessonId)
        val records = root.optJSONObject("italianLessonStageStarted") ?: JSONObject()
        val stages = records.optJSONArray(lessonId) ?: JSONArray()
        val started = (0 until stages.length()).map { stages.optString(it) }.toMutableSet()
        started.add(stage.name)
        records.put(lessonId, JSONArray().also { array -> started.forEach(array::put) })
        root.put("italianLessonStageStarted", records)
        writeRoot(root)
        return started.mapNotNull { value -> ItalianLessonStage.values().firstOrNull { it.name == value } }.toSet()
    }

    /** Read persisted exercise attempts for a lesson, newest timestamp first. */
    @Synchronized
    fun italianExerciseAttempts(lessonId: String): List<ItalianExerciseAttempt> {
        if (ItalianCurriculum.lessons.none { it.id == lessonId }) return emptyList()
        val records = readRoot().optJSONObject("italianExerciseAttempts") ?: return emptyList()
        val array = records.optJSONArray(lessonId) ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            ItalianExerciseAttempt(
                exerciseId = item.optString("exerciseId"),
                lessonId = lessonId,
                correct = item.optBoolean("correct", false),
                answeredAt = item.optLong("answeredAt", 0L)
            )
        }.filter { it.exerciseId.isNotBlank() }
            .sortedByDescending { it.answeredAt }
    }

    /** All persisted exercise attempts across lessons, newest timestamp first. */
    @Synchronized
    fun italianExerciseAttempts(): List<ItalianExerciseAttempt> {
        val records = readRoot().optJSONObject("italianExerciseAttempts") ?: return emptyList()
        val result = mutableListOf<ItalianExerciseAttempt>()
        val keys = records.keys()
        while (keys.hasNext()) {
            val lessonId = keys.next()
            val array = records.optJSONArray(lessonId) ?: continue
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                result += ItalianExerciseAttempt(
                    exerciseId = item.optString("exerciseId"),
                    lessonId = lessonId,
                    correct = item.optBoolean("correct", false),
                    answeredAt = item.optLong("answeredAt", 0L)
                )
            }
        }
        return result.filter { it.exerciseId.isNotBlank() }
            .sortedByDescending { it.answeredAt }
    }

    /**
     * Persist one exercise attempt. Additive record only: existing course
     * progress, mastery, vocabulary schedule and mistake history are untouched.
     */
    @Synchronized
    fun recordItalianExerciseAttempt(attempt: ItalianExerciseAttempt) {
        if (ItalianCurriculum.lessons.none { it.id == attempt.lessonId }) return
        if (attempt.exerciseId.isBlank()) return
        val root = readRoot()
        val records = root.optJSONObject("italianExerciseAttempts") ?: JSONObject()
        val existing = ItalianExerciseAttemptHistory.parseLessonArray(records.optJSONArray(attempt.lessonId))
        val combined = ItalianExerciseAttemptHistory.merge(
            existing,
            listOf(
                ItalianExerciseAttemptHistory.Attempt(
                    exerciseId = attempt.exerciseId,
                    correct = attempt.correct,
                    answeredAt = attempt.answeredAt
                )
            )
        )
        records.put(attempt.lessonId, ItalianExerciseAttemptHistory.toJson(combined))
        root.put("italianExerciseAttempts", records)
        writeRoot(root)
    }

    /** Read completed stages for every known lesson without exposing raw storage data. */
    @Synchronized
    fun italianLessonStageProgress(): Map<String, Set<ItalianLessonStage>> {
        val records = readRoot().optJSONObject("italianLessonStageProgress") ?: return emptyMap()
        val result = LinkedHashMap<String, Set<ItalianLessonStage>>()
        val keys = records.keys()
        while (keys.hasNext()) {
            val lessonId = keys.next()
            if (ItalianCurriculum.lessons.none { it.id == lessonId }) continue
            val stages = records.optJSONArray(lessonId) ?: continue
            result[lessonId] = (0 until stages.length()).mapNotNull { index ->
                ItalianLessonStage.values().firstOrNull { it.name == stages.optString(index) }
            }.toSet()
        }
        return result
    }

    /**
     * Persist a stage only after the learner explicitly confirms completion.
     * Repeated taps are idempotent and do not alter quiz mastery.
     */
    @Synchronized
    fun completeItalianLessonStage(lessonId: String, stage: ItalianLessonStage): Set<ItalianLessonStage> {
        if (ItalianCurriculum.lessons.none { it.id == lessonId }) return emptySet()
        val root = readRoot()
        val records = root.optJSONObject("italianLessonStageProgress") ?: JSONObject()
        val stages = records.optJSONArray(lessonId) ?: JSONArray()
        val completed = LinkedHashSet<String>()
        for (index in 0 until stages.length()) {
            val value = stages.optString(index)
            if (ItalianLessonStage.values().any { it.name == value }) completed.add(value)
        }
        val currentStages = completed.mapNotNull { value ->
            ItalianLessonStage.values().firstOrNull { it.name == value }
        }.toSet()
        val startedArray = root.optJSONObject("italianLessonStageStarted")?.optJSONArray(lessonId) ?: JSONArray()
        val startedStages = (0 until startedArray.length()).mapNotNull { index ->
            ItalianLessonStage.values().firstOrNull { it.name == startedArray.optString(index) }
        }.toSet()
        val updatedStages = ItalianLessonStageProgress.complete(currentStages, startedStages, stage)
        if (stage !in updatedStages) return currentStages
        completed.add(stage.name)
        records.put(lessonId, JSONArray().also { array -> completed.forEach(array::put) })
        root.put("italianLessonStageProgress", records)
        writeRoot(root)
        return completed.mapNotNull { value -> ItalianLessonStage.values().firstOrNull { it.name == value } }.toSet()
    }

    /** Save a learner-confirmed word with optional CEFR metadata. */
    @Synchronized
    fun addVocabulary(
        italian: String, chinese: String, example: String = "",
        level: String = VocabularyLevel.A1.name,
        category: String = VocabularyCategory.DAILY.name,
        partOfSpeech: String = ""
    ): Boolean {
        val word = italian.trim().take(MAX_VOCAB_WORD_CHARS)
        val meaning = chinese.trim().take(MAX_VOCAB_MEANING_CHARS)
        val sentence = example.trim().take(MAX_VOCAB_EXAMPLE_CHARS)
        if (word.length < 2 || meaning.isBlank()) return false
        val root = readRoot()
        val cards = root.optJSONArray("vocabulary") ?: JSONArray()
        // A lemma may legitimately have multiple meanings (for example, "tempo"
        // as "time" and "weather"). Deduplicate the complete bilingual card identity,
        // not the Italian spelling alone, so automatic capture preserves distinct senses.
        val duplicate = (0 until cards.length()).any { index ->
            val card = cards.optJSONObject(index) ?: return@any false
            ItalianLessonVocabularyIdentity.matches(
                card.optString("italian"), card.optString("chinese"), word, meaning
            )
        }
        if (duplicate) return false
        val now = System.currentTimeMillis()
        cards.put(vocabularyJson(VocabularyCard(
            id = UUID.randomUUID().toString(), italian = word, chinese = meaning, example = sentence,
            createdAt = now, dueAt = now, intervalDays = 0, repetitions = 0, lapses = 0,
            easeFactor = 2.5, level = level.takeIf { it in VocabularyLevel.values().map(VocabularyLevel::name) } ?: "A1",
            category = category.takeIf { it in VocabularyCategory.values().map(VocabularyCategory::name) } ?: "DAILY",
            partOfSpeech = partOfSpeech.take(40)
        )))
        while (cards.length() > MAX_VOCABULARY_CARDS) cards.remove(0)
        root.put("vocabulary", cards)
        writeRoot(root)
        return true
    }

    /**
     * Promote the current lesson's vocabulary into the learner's spaced-review queue.
     * Existing catalog cards keep their review history; unseen lesson items are stored
     * as personal course cards and become due immediately.
     */
    @Synchronized
    fun ensureLessonVocabulary(
        lesson: ItalianCurriculumLesson,
        now: Long = System.currentTimeMillis()
    ): Int {
        val root = readRoot()
        val cards = root.optJSONArray("vocabulary") ?: JSONArray()
        var changed = false
        var addedOrActivated = 0
        val catalogByIdentity = VocabularyCatalog.entries.associateBy {
            ItalianLessonVocabularyIdentity.key(it.italian, it.chinese)
        }
        lesson.vocabulary.forEach { raw ->
            val parts = raw.split(Regex("\\s*[—–→|：:]\\s*"), limit = 2)
            if (parts.size != 2) return@forEach
            val italian = parts[0].trim()
            val chinese = parts[1].trim()
            if (italian.length < 2 || chinese.isBlank()) return@forEach
            val identity = ItalianLessonVocabularyIdentity.key(italian, chinese)
            val existingIndex = (0 until cards.length()).firstOrNull { index ->
                val card = cards.optJSONObject(index) ?: return@firstOrNull false
                ItalianLessonVocabularyIdentity.matches(
                    card.optString("italian"), card.optString("chinese"), italian, chinese
                )
            }
            if (existingIndex != null) {
                val card = cards.optJSONObject(existingIndex) ?: return@forEach
                if (card.optBoolean("isCatalogEntry", false)) {
                    card.put("isCatalogEntry", false)
                    card.put("dueAt", minOf(card.optLong("dueAt", now).takeIf { it > 0L } ?: now, now))
                    if (card.optString("example").isBlank()) {
                        catalogByIdentity[identity]?.example?.takeIf { it.isNotBlank() }?.let {
                            card.put("example", it)
                        }
                    }
                    cards.put(existingIndex, card)
                    changed = true
                    addedOrActivated++
                }
                return@forEach
            }
            if (cards.length() >= MAX_VOCABULARY_CARDS) return@forEach
            val catalog = catalogByIdentity[identity]
            val lessonExample = lesson.patterns
                .firstOrNull { it.substringBefore(" — ").contains(italian, ignoreCase = true) }
                ?.substringBefore(" — ")?.trim()
            val category = catalog?.category ?: VocabularyCategory.DAILY.name
            cards.put(vocabularyJson(VocabularyCard(
                id = UUID.randomUUID().toString(),
                italian = italian.take(MAX_VOCAB_WORD_CHARS),
                chinese = chinese.take(MAX_VOCAB_MEANING_CHARS),
                example = (catalog?.example?.takeIf { it.isNotBlank() } ?: lessonExample.orEmpty())
                    .take(MAX_VOCAB_EXAMPLE_CHARS),
                createdAt = now,
                dueAt = now,
                intervalDays = 0,
                repetitions = 0,
                lapses = 0,
                easeFactor = 2.5,
                level = lesson.level,
                category = category,
                partOfSpeech = catalog?.partOfSpeech ?: "课程词汇"
            )))
            changed = true
            addedOrActivated++
        }
        if (changed) {
            root.put("vocabulary", cards)
            writeRoot(root)
        }
        return addedOrActivated
    }

    /** Merge built-in catalog definitions while preserving each learner's review history. */
    @Synchronized
    fun ensureVocabularyCatalog(entries: List<VocabularyCard>) {
        val root = readRoot()
        val cards = root.optJSONArray("vocabulary") ?: JSONArray()
        val indexById = HashMap<String, Int>()
        for (index in 0 until cards.length()) {
            val id = cards.optJSONObject(index)?.optString("id").orEmpty()
            if (id.isNotBlank()) indexById[id] = index
        }
        var changed = false
        val now = System.currentTimeMillis()
        entries.forEach { entry ->
            if (!entry.isCatalogEntry) return@forEach
            val existingIndex = indexById[entry.id]
            if (existingIndex != null) {
                val current = cards.optJSONObject(existingIndex) ?: return@forEach
                // Preserve learner-owned definitions except for exact legacy combined
                // catalog meanings that this release deliberately separates.
                val isLegacyCombinedCard = VocabularyCatalogMigrationPolicy.matches(
                    entry.id,
                    current.optString("italian"),
                    current.optString("chinese"),
                    entry.italian
                )
                if (!current.optBoolean("isCatalogEntry", false) && !isLegacyCombinedCard) return@forEach
                val updates = listOf(
                    "italian" to entry.italian,
                    "chinese" to entry.chinese,
                    "example" to entry.example,
                    "level" to entry.level,
                    "category" to entry.category,
                    "partOfSpeech" to entry.partOfSpeech,
                    "frequencyRank" to entry.frequencyRank
                )
                var cardChanged = false
                updates.forEach { (key, value) ->
                    if (current.optString(key) != value.toString()) {
                        current.put(key, value)
                        cardChanged = true
                    }
                }
                if (cardChanged) {
                    cards.put(existingIndex, current)
                    changed = true
                }
            } else {
                if (cards.length() >= MAX_VOCABULARY_CARDS) return@forEach
                cards.put(vocabularyJson(entry.copy(createdAt = now, dueAt = now)))
                indexById[entry.id] = cards.length() - 1
                changed = true
            }
        }
        if (changed) {
            root.put("vocabulary", cards)
            writeRoot(root)
        }
    }

    @Synchronized
    fun vocabulary(): List<VocabularyCard> {
        val cards = readRoot().optJSONArray("vocabulary") ?: return emptyList()
        return (0 until cards.length()).mapNotNull { index ->
            cards.optJSONObject(index)?.let(::parseVocabularyCard)
        }.sortedBy { it.dueAt }
    }

    @Synchronized
    fun dueVocabulary(now: Long = System.currentTimeMillis(), limit: Int = 20): List<VocabularyCard> =
        vocabulary().filter { VocabularyReview.isDueForReview(it, now) }
            .take(limit.coerceIn(1, MAX_VOCABULARY_CARDS))

    @Synchronized
    fun mistakeVocabulary(): List<VocabularyCard> = vocabulary().filter { it.mistakeActive }

    @Synchronized
    fun reviewVocabulary(
        id: String,
        grade: VocabularyGrade,
        now: Long = System.currentTimeMillis()
    ): VocabularyCard? {
        val root = readRoot()
        val cards = root.optJSONArray("vocabulary") ?: return null
        for (index in 0 until cards.length()) {
            val item = cards.optJSONObject(index) ?: continue
            if (item.optString("id") != id) continue
            val updated = VocabularyReview.schedule(parseVocabularyCard(item), grade, now)
            cards.put(index, vocabularyJson(updated))
            root.put("vocabulary", cards)
            writeRoot(root)
            return updated
        }
        return null
    }

    @Synchronized
    fun removeVocabulary(id: String): Boolean {
        val root = readRoot()
        val cards = root.optJSONArray("vocabulary") ?: return false
        val index = (0 until cards.length()).firstOrNull {
            cards.optJSONObject(it)?.optString("id") == id
        } ?: return false
        cards.remove(index)
        root.put("vocabulary", cards)
        writeRoot(root)
        return true
    }

    private fun parseVocabularyCard(item: JSONObject): VocabularyCard = VocabularyCard(
        id = item.getString("id"),
        italian = item.getString("italian"),
        chinese = item.getString("chinese"),
        example = item.optString("example", ""),
        createdAt = item.getLong("createdAt"),
        dueAt = item.getLong("dueAt"),
        intervalDays = item.getInt("intervalDays"),
        repetitions = item.getInt("repetitions"),
        lapses = item.getInt("lapses"),
        easeFactor = item.getDouble("easeFactor"),
        level = item.optString("level", "A1"),
        category = item.optString("category", "DAILY"),
        partOfSpeech = item.optString("partOfSpeech", ""),
        frequencyRank = item.optInt("frequencyRank", 0),
        isCatalogEntry = item.optBoolean("isCatalogEntry", false),
        mistakeActive = item.optBoolean("mistakeActive", item.optInt("lapses", 0) > 0),
        correctStreak = item.optInt("correctStreak", 0)
    )

    private fun vocabularyJson(card: VocabularyCard): JSONObject = JSONObject()
        .put("id", card.id)
        .put("italian", card.italian)
        .put("chinese", card.chinese)
        .put("example", card.example)
        .put("createdAt", card.createdAt)
        .put("dueAt", card.dueAt)
        .put("intervalDays", card.intervalDays)
        .put("repetitions", card.repetitions)
        .put("lapses", card.lapses)
        .put("easeFactor", card.easeFactor)
        .put("level", card.level)
        .put("category", card.category)
        .put("partOfSpeech", card.partOfSpeech)
        .put("frequencyRank", card.frequencyRank)
        .put("isCatalogEntry", card.isCatalogEntry)
        .put("mistakeActive", card.mistakeActive)
        .put("correctStreak", card.correctStreak)

    /** Delete one persisted turn by its visible history index. */
    @Synchronized
    fun deleteConversationMessage(index: Int): Boolean {
        val root = readRoot()
        val messages = root.optJSONArray("messages") ?: return false
        if (index !in 0 until messages.length()) return false
        messages.remove(index)
        root.put("messages", messages)
        // A derived summary may contain the deleted turn in paraphrased form.
        invalidateAutomaticCompaction(root)
        writeRoot(root)
        AppStorageCoordinator.notifyConversationChanged()
        return true
    }

    /** Start a clean chat while preserving explicit facts, vocabulary and learning progress. */
    @Synchronized
    fun clearConversationHistory() {
        val root = readRoot()
        val hadMessages = (root.optJSONArray("messages")?.length() ?: 0) > 0
        root.put("messages", JSONArray())
        invalidateAutomaticCompaction(root)
        writeRoot(root)
        if (hadMessages) AppStorageCoordinator.notifyConversationChanged()
    }

    @Synchronized
    fun history(): List<Message> = historyFromRoot(readRoot())

    /**
     * Read history and its process-wide revision while holding the same store lock.
     * This prevents a write from landing between the history read and revision read,
     * which could otherwise label a stale snapshot with a newer revision.
     */
    @Synchronized
    fun historySnapshot(): Pair<List<Message>, Long> {
        val snapshot = historyFromRoot(readRoot())
        return snapshot to AppStorageCoordinator.conversationGeneration
    }

    private fun historyFromRoot(root: JSONObject): List<Message> {
        val messages = root.optJSONArray("messages") ?: return emptyList()
        return buildList {
            for (i in 0 until messages.length()) {
                val item = messages.optJSONObject(i) ?: continue
                val role = item.optString("role")
                val content = item.optString("content")
                if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                    add(Message(role, content, item.optLong("time", 0L), messageId(item)))
                }
            }
        }
    }

    /**
     * Return a bounded, not-yet-compacted block of older conversation messages.
     * The newest turns are deliberately excluded so compaction never races the live chat window.
     */
    @Synchronized
    fun pendingConversationCompaction(
        keepRecent: Int = RECENT_MESSAGES,
        maxMessages: Int = 80,
        maxChars: Int = 10000
    ): ConversationCompactionBatch? {
        require(keepRecent in 2..100) { "保留的近期对话数量无效" }
        require(maxMessages in 2..200) { "摘要批次大小无效" }
        require(maxChars in 3000..24000) { "摘要字符预算无效" }
        val root = readRoot()
        val raw = root.optJSONArray("messages") ?: return null
        val parsed = buildList {
            for (index in 0 until raw.length()) {
                val item = raw.optJSONObject(index) ?: continue
                val role = item.optString("role")
                val content = item.optString("content")
                if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                    add(Message(role, content, item.optLong("time", 0L), messageId(item)))
                }
            }
        }
        val cursor = root.optJSONObject("conversationCompaction")
        val cursorId = cursor?.optString("throughMessageId").orEmpty()
        val cursorTime = cursor?.optLong("throughTime", 0L) ?: 0L
        val cursorIndex = parsed.indexOfFirst { it.id == cursorId && cursorId.isNotBlank() }
        val start = when {
            cursorIndex >= 0 -> cursorIndex + 1
            cursorTime > 0L -> parsed.indexOfFirst { it.timestamp > cursorTime }.let {
                if (it >= 0) it else parsed.size
            }
            else -> 0
        }
        val end = (parsed.size - keepRecent).coerceAtLeast(0)
        if (end - start < MIN_COMPACTION_MESSAGES) return null
        val selected = ArrayList<Message>()
        var usedChars = 0
        for (candidate in parsed.subList(start, end).take(maxMessages)) {
            if (usedChars + candidate.content.length > maxChars) break
            selected.add(candidate)
            usedChars += candidate.content.length
        }
        if (selected.size < MIN_COMPACTION_MESSAGES) return null
        val previous = root.optJSONArray("stageSummaries")?.let { summaries ->
            (0 until summaries.length()).mapNotNull { summaries.optJSONObject(it) }
                .firstOrNull { it.optString("title") == AUTO_COMPACTION_SUMMARY_TITLE }
                ?.optString("content").orEmpty()
        }.orEmpty()
        return ConversationCompactionBatch(selected, selected.last().id, previous)
    }

    /**
     * Atomically persist the merged rolling summary and advance its cursor.
     * A failed write leaves both the previous summary and cursor untouched.
     */
    @Synchronized
    fun commitConversationCompaction(summary: String, throughMessageId: String): Boolean {
        val clean = summary.trim().take(MAX_STAGE_SUMMARY_CHARS)
        if (clean.length < 20 || throughMessageId.isBlank()) return false
        val root = readRoot()
        val messages = root.optJSONArray("messages") ?: return false
        val parsed = (0 until messages.length()).mapNotNull { index ->
            messages.optJSONObject(index)?.let { item ->
                Triple(messageId(item), item.optLong("time", 0L), index)
            }
        }
        val target = parsed.firstOrNull { it.first == throughMessageId } ?: return false
        if (target.third >= messages.length() - 2) return false
        val current = root.optJSONObject("conversationCompaction")
        val currentTime = current?.optLong("throughTime", 0L) ?: 0L
        if (target.second < currentTime) return false

        val summaries = root.optJSONArray("stageSummaries") ?: JSONArray()
        val now = System.currentTimeMillis()
        val existingIndex = (0 until summaries.length()).firstOrNull { index ->
            summaries.optJSONObject(index)?.optString("title") == AUTO_COMPACTION_SUMMARY_TITLE
        }
        val existing = existingIndex?.let { summaries.optJSONObject(it) }
        val saved = JSONObject()
            .put("id", existing?.optString("id")?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString())
            .put("title", AUTO_COMPACTION_SUMMARY_TITLE)
            .put("content", clean)
            .put("tags", JSONArray(listOf("自动摘要", "对话滚动")))
            .put("createdAt", existing?.optLong("createdAt", now) ?: now)
            .put("updatedAt", now)
        if (existingIndex != null) summaries.put(existingIndex, saved) else summaries.put(saved)
        while (summaries.length() > MAX_STAGE_SUMMARIES) summaries.remove(0)
        root.put("stageSummaries", summaries)
        root.put("conversationCompaction", JSONObject()
            .put("throughMessageId", target.first)
            .put("throughTime", target.second))
        writeRoot(root)
        return true
    }

    private fun messageId(item: JSONObject): String {
        val stored = item.optString("id")
        if (stored.isNotBlank()) return stored
        return "legacy:" + item.optLong("time", 0L) + ":" +
            item.optString("role") + ":" + item.optString("content").hashCode()
    }

    /**
     * Cloud-safe conversation context: recent and query-relevant turns only.
     * Explicit facts, stage summaries, vocabulary, and other long-term memory are excluded.
     */
    @Synchronized
    fun recentConversationContextForModel(query: String): String {
        val root = readRoot()
        val messages = root.optJSONArray("messages") ?: JSONArray()
        val all = buildList {
            for (index in 0 until messages.length()) {
                val item = messages.optJSONObject(index) ?: continue
                val role = item.optString("role")
                val content = item.optString("content")
                if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                    add(Message(role, content, item.optLong("time", 0L), messageId(item)))
                }
            }
        }
        // The current user message is supplied separately in the API request.
        val priorTurns = conversationHistoryBeforeCurrentTurn(all, query)
        val recent = priorTurns.takeLast(RECENT_MESSAGES)
        val older = priorTurns.dropLast(recent.size)
        val relevant = if (query.isBlank()) emptyList() else MemorySearch.rank(
            older.map { MemorySearch.Candidate(it.content, it.timestamp) },
            query,
            MAX_RELEVANT_MESSAGES
        )
        val selected = if (query.isBlank()) recent else priorTurns.filterIndexed { index, _ ->
            index >= older.size || index in relevant
        }
        if (selected.isEmpty()) return ""
        return ("相关历史对话（仅包含近期对话，不含长期记忆）：\n" +
            selected.joinToString("\n") {
                "${if (it.role == "user") "用户" else "助手"}：${it.content.take(800)}"
            }).take(MAX_CONTEXT_CHARS)
    }

    /** Recent turns plus bilingual keyword-relevant older turns and explicit long-term facts. */
    @Synchronized
    fun contextForModel(query: String = ""): String {
        // Parse the decrypted root once per turn. The previous path called history(),
        // facts() and vocabulary() separately, repeatedly cloning/parsing the same JSON.
        val root = readRoot()
        val messages = root.optJSONArray("messages") ?: JSONArray()
        val all = buildList {
            for (index in 0 until messages.length()) {
                val item = messages.optJSONObject(index) ?: continue
                val role = item.optString("role")
                val content = item.optString("content")
                if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                    add(Message(role, content, item.optLong("time", 0L), messageId(item)))
                }
            }
        }
        // The current user message is already sent as the request body; never echo it in history.
        val priorTurns = conversationHistoryBeforeCurrentTurn(all, query)
        val factsArray = root.optJSONArray("facts") ?: JSONArray()
        val facts = (0 until factsArray.length()).map { factsArray.optString(it) }.filter { it.isNotBlank() }
        val expandedQuery = if (query.isBlank()) query else {
            val cards = root.optJSONArray("vocabulary") ?: JSONArray()
            val vocabulary = (0 until cards.length()).mapNotNull { cards.optJSONObject(it)?.let(::parseVocabularyCard) }
            MemorySearch.expandQuery(query, vocabulary)
        }
        val recent = priorTurns.takeLast(RECENT_MESSAGES)
        val older = priorTurns.dropLast(recent.size)
        val relevantIndexes = if (query.isBlank()) emptyList() else MemorySearch.rank(
            older.map { MemorySearch.Candidate(it.content, it.timestamp) },
            expandedQuery,
            MAX_RELEVANT_MESSAGES
        )
        // Keep the recent conversation window even when older messages are ranked.
        // Select by original history index so legacy timestamps cannot reorder the dialogue.
        val relevantIndexSet = relevantIndexes.toSet()
        val selected = if (query.isBlank()) recent else priorTurns.filterIndexed { index, _ ->
            index >= older.size || index in relevantIndexSet
        }
        val rankedFacts = if (query.isBlank()) facts.takeLast(MAX_RELEVANT_FACTS) else {
            val indexes = MemorySearch.rank(
                facts.map { MemorySearch.Candidate(it) },
                expandedQuery,
                MAX_RELEVANT_FACTS
            )
            val scored = indexes.map { facts[it] }
            if (scored.isEmpty()) facts.takeLast(4) else scored
        }
        val factText = if (rankedFacts.isEmpty()) "" else
            "用户明确要求记住的长期信息：\n" + rankedFacts.joinToString("\n") { "• $it" }
        val summaryArray = root.optJSONArray("stageSummaries") ?: JSONArray()
        val summaries = (0 until summaryArray.length()).mapNotNull { summaryArray.optJSONObject(it)?.let(::parseStageSummary) }
        val rankedSummaries = if (query.isBlank()) summaries.sortedByDescending { it.updatedAt }.take(MAX_CONTEXT_STAGE_SUMMARIES)
        else {
            val indexes = MemorySearch.rank(
                summaries.map { summary ->
                    MemorySearch.Candidate(
                        summary.title + " " + summary.tags.joinToString(" ") + " " + summary.content,
                        summary.updatedAt
                    )
                },
                expandedQuery,
                MAX_CONTEXT_STAGE_SUMMARIES
            )
            indexes.map { summaries[it] }
        }
        val summaryText = if (rankedSummaries.isEmpty()) "" else
            "相关阶段总结（用于延续较早的项目与学习进度）：\n" +
                rankedSummaries.joinToString("\n") { summary ->
                    "【${summary.title}】${summary.content.take(MAX_CONTEXT_STAGE_SUMMARY_CHARS)}"
                }
        // Reserve prompt space for both durable facts and phase checkpoints; a large
        // fact list must not crowd every summary out of the bounded context.
        val boundedFactText = factText.take(MAX_CONTEXT_FACT_CHARS)
        val boundedSummaryText = summaryText.take(MAX_CONTEXT_SUMMARY_CHARS)
        val priorityText = listOf(boundedFactText, boundedSummaryText)
            .filter { it.isNotBlank() }.joinToString("\n\n")
        val historyText = if (selected.isEmpty()) "" else
            "相关历史对话：\n" + selected.joinToString("\n") {
                "${if (it.role == "user") "用户" else "助手"}：${it.content.take(800)}"
            }
        return MemoryContextComposer.compose(priorityText, historyText, MAX_CONTEXT_CHARS)
    }

    @Synchronized
    fun clear() {
        // Remove legacy plaintext first. If cleanup fails, retain the encrypted copy.
        if (legacyJsonFile.exists() && !legacyJsonFile.delete()) {
            throw IllegalStateException("无法删除旧版本地记忆文件；加密记忆仍保留")
        }
        if (!legacyPreferences.edit().clear().commit()) {
            throw IllegalStateException("无法清理旧版记忆偏好数据；加密记忆仍保留")
        }
        // Keep the non-exportable Keystore key for future use.
        if (storeFile.exists() && !storeFile.delete()) {
            throw IllegalStateException("无法删除本地加密记忆文件")
        }
        cachedRootJson = null
        cacheLoaded = false
    }

    private fun readRoot(): JSONObject {
        if (cacheLoaded) return JSONObject(cachedRootJson ?: "{}")
        if (storeFile.isFile) {
            // Bound corrupted or replaced ciphertext before allocating it in memory.
            require(storeFile.length() in 1L..MAX_ENCRYPTED_MEMORY_FILE_BYTES) {
                "本地加密记忆文件超过安全大小上限；原文件已保留。"
            }
            // Never treat a decryption/authentication error as an empty store.
            val decrypted = decrypt(storeFile.readBytes())
            cleanupLegacySources()
            cacheRoot(decrypted)
            return JSONObject(decrypted.toString())
        }
        val legacy = readLegacyRoot() ?: JSONObject()
        if (legacyJsonFile.exists() || legacyPreferences.contains("messages")) {
            // Do not cache until the encrypted replacement is read back and plaintext
            // sources have been removed successfully.
            writeRoot(legacy, updateCache = false)
            val verified = decrypt(storeFile.readBytes())
            cleanupLegacySources()
            cacheRoot(verified)
            return JSONObject(verified.toString())
        }
        cacheRoot(legacy)
        return JSONObject(legacy.toString())
    }

    /** Retry plaintext cleanup on every successful encrypted read after an interrupted migration. */
    private fun cleanupLegacySources() {
        if (legacyJsonFile.exists() && !legacyJsonFile.delete()) {
            throw IllegalStateException("加密记忆可正常读取，但无法清理旧版明文记忆文件")
        }
        if (legacyPreferences.contains("messages") && !legacyPreferences.edit().clear().commit()) {
            throw IllegalStateException("加密记忆可正常读取，但无法清理旧版明文偏好数据")
        }
    }

    private fun readLegacyRoot(): JSONObject? {
        val legacyRoot = if (legacyJsonFile.isFile) {
            require(legacyJsonFile.length() in 1L..MAX_LOCAL_MEMORY_JSON_BYTES) {
                "旧版记忆文件超过安全大小上限；原文件已保留。"
            }
            try {
                JSONObject(legacyJsonFile.readText(Charsets.UTF_8))
            } catch (error: Exception) {
                throw IllegalStateException("旧版记忆文件无法解析，已保留原文件以防数据丢失", error)
            }
        } else null
        if (legacyRoot != null) {
            if (legacyRoot.has("messages") && legacyRoot.optJSONArray("messages") == null) {
                throw IllegalStateException("旧版记忆文件的 messages 字段格式无效，已保留原文件")
            }
            if (legacyRoot.has("facts") && legacyRoot.optJSONArray("facts") == null) {
                throw IllegalStateException("旧版记忆文件的 facts 字段格式无效，已保留原文件")
            }
        }
        val rawPreferences = legacyPreferences.getString("messages", null)
        if (legacyRoot == null && rawPreferences == null) return null

        val messages = legacyRoot?.optJSONArray("messages") ?: JSONArray()
        if (rawPreferences != null) {
            try {
                val oldMessages = JSONArray(rawPreferences)
                for (i in 0 until oldMessages.length()) {
                    val item = oldMessages.optJSONObject(i)
                        ?: throw IllegalStateException("旧版偏好记忆第 $i 项不是有效对象")
                    val roleValue = item.opt("role")
                    val contentValue = item.opt("content")
                    if (roleValue != "user" && roleValue != "assistant") {
                        throw IllegalStateException("旧版偏好记忆第 $i 项的角色字段无效")
                    }
                    if (contentValue !is String) {
                        throw IllegalStateException("旧版偏好记忆第 $i 项的内容字段无效")
                    }
                    val role = roleValue as String
                    val content = contentValue
                    if (content.isBlank()) continue
                    val duplicate = (0 until messages.length()).any { index ->
                        val existing = messages.optJSONObject(index) ?: return@any false
                        existing.optString("role") == role &&
                            existing.optString("content") == content
                    }
                    if (!duplicate) {
                        messages.put(JSONObject()
                            .put("role", role)
                            .put("content", content.take(MAX_MESSAGE_CHARS))
                            .put("time", 0L))
                    }
                }
            } catch (error: Exception) {
                throw IllegalStateException("旧版偏好记忆无法解析，已保留原数据以防丢失", error)
            }
        }
        while (messages.length() > MAX_MESSAGES) messages.remove(0)
        val facts = legacyRoot?.optJSONArray("facts") ?: JSONArray()
        return JSONObject().put("messages", messages).put("facts", facts)
    }

    private fun writeRoot(root: JSONObject, updateCache: Boolean = true) {
        val encrypted = encrypt(root)
        require(encrypted.size.toLong() <= MAX_ENCRYPTED_MEMORY_FILE_BYTES) {
            "本地记忆数据超过安全存储上限；原文件未更改。"
        }
        val parent = storeFile.parentFile ?: throw IllegalStateException("记忆目录不可用")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IllegalStateException("无法创建本地记忆目录")
        }
        val temp = File(parent, storeFile.name + ".tmp")
        try {
            FileOutputStream(temp).use { output ->
                output.write(encrypted)
                output.fd.sync()
            }
            // Verify the staged ciphertext before replacing the previous valid store.
            // Same-directory rename is atomic on Android app storage; never copy over
            // the previous ciphertext because a partial copy could destroy it.
            decrypt(temp.readBytes())
            if (!temp.renameTo(storeFile)) {
                throw IllegalStateException("无法原子替换本地加密记忆文件")
            }
            if (updateCache) cacheRoot(root)
        } catch (error: Exception) {
            temp.delete()
            throw IllegalStateException("无法安全保存本地加密记忆", error)
        }
    }

    private fun cacheRoot(root: JSONObject) {
        cachedRootJson = root.toString()
        cacheLoaded = true
    }

    private fun encrypt(root: JSONObject): ByteArray {
        val validated = validateRoot(root)
        val payload = MemoryCrypto.encrypt(
            validated.toString().toByteArray(Charsets.UTF_8),
            getOrCreateKey(),
            ENVELOPE_V2_AAD
        )
        return JSONObject()
            .put("version", FORMAT_VERSION)
            .put("iv", Base64.encodeToString(payload.iv, Base64.NO_WRAP))
            .put("ciphertext", Base64.encodeToString(payload.ciphertext, Base64.NO_WRAP))
            .toString().toByteArray(Charsets.UTF_8)
    }

    private fun decrypt(payload: ByteArray): JSONObject {
        try {
            val envelope = JSONObject(payload.toString(Charsets.UTF_8))
            val versionValue = envelope.get("version")
            require(versionValue is Number && versionValue.toInt().toDouble() == versionValue.toDouble()) {
                "记忆文件版本字段无效"
            }
            val version = versionValue.toInt()
            require(version == LEGACY_FORMAT_VERSION || version == FORMAT_VERSION) {
                "不支持的记忆文件版本"
            }
            val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
            val ciphertext = Base64.decode(envelope.getString("ciphertext"), Base64.NO_WRAP)
            val aad = if (version == FORMAT_VERSION) ENVELOPE_V2_AAD else null
            val plaintext = MemoryCrypto.decrypt(iv, ciphertext, getExistingKey(), aad)
            try {
                require(plaintext.size.toLong() <= MAX_LOCAL_MEMORY_JSON_BYTES) {
                    "本地记忆解密后超过安全大小上限"
                }
                return validateRoot(JSONObject(plaintext.toString(Charsets.UTF_8)))
            } finally {
                plaintext.fill(0)
            }
        } catch (error: Exception) {
            throw IllegalStateException("本地记忆解密或完整性校验失败；原数据已保留，未重置记忆", error)
        }
    }

    /** Reject authenticated but structurally invalid payloads instead of silently dropping data. */
    private fun validateRoot(root: JSONObject): JSONObject {
        if (root.has("messages") && root.optJSONArray("messages") == null) {
            throw IllegalStateException("记忆数据的 messages 字段格式无效")
        }
        if (root.has("facts") && root.optJSONArray("facts") == null) {
            throw IllegalStateException("记忆数据的 facts 字段格式无效")
        }
        if (root.has("vocabulary") && root.optJSONArray("vocabulary") == null) {
            throw IllegalStateException("记忆数据的 vocabulary 字段格式无效")
        }
        if (root.has("stageSummaries") && root.optJSONArray("stageSummaries") == null) {
            throw IllegalStateException("阶段总结数据格式无效")
        }
        if (root.has("italianLearning") && root.optJSONObject("italianLearning") == null) {
            throw IllegalStateException("意大利语学习进度格式无效")
        }
        if (root.has("italianErrors") && root.optJSONArray("italianErrors") == null) {
            throw IllegalStateException("意大利语错题本格式无效")
        }
        if (root.has("italianCorrections") && root.optJSONArray("italianCorrections") == null) {
            throw IllegalStateException("意大利语语法纠错记录格式无效")
        }
        if (root.has("italianStudyPlan") && root.optJSONObject("italianStudyPlan") == null) {
            throw IllegalStateException("意大利语主动学习计划格式无效")
        }
        if (root.has("italianCourseQuizMistakes") && root.optJSONArray("italianCourseQuizMistakes") == null) {
            throw IllegalStateException("课程错题本格式无效")
        }
        val courseQuizMistakes = root.optJSONArray("italianCourseQuizMistakes") ?: JSONArray()
        require(courseQuizMistakes.length() <= ItalianCourseQuizMistakePolicy.MAX_RETAINED_MISTAKES) { "课程错题数量超出安全上限" }
        val courseQuizMistakeIds = mutableSetOf<String>()
        for (index in 0 until courseQuizMistakes.length()) {
            val item = courseQuizMistakes.optJSONObject(index) ?: throw IllegalStateException("课程错题第 $index 项格式无效")
            val lesson = ItalianCurriculum.lessons.firstOrNull { it.id == item.optString("lessonId") }
                ?: throw IllegalStateException("课程错题引用了未知课程")
            val question = lesson.questions.getOrNull(item.optInt("questionIndex", -1))
                ?: throw IllegalStateException("课程错题题目编号无效")
            require(item.optString("id").isNotBlank() && courseQuizMistakeIds.add(item.optString("id"))) { "课程错题 ID 无效或重复" }
            require(item.optString("selectedAnswer").isNotBlank() && item.optString("selectedAnswer").length <= MAX_ITALIAN_TEXT_CHARS)
            require(item.optLong("timestamp", -1L) >= 0L)
            require(item.optString("selectedAnswer") in question.options && ItalianCourseQuizMistakePolicy.isWrongAnswer(question, question.options.indexOf(item.optString("selectedAnswer"))))
        }
        if (root.has("italianLessonStageStarted") && root.optJSONObject("italianLessonStageStarted") == null) {
            throw IllegalStateException("课程阶段开始记录格式无效")
        }
        root.optJSONObject("italianLessonStageStarted")?.let { records ->
            val keys = records.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                require(ItalianCurriculum.lessons.any { it.id == id }) { "阶段开始记录包含未知课程" }
                val stages = records.optJSONArray(id) ?: throw IllegalStateException("课程阶段开始记录格式无效")
                require(stages.length() <= ItalianLessonStage.values().size) { "课程阶段开始记录数量超出上限" }
                val seen = mutableSetOf<String>()
                for (index in 0 until stages.length()) {
                    val stage = stages.optString(index)
                    require(ItalianLessonStage.values().any { it.name == stage } && seen.add(stage)) { "课程阶段开始标识无效或重复" }
                    require(ItalianLessonStage.values().take(ItalianLessonStage.values().indexOfFirst { it.name == stage }).all { it.name in seen }) { "课程阶段开始记录不能跳过前置环节" }
                }
            }
        }
        if (root.has("italianLessonStageProgress") && root.optJSONObject("italianLessonStageProgress") == null) {
            throw IllegalStateException("课程阶段进度格式无效")
        }
        root.optJSONObject("italianLessonStageProgress")?.let { records ->
            val keys = records.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                require(ItalianCurriculum.lessons.any { it.id == id }) { "阶段进度包含未知课程" }
                val stages = records.optJSONArray(id) ?: throw IllegalStateException("课程阶段记录格式无效")
                require(stages.length() <= ItalianLessonStage.values().size) { "课程阶段数量超出上限" }
                val seen = mutableSetOf<String>()
                for (index in 0 until stages.length()) {
                    val stage = stages.optString(index)
                    require(ItalianLessonStage.values().any { it.name == stage } && seen.add(stage)) { "课程阶段标识无效或重复" }
                    require(ItalianLessonStage.values().take(ItalianLessonStage.values().indexOfFirst { it.name == stage }).all { it.name in seen }) { "课程阶段不能跳过前置环节" }
                }
            }
        }
        root.optJSONObject("italianLessonStageProgress")?.let { completedRecords ->
            val startedRecords = root.optJSONObject("italianLessonStageStarted") ?: JSONObject()
            val keys = completedRecords.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val completed = completedRecords.optJSONArray(id) ?: JSONArray()
                val started = startedRecords.optJSONArray(id) ?: JSONArray()
                val startedNames = (0 until started.length()).map { started.optString(it) }.toSet()
                for (index in 0 until completed.length()) {
                    require(completed.optString(index) in startedNames) { "未开始的课程环节不能标记为已完成" }
                }
            }
        }
        if (root.has("italianExerciseAttempts") && root.optJSONObject("italianExerciseAttempts") == null) {
            throw IllegalStateException("练习答题记录格式无效")
        }
        root.optJSONObject("italianExerciseAttempts")?.let { records ->
            val keys = records.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                require(ItalianCurriculum.lessons.any { it.id == id }) { "练习答题记录包含未知课程" }
                val attempts = records.optJSONArray(id) ?: throw IllegalStateException("练习答题记录格式无效")
                val parsed = ArrayList<ItalianExerciseAttemptHistory.Attempt>(attempts.length())
                for (index in 0 until attempts.length()) {
                    val item = attempts.optJSONObject(index) ?: throw IllegalStateException("练习答题记录第 $index 项格式无效")
                    val exerciseId = item.optString("exerciseId")
                    require(
                        exerciseId.isNotBlank() &&
                            exerciseId.length <= ItalianExerciseAttemptHistory.MAX_EXERCISE_ID_CHARS
                    ) { "练习答题记录缺少有效练习标识" }
                    if (item.has("correct")) {
                        require(item.get("correct") is Boolean) { "练习答题结果格式无效" }
                    }
                    val answeredAt = item.optLong("answeredAt", -1L)
                    require(answeredAt >= 0L) { "练习答题记录时间戳无效" }
                    parsed += ItalianExerciseAttemptHistory.Attempt(
                        exerciseId = exerciseId,
                        correct = item.optBoolean("correct", false),
                        answeredAt = answeredAt
                    )
                }
                // Self-heal an over-cap history written by an older build: keep newest.
                val retained = ItalianExerciseAttemptHistory.retainNewest(parsed)
                if (retained.size != attempts.length()) {
                    records.put(id, ItalianExerciseAttemptHistory.toJson(retained))
                }
            }
        }
        if (root.has("italianCourseProgress") && root.optJSONObject("italianCourseProgress") == null) {
            throw IllegalStateException("意大利语课程进度格式无效")
        }
        root.optJSONObject("italianCourseProgress")?.let { records ->
            // Fill inserted bridge lessons for legacy users before the strict
            // prefix consistency check; never erase real scores or history.
            migrateLegacyCourseProgress(records)
            val keys = records.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                require(ItalianCurriculum.lessons.any { it.id == id }) { "课程进度包含未知课程" }
                val item = records.optJSONObject(id) ?: throw IllegalStateException("课程进度记录格式无效")
                require(item.optInt("attempts", -1) in 0..100000) { "课程测验次数无效" }
                require(item.optInt("bestScore", -1) in 0..100) { "课程测验分数无效" }
                if (item.has("mastered")) {
                    require(item.get("mastered") is Boolean) { "课程掌握状态格式无效" }
                }
                require(item.optLong("masteredAt", 0L) >= 0L && item.optLong("lastAttemptAt", 0L) >= 0L) {
                    "课程测验时间无效"
                }
            }
            val progressByLesson = ItalianCurriculum.lessons.associate { lesson ->
                lesson.id to ItalianCourseProgress(
                    lessonId = lesson.id,
                    mastered = records.optJSONObject(lesson.id)?.optBoolean("mastered", false) == true
                )
            }
            require(ItalianCurriculum.hasConsistentMasteryProgress(progressByLesson)) {
                "课程掌握记录跳过了未完成的前置课程；请检查学习数据后重试。"
            }
        }
        root.optJSONObject("italianStudyPlan")?.let(::validateStudyPlanSnapshot)
        // Iteration 28 could legitimately persist either collection before the other
        // existed. Normalize absent arrays while preserving compatibility with v1 files.
        val messages = root.optJSONArray("messages") ?: JSONArray().also { root.put("messages", it) }
        val facts = root.optJSONArray("facts") ?: JSONArray().also { root.put("facts", it) }
        val vocabulary = root.optJSONArray("vocabulary") ?: JSONArray().also { root.put("vocabulary", it) }
        val stageSummaries = root.optJSONArray("stageSummaries") ?: JSONArray().also { root.put("stageSummaries", it) }
        root.optJSONObject("conversationCompaction")?.let { cursor ->
            require(cursor.optString("throughMessageId").isNotBlank()) { "对话摘要游标无效" }
            require(cursor.optLong("throughTime", -1L) >= 0L) { "对话摘要时间无效" }
        }
        require(messages.length() <= MAX_MESSAGES) { "记忆对话数量超出安全上限" }
        require(facts.length() <= MAX_FACTS) { "长期记忆数量超出安全上限" }
        require(vocabulary.length() <= MAX_VOCABULARY_CARDS) { "词汇卡片数量超出安全上限" }
        require(stageSummaries.length() <= MAX_STAGE_SUMMARIES) { "阶段总结数量超出安全上限" }
        for (index in 0 until stageSummaries.length()) {
            val item = stageSummaries.optJSONObject(index)
                ?: throw IllegalStateException("阶段总结第 $index 项格式无效")
            require(item.optString("id").isNotBlank()) { "阶段总结 ID 无效" }
            require(item.optString("title").length in 2..MAX_STAGE_SUMMARY_TITLE_CHARS) { "阶段总结标题无效" }
            require(item.optString("content").length in 20..MAX_STAGE_SUMMARY_CHARS) { "阶段总结内容无效" }
            require(item.optLong("createdAt", -1L) >= 0L && item.optLong("updatedAt", -1L) >= 0L) { "阶段总结时间无效" }
            if (item.has("tags") && item.optJSONArray("tags") == null) {
                throw IllegalStateException("阶段总结标签格式无效")
            }
            val tags = item.optJSONArray("tags") ?: JSONArray()
            require(tags.length() <= MAX_STAGE_SUMMARY_TAGS) { "阶段总结标签数量无效" }
            for (tagIndex in 0 until tags.length()) {
                require(tags.optString(tagIndex).isNotBlank() && tags.optString(tagIndex).length <= MAX_STAGE_SUMMARY_TAG_CHARS) {
                    "阶段总结标签无效"
                }
            }
        }
        for (index in 0 until messages.length()) {
            val item = messages.optJSONObject(index)
                ?: throw IllegalStateException("记忆对话第 $index 项格式无效")
            val role = item.opt("role")
            val content = item.opt("content")
            require(role == "user" || role == "assistant") { "记忆对话角色字段无效" }
            require(content is String && content.isNotBlank() && content.length <= MAX_MESSAGE_CHARS) {
                "记忆对话内容字段无效"
            }
        }
        if (root.has("pendingChatDraft")) {
            val draft = root.opt("pendingChatDraft")
            require(draft is String && draft.isNotBlank() && draft.length <= MAX_MESSAGE_CHARS) {
                "待发送聊天草稿格式无效"
            }
        }
        for (index in 0 until facts.length()) {
            val fact = facts.opt(index)
            require(fact is String && fact.isNotBlank() && fact.length <= MAX_FACT_CHARS) {
                "长期记忆第 $index 项格式无效"
            }
        }
        val learning = root.optJSONObject("italianLearning")
        if (learning != null) {
            require(learning.optInt("sessions", -1) in 0..1_000_000) { "意大利语练习次数无效" }
            val totalAccuracy = learning.optDouble("totalAccuracy", Double.NaN)
            require(totalAccuracy.isFinite() && totalAccuracy in 0.0..(learning.optInt("sessions", 0).coerceAtLeast(0) * 100.0)) {
                "意大利语学习准确度统计无效"
            }
            if (learning.has("lastAccuracy")) require(learning.optInt("lastAccuracy", -1) in 0..100)
            require(learning.optLong("lastPracticedAt", 0L) >= 0L)
        }
        val studyPlan = root.optJSONObject("italianStudyPlan")
        if (studyPlan != null) {
            require(studyPlan.optInt("dailyMinutes",-1) in setOf(10,20,30)) { "每日学习目标无效" }
            require(studyPlan.optString("dateKey").matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { "学习计划日期无效" }
            require(studyPlan.optInt("streakDays",0) in 0..1_000_000) { "学习连续天数无效" }
            require(studyPlan.optInt("totalCompletedDays",0) in 0..1_000_000) { "学习完成天数无效" }
            require(studyPlan.optString("lastCompletedDate").isEmpty() || studyPlan.optString("lastCompletedDate").matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { "学习完成日期无效" }
            val completed=studyPlan.optJSONArray("completedTaskIds") ?: JSONArray()
            require(completed.length()<=4) { "每日学习任务数量无效" }
            val allowed=setOf("vocabulary","shadowing","grammar","roleplay")
            val seen=mutableSetOf<String>()
            for(n in 0 until completed.length()) { val id=completed.optString(n); require(id in allowed && seen.add(id)) { "每日学习任务记录无效" } }
        }
        val corrections = root.optJSONArray("italianCorrections") ?: JSONArray()
        require(corrections.length() <= MAX_ITALIAN_CORRECTIONS) { "语法纠错记录超出安全上限" }
        for (index in 0 until corrections.length()) {
            val item = corrections.optJSONObject(index)
                ?: throw IllegalStateException("语法纠错第 $index 项格式无效")
            require(item.optString("original").length in 1..MAX_ITALIAN_TEXT_CHARS)
            require(item.optString("corrected").length in 1..MAX_ITALIAN_TEXT_CHARS)
            require(item.optString("explanation").length <= MAX_ITALIAN_EXPLANATION_CHARS)
            require(item.optLong("time", -1L) >= 0L)
        }
        val italianErrors = root.optJSONArray("italianErrors") ?: JSONArray()
        require(italianErrors.length() <= MAX_ITALIAN_ERRORS) { "意大利语错题记录超出安全上限" }
        for (index in 0 until italianErrors.length()) {
            val item = italianErrors.optJSONObject(index)
                ?: throw IllegalStateException("意大利语错题第 $index 项格式无效")
            require(item.optString("expected").length in 1..MAX_ITALIAN_TEXT_CHARS)
            require(item.optString("recognized").length <= MAX_ITALIAN_TEXT_CHARS)
            require(item.optInt("accuracy", -1) in 0..99)
            require(item.optLong("time", -1L) >= 0L)
        }
        for (index in 0 until vocabulary.length()) {
            val item = vocabulary.optJSONObject(index)
                ?: throw IllegalStateException("词汇卡片第 $index 项格式无效")
            require(item.optString("id").isNotBlank()) { "词汇卡片 ID 无效" }
            require(item.optString("italian").length in 2..MAX_VOCAB_WORD_CHARS) { "意大利语词条无效" }
            require(item.optString("chinese").isNotBlank() && item.optString("chinese").length <= MAX_VOCAB_MEANING_CHARS) { "词汇中文释义无效" }
            require(item.optString("example").length <= MAX_VOCAB_EXAMPLE_CHARS) { "词汇例句过长" }
            require(item.optLong("createdAt", -1L) >= 0L && item.optLong("dueAt", -1L) >= 0L) { "词汇复习时间无效" }
            require(item.optInt("intervalDays", -1) >= 0 && item.optInt("repetitions", -1) >= 0 && item.optInt("lapses", -1) >= 0) { "词汇复习进度无效" }
            val ease = item.optDouble("easeFactor", Double.NaN)
            require(ease.isFinite() && ease in 1.3..3.0) { "词汇难度系数无效" }
            require(item.optString("level", "A1") in VocabularyLevel.values().map { it.name }) { "词汇 CEFR 等级无效" }
            require(item.optString("category", "DAILY") in VocabularyCategory.values().map { it.name }) { "词汇分类无效" }
            require(item.optString("partOfSpeech", "").length <= 40) { "词性字段过长" }
            require(item.optInt("frequencyRank", 0) in 0..100_000) { "高频词排序无效" }
            require(item.optInt("correctStreak", 0) in 0..VocabularyReview.CORRECT_STREAK_TO_CLEAR_MISTAKE) { "错词复习连续正确次数无效" }
        }
        return root
    }

    private fun getExistingKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            ?: throw IllegalStateException("本地加密密钥不存在；原记忆文件已保留，未创建替代密钥")
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "personal_ai_memory_aes_gcm_v1"
        private const val LEGACY_FORMAT_VERSION = 1
        private const val FORMAT_VERSION = 2
        private val ENVELOPE_V2_AAD = "com.personalassistant.ai:local-memory:envelope:v2".toByteArray(Charsets.UTF_8)
        private const val MAX_BACKUP_SNAPSHOT_BYTES = 8 * 1024 * 1024
        private const val MAX_LOCAL_MEMORY_JSON_BYTES = 8L * 1024L * 1024L
        private const val MAX_ENCRYPTED_MEMORY_FILE_BYTES = 16L * 1024L * 1024L
        private const val MAX_MESSAGES = 500
        private const val MIN_COMPACTION_MESSAGES = 2
        private const val AUTO_COMPACTION_SUMMARY_TITLE = "自动滚动摘要"
        private const val MAX_MESSAGE_CHARS = 3000
        private const val MAX_FACTS = 100
        private const val MAX_FACT_CHARS = 500
        private const val MAX_VOCABULARY_CARDS = 2000
        private const val MAX_STAGE_SUMMARIES = 40
        private const val MAX_STAGE_SUMMARY_TITLE_CHARS = 100
        private const val MAX_STAGE_SUMMARY_CHARS = 2400
        private const val MAX_STAGE_SUMMARY_TAGS = 8
        private const val MAX_STAGE_SUMMARY_TAG_CHARS = 40
        private const val MAX_ITALIAN_ERRORS = 100
        const val MAX_ITALIAN_CORRECTIONS = 100
        private const val MAX_ITALIAN_EXPLANATION_CHARS = 300
        private const val MAX_LEARNING_SESSIONS = 1_000_000
        private const val MAX_ITALIAN_TEXT_CHARS = 200
        private const val MAX_VOCAB_WORD_CHARS = 100
        private const val MAX_VOCAB_MEANING_CHARS = 200
        private const val MAX_VOCAB_EXAMPLE_CHARS = 500
        private const val RECENT_MESSAGES = 16
        private const val MAX_RELEVANT_MESSAGES = 6
        private const val MAX_RELEVANT_FACTS = 8
        private const val MAX_CONTEXT_STAGE_SUMMARIES = 4
        private const val MAX_CONTEXT_STAGE_SUMMARY_CHARS = 900
        private const val MAX_CONTEXT_FACT_CHARS = 1200
        private const val MAX_CONTEXT_SUMMARY_CHARS = 1400
        private const val MAX_CONTEXT_CHARS = 3600
    }
}
