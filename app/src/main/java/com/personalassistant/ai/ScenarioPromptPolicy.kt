package com.personalassistant.ai

/**
 * Stage 1 restaurant-scenario prompt injection rules.
 *
 * The scenario pack phrases, ingredient words, allergen words and Anki cards
 * stay local data. Only the short service-flow outline is injected into a
 * restaurant role-play turn; the full sentence library, ingredient list and
 * cards are never sent with every chat request.
 */
internal object ScenarioPromptPolicy {

    /** Character cap for the injected flow outline. */
    const val MAX_OUTLINE_CHARS = 240

    /** The full pack (phrases, ingredients, allergens, Anki cards) is not injected per turn. */
    fun fullPackInjectedPerTurn(): Boolean = false

    /** Inject the flow outline only in enabled learning mode on the restaurant topic. */
    fun shouldInjectFlowOutline(learningEnabled: Boolean, topic: String): Boolean =
        learningEnabled && topic == RestaurantScenarioPack.TOPIC

    /** Ordered stage labels used to build the short outline. */
    fun outlineStageLabels(): List<String> =
        RestaurantScenarioPack.stages.map { it.label }

    /** Flow outline truncated to [maxChars]; phrases and word lists are not included. */
    fun boundedOutline(maxChars: Int = MAX_OUTLINE_CHARS): String {
        val joined = outlineStageLabels().joinToString(" → ")
        return if (joined.length <= maxChars) joined else joined.take(maxChars)
    }

    /** Remaining context budget for history after saved facts take their share. */
    fun historyBudget(factChars: Int, totalBudget: Int): Int =
        (totalBudget - factChars).coerceAtLeast(0)
}
