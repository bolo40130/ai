package com.personalassistant.ai

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Android-free learning backup snapshot codec extracted from [LocalMemoryStore]
 * so the migration -> export -> validate -> restore pipeline is JVM-testable.
 * The encrypted store owns file/Keystore persistence and destination-root
 * validation; this object only transforms JSON.
 *
 * format 1 = original snapshot. format 2 adds `italianExerciseAttempts` and the
 * per-progress `legacyInferred` marker. [exportLegacyCompatible] emits a format-1
 * snapshot stripped of v2-only fields so older builds can still import it.
 */
object LearningSnapshotCodec {
    const val FORMAT_CURRENT = 2
    const val FORMAT_LEGACY = 1

    private const val MAX_BACKUP_SNAPSHOT_BYTES = 8 * 1024 * 1024
    private const val MAX_VOCABULARY_CARDS = 2000
    private const val MAX_VOCAB_WORD_CHARS = 100
    private const val MAX_VOCAB_MEANING_CHARS = 200
    private const val MAX_VOCAB_EXAMPLE_CHARS = 500
    private const val MAX_ITALIAN_TEXT_CHARS = 200

    fun export(root: JSONObject): String = export(root, legacyCompatible = false)

    /** Format-1 export without fields unknown to pre-1.1.3 builds. */
    fun exportLegacyCompatible(root: JSONObject): String = export(root, legacyCompatible = true)

    fun export(root: JSONObject, legacyCompatible: Boolean): String {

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
            .put("format", if (legacyCompatible) FORMAT_LEGACY else FORMAT_CURRENT)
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
                val source = records.optJSONObject(id) ?: continue
                // Normalize on a copy so missing legacy fields get explicit
                // defaults and a mastered-without-score row gets its inferred
                // marker persisted; wrong-typed values fail export instead of
                // being silently coerced to zero.
                val item = ItalianCourseProgressSchema.normalize(id, JSONObject(source.toString()))
                val safeItem = JSONObject()
                    .put("attempts", item.getInt("attempts").coerceIn(0, 100000))
                    .put("bestScore", item.getInt("bestScore").coerceIn(0, 100))
                    .put("mastered", item.getBoolean("mastered"))
                    .put("masteredAt", item.getLong("masteredAt").coerceAtLeast(0L))
                    .put("lastAttemptAt", item.getLong("lastAttemptAt").coerceAtLeast(0L))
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
        if (legacyCompatible) {
            filterForLegacyCurriculum(snapshot)
        }
        val encoded = snapshot.toString()
        require(encoded.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_SNAPSHOT_BYTES) {
            "学习进度超过备份大小限制。"
        }
        return encoded

    }


    /** Lesson ids shipped before the 1.1.3 u9/u10 insertion (original 8 per level). */
    val legacyLessonIds: Set<String> by lazy {
        ItalianCurriculum.lessons
            .filter { it.unit <= ItalianLegacyProgressMigration.ORIGINAL_UNITS_PER_LEVEL }
            .map { it.id }
            .toSet()
    }

    /**
     * Produce a format-1 snapshot a pre-1.1.3 build can import: remove the
     * exercise-history field added in 1.1.3, drop every row keyed by a lesson
     * that did not exist in the old curriculum (course progress, stage start/
     * completion, quiz mistakes), and remove the `legacyInferred` marker field.
     * Real scores/attempts/timestamps for old lessons are preserved. The
     * remaining prefix must still satisfy continuous-mastery validation.
     */
    internal fun filterForLegacyCurriculum(snapshot: JSONObject) {
        snapshot.remove("italianExerciseAttempts")

        snapshot.optJSONObject("italianCourseProgress")?.let { progress ->
            progress.keys().asSequence().toList().forEach { id ->
                if (id !in legacyLessonIds) {
                    progress.remove(id)
                } else {
                    progress.optJSONObject(id)?.remove("legacyInferred")
                }
            }
            val mastered = LinkedHashMap<String, ItalianCourseProgress>()
            progress.keys().forEach { id ->
                val item = progress.optJSONObject(id)
                mastered[id] = ItalianCourseProgress(
                    lessonId = id,
                    mastered = item?.optBoolean("mastered", false) == true
                )
            }
            // Validate continuity against the OLD curriculum (8 units/level).
            // The new u9/u10 rows were removed above, so validating against the
            // full current lesson list would stop at the first missing u9 even
            // for a perfectly valid old backup.
            val legacyLessons = ItalianCurriculum.lessons.filter {
                it.unit <= ItalianLegacyProgressMigration.ORIGINAL_UNITS_PER_LEVEL
            }
            val legacyPrefix = legacyLessons.takeWhile { mastered[it.id]?.mastered == true }.size
            val legacyMasteredCount = legacyLessons.count { mastered[it.id]?.mastered == true }
            require(legacyPrefix == legacyMasteredCount) {
                "旧版兼容导出的课程进度未通过连续掌握校验，已阻止生成可能被旧版拒绝的备份。"
            }
        }

        listOf("italianLessonStageProgress", "italianLessonStageStarted").forEach { key ->
            snapshot.optJSONObject(key)?.let { stages ->
                stages.keys().asSequence().toList().forEach { id ->
                    if (id !in legacyLessonIds) stages.remove(id)
                }
            }
        }

        snapshot.optJSONArray("italianCourseQuizMistakes")?.let { mistakes ->
            val kept = JSONArray()
            for (index in 0 until mistakes.length()) {
                val item = mistakes.optJSONObject(index) ?: continue
                if (item.optString("lessonId") in legacyLessonIds) kept.put(item)
            }
            snapshot.put("italianCourseQuizMistakes", kept)
        }
    }

    fun validate(snapshot: String) {
        require(snapshot.toByteArray(Charsets.UTF_8).size in 1..MAX_BACKUP_SNAPSHOT_BYTES) {
            "备份中的学习进度为空或超过大小限制。"
        }
        val payload = JSONObject(snapshot)
        require(payload.optInt("format", -1) in setOf(FORMAT_LEGACY, FORMAT_CURRENT)) {
            "不支持的学习备份版本。"
        }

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
                return value.toLong()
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
                // Fill legacy-missing fields and reject wrong-typed values before
                // the range/consistency checks. Mutates the parsed snapshot so
                // restore writes normalized defaults.
                ItalianCourseProgressSchema.normalize(id, item)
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
                if (item.has("mastered")) {
                    require(item.get("mastered") is Boolean) { "课程掌握状态格式无效。" }
                }
                val legacyInferred = if (item.has("legacyInferred")) {
                    require(item.get("legacyInferred") is Boolean) { "课程掌握迁移标记格式无效。" }
                    item.getBoolean("legacyInferred")
                } else {
                    false
                }
                // A legacy-inferred bridge row carries no quiz attempts; the
                // attempts>=1 rule applies only to real quiz records.
                require(
                    attempts in 1..100000 || (legacyInferred && attempts == 0)
                ) { "课程测验次数无效。" }
                require(bestScore in 0..100) { "课程测验分数无效。" }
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

    }


    /** Merge the snapshot into [destination]; returns the mutated root. */
    fun restore(destination: JSONObject, snapshot: String): JSONObject {
        validate(snapshot)
        val payload = JSONObject(snapshot)
        val root = destination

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
                val mergedAttempts = ItalianLearningBackupMergePolicy.mergeMonotonicCount(
                    current.optInt("attempts", 0), incoming.optInt("attempts", 0)
                )
                val mergedBestScore = ItalianLearningBackupMergePolicy.mergeMonotonicCount(
                    current.optInt("bestScore", 0), incoming.optInt("bestScore", 0)
                )
                val masteredTimes = listOf(current.optLong("masteredAt", 0L), incoming.optLong("masteredAt", 0L)).filter { it > 0L }
                // Only a real passing score clears the inferred-bridge marker.
                // A failed attempt (attempts>0 but low bestScore) must not clear it.
                val keepInferred = ItalianCourseMastery.mergeLegacyInferred(
                    current.optBoolean("legacyInferred", false),
                    incoming.optBoolean("legacyInferred", false),
                    mergedBestScore
                )
                existing.put(id, JSONObject()
                    .put("attempts", mergedAttempts)
                    .put("bestScore", mergedBestScore)
                    .put("mastered", mastered)
                    .put("legacyInferred", keepInferred)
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



        return root
    }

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
}

internal fun parseVocabularyCard(item: JSONObject): VocabularyCard = VocabularyCard(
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

internal fun vocabularyJson(card: VocabularyCard): JSONObject = JSONObject()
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
