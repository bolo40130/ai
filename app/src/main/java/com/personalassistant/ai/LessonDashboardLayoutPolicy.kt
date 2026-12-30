package com.personalassistant.ai

/** Badge state for one lesson row, derived without touching any Android View or widget. */
enum class DashboardLessonBadge { MASTERED, AVAILABLE, LOCKED }

/** Immutable view-independent row model for the course dashboard. */
data class DashboardLessonRow(
    val lessonId: String,
    val level: String,
    val unit: Int,
    val title: String,
    val badge: DashboardLessonBadge,
    val unlocked: Boolean,
    val mastered: Boolean
)

/** Immutable layout/state decision for the course dashboard screen. */
data class DashboardLayout(
    val rows: List<DashboardLessonRow>,
    val empty: Boolean,
    val showMistakesSection: Boolean,
    val sectionOrder: List<String>
)

/**
 * Pure policy that extracts dashboard layout decisions (section order, badge flags, empty state)
 * from plain data. It constructs no Android View, widget, canvas or resource; the native screen
 * layer renders these outputs later.
 */
internal object LessonDashboardLayoutPolicy {
    const val SECTION_OVERVIEW = "overview"
    const val SECTION_LESSONS = "lessons"
    const val SECTION_MISTAKES = "mistakes"

    /** Fixed top-to-bottom section order shared by every dashboard state. */
    fun sectionOrder(): List<String> = listOf(SECTION_OVERVIEW, SECTION_LESSONS, SECTION_MISTAKES)

    fun layout(
        lessons: List<ItalianCurriculumLesson>,
        progress: Map<String, ItalianCourseProgress>,
        unresolvedMistakes: Int
    ): DashboardLayout {
        val rows = lessons.map { lesson ->
            val mastered = ItalianCurriculum.isMastered(lesson.id, progress)
            val unlocked = ItalianCurriculum.isUnlocked(lesson.id, progress)
            val badge = when {
                mastered -> DashboardLessonBadge.MASTERED
                unlocked -> DashboardLessonBadge.AVAILABLE
                else -> DashboardLessonBadge.LOCKED
            }
            DashboardLessonRow(
                lessonId = lesson.id,
                level = lesson.level,
                unit = lesson.unit,
                title = lesson.title,
                badge = badge,
                unlocked = unlocked,
                mastered = mastered
            )
        }

        return DashboardLayout(
            rows = rows,
            empty = lessons.isEmpty(),
            showMistakesSection = unresolvedMistakes > 0,
            sectionOrder = sectionOrder()
        )
    }
}
