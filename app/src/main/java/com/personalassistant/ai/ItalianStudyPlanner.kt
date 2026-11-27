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
    fun tasks(dailyMinutes:Int,dueVocabularyCount:Int,averageAccuracyPercent:Int,recentErrorCount:Int,grammarCorrectionCount:Int,now:Long=System.currentTimeMillis()):List<ItalianStudyTask> {
        val target=normalizeDailyMinutes(dailyMinutes)
        val mins=when(target) { 10->listOf(2,3,2,3); 20->listOf(5,5,4,6); else->listOf(8,7,6,9) }
        val topics=listOf("餐厅与顾客交流 · Al ristorante","日常生活 · La vita quotidiana","购物与点餐 · Fare acquisti e ordinare","交通与出行 · Trasporti e spostamenti","公共服务 · Servizi pubblici")
        val day=Calendar.getInstance().apply { timeInMillis=now }.get(Calendar.DAY_OF_YEAR)
        val topic=topics[(day-1).mod(topics.size)]
        val vocabTitle=if(dueVocabularyCount>0) "复习到期词汇" else "积累实用词汇"
        val vocabDesc=if(dueVocabularyCount>0) "词汇本中有 $dueVocabularyCount 张到期卡片。先回忆中文意思，再选择真实掌握程度。" else "从今天的主题中选出 3 个常用意大利语词或短语，写入词汇本并造句。"
        val shadowTitle=if(averageAccuracyPercent in 1..74 || recentErrorCount>0) "针对薄弱句子跟读" else "听读与发音练习"
        val shadowDesc=if(recentErrorCount>0) "优先重练最近 $recentErrorCount 条跟读错句中的高频表达。文本匹配度只作参考，不等同于发音评分。" else "用短句练习节奏、重音和连读；先听或读，再跟读并核对识别文本。"
        val grammarTitle=if(grammarCorrectionCount>0) "复习已确认的语法纠错" else "练习实用句型"
        val grammarDesc=if(grammarCorrectionCount>0) "从已保存的语法纠错中选 1 条，先自己改写，再对照自然表达。" else "围绕今天的主题练习 2 个简单句型，注意冠词、介词和动词变位。"
        return listOf(
            ItalianStudyTask("vocabulary",vocabTitle,mins[0],vocabDesc,"请帮我完成今天的意大利语词汇学习。使用简单自然的意大利语，给出 3 个与“$topic”有关的高频词或短语，附中文释义和短例句。"),
            ItalianStudyTask("shadowing",shadowTitle,mins[1],shadowDesc,"请进行意大利语跟读练习。每次只给我一句简单自然的意大利语，等我回答后再纠正，并用中文简短解释。"),
            ItalianStudyTask("grammar",grammarTitle,mins[2],grammarDesc,"请用简单的意大利语和中文，围绕“$topic”做语法练习。一次只出一道题，等我回答后再温和纠正。"),
            ItalianStudyTask("roleplay","情景对话 · $topic",mins[3],"你扮演真实场景中的意大利语对话对象。我来回答。语速和句子难度适合初学者；不要一次给出多轮台词，必要时再用中文解释。","请和我进行“$topic”的意大利语角色扮演。你先说第一句，使用简单、自然、日常的意大利语。一次只进行一轮对话，并温和纠正我的错误。")
        )
    }
}