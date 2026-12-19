package com.personalassistant.ai

/**
 * Frozen fixed sample kit for the one-click local-model benchmark.
 *
 * The kit is side-effect-free: it only describes the prompts and turn schedule.
 * Execution, model loading and metric sampling belong to the device runner.
 * Prompts are stored verbatim and must not change between cold-start and
 * resident rounds.
 */
internal enum class BenchmarkSampleCategory {
    GREETING,
    TRANSLATION_ZH_IT,
    RESTAURANT_PHRASE,
    KNOWLEDGE_QA
}

internal data class BenchmarkSample(
    val id: String,
    val category: BenchmarkSampleCategory,
    val prompt: String,
    val note: String
)

internal data class BenchmarkTurnSlot(
    val sequence: Int,
    val residency: TurnResidency,
    val sample: BenchmarkSample
)

internal object BenchmarkSampleKit {
    /** Resident rounds repeated after the cold-start load turn; within 2–4. */
    const val RESIDENT_REPEAT_ROUNDS = 3
    const val MIN_RESIDENT_ROUNDS = 2
    const val MAX_RESIDENT_ROUNDS = 4

    val samples: List<BenchmarkSample> = listOf(
        BenchmarkSample(
            id = "BMK-GREETING",
            category = BenchmarkSampleCategory.GREETING,
            prompt = "Ciao, come stai?",
            note = "问候寒暄（意大利语短句）"
        ),
        BenchmarkSample(
            id = "BMK-TRANSLATE",
            category = BenchmarkSampleCategory.TRANSLATION_ZH_IT,
            prompt = "翻译：我想要一杯咖啡。",
            note = "中文→意大利语短句翻译"
        ),
        BenchmarkSample(
            id = "BMK-RESTAURANT",
            category = BenchmarkSampleCategory.RESTAURANT_PHRASE,
            prompt = "Come posso chiedere le allergie al ristorante?",
            note = "餐厅场景：忌口与过敏询问"
        ),
        BenchmarkSample(
            id = "BMK-KNOWLEDGE",
            category = BenchmarkSampleCategory.KNOWLEDGE_QA,
            prompt = "Spiega in una frase breve cosa fa un cameriere in un ristorante.",
            note = "简短知识/教学问答（意大利语单句解释）"
        )
    )

    /** First turn: cold-start model load, measured separately from resident replies. */
    fun coldStartSlot(): BenchmarkTurnSlot =
        BenchmarkTurnSlot(sequence = 0, residency = TurnResidency.COLD_START, sample = samples.first())

    /** Resident rounds after the model engine is kept warm; schedule repeats the kit. */
    fun residentSlots(): List<BenchmarkTurnSlot> {
        var sequence = 1
        val slots = mutableListOf<BenchmarkTurnSlot>()
        repeat(RESIDENT_REPEAT_ROUNDS) {
            samples.forEach { sample ->
                slots += BenchmarkTurnSlot(sequence = sequence, residency = TurnResidency.WARM_RESIDENT, sample = sample)
                sequence += 1
            }
        }
        return slots
    }

    fun allSlots(): List<BenchmarkTurnSlot> = listOf(coldStartSlot()) + residentSlots()

    fun sampleById(id: String): BenchmarkSample? = samples.firstOrNull { it.id == id }

    /** Every fixed category must have at least one registered sample. */
    fun categoriesCovered(): Set<BenchmarkSampleCategory> = samples.map { it.category }.toSet()

    fun hasAllCategories(): Boolean =
        categoriesCovered() == BenchmarkSampleCategory.values().toSet()
}
