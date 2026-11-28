package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemorySearchTest {
    @Test
    fun ranksChineseOverlappingBigramsByRelevantContent() {
        val candidates = listOf(
            MemorySearch.Candidate("今天学习天气和交通。", 100L),
            MemorySearch.Candidate("我在餐厅工作，正在学习意大利语。", 200L),
            MemorySearch.Candidate("餐厅工作需要练习点餐和服务用语。", 300L)
        )

        val ranked = MemorySearch.rank(candidates, "餐厅工作", 3)

        assertEquals(setOf(1, 2), ranked.toSet())
    }

    @Test
    fun normalizesItalianAccentsAndRanksExactPhraseFirst() {
        val candidates = listOf(
            MemorySearch.Candidate("Non so perché oggi è difficile.", 20L),
            MemorySearch.Candidate("Perche studi italiano ogni giorno?", 10L),
            MemorySearch.Candidate("Studio italiano al ristorante.", 30L)
        )

        val ranked = MemorySearch.rank(candidates, "perché", 3)

        assertEquals(listOf(0, 1), ranked)
    }

    @Test
    fun mixedChineseAndItalianQueryUsesBothLanguages() {
        val candidates = listOf(
            MemorySearch.Candidate("Vorrei un tavolo per due.", 1L),
            MemorySearch.Candidate("我在 ristorante 学习意大利语服务用语。", 2L),
            MemorySearch.Candidate("我喜欢学习中文。", 3L)
        )

        val ranked = MemorySearch.rank(candidates, "ristorante 意大利语", 3)

        assertEquals(listOf(1), ranked)
    }

    @Test
    fun learnerVocabularyExpandsChineseQueryToItalianRecall() {
        val card = VocabularyCard(
            id = "1",
            italian = "Buongiorno",
            chinese = "早上好",
            example = "Buongiorno, vorrei un tavolo.",
            createdAt = 1L,
            dueAt = 1L,
            intervalDays = 0,
            repetitions = 0,
            lapses = 0,
            easeFactor = 2.5
        )
        val expanded = MemorySearch.expandQuery("早上好", listOf(card))
        val ranked = MemorySearch.rank(
            listOf(
                MemorySearch.Candidate("Buongiorno, oggi lavoro al ristorante."),
                MemorySearch.Candidate("Buona sera, a domani.")
            ),
            expanded,
            2
        )
        assertTrue(expanded.contains("Buongiorno"))
        assertEquals(listOf(0), ranked)
    }

    @Test
    fun duplicateQueryTokensDoNotInflateScore() {
        val once = MemorySearch.score("Studio italiano ogni giorno.", "italiano")
        val repeated = MemorySearch.score("Studio italiano ogni giorno.", "italiano italiano italiano")

        assertEquals(once, repeated, 0.0000001)
        assertTrue(once > 0)
    }

    @Test
    fun bm25PenalizesLongUnrelatedDocuments() {
        val candidates = listOf(
            MemorySearch.Candidate("sushi"),
            MemorySearch.Candidate("sushi " + "unrelated ".repeat(80))
        )
        assertEquals(listOf(0, 1), MemorySearch.rank(candidates, "sushi", 2))
    }

    @Test
    fun newerCandidateBreaksEqualScoreTies() {
        val candidates = listOf(
            MemorySearch.Candidate("Mi piace il sushi.", 100L),
            MemorySearch.Candidate("Mi piace il sushi.", 200L)
        )

        assertEquals(listOf(1, 0), MemorySearch.rank(candidates, "sushi", 2))
    }

    @Test
    fun supportsSingleChineseCharacterQueries() {
        assertTrue(MemorySearch.score("不喜欢洋葱。", "不") > 0)
    }

    @Test
    fun keepsNegationAsAUsefulSearchTerm() {
        assertTrue(MemorySearch.score("Non voglio il formaggio.", "non formaggio") > 0)
    }
    @Test
    fun boundedContextPreservesExplicitFactsBeforeRecentHistory() {
        val facts = "用户明确记住的信息：\n• 不吃洋葱\n• 喜欢简短例句"
        val history = "相关历史对话：\n" + "旧对话。".repeat(30) + "最近一次讨论。"
        val result = MemoryContextComposer.compose(facts, history, 100)

        assertTrue(result.startsWith(facts))
        assertTrue(result.contains("相关历史对话："))
        assertTrue(result.endsWith("最近一次讨论。"))
        assertTrue(result.length <= 100)
    }

    @Test
    fun boundedContextKeepsUsefulHistoryWhenThereAreNoExplicitFacts() {
        val history = "相关历史对话：\n" + "较早内容。".repeat(30) + "最新内容。"
        val result = MemoryContextComposer.compose("", history, 45)

        assertTrue(result.length <= 45)
        assertTrue(result.endsWith("最新内容。"))
    }

}
