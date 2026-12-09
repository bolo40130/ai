package com.personalassistant.ai

/** Supported CEFR levels for the Italian tutor. */
internal object ItalianLearningLevel {
    val ALL = listOf("A1", "A2", "B1", "B2")
    fun normalize(value: String?): String = value?.trim()?.uppercase()
        ?.takeIf { it in ALL } ?: "A1"
}
