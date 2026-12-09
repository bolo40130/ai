package com.personalassistant.ai

/**
 * Turns a curriculum unit into a guided, stage-based lesson session.
 * The tutor generates original examples from the unit language targets.
 */
enum class ItalianLessonStage(val title: String, val instruction: String) {
    ORIENTATION("导入与学习目标", "先用简明中文说明本课能学会什么、在哪些真实场景使用。给出一个很短的意大利语示例并解释。最后只问我一个热身问题，等待我的回答。"),
    DIALOGUE("情景对话", "围绕本课主题创作一段自然、符合意大利真实表达习惯的原创对话，至少包含 6 轮。每轮先给意大利语，再给中文意思；标出本课目标句型。对话结束后只提出一个理解问题，等待我回答。"),
    GRAMMAR("语法拆解", "把本课语法重点拆成 2 至 4 个小点。每点按规则、使用场景、结构、例句、中文解释和常见错误讲解。每讲完一个重点，只问一个简短检查问题并等待我回答。"),
    VOCABULARY("高频词汇与固定表达", "从本课词汇和句型中挑选最值得掌握的内容，按场景分组讲解。每项包含意大利语、中文、词性或使用场景、自然例句和中文翻译；指出必要的搭配或变位。不要为了增加数量加入无关词汇。最后让我用其中 2 项造句。"),
    GUIDED_PRACTICE("分步练习", "设计由易到难的 5 个互动练习，覆盖选择、填空、改错和情景回应。每次只发一道题，等我回答后再判断；解释错误原因并给出正确表达，不要提前显示后续题目或答案。"),
    PRODUCTION("真实场景输出", "设置一个贴近现实生活的角色扮演任务，让我主动用意大利语完成交流。根据本课等级控制难度；先扮演对方，每轮只说一句或提出一个问题。纠正我的关键错误，给出更自然的说法，并在结束时用中文总结本课表现和需要复习的内容。")
}

object ItalianLessonTeachingPlan {
    /** Compare the saved lesson draft with the trimmed composer message. */
    fun matchesPrompt(expected: String?, actual: String): Boolean =
        !expected.isNullOrBlank() && expected.trim() == actual.trim()

    fun prompt(lesson: ItalianCurriculumLesson, stage: ItalianLessonStage): String = buildString {
        appendLine("你是我的意大利语私人教师。现在进行课程 ${lesson.level} 第 ${lesson.unit} 单元：${lesson.title}。")
        appendLine("课程主题：${lesson.theme}。")
        appendLine("本阶段：${stage.title}。")
        appendLine()
        appendLine("本课学习目标：")
        lesson.objectives.forEach { appendLine("- $it") }
        appendLine()
        appendLine("本课语法重点：${lesson.grammarFocus}")
        appendLine("核心词汇：${lesson.vocabulary.joinToString("；")}")
        appendLine("实用句型：")
        lesson.patterns.forEach { appendLine("- $it") }
        appendLine()
        appendLine("教学要求：")
        appendLine("- 以中文解释为主，保留完整意大利语原文。")
        appendLine("- 严格遵循 ${lesson.level} 难度，不突然引入更高等级语法。")
        appendLine("- 使用原创、自然、实用的意大利语例句，不编造词汇含义。")
        appendLine("- 一次只推进一个教学步骤，提出问题后等待我回答，不要一次性给出整套答案。")
        appendLine("- 对我的回答先指出是否正确，再用中文解释原因，并提供更自然的表达。")
        appendLine("- 不要声称我已经掌握；掌握情况以我的实际练习表现为准。")
        appendLine()
        appendLine("本阶段具体任务：${stage.instruction}")
    }
}
/** Pure ordering rules shared by the encrypted store and unit tests. */
object ItalianLessonStageProgress {
    fun canStart(
        completed: Set<ItalianLessonStage>,
        stage: ItalianLessonStage
    ): Boolean {
        val stages = ItalianLessonStage.values()
        val stageIndex = stages.indexOf(stage)
        return stages.take(stageIndex).all { it in completed }
    }

    fun complete(
        completed: Set<ItalianLessonStage>,
        started: Set<ItalianLessonStage>,
        stage: ItalianLessonStage
    ): Set<ItalianLessonStage> {
        if (stage !in started || !canStart(completed, stage)) return completed
        return completed + stage
    }

    fun next(completed: Set<ItalianLessonStage>): ItalianLessonStage? =
        ItalianLessonStage.values().firstOrNull { it !in completed && canStart(completed, it) }

    /** Completed stages must have been started; started stages require all earlier stages completed. */
    fun isConsistent(
        completed: Set<ItalianLessonStage>,
        started: Set<ItalianLessonStage>
    ): Boolean = completed.all { it in started } &&
        started.all { stage -> canStart(completed, stage) }
}
