package com.personalassistant.ai
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ItalianStudyTask(val id:String,val title:String,val minutes:Int,val description:String,val starterPrompt:String)
data class ItalianStudyPlanState(
    val dailyMinutes:Int,val dateKey:String,val completedTaskIds:Set<String>,
    val streakDays:Int,val totalCompletedDays:Int,val tasks:List<ItalianStudyTask>
) {
    val completedTasks:Int get()=tasks.count { it.id in completedTaskIds }
    val completedMinutes:Int get()=tasks.filter { it.id in completedTaskIds }.sumOf { it.minutes }
    val totalMinutes:Int get()=tasks.sumOf { it.minutes }
    val isComplete:Boolean get()=tasks.isNotEmpty() && completedTasks==tasks.size
}

/** Offline-first adaptive Italian study planner. Missed days never create study debt. */
object ItalianStudyPlanner {
    private val dateFormatter=SimpleDateFormat("yyyy-MM-dd",Locale.ROOT)
    fun dateKey(now:Long=System.currentTimeMillis()):String =
        synchronized(dateFormatter) { dateFormatter.format(Date(now)) }
    fun previousDateKey(now:Long):String {
        val c=Calendar.getInstance().apply { timeInMillis=now; add(Calendar.DAY_OF_YEAR,-1) }
        return dateKey(c.timeInMillis)
    }
    fun effectiveStreakDays(storedStreak:Int,lastCompletedDate:String,now:Long):Int {
        val today=dateKey(now)
        return if(lastCompletedDate==today || lastCompletedDate==previousDateKey(now)) storedStreak.coerceAtLeast(0) else 0
    }
    fun normalizeDailyMinutes(minutes:Int):Int=when { minutes<=10->10; minutes<=20->20; else->30 }
    fun tasks(dailyMinutes:Int,dueVocabularyCount:Int,grammarCorrectionCount:Int,now:Long=System.currentTimeMillis()):List<ItalianStudyTask> {
        val target=normalizeDailyMinutes(dailyMinutes)
        val mins=when(target) { 10->listOf(2,3,2,3); 20->listOf(5,5,4,6); else->listOf(8,7,6,9) }
        val topics=listOf("餐厅与顾客交流 · Al ristorante","日常生活 · La vita quotidiana","购物与点餐 · Fare acquisti e ordinare","交通与出行 · Trasporti e spostamenti","公共服务 · Servizi pubblici")
        val day=Calendar.getInstance().apply { timeInMillis=now }.get(Calendar.DAY_OF_YEAR)
        val topic=topics[(day-1).mod(topics.size)]
        val vocabTitle=if(dueVocabularyCount>0) "复习到期词汇" else "积累实用词汇"
        val vocabDesc=if(dueVocabularyCount>0) "词汇本中有 $dueVocabularyCount 张到期卡片。先回忆中文意思，再选择真实掌握程度。" else "从今天的主题中选出 3 个常用意大利语词或短语，写入词汇本并造句。"
        // Keep the persisted task ID "shadowing" for compatibility with existing
        // encrypted study plans, but make the v1.0 task entirely text-based.
        val expressionTitle="日常表达练习"
        val expressionDesc="围绕今天的主题写出 2–3 个简单句子；先自己表达，再让老师帮你改成自然的意大利语。无需录音或发音评分。"
        val grammarTitle=if(grammarCorrectionCount>0) "复习已确认的语法纠错" else "练习实用句型"
        val grammarDesc=if(grammarCorrectionCount>0) "从已保存的语法纠错中选 1 条，先自己改写，再对照自然表达。" else "围绕今天的主题练习 2 个简单句型，注意冠词、介词和动词变位。"
        return listOf(
            ItalianStudyTask("vocabulary",vocabTitle,mins[0],vocabDesc,"请帮我完成今天的意大利语词汇学习。使用简单自然的意大利语，给出 3 个与“$topic”有关的高频词或短语，附中文释义和短例句。"),
            ItalianStudyTask("shadowing",expressionTitle,mins[1],expressionDesc,"请围绕“$topic”给我一个日常表达小练习。让我先用意大利语写 2–3 个简单句子，再温和地修改最重要的一处，并用中文简短解释。"),
            ItalianStudyTask("grammar",grammarTitle,mins[2],grammarDesc,"请用简单的意大利语和中文，围绕“$topic”做语法练习。一次只出一道题，等我回答后再温和纠正。"),
            ItalianStudyTask("roleplay","情景对话 · $topic",mins[3],"你扮演真实场景中的意大利语对话对象。我来回答。语速和句子难度适合初学者；不要一次给出多轮台词，必要时再用中文解释。","请和我进行“$topic”的意大利语角色扮演。你先说第一句，使用简单、自然、日常的意大利语。一次只进行一轮对话，并温和纠正我的错误。")
        )
    }


    /** Tie daily vocabulary, expressions, grammar and role-play to the current course lesson. */
    fun withCurriculumLesson(
        plan: ItalianStudyPlanState,
        lesson: ItalianCurriculumLesson?,
        learnerLevel: String? = null
    ): ItalianStudyPlanState {
        if (lesson == null) return plan
        val words = lesson.vocabulary.joinToString("；")
        val patterns = lesson.patterns.joinToString("\n")
        val lessonLabel = "${lesson.level} 第${lesson.unit}单元《${lesson.title}》"
        val level = learnerLevel?.let { ItalianLearningLevel.normalize(it) }
        val levelLabel = when (level) {
            "A1" -> "A1 入门"
            "A2" -> "A2 初级"
            "B1" -> "B1 中级"
            "B2" -> "B2 中高级"
            else -> null
        }
        val levelGuidance = levelLabel?.let { "学习者当前选择的水平为 $it。请保持该难度，不要默认降为 A1；必要时可先用中文解释较难表达。" }.orEmpty()
        val tasks = plan.tasks.map { task ->
            when (task.id) {
                "vocabulary" -> task.copy(
                    description = task.description + " 当前课程：$lessonLabel。重点词汇：$words",
                    starterPrompt = "请把今天的词汇任务与当前课程 $lessonLabel 联动。$levelGuidance 重点词汇：$words。先检查到期词汇（如有），再解释本课词汇的中文含义、词性和自然例句，并从本课表达中选 2 个让我造句。"
                )
                "shadowing" -> task.copy(
                    description = task.description + " 当前课程句型：${lesson.patterns.joinToString("；")}",
                    starterPrompt = "请根据当前课程 $lessonLabel 练习日常表达。$levelGuidance 先让我理解并使用这些句型：\n$patterns\n再让我自己写 2–3 句符合当前水平的表达，等我回答后逐句温和修改。"
                )
                "grammar" -> task.copy(
                    description = task.description + " 本课语法重点：${lesson.grammarFocus}",
                    starterPrompt = "请围绕当前课程 $lessonLabel 练习语法重点：${lesson.grammarFocus}。$levelGuidance 先用中文简洁解释，再给一个符合当前水平的生活化例句，然后一次只出一道题，等我回答后再纠正。"
                )
                "roleplay" -> task.copy(
                    description = task.description + " 场景来自当前课程：${lesson.theme}",
                    starterPrompt = "请进行当前课程 $lessonLabel 的真实情景对话，场景：${lesson.theme}。$levelGuidance 目标：${lesson.objectives.joinToString("；")}。把本课固定句型自然融入对话，一次只说一句，等我回答后继续，并按当前水平调整句长和词汇复杂度。"
                )
                else -> task
            }
        }
        return plan.copy(tasks = tasks)
    }

    /**
     * Apply the learner's persisted CEFR level to the daily plan's actual exercises.
     * The plan state remains level-agnostic in encrypted storage; prompts are derived
     * at presentation time so changing level never rewrites completion history.
     */
    fun withLearnerLevel(
        plan: ItalianStudyPlanState,
        learnerLevel: String
    ): ItalianStudyPlanState {
        val level = ItalianLearningLevel.normalize(learnerLevel)
        val levelLabel = when (level) {
            "A1" -> "A1 入门"
            "A2" -> "A2 初级"
            "B1" -> "B1 中级"
            else -> "B2 中高级"
        }
        val tasks = plan.tasks.map { task ->
            when (task.id) {
                "vocabulary" -> task.copy(
                    description = "按 $levelLabel 水平学习今天主题中的高频词，理解词义、词性和实际用法。",
                    starterPrompt = "请按 $levelLabel 水平完成今天的意大利语词汇学习。围绕今天的主题给出 3 个符合该等级的高频词或短语，附中文释义、词性和自然短例句；不要降级成 A1 内容。"
                )
                "shadowing" -> task.copy(
                    description = "围绕今天的主题写出 2–3 个符合 $levelLabel 水平的意大利语句子；先自己表达，再让老师帮你改成自然的意大利语。",
                    starterPrompt = "请围绕今天的主题给我一个 $levelLabel 难度的日常表达练习。让我先用意大利语写 2–3 个符合该等级的句子，再温和地修改最重要的一处，并用中文简短解释。"
                )
                "grammar" -> task.copy(
                    description = "按 $levelLabel 水平练习语法和句型；一次只做一道题，回答后再纠正。",
                    starterPrompt = "请按 $levelLabel 水平进行意大利语语法练习。选择符合该等级的语法点和例句，一次只出一道题，等我回答后再温和纠正，并用中文解释。不要默认我是 A1 初学者。"
                )
                "roleplay" -> task.copy(
                    description = "进行真实场景对话，难度按 $levelLabel 调整；每次一轮，必要时用中文解释。",
                    starterPrompt = "请和我进行 $levelLabel 难度的意大利语情景角色扮演。根据该等级调整词汇、句长和语法复杂度，不要默认使用 A1 简单句。你先说第一句，每次只进行一轮对话，等我回答后再继续，并温和纠正错误。"
                )
                else -> task
            }
        }
        return plan.copy(tasks = tasks)
    }
}