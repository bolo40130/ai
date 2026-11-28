package com.personalassistant.ai

/**
 * Bounds the prompt context without allowing a long recent-history tail to evict
 * explicitly saved facts. Facts are the priority; history uses the remaining budget.
 */
internal object MemoryContextComposer {
    fun compose(factText: String, historyText: String, maxChars: Int): String {
        require(maxChars >= 0) { "Context character limit cannot be negative" }
        if (maxChars == 0) return ""
        if (factText.isBlank()) return historyText.takeLast(maxChars)
        val facts = factText.take(maxChars)
        if (historyText.isBlank() || facts.length == maxChars) return facts

        val separator = "\n\n"
        val remaining = maxChars - facts.length - separator.length
        if (remaining <= 0) return facts
        if (historyText.length <= remaining) return facts + separator + historyText

        val headerEnd = historyText.indexOf('\n')
        val header = if (headerEnd >= 0) historyText.substring(0, headerEnd + 1) else ""
        val body = if (headerEnd >= 0) historyText.substring(headerEnd + 1) else historyText
        val bodyBudget = (remaining - header.length).coerceAtLeast(0)
        val boundedHistory = if (bodyBudget == 0) header.take(remaining)
            else header + body.takeLast(bodyBudget)
        return facts + separator + boundedHistory
    }
}
