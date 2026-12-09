package com.personalassistant.ai

/** Identity rules for matching a curriculum item to a learner's vocabulary card. */
internal object ItalianLessonVocabularyIdentity {
    fun key(italian: String, chinese: String): String =
        VocabularyAnswer.normalize(italian) + "\u0000" +
            VocabularyAnswer.normalize(chinese)

    fun matches(
        existingItalian: String,
        existingChinese: String,
        lessonItalian: String,
        lessonChinese: String
    ): Boolean = key(existingItalian, existingChinese) == key(lessonItalian, lessonChinese)
}
