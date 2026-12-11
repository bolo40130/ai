package com.personalassistant.ai

import android.content.Context
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.KeyStore
import javax.crypto.SecretKey
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalMemoryStoreInstrumentedTest {
    private lateinit var context: Context
    private lateinit var store: LocalMemoryStore

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        resetMemoryFilesAndKey()
        store = LocalMemoryStore(context)
    }

    @After
    fun tearDown() {
        resetMemoryFilesAndKey()
    }


    @Test
    fun cefrCatalogPersistsLevelsAndMistakeBookWithoutResettingProgress() {
        store.ensureVocabularyCatalog(VocabularyCatalog.entries)
        val seeded = store.vocabulary()
        assertTrue(seeded.any { it.level == "A1" && it.category == "NOUNS" && it.isCatalogEntry })
        assertTrue(seeded.any { it.level == "A2" && it.isCatalogEntry })
        assertTrue(seeded.any { it.level == "B1" && it.isCatalogEntry })
        assertTrue(seeded.any { it.level == "B2" && it.isCatalogEntry })

        val school = seeded.single { it.italian == "scuola" }
        store.reviewVocabulary(school.id, VocabularyGrade.AGAIN)
        assertTrue(store.mistakeVocabulary().any { it.id == school.id })

        repeat(3) { store.reviewVocabulary(school.id, VocabularyGrade.GOOD) }
        assertFalse(store.mistakeVocabulary().any { it.id == school.id })

        // Re-seeding after progress must not reset review intervals or re-add mistakes.
        val before = store.vocabulary().single { it.id == school.id }
        store.ensureVocabularyCatalog(VocabularyCatalog.entries)
        val after = store.vocabulary().single { it.id == school.id }
        assertEquals(before.dueAt, after.dueAt)
        assertEquals(before.repetitions, after.repetitions)
        assertFalse(after.mistakeActive)
    }

    @Test
    fun dueVocabularyExcludesCardsThatHaveBeenSuccessfullyRescheduled() {
        store.ensureVocabularyCatalog(VocabularyCatalog.entries)
        assertTrue(store.addVocabulary("paroladitestuno", "测试词一"))
        assertTrue(store.addVocabulary("paroladitestdue", "测试词二"))
        val now = System.currentTimeMillis() + 1_000L
        val cards = store.vocabulary()
        val reviewedCard = cards.single { it.italian == "paroladitestuno" }
        val stillDueCard = cards.single { it.italian == "paroladitestdue" }

        // Fresh built-in catalog entries are level-learning material, not review-queue items.
        assertFalse(store.dueVocabulary(now = now, limit = 100).any { it.italian == "scuola" })
        assertTrue(store.dueVocabulary(now = now, limit = 100).any { it.id == reviewedCard.id })
        assertTrue(store.dueVocabulary(now = now, limit = 100).any { it.id == stillDueCard.id })

        store.reviewVocabulary(reviewedCard.id, VocabularyGrade.GOOD, now)
        val dueAfterReview = store.dueVocabulary(now = now + 1, limit = 100)
        assertFalse(dueAfterReview.any { it.id == reviewedCard.id })
        assertTrue(dueAfterReview.any { it.id == stillDueCard.id })
    }

    @Test
    fun retryingAnUnansweredUserTurnDoesNotDuplicateHistory() {
        store.addUserMessageForTurn("请解释一下 ancora。")
        store.addUserMessageForTurn("请解释一下 ancora。")
        assertEquals(1, store.history().count { it.role == "user" })

        store.add("assistant", "ancora 可以表示仍然，也可以表示再一次。")
        store.addUserMessageForTurn("请解释一下 ancora。")
        assertEquals(2, store.history().count { it.role == "user" })
        assertEquals(3, store.history().size)
    }

    @Test
    fun lessonReplyAndStartedMarkerArePersistedTogether() {
        val lesson = ItalianCurriculum.lessons.first()
        val stage = ItalianLessonStage.ORIENTATION
        val userMessage = ItalianLessonTeachingPlan.prompt(lesson, stage)
        store.addUserMessageForTurn(userMessage)
        store.setPendingChatDraft(userMessage)

        assertTrue(store.completeChatTurnAndStartItalianLessonStage(
            assistantContent = "本课先学习问候语。",
            expectedUserMessage = userMessage,
            lessonId = lesson.id,
            stage = stage
        ))

        val reloaded = LocalMemoryStore(context)
        assertTrue(stage in reloaded.italianLessonStageStarted(lesson.id))
        assertEquals("assistant", reloaded.history().last().role)
        assertEquals("本课先学习问候语。", reloaded.history().last().content)
        assertNull(reloaded.pendingChatDraft())
    }

    @Test
    fun staleLessonReplyIsSavedWithoutUnlockingAnOutOfOrderStage() {
        val lesson = ItalianCurriculum.lessons.first()
        val userMessage = "旧的课程草稿"
        store.addUserMessageForTurn(userMessage)
        store.setPendingChatDraft(userMessage)

        assertFalse(store.completeChatTurnAndStartItalianLessonStage(
            assistantContent = "这是已完成的回复。",
            expectedUserMessage = userMessage,
            lessonId = lesson.id,
            stage = ItalianLessonStage.DIALOGUE
        ))

        assertTrue(store.italianLessonStageStarted(lesson.id).isEmpty())
        assertEquals("assistant", store.history().last().role)
        assertNull(store.pendingChatDraft())
    }

    @Test
    fun emptyLessonReplyCannotStartStageOrChangeHistory() {
        val lesson = ItalianCurriculum.lessons.first()
        val before = store.history().size
        assertFalse(store.completeChatTurnAndStartItalianLessonStage(
            assistantContent = "   ",
            expectedUserMessage = "课程提示",
            lessonId = lesson.id,
            stage = ItalianLessonStage.ORIENTATION
        ))
        assertTrue(store.italianLessonStageStarted(lesson.id).isEmpty())
        assertEquals(before, store.history().size)
    }

    @Test
    fun partialAssistantTurnCanBeReloadedAfterActivityRecreation() {
        store.addUserMessageForTurn("解释一下 ancora。")
        store.setPendingChatDraft("解释一下 ancora。")
        store.completeChatTurn("ancora 有仍然、再一次等意思。", "解释一下 ancora。", clearPendingDraft = false)

        val restored = store.history().takeLast(2)
        assertEquals("user", restored[0].role)
        assertEquals("assistant", restored[1].role)
        assertEquals("解释一下 ancora。", store.pendingChatDraft())
    }

    @Test
    fun partialAssistantTurnKeepsRetryDraftAndPublishesHistoryChange() {
        val before = AppStorageCoordinator.conversationGeneration
        store.addUserMessageForTurn("解释一下 ancora。")
        store.setPendingChatDraft("解释一下 ancora。")
        store.completeChatTurn(
            assistantContent = "ancora 有仍然、再一次等意思。",
            expectedUserMessage = "解释一下 ancora。",
            clearPendingDraft = false
        )

        assertEquals("解释一下 ancora。", store.pendingChatDraft())
        assertEquals("assistant", store.history().last().role)
        assertTrue(AppStorageCoordinator.conversationGeneration >= before + 2L)
    }

    @Test
    fun deletingForgettingAndClearingMessagesAdvanceConversationRevision() {
        store.add("user", "delete this conversation item")
        var revision = AppStorageCoordinator.conversationGeneration
        assertTrue(store.deleteConversationMessage(0))
        assertEquals(revision + 1L, AppStorageCoordinator.conversationGeneration)

        store.add("user", "forget this conversation item")
        revision = AppStorageCoordinator.conversationGeneration
        assertTrue(store.forget("forget this conversation item") > 0)
        assertEquals(revision + 1L, AppStorageCoordinator.conversationGeneration)

        store.add("user", "clear this conversation item")
        revision = AppStorageCoordinator.conversationGeneration
        store.clearConversationHistory()
        assertEquals(revision + 1L, AppStorageCoordinator.conversationGeneration)
        assertTrue(store.history().isEmpty())
    }

    @Test
    fun conversationHistorySnapshotCarriesTheRevisionForTheSameLockedRead() {
        val before = store.historySnapshot()
        store.add("user", "检查历史快照版本。")
        val after = store.historySnapshot()

        assertEquals(before.first.size + 1, after.first.size)
        assertTrue(after.second > before.second)
        assertEquals(AppStorageCoordinator.conversationGeneration, after.second)
    }

    @Test
    fun encryptedPendingChatDraftSurvivesUntilItsMatchingAssistantTurnCompletes() {
        store.setPendingChatDraft("请解释一下 ancora。")
        assertEquals("请解释一下 ancora。", store.pendingChatDraft())

        store.addUserMessageForTurn("请解释一下 ancora。")
        store.setPendingChatDraft("下一条尚未发送的草稿")
        store.completeChatTurn("ancora 表示仍然，也可以表示再一次。", "请解释一下 ancora。")

        assertEquals("下一条尚未发送的草稿", store.pendingChatDraft())
        assertEquals(2, store.history().size)
        assertEquals("assistant", store.history().last().role)
    }

    @Test
    fun sendingAnotherMessageDoesNotOverwriteANewerDraft() {
        store.setPendingChatDraft("这是一条新草稿")
        store.addUserMessageForTurn("上一条已经发送的消息")
        assertEquals("这是一条新草稿", store.pendingChatDraft())

        store.setPendingChatDraft("解释一下 ancora。 ")
        store.completeChatTurn("ancora 表示仍然或再一次。", "解释一下 ancora。")
        assertEquals("", store.pendingChatDraft())
    }

    @Test
    fun retryingRememberAndForgetCommandsDoesNotDuplicateUnansweredTurns() {
        store.rememberAndAdd("喜欢学习意大利语", "请记住：喜欢学习意大利语")
        store.rememberAndAdd("喜欢学习意大利语", "请记住：喜欢学习意大利语")
        assertEquals(1, store.history().count { it.role == "user" })

        store.forgetAndAdd("不存在的记忆", "忘记：不存在的记忆")
        store.forgetAndAdd("不存在的记忆", "忘记：不存在的记忆")
        assertEquals(2, store.history().count { it.role == "user" })
    }

    @Test
    fun cloudSafeConversationContextExcludesLongTermFactsAndStageSummaries() {
        store.add("user", "最近聊天上下文标记")
        store.add("assistant", "这是上一轮对话的回答")
        store.remember("长期记忆私密标记")
        store.saveStageSummary("阶段总结私密标题", "这是一段用于验证云端上下文隔离的私密阶段总结正文。")
        store.add("user", "当前提问标记")

        val context = store.recentConversationContextForModel("当前提问标记")

        assertTrue(context.contains("最近聊天上下文标记"))
        assertTrue(context.contains("上一轮对话的回答"))
        assertFalse(context.contains("当前提问标记"))
        assertFalse(context.contains("长期记忆私密标记"))
        assertFalse(context.contains("阶段总结私密标题"))
        assertFalse(context.contains("阶段总结私密正文"))
    }

    @Test
    fun forgettingOrDeletingConversationInvalidatesDerivedRollingSummary() {
        repeat(24) { index -> store.add("user", "ordinary-conversation-item-$index") }
        val batch = store.pendingConversationCompaction(keepRecent = 4, maxMessages = 10)
        assertTrue(batch != null)
        assertTrue(store.commitConversationCompaction(
            "用户讨论了秘密关键词，并明确要求保留项目目标和下一步。", batch!!.throughMessageId
        ))
        assertEquals(1, store.forget("秘密关键词"))
        assertTrue(store.stageSummaries().isEmpty())
        assertTrue(store.pendingConversationCompaction(keepRecent = 4, maxMessages = 10) != null)

        val nextBatch = store.pendingConversationCompaction(keepRecent = 4, maxMessages = 10)
        assertTrue(nextBatch != null)
        assertTrue(store.commitConversationCompaction(
            "滚动摘要保留普通讨论、项目目标和下一步计划。", nextBatch!!.throughMessageId
        ))
        assertTrue(store.deleteConversationMessage(0))
        assertTrue(store.stageSummaries().none { it.title == "自动滚动摘要" })
    }

    @Test
    fun forgettingSourceMessageInvalidatesRollingSummaryEvenWhenSummaryParaphrasesIt() {
        repeat(24) { index -> store.add("user", "source-message-$index") }
        val batch = store.pendingConversationCompaction(keepRecent = 4, maxMessages = 10)
        assertTrue(batch != null)
        assertTrue(store.commitConversationCompaction(
            "用户讨论了某个敏感私人事项，并决定暂缓公开。", batch!!.throughMessageId
        ))
        // The summary deliberately does not contain the exact source phrase.
        assertEquals(1, store.forget("source-message-0"))
        assertTrue(store.stageSummaries().isEmpty())
        assertTrue(store.pendingConversationCompaction(keepRecent = 4, maxMessages = 10) != null)
    }

    @Test
    fun clearingConversationHistoryRemovesOnlyDerivedSummaryAndKeepsManualStageNotes() {
        repeat(20) { index -> store.add("user", "history-item-$index") }
        val batch = store.pendingConversationCompaction(keepRecent = 4, maxMessages = 10)
        assertTrue(batch != null)
        assertTrue(store.commitConversationCompaction(
            "自动摘要记录旧聊天中的项目进度和下一步安排。", batch!!.throughMessageId
        ))
        store.saveStageSummary("人工项目笔记", "这是用户手动保存的独立项目阶段总结，清空聊天时继续保留。")

        store.clearConversationHistory()

        assertTrue(store.history().isEmpty())
        assertEquals(listOf("人工项目笔记"), store.stageSummaries().map { it.title })
        assertEquals(null, store.pendingConversationCompaction())
    }

    @Test
    fun conversationCompactionUsesBoundedBatchesAndAdvancesOnlyAfterCommit() {
        repeat(24) { index -> store.add("user", "conversation-item-$index") }

        val first = store.pendingConversationCompaction(keepRecent = 4, maxMessages = 10)
        assertTrue(first != null)
        assertEquals(10, first!!.messages.size)
        assertEquals("conversation-item-0", first.messages.first().content)
        assertTrue(store.commitConversationCompaction(
            "阶段目标：保留前十条旧对话中的重要决定、进度和未完成事项。", first.throughMessageId
        ))

        val second = store.pendingConversationCompaction(keepRecent = 4, maxMessages = 10)
        assertTrue(second != null)
        assertEquals(10, second!!.messages.size)
        assertEquals("conversation-item-10", second.messages.first().content)
        assertTrue(second.previousSummary.contains("阶段目标"))
        assertTrue(store.commitConversationCompaction(
            "阶段目标：合并第一批与第二批旧对话，保留决定、进度和下一步。", second.throughMessageId
        ))

        assertEquals(null, store.pendingConversationCompaction(keepRecent = 4, maxMessages = 10))
        assertEquals("阶段目标：合并第一批与第二批旧对话，保留决定、进度和下一步。",
            store.stageSummaries().single { it.title == "自动滚动摘要" }.content)
        assertEquals(24, store.history().size)
    }

    @Test
    fun encryptsConversationAtRestAndReloadsWithAndroidKeystore() {
        store.add("user", "private-memory-marker-zh-it")

        val encryptedFile = encryptedFile()
        assertTrue(encryptedFile.isFile)
        val envelopeText = encryptedFile.readText(Charsets.UTF_8)
        assertFalse(envelopeText.contains("private-memory-marker-zh-it"))
        assertEquals(2, JSONObject(envelopeText).getInt("version"))
        assertEquals(
            "private-memory-marker-zh-it",
            LocalMemoryStore(context).history().single().content
        )
        assertTrue(keyStore().containsAlias(KEY_ALIAS))
    }

    @Test
    fun migratesLegacyJsonAndPreferencesBeforeRemovingPlaintext() {
        val legacyFile = File(context.filesDir, LEGACY_FILE_NAME)
        val legacyMessage = "legacy-json-private-marker"
        val preferenceMessage = "legacy-preference-private-marker"
        val root = JSONObject()
            .put("messages", JSONArray().put(message("user", legacyMessage)))
            .put("facts", JSONArray().put("旧版长期记忆"))
        legacyFile.writeText(root.toString(), Charsets.UTF_8)
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(
                "messages",
                JSONArray().put(message("assistant", preferenceMessage)).toString()
            )
            .commit()

        val migrated = LocalMemoryStore(context)
        val history = migrated.history()

        assertEquals(listOf(legacyMessage, preferenceMessage), history.map { it.content })
        assertEquals(listOf("旧版长期记忆"), migrated.facts())
        assertFalse(legacyFile.exists())
        assertFalse(
            context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .contains("messages")
        )
        val ciphertext = encryptedFile().readText(Charsets.UTF_8)
        assertFalse(ciphertext.contains(legacyMessage))
        assertFalse(ciphertext.contains(preferenceMessage))
    }

    @Test
    fun malformedLegacyJsonIsPreservedInsteadOfMigratingAsEmptyMemory() {
        val legacyFile = File(context.filesDir, LEGACY_FILE_NAME)
        val malformed = JSONObject()
            .put("messages", "not-an-array")
            .put("facts", JSONArray())
            .toString()
        legacyFile.writeText(malformed, Charsets.UTF_8)

        try {
            LocalMemoryStore(context).history()
            throw AssertionError("Malformed legacy schema must fail closed")
        } catch (_: IllegalStateException) {
            // Expected: the migration must not silently discard malformed legacy content.
        }

        assertTrue(legacyFile.isFile)
        assertEquals(malformed, legacyFile.readText(Charsets.UTF_8))
        assertFalse(encryptedFile().exists())
    }

    @Test
    fun readsIteration28V1CiphertextAndUpgradesItOnNextWrite() {
        // First write provisions the same Android Keystore alias used by the store.
        store.add("user", "bootstrap")
        val key = keyStore().getKey(KEY_ALIAS, null) as SecretKey
        val root = JSONObject()
            .put("messages", JSONArray().put(message("user", "iteration28-v1-marker")))
            .put("facts", JSONArray())
        val legacyPayload = MemoryCrypto.encrypt(
            root.toString().toByteArray(Charsets.UTF_8),
            key
        )
        encryptedFile().writeText(
            JSONObject()
                .put("version", 1)
                .put("iv", Base64.encodeToString(legacyPayload.iv, Base64.NO_WRAP))
                .put("ciphertext", Base64.encodeToString(legacyPayload.ciphertext, Base64.NO_WRAP))
                .toString(),
            Charsets.UTF_8
        )

        val migrated = LocalMemoryStore(context)
        assertEquals("iteration28-v1-marker", migrated.history().single().content)

        migrated.add("assistant", "v2-upgrade")
        assertEquals(2, JSONObject(encryptedFile().readText()).getInt("version"))
    }

    @Test
    fun authenticatesEnvelopeVersionMetadata() {
        store.add("user", "envelope-version-marker")
        val file = encryptedFile()
        val envelope = JSONObject(file.readText(Charsets.UTF_8)).put("version", 1)
        file.writeText(envelope.toString(), Charsets.UTF_8)
        val tampered = file.readBytes()

        try {
            LocalMemoryStore(context).history()
            throw AssertionError("Changing v2 envelope version must fail authentication")
        } catch (_: IllegalStateException) {
            // Expected: v2 ciphertext is authenticated with the v2 AAD marker.
        }
        assertArrayEquals(tampered, file.readBytes())
    }

    @Test
    fun readsV1StoreThatContainsFactsButNoMessagesArray() {
        store.remember("legacy-facts-only")
        val key = keyStore().getKey(KEY_ALIAS, null) as SecretKey
        val root = JSONObject().put("facts", JSONArray().put("legacy-facts-only"))
        val payload = MemoryCrypto.encrypt(root.toString().toByteArray(Charsets.UTF_8), key)
        encryptedFile().writeText(
            JSONObject()
                .put("version", 1)
                .put("iv", Base64.encodeToString(payload.iv, Base64.NO_WRAP))
                .put("ciphertext", Base64.encodeToString(payload.ciphertext, Base64.NO_WRAP))
                .toString(),
            Charsets.UTF_8
        )

        val migrated = LocalMemoryStore(context)
        assertEquals(listOf("legacy-facts-only"), migrated.facts())
        migrated.add("assistant", "after-v1")
        assertEquals(listOf("after-v1"), migrated.history().map { it.content })
        assertEquals(2, JSONObject(encryptedFile().readText()).getInt("version"))
    }

    @Test
    fun tamperedCiphertextFailsClosedAndPreservesTheFile() {
        store.add("user", "tamper-detection-marker")
        val file = encryptedFile()
        val envelope = JSONObject(file.readText(Charsets.UTF_8))
        val ciphertext = Base64.decode(envelope.getString("ciphertext"), Base64.NO_WRAP)
        ciphertext[ciphertext.lastIndex] = (ciphertext.last().toInt() xor 1).toByte()
        envelope.put("ciphertext", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
        file.writeText(envelope.toString(), Charsets.UTF_8)
        val tamperedBytes = file.readBytes()

        try {
            LocalMemoryStore(context).history()
            throw AssertionError("Tampered encrypted memory must not be read as an empty store")
        } catch (_: IllegalStateException) {
            // Expected: GCM authentication fails closed.
        }

        assertArrayEquals(tamperedBytes, file.readBytes())
    }

    @Test
    fun missingKeystoreKeyDoesNotCreateReplacementOrOverwriteCiphertext() {
        store.add("user", "key-loss-marker")
        val file = encryptedFile()
        val original = file.readBytes()
        keyStore().deleteEntry(KEY_ALIAS)

        try {
            LocalMemoryStore(context).history()
            throw AssertionError("Missing key must fail closed")
        } catch (_: IllegalStateException) {
            // Expected.
        }

        assertFalse(keyStore().containsAlias(KEY_ALIAS))
        assertArrayEquals(original, file.readBytes())
    }

    @Test
    fun rememberAndAddPersistsFactAndCommandTogether() {
        assertTrue(store.rememberAndAdd("喜欢寿司", "记住：喜欢寿司"))

        assertEquals(listOf("喜欢寿司"), store.facts())
        assertEquals(listOf("记住：喜欢寿司"), store.history().map { it.content })
    }

    @Test
    fun rememberReturnsFalseForDuplicateWithoutAddingAnotherFact() {
        assertTrue(store.remember("喜欢寿司"))
        assertFalse(store.remember("喜欢寿司"))

        assertEquals(listOf("喜欢寿司"), store.facts())
    }

    @Test
    fun rememberAndAddDuplicateKeepsCommandHistoryWithoutDuplicatingFact() {
        assertTrue(store.rememberAndAdd("喜欢寿司", "记住：喜欢寿司"))
        assertFalse(store.rememberAndAdd("喜欢寿司", "记住：我喜欢寿司"))

        assertEquals(listOf("喜欢寿司"), store.facts())
        assertEquals(
            listOf("记住：喜欢寿司", "记住：我喜欢寿司"),
            store.history().map { it.content }
        )
    }

    @Test
    fun forgetAndAddRemovesMatchesAndPersistsCommandTogether() {
        store.remember("喜欢洋葱")
        store.add("user", "我喜欢洋葱")

        val removed = store.forgetAndAdd("洋葱", "忘记：洋葱")

        assertEquals(2, removed)
        assertTrue(store.facts().isEmpty())
        assertEquals(listOf("忘记：洋葱"), store.history().map { it.content })
    }

    @Test
    fun clearRemovesEncryptedAndLegacyMemoryButKeepsKeystoreKey() {
        store.remember("clear-me-fact")
        store.add("user", "clear-me-message")
        File(context.filesDir, LEGACY_FILE_NAME).writeText("legacy plaintext")
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit().putString("messages", "[]").commit()

        store.clear()

        assertFalse(encryptedFile().exists())
        assertFalse(File(context.filesDir, LEGACY_FILE_NAME).exists())
        assertFalse(
            context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .contains("messages")
        )
        assertTrue(store.history().isEmpty())
        assertTrue(keyStore().containsAlias(KEY_ALIAS))
    }

    @Test
    fun vocabularyNotebookPersistsEncryptedCardsAndSchedulesReviews() {
        assertTrue(store.addVocabulary("prenotazione", "预订", "Vorrei fare una prenotazione."))
        assertFalse(store.addVocabulary("prenotazione", "预订", "Duplicated card"))
        val first = store.dueVocabulary().single()
        assertEquals("prenotazione", first.italian)

        val reviewed = store.reviewVocabulary(first.id, VocabularyGrade.GOOD, 1_800_000_000_000L)!!
        assertEquals(1, reviewed.intervalDays)
        assertEquals(1, reviewed.repetitions)
        assertTrue(reviewed.dueAt > 1_800_000_000_000L)

        val reloaded = LocalMemoryStore(context).vocabulary().single()
        assertEquals(reviewed, reloaded)
        assertTrue(encryptedFile().isFile)
        assertFalse(encryptedFile().readText(Charsets.UTF_8).contains("prenotazione"))
        assertFalse(encryptedFile().readText(Charsets.UTF_8).contains("预订"))
    }

    @Test
    fun vocabularyAgainGradeCreatesShortRetryAndCanBeDeleted() {
        store.addVocabulary("paroladitestuno", "车票")
        val card = store.vocabulary().single()
        val reviewed = store.reviewVocabulary(card.id, VocabularyGrade.AGAIN, 1_800_000_000_000L)!!

        assertEquals(1_800_000_000_000L + VocabularyReview.AGAIN_DELAY_MS, reviewed.dueAt)
        assertEquals(1, reviewed.lapses)
        assertEquals(0, reviewed.repetitions)
        assertTrue(store.removeVocabulary(card.id))
        assertTrue(store.vocabulary().isEmpty())
    }

    @Test
    fun contextKeepsRecentTurnsAlongsideOlderRelevantHistory() {
        store.add("user", "Older detail: ristorante vocabulary and ordering phrases.")
        store.add("user", "Older unrelated item should not appear.")

        repeat(16) { index ->
            store.add("user", "Unrelated recent topic number $index.")
        }
        store.add("user", "Recent update should remain available.")
        store.add("assistant", "Recent reply should remain available too.")

        val context = store.contextForModel("ristorante")

        assertTrue(context.contains("Older detail: ristorante vocabulary"))
        assertTrue(context.contains("Recent update should remain available"))
        assertTrue(context.contains("Recent reply should remain available too"))
        assertFalse(context.contains("Older unrelated item"))
    }

    @Test
    fun retrievesOlderRelevantMessageAtItsCorrectOriginalHistoryIndex() {
        store.add("user", "Older unrelated detail must stay excluded.")
        store.add("user", "Another unrelated historical note.")
        store.add("user", "Distinctive ristorante phrase needed for retrieval.")

        repeat(18) { index ->
            store.add("user", "Recent unrelated conversation $index.")
        }

        val context = store.contextForModel("ristorante")

        assertTrue(context.contains("Distinctive ristorante phrase needed for retrieval."))
        assertFalse(context.contains("Older unrelated detail must stay excluded."))
        assertFalse(context.contains("Another unrelated historical note."))
    }

    @Test
    fun learnerConfirmedGrammarCorrectionsAreEncryptedAndBounded() {
        store.recordItalianGrammarCorrection(
            "Io sono andato a casa ieri.",
            "Sono andato a casa ieri.",
            "主语代词通常可以省略。"
        )
        val correction = store.italianGrammarCorrections().single()
        assertEquals("Io sono andato a casa ieri.", correction.original)
        assertEquals("Sono andato a casa ieri.", correction.corrected)
        assertEquals("主语代词通常可以省略。", correction.explanation)

        val ciphertext = encryptedFile().readText(Charsets.UTF_8)
        assertFalse(ciphertext.contains("Sono andato a casa ieri."))

        store.clearItalianGrammarCorrections()
        assertTrue(store.italianGrammarCorrections().isEmpty())
    }

    @Test
    fun newConversationClearsOnlyMessagesAndPreservesLongTermLearningData() {
        store.add("user", "old conversation message")
        store.remember("长期事实保留")
        store.addVocabulary("buongiorno", "早上好")
        store.recordItalianGrammarCorrection("Io sono pronto.", "Sono pronto.")

        store.clearConversationHistory()

        assertTrue(store.history().isEmpty())
        assertEquals(listOf("长期事实保留"), store.facts())
        assertEquals("buongiorno", store.vocabulary().single().italian)
        assertEquals("Sono pronto.", store.italianGrammarCorrections().single().corrected)
    }

    @Test
    fun readsV1EnvelopeAndUpgradesToV2OnNextWriteWithoutLosingData() {
        // Create the current Keystore key, then encode a genuine pre-AAD v1 envelope.
        store.remember("seed")
        val key = keyStore().getKey(KEY_ALIAS, null) as SecretKey
        val legacyRoot = JSONObject()
            .put("messages", JSONArray().put(message("user", "v1 legacy conversation")))
            .put("facts", JSONArray().put("v1 legacy fact"))
        val encrypted = MemoryCrypto.encrypt(
            legacyRoot.toString().toByteArray(Charsets.UTF_8),
            key
        )
        encryptedFile().writeText(
            JSONObject()
                .put("version", 1)
                .put("iv", Base64.encodeToString(encrypted.iv, Base64.NO_WRAP))
                .put("ciphertext", Base64.encodeToString(encrypted.ciphertext, Base64.NO_WRAP))
                .toString(),
            Charsets.UTF_8
        )

        val reopened = LocalMemoryStore(context)
        assertEquals("v1 legacy conversation", reopened.history().single().content)
        assertEquals(listOf("v1 legacy fact"), reopened.facts())
        assertEquals(1, JSONObject(encryptedFile().readText(Charsets.UTF_8)).getInt("version"))

        reopened.remember("new v2 fact")
        assertEquals(2, JSONObject(encryptedFile().readText(Charsets.UTF_8)).getInt("version"))
        assertEquals(
            listOf("v1 legacy fact", "new v2 fact"),
            reopened.facts()
        )
    }

    @Test
    fun tamperedEnvelopeFailsClosedAndPreservesOriginalCiphertextFile() {
        store.add("user", "must survive tampering detection")
        val original = encryptedFile().readBytes()
        val envelope = JSONObject(original.toString(Charsets.UTF_8))
        val ciphertext = Base64.decode(envelope.getString("ciphertext"), Base64.NO_WRAP)
        ciphertext[ciphertext.lastIndex] = (ciphertext.last().toInt() xor 0x01).toByte()
        envelope.put("ciphertext", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
        encryptedFile().writeText(envelope.toString(), Charsets.UTF_8)
        val tampered = encryptedFile().readBytes()

        try {
            LocalMemoryStore(context).history()
            throw AssertionError("Tampered encrypted memory must fail closed")
        } catch (_: IllegalStateException) {
            // Expected: do not replace or reset data after authentication failure.
        }
        assertTrue(encryptedFile().isFile)
        assertArrayEquals(tampered, encryptedFile().readBytes())
    }

    @Test
    fun clearingMemoryInvalidatesPlaintextCacheImmediately() {
        store.remember("temporary private fact")
        assertEquals(listOf("temporary private fact"), store.facts())

        store.clear()

        assertFalse(encryptedFile().exists())
        assertTrue(store.facts().isEmpty())
        assertTrue(store.history().isEmpty())
    }

    private fun message(role: String, content: String): JSONObject =
        JSONObject().put("role", role).put("content", content).put("time", 1L)

    private fun encryptedFile() = File(context.filesDir, ENCRYPTED_FILE_NAME)

    private fun keyStore(): KeyStore =
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun resetMemoryFilesAndKey() {
        File(context.filesDir, ENCRYPTED_FILE_NAME).delete()
        File(context.filesDir, LEGACY_FILE_NAME).delete()
        File(context.filesDir, "$ENCRYPTED_FILE_NAME.tmp").delete()
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
        val keyStore = keyStore()
        if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
    }

    companion object {
        private const val KEY_ALIAS = "personal_ai_memory_aes_gcm_v1"
        private const val ENCRYPTED_FILE_NAME = "private_memory_v3.enc"
        private const val LEGACY_FILE_NAME = "private_memory_v2.json"
        private const val PREFERENCES_NAME = "private_conversation_memory"
    }
    @Test
    fun activeItalianStudyPlanPersistsDailyTasksAndCompletionAcrossStoreInstances() {
        val now=System.currentTimeMillis()
        val first=store.italianStudyPlan(now)
        assertEquals(20,first.totalMinutes); assertEquals(4,first.tasks.size); assertEquals(0,first.completedTasks)
        val one=store.completeItalianStudyTask(first.tasks.first().id,now)
        assertEquals(1,one.completedTasks)
        val reopened=LocalMemoryStore(context).italianStudyPlan(now)
        assertEquals(1,reopened.completedTasks); assertEquals(first.dateKey,reopened.dateKey)
        reopened.tasks.filterNot { it.id in reopened.completedTaskIds }.forEach { store.completeItalianStudyTask(it.id,now) }
        val done=LocalMemoryStore(context).italianStudyPlan(now)
        assertTrue(done.isComplete); assertEquals(1,done.streakDays); assertEquals(1,done.totalCompletedDays)
    }

    @Test
    fun activeItalianStudyPlanResetsTasksNextDayAndSupportsAdjustableGoal() {
        val now=System.currentTimeMillis()
        val first=store.italianStudyPlan(now)
        val nextDay=java.util.Calendar.getInstance().apply { timeInMillis=now; add(java.util.Calendar.DAY_OF_YEAR,1) }.timeInMillis
        val next=LocalMemoryStore(context).italianStudyPlan(nextDay)
        assertEquals(0,next.completedTasks); assertTrue(next.dateKey!=first.dateKey)
        val adjusted=store.setItalianStudyDailyMinutes(10,nextDay)
        assertEquals(10,adjusted.dailyMinutes); assertEquals(10,adjusted.totalMinutes); assertEquals(4,adjusted.tasks.size)
    }


    @Test
    fun stageSummariesPersistUpdateByTitleAndAreRetrievedInRelevantContext() {
        val first = store.saveStageSummary(
            "意大利语学习",
            "已完成餐厅常用表达练习，正在巩固点餐、询问菜单和结账的自然说法。",
            listOf("Italiano", "学习")
        )
        val updated = store.saveStageSummary(
            "意大利语学习",
            "已完成餐厅点餐表达练习，下一阶段重点练习顾客沟通和听力理解。",
            listOf("Italiano", "口语")
        )
        assertEquals(first.id, updated.id)
        assertEquals(1, store.stageSummaries().size)
        assertEquals("口语", store.stageSummaries().single().tags.last())
        val context = store.contextForModel("餐厅顾客沟通")
        assertTrue(context.contains("意大利语学习"))
        assertTrue(context.contains("顾客沟通"))
        val reopened = LocalMemoryStore(this@LocalMemoryStoreInstrumentedTest.context)
        assertEquals(1, reopened.stageSummaries().size)
    }

    @Test
    fun stageSummaryCanBeDeletedWithoutRemovingLongTermFacts() {
        store.remember("长期偏好：只使用中文和意大利语")
        val summary = store.saveStageSummary(
            "项目阶段",
            "已经完成本地加密记忆的基础实现，下一步增加独立阶段总结和摘要检索。",
            listOf("开发")
        )
        assertTrue(store.deleteStageSummary(summary.id))
        assertFalse(store.deleteStageSummary(summary.id))
        assertTrue(store.stageSummaries().isEmpty())
        assertEquals(listOf("长期偏好：只使用中文和意大利语"), store.facts())
    }

    @Test
    fun cefrCourseAttemptsPersistMasteryAndUnlockLessons() {
        val firstAttempt = store.recordItalianCourseAttempt("a1_u1", 1, 3, 1_800_000_000_000L)!!
        assertFalse(firstAttempt.mastered)
        assertEquals(33, firstAttempt.bestScore)
        assertFalse(ItalianCurriculum.isUnlocked("a1_u2", store.italianCourseProgress()))

        val passed = store.recordItalianCourseAttempt("a1_u1", 2, 3, 1_800_000_100_000L)!!
        assertTrue(passed.mastered)
        assertEquals(67, passed.bestScore)
        assertEquals(2, passed.attempts)
        assertTrue(ItalianCurriculum.isUnlocked("a1_u2", store.italianCourseProgress()))

        val reopened = LocalMemoryStore(context)
        val persisted = reopened.italianCourseProgress().getValue("a1_u1")
        assertTrue(persisted.mastered)
        assertEquals(2, persisted.attempts)
        assertEquals(67, persisted.bestScore)
        assertEquals(1_800_000_100_000L, persisted.masteredAt)
        assertNull(reopened.recordItalianCourseAttempt("unknown_lesson", 3, 3))
    }

    @Test
    fun courseMasteryIsIncludedInLearningOnlyBackupAndRestoredWithoutChatHistory() {
        store.add("user", "private chat must not be in learning backup")
        store.recordItalianCourseAttempt("a1_u1", 3, 3, 1_800_000_000_000L)
        val snapshot = store.exportLearningSnapshotForBackup()
        assertTrue(snapshot.contains("italianCourseProgress"))
        assertFalse(snapshot.contains("private chat must not be in learning backup"))

        resetMemoryFilesAndKey()
        val restored = LocalMemoryStore(context)
        restored.restoreLearningSnapshotFromBackup(snapshot)

        assertTrue(restored.italianCourseProgress().getValue("a1_u1").mastered)
        assertTrue(restored.history().isEmpty())
        assertTrue(ItalianCurriculum.isUnlocked("a1_u2", restored.italianCourseProgress()))
    }

    @Test
    fun learningBackupRejectsUnknownCurriculumLessonIds() {
        val snapshot = JSONObject()
            .put("format", 1)
            .put("vocabulary", JSONArray())
            .put("italianCourseProgress", JSONObject().put("fake_lesson", JSONObject()
                .put("attempts", 1).put("bestScore", 100).put("mastered", true)))
            .toString()
        try {
            store.validateLearningSnapshotForBackup(snapshot)
            throw AssertionError("Unknown lesson IDs must not be restored")
        } catch (_: IllegalArgumentException) {
            // Expected: only the app's known curriculum IDs can be restored.
        }
    }

    @Test
    fun learningBackupRejectsCourseMasteryThatConflictsWithQuizHistory() {
        fun snapshot(attempts: Int, bestScore: Int, mastered: Boolean) = JSONObject()
            .put("format", 1)
            .put("vocabulary", JSONArray())
            .put("italianCourseProgress", JSONObject().put("a1_u1", JSONObject()
                .put("attempts", attempts)
                .put("bestScore", bestScore)
                .put("mastered", mastered)
                .put("masteredAt", if (mastered) 1_900_000_000_000L else 0L)
                .put("lastAttemptAt", 1_900_000_000_000L)))
            .toString()

        // A failed quiz is a valid history, but it cannot grant mastery.
        store.validateLearningSnapshotForBackup(snapshot(1, 0, false))
        val inconsistent = listOf(
            snapshot(0, 0, false),
            snapshot(1, 80, false),
            snapshot(1, 30, true),
            snapshot(0, 100, true)
        )
        inconsistent.forEach { malformed ->
            try {
                store.validateLearningSnapshotForBackup(malformed)
                throw AssertionError("Inconsistent quiz mastery must be rejected")
            } catch (_: IllegalArgumentException) {
                // Expected: invalid mastery records must not unlock curriculum lessons.
            }
        }
        assertTrue(store.italianCourseProgress().isEmpty())
    }

    @Test
    fun lockedCourseLessonsCannotRecordQuizAttempts() {
        assertNull(store.recordItalianCourseAttempt("a2_u1", 3, 3))
        assertTrue(store.italianCourseProgress().isEmpty())
    }

    @Test
    fun learningBackupIdCollisionCannotReplaceAnotherQuizQuestionMistake() {
        val lesson = ItalianCurriculum.lessons.first()
        val firstQuestion = lesson.questions[0]
        val secondQuestion = lesson.questions[1]
        val firstWrongIndex = (firstQuestion.correctIndex + 1) % firstQuestion.options.size
        val secondWrongIndex = (secondQuestion.correctIndex + 1) % secondQuestion.options.size
        val timestamp = 1_900_000_100_000L

        store.recordItalianCourseQuizResult(
            lessonId = lesson.id,
            correctAnswers = 0,
            totalQuestions = lesson.questions.size,
            wrongAnswers = listOf(0 to firstWrongIndex),
            now = timestamp
        )
        val original = store.italianCourseQuizMistakes().single()
        val importedCollision = JSONObject()
            .put("id", original.id)
            .put("lessonId", lesson.id)
            .put("questionIndex", 1)
            .put("prompt", secondQuestion.prompt)
            .put("selectedAnswer", secondQuestion.options[secondWrongIndex])
            .put("correctAnswer", secondQuestion.options[secondQuestion.correctIndex])
            .put("explanation", secondQuestion.explanation)
            .put("timestamp", timestamp + 1L)
            .put("resolved", false)
        val snapshot = JSONObject()
            .put("format", 1)
            .put("vocabulary", JSONArray())
            .put("italianCourseQuizMistakes", JSONArray().put(importedCollision))
            .toString()

        store.restoreLearningSnapshotFromBackup(snapshot)

        // Reopen the encrypted store so the assertion covers durable persistence,
        // not only the in-memory state used by the restore call.
        val restored = LocalMemoryStore(context).italianCourseQuizMistakes()
        assertEquals(2, restored.size)
        assertTrue(restored.any { it.lessonId == lesson.id && it.questionIndex == 0 })
        assertTrue(restored.any { it.lessonId == lesson.id && it.questionIndex == 1 })
        assertEquals(2, restored.map { it.id }.toSet().size)
    }

    @Test
    fun finishedCourseQuizPersistsProgressAndItsWrongAnswersTogether() {
        val lesson = ItalianCurriculum.lessons.first()
        val question = lesson.questions.first()
        val wrongIndex = (question.correctIndex + 1) % question.options.size
        val now = 1_900_000_000_000L

        val outcome = store.recordItalianCourseQuizResult(
            lessonId = lesson.id,
            correctAnswers = lesson.questions.size - 1,
            totalQuestions = lesson.questions.size,
            wrongAnswers = listOf(0 to wrongIndex),
            now = now
        )

        assertNotNull(outcome)
        val (progress, savedMistakes) = outcome!!
        assertEquals(1, savedMistakes)
        assertEquals(1, progress.attempts)
        val expectedScore = ((lesson.questions.size - 1) * 100 + lesson.questions.size / 2) /
            lesson.questions.size
        assertEquals(expectedScore, progress.bestScore)
        assertEquals(progress, store.italianCourseProgress()[lesson.id])

        val mistake = store.italianCourseQuizMistakes().single()
        assertEquals(lesson.id, mistake.lessonId)
        assertEquals(0, mistake.questionIndex)
        assertEquals(question.options[wrongIndex], mistake.selectedAnswer)
        assertEquals(question.options[question.correctIndex], mistake.correctAnswer)
        assertEquals(now, mistake.timestamp)
    }

    @Test
    fun repeatedCourseQuizMistakeUpdatesOpenRecordAndCanBeReopenedAfterResolution() {
        val lesson = ItalianCurriculum.lessons.first()
        val question = lesson.questions.first()
        val wrongIndex = (question.correctIndex + 1) % question.options.size

        val first = store.recordItalianCourseQuizResult(
            lesson.id, 0, lesson.questions.size, listOf(0 to wrongIndex), 1_900_000_000_000L
        )!!
        assertEquals(1, first.second)
        val original = store.italianCourseQuizMistakes().single()

        val repeated = store.recordItalianCourseQuizResult(
            lesson.id, 0, lesson.questions.size, listOf(0 to wrongIndex), 1_900_000_100_000L
        )!!
        assertEquals(0, repeated.second)
        val refreshed = store.italianCourseQuizMistakes().single()
        assertEquals(original.id, refreshed.id)
        assertEquals(1_900_000_100_000L, refreshed.timestamp)

        assertTrue(store.resolveItalianCourseQuizMistake(original.id))
        assertTrue(store.italianCourseQuizMistakes().isEmpty())

        val afterResolution = store.recordItalianCourseQuizResult(
            lesson.id, 0, lesson.questions.size, listOf(0 to wrongIndex), 1_900_000_200_000L
        )!!
        assertEquals(1, afterResolution.second)
        val reopened = store.italianCourseQuizMistakes().single()
        assertNotEquals(original.id, reopened.id)
        assertEquals(1_900_000_200_000L, reopened.timestamp)

        val retained = JSONObject(store.exportLearningSnapshotForBackup())
            .getJSONArray("italianCourseQuizMistakes")
        val historical = (0 until retained.length())
            .map { retained.getJSONObject(it) }
        assertTrue(historical.any { it.optString("id") == original.id && it.optBoolean("resolved") })
        assertTrue(historical.any { it.optString("id") == reopened.id && !it.optBoolean("resolved") })
    }

    @Test
    fun grammarAdaptationCanReadOlderEntriesWithinTheRetainedHistory() {
        repeat(30) { index ->
            store.recordItalianGrammarCorrection(
                "原句 $index",
                "修正句 $index",
                "已由学习者确认"
            )
        }

        val retained = store.italianGrammarCorrections(
            limit = ItalianLearningAdaptation.GRAMMAR_HISTORY_LIMIT
        )

        assertEquals(30, retained.size)
        assertTrue(retained.any { it.original == "原句 0" && it.corrected == "修正句 0" })
    }


    @Test
    fun learningBackupRejectsMalformedVocabularyReviewStateAndDuplicateIdentity() {
        fun card(id: String = "card-1", italian: String = "ciao", chinese: String = "你好") =
            JSONObject()
                .put("id", id)
                .put("italian", italian)
                .put("chinese", chinese)
                .put("example", "Ciao, come stai?")
                .put("createdAt", 1_900_000_000_000L)
                .put("dueAt", 1_900_000_000_000L)
                .put("intervalDays", 3)
                .put("repetitions", 2)
                .put("lapses", 1)
                .put("easeFactor", 2.3)
                .put("level", "A1")
                .put("category", "DAILY")
                .put("partOfSpeech", "interiezione")
                .put("frequencyRank", 1)
                .put("isCatalogEntry", false)
                .put("mistakeActive", true)
                .put("correctStreak", 1)

        fun snapshot(vararg cards: JSONObject) = JSONObject()
            .put("format", 1)
            .put("vocabulary", JSONArray().also { array -> cards.forEach(array::put) })
            .toString()

        store.validateLearningSnapshotForBackup(snapshot(card()))

        val malformedCards = listOf(
            card().put("lapses", -1),
            card().put("dueAt", -1L),
            card().put("easeFactor", 9.0),
            card().put("level", "C1"),
            card().put("category", "UNKNOWN"),
            card().put("mistakeActive", "true"),
            card().put("correctStreak", 4),
            card().put("italian", ""),
            card().put("createdAt", "1900000000000"),
            card().put("privateNote", "not allowed")
        )
        malformedCards.forEach { malformed ->
            try {
                store.validateLearningSnapshotForBackup(snapshot(malformed))
                throw AssertionError("Malformed vocabulary review state must be rejected: $malformed")
            } catch (_: IllegalArgumentException) {
                // Expected: reject before any learning data is merged or written.
            }
        }

        try {
            store.validateLearningSnapshotForBackup(snapshot(card(), card(id = "card-2")))
            throw AssertionError("Duplicate bilingual vocabulary identity must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
        try {
            store.validateLearningSnapshotForBackup(snapshot(card(), card(id = "card-1", italian = "grazie", chinese = "谢谢")))
            throw AssertionError("Duplicate vocabulary IDs must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }

    @Test
    fun reviewingOnePolysemousSenseDoesNotChangeTheOtherSense() {
        store.ensureVocabularyCatalog(VocabularyCatalog.entries)
        val time = store.vocabulary().single { it.italian == "tempo" && it.chinese == "时间" }
        val weather = store.vocabulary().single { it.italian == "tempo" && it.chinese == "天气" }
        val fixedNow = 1_800_000_000_000L

        val reviewedWeather = store.reviewVocabulary(weather.id, VocabularyGrade.AGAIN, fixedNow)

        assertNotNull(reviewedWeather)
        assertTrue(reviewedWeather!!.mistakeActive)
        assertEquals(1, reviewedWeather.lapses)
        assertEquals(fixedNow + VocabularyReview.AGAIN_DELAY_MS, reviewedWeather.dueAt)

        val reloaded = LocalMemoryStore(context).vocabulary()
        val unchangedTime = reloaded.single { it.id == time.id }
        val persistedWeather = reloaded.single { it.id == weather.id }

        assertEquals(time, unchangedTime)
        assertEquals(reviewedWeather, persistedWeather)
        assertTrue(LocalMemoryStore(context).mistakeVocabulary().any { it.id == weather.id })
        assertFalse(LocalMemoryStore(context).mistakeVocabulary().any { it.id == time.id })
    }

    @Test
    fun dailyPlanStageProgressAndQuizMasteryRemainIndependentAcrossReloads() {
        val now = System.currentTimeMillis()
        val lesson = ItalianCurriculum.lessons.first()
        val lessonId = lesson.id
        val stage = ItalianLessonStage.values().first()

        // Completing a curriculum stage must not silently complete a daily-plan task or quiz.
        assertEquals(setOf(stage), store.startItalianLessonStage(lessonId, stage))
        assertEquals(setOf(stage), store.completeItalianLessonStage(lessonId, stage))
        assertEquals(0, store.italianStudyPlan(now).completedTasks)
        assertTrue(store.italianCourseProgress().isEmpty())

        // Completing a daily task must not alter curriculum stage progress or quiz mastery.
        val initialPlan = store.italianStudyPlan(now)
        store.completeItalianStudyTask(initialPlan.tasks.first().id, now)
        assertEquals(1, store.italianStudyPlan(now).completedTasks)
        assertEquals(setOf(stage), store.italianLessonStageProgress(lessonId))
        assertTrue(store.italianCourseProgress().isEmpty())

        // A passed unit quiz updates mastery only; it must not complete the other two domains.
        val passedQuiz = store.recordItalianCourseAttempt(
            lessonId, lesson.questions.size, lesson.questions.size, now + 1L
        )!!
        assertTrue(passedQuiz.mastered)
        assertEquals(setOf(stage), store.italianLessonStageProgress(lessonId))
        assertEquals(1, store.italianStudyPlan(now).completedTasks)

        // Finish the remaining daily tasks and verify repeated completion is idempotent.
        initialPlan.tasks.drop(1).forEach { task ->
            store.completeItalianStudyTask(task.id, now)
        }
        val repeatedCompletion = store.completeItalianStudyTask(initialPlan.tasks.first().id, now)
        assertTrue(repeatedCompletion.isComplete)
        assertEquals(1, repeatedCompletion.totalCompletedDays)

        // All three independently persisted records must survive a fresh store instance.
        val reopened = LocalMemoryStore(context)
        assertTrue(reopened.italianStudyPlan(now).isComplete)
        assertEquals(setOf(stage), reopened.italianLessonStageProgress(lessonId))
        assertTrue(reopened.italianCourseProgress().getValue(lessonId).mastered)
    }

    @Test
    fun lessonStageStartAndCompletionPersistAndEnforcePrerequisites() {
        val lessonId = "a1_u1"
        val stages = ItalianLessonStage.values()
        val first = stages.first()
        val second = stages[1]

        assertTrue(store.italianLessonStageStarted(lessonId).isEmpty())
        assertTrue(store.startItalianLessonStage(lessonId, second).isEmpty())
        assertTrue(store.italianLessonStageStarted(lessonId).isEmpty())

        assertEquals(setOf(first), store.startItalianLessonStage(lessonId, first))
        assertEquals(setOf(first), store.italianLessonStageStarted(lessonId))
        assertTrue(store.italianLessonStageProgress(lessonId).isEmpty())

        assertEquals(setOf(first), store.completeItalianLessonStage(lessonId, first))
        assertEquals(setOf(first), store.italianLessonStageProgress(lessonId))
        assertEquals(setOf(first, second), store.startItalianLessonStage(lessonId, second))

        val reloaded = LocalMemoryStore(context)
        assertEquals(setOf(first), reloaded.italianLessonStageProgress(lessonId))
        assertEquals(setOf(first, second), reloaded.italianLessonStageStarted(lessonId))
        assertEquals(
            setOf(first, second),
            reloaded.completeItalianLessonStage(lessonId, second)
        )
        assertEquals(setOf(first, second), LocalMemoryStore(context).italianLessonStageProgress(lessonId))
    }

}
