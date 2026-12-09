package com.personalassistant.ai

data class ItalianCourseDashboardStats(
    val masteredLessons: Int,
    val totalLessons: Int,
    val attemptedLessons: Int,
    val totalAttempts: Int,
    val averageBestScore: Int,
    val unresolvedMistakes: Int,
    val completedStages: Int,
    val totalStages: Int
) {
    val progressPercent: Int
        get() = if (totalLessons == 0) 0 else masteredLessons * 100 / totalLessons
}

object ItalianCourseDashboard {
    fun calculate(
        progress: Map<String, ItalianCourseProgress>,
        unresolvedMistakes: Int,
        stageProgress: Map<String, Set<ItalianLessonStage>>
    ): ItalianCourseDashboardStats {
        val lessons = ItalianCurriculum.lessons
        val validProgress = lessons.mapNotNull { progress[it.id] }
        val attempted = validProgress.filter { it.attempts > 0 }
        val completedStages = lessons.sumOf { lesson ->
            stageProgress[lesson.id].orEmpty().size.coerceAtMost(ItalianLessonStage.values().size)
        }
        return ItalianCourseDashboardStats(
            masteredLessons = lessons.count { progress[it.id]?.mastered == true },
            totalLessons = lessons.size,
            attemptedLessons = attempted.size,
            totalAttempts = validProgress.sumOf { it.attempts.coerceAtLeast(0) },
            averageBestScore = if (attempted.isEmpty()) 0 else attempted.map { it.bestScore.coerceIn(0, 100) }.average().toInt(),
            unresolvedMistakes = unresolvedMistakes.coerceAtLeast(0),
            completedStages = completedStages,
            totalStages = lessons.size * ItalianLessonStage.values().size
        )
    }
}
