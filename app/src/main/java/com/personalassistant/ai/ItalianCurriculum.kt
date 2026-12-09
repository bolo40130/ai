package com.personalassistant.ai

data class ItalianCurriculumQuestion(
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class ItalianCurriculumLesson(
    val id: String,
    val level: String,
    val unit: Int,
    val title: String,
    val theme: String,
    val objectives: List<String>,
    val grammarFocus: String,
    val vocabulary: List<String>,
    val patterns: List<String>,
    val lessonPrompt: String,
    val questions: List<ItalianCurriculumQuestion>
)

data class ItalianCourseProgress(
    val lessonId: String,
    val attempts: Int = 0,
    val bestScore: Int = 0,
    val mastered: Boolean = false,
    val masteredAt: Long = 0L,
    val lastAttemptAt: Long = 0L
)

/**
 * Original CEFR-aligned curriculum scaffold. It follows a textbook-like progression
 * (input, language focus, controlled practice, real-life transfer) without copying
 * protected lesson text from any commercial textbook.
 */
object ItalianCurriculum {
    val lessons: List<ItalianCurriculumLesson> = listOf(
        lesson("a1_u1", "A1", 1, "打招呼与自我介绍", "认识新朋友",
            listOf("问候和告别", "介绍姓名、国籍与居住地", "用 essere 和 chiamarsi 做简单陈述"),
            "主语人称、essere、chiamarsi、名词阴阳性初识",
            listOf("ciao — 你好/再见", "buongiorno — 早上好", "mi chiamo — 我叫", "sono — 我是", "abito — 我住"),
            listOf("Mi chiamo… — 我叫……", "Sono di… — 我来自……", "Abito a… — 我住在……"),
            "请按 A1 教授本课“打招呼与自我介绍”。先用中文简述目标，再给自然意大利语对话、关键词与语法说明；分步提问，等我回答后再继续。最后引导我用 3 句话介绍自己。", listOf(
                q("“我叫 Luca”应怎么说？", listOf("Mi chiamo Luca.", "Sono chiamo Luca.", "Io abito Luca."), 0, "Mi chiamo + 名字，表示“我叫……”"),
                q("“我住在米兰”应怎么说？", listOf("Sono Milano.", "Abito a Milano.", "Mi chiamo Milano."), 1, "abito a + 城市，表示居住地点。"),
                q("“早上好”最合适的是？", listOf("Buongiorno.", "Buonanotte.", "Arrivederci."), 0, "Buongiorno 用于白天问候；buonanotte 是晚安。")
            )),
        lesson("a1_u2", "A1", 2, "咖啡馆与点餐", "在咖啡馆点饮料和食物",
            listOf("礼貌点单", "询问价格", "表达想要什么"),
            "定冠词/不定冠词初步、vorrei、avere、礼貌请求",
            listOf("un caffè — 一杯咖啡", "acqua — 水", "il conto — 账单", "quanto costa — 多少钱", "vorrei — 我想要"),
            listOf("Vorrei un caffè. — 我想要一杯咖啡。", "Quanto costa? — 多少钱？", "Il conto, per favore. — 请结账。"),
            "请按 A1 教授咖啡馆点餐。模拟顾客与店员对话，讲解 vorrei 的礼貌用法和冠词；每次只推进一个问题，并让我自己完成点单。", listOf(
                q("礼貌地说“我想要一杯咖啡”是？", listOf("Voglio caffè subito.", "Vorrei un caffè.", "Sono un caffè."), 1, "Vorrei 是 vorere 的条件式礼貌表达，点单常用。"),
                q("“请问多少钱？”是？", listOf("Quanto costa?", "Dove abiti?", "Come ti chiami?"), 0, "Quanto costa? 用于询问单价。"),
                q("“账单，谢谢”是？", listOf("Il tavolo, grazie.", "Il conto, per favore.", "La casa, grazie."), 1, "il conto 是账单；per favore 表示请。")
            )),
        lesson("a2_u1", "A2", 1, "日常安排与约时间", "安排一天、约定时间",
            listOf("描述日常作息", "询问和确认时间", "使用频率副词"),
            "反身动词现在时、时间表达、sempre/spesso/mai",
            listOf("svegliarsi — 起床", "di solito — 通常", "appuntamento — 约会/预约", "in ritardo — 迟到"),
            listOf("A che ora…? — 几点……？", "Di solito mi sveglio alle… — 我通常……点起床。", "Ci vediamo alle otto. — 我们八点见。"),
            "请按 A2 教授日常安排与约时间。讲解反身动词和频率副词，先示范一天的安排，再让我描述自己的作息并安排见面时间。", listOf(
                q("“我通常七点起床”是？", listOf("Di solito mi sveglio alle sette.", "Di solito sveglio sette.", "Sono sveglio a sette."), 0, "svegliarsi 是反身动词，第一人称为 mi sveglio。"),
                q("“我们八点见”是？", listOf("Ci vediamo alle otto.", "Vediamo otto.", "Siamo otto."), 0, "Ci vediamo 是“我们见面”，alle otto 表示八点。"),
                q("“我经常坐公交车”中“经常”是？", listOf("mai", "spesso", "ieri"), 1, "spesso 表示经常；mai 表示从不。")
            )),
        lesson("a2_u2", "A2", 2, "购物与描述经历", "商店购物、尺码和过去经历",
            listOf("询问商品和尺码", "表达偏好", "用近过去时描述刚发生的事"),
            "passato prossimo 与 avere/essere 助动词、形容词配合初步",
            listOf("taglia — 尺码", "provare — 试穿", "scontrino — 收据", "ho comprato — 我买了", "mi piace — 我喜欢"),
            listOf("Posso provarlo? — 我可以试一下吗？", "Che taglia porta? — 您穿什么尺码？", "Ho comprato… — 我买了……"),
            "请按 A2 教授购物场景与 passato prossimo。讲解试穿、询问尺码和简单过去经历，让我完成一段购物对话。", listOf(
                q("“我买了一件外套”是？", listOf("Ho comprato un cappotto.", "Sono comprato un cappotto.", "Compro ieri cappotto."), 0, "comprare 通常与 avere 构成 passato prossimo：ho comprato。"),
                q("“我可以试穿吗？”是？", listOf("Posso provarlo?", "Dove lo compro ieri?", "Mi chiamo provarlo?"), 0, "Posso + 动词原形表示“我可以……吗？”"),
                q("“收据”是？", listOf("taglia", "scontrino", "appuntamento"), 1, "scontrino 是购物收据。")
            )),
        lesson("b1_u1", "B1", 1, "讲述经历与表达观点", "描述一次经历并说明感受",
            listOf("连贯讲述过去经历", "区分背景与完成事件", "表达个人看法并给出理由"),
            "imperfetto 与 passato prossimo 对比、连接词、观点表达",
            listOf("esperienza — 经历", "secondo me — 在我看来", "mentre — 当……时", "invece — 相反/而"),
            listOf("Secondo me… — 在我看来……", "Mentre…, è successo che… — 当……时，发生了……", "Quello che mi ha colpito è… — 让我印象深刻的是……"),
            "请按 B1 教授讲述经历与表达观点。用原创生活故事对比 imperfetto 和 passato prossimo，随后让我叙述经历并给出理由。", listOf(
                q("描述过去持续背景通常更适合？", listOf("imperfetto", "futuro semplice", "imperativo"), 0, "imperfetto 常用于背景、习惯或持续状态。"),
                q("“在我看来”是？", listOf("A causa di", "Secondo me", "Nonostante"), 1, "Secondo me 用于表达个人观点。"),
                q("“然而/相反”常用哪个连接表达？", listOf("invece", "domani", "subito"), 0, "invece 用于对比或转折。")
            )),
        lesson("b1_u2", "B1", 2, "工作沟通与解决问题", "解释问题、提出建议",
            listOf("说明工作中的问题", "提出可行建议", "使用条件式表达委婉请求"),
            "condizionale presente、建议表达、因果与让步连接词",
            listOf("problema — 问题", "soluzione — 解决方案", "proporre — 提议", "dipendere — 取决于"),
            listOf("Potremmo… — 我们可以……", "Sarebbe meglio… — ……会更好。", "Dipende da… — 这取决于……"),
            "请按 B1 教授工作沟通与解决问题。讲解 condizionale presente 的委婉建议用法，模拟同事讨论问题并提出方案。", listOf(
                q("更委婉地说“我们可以试试”是？", listOf("Potremmo provare.", "Proviamo ieri.", "Siamo provare."), 0, "Potremmo 是 potere 的条件式，常用于委婉建议。"),
                q("“这取决于时间”是？", listOf("Dipende dal tempo.", "È tempo dipende.", "Tempo sono."), 0, "dipendere da 表示取决于；il + da 常缩合为 dal。"),
                q("“解决方案”是？", listOf("soluzione", "esperienza", "abitudine"), 0, "soluzione 是解决方案。")
            )),
        lesson("b2_u1", "B2", 1, "深入讨论与论证", "围绕社会或工作议题表达有依据的观点",
            listOf("组织清晰论点", "表达让步和限制条件", "区分事实、推测与评价"),
            "congiuntivo presente/passato、让步结构、论证连接词",
            listOf("tuttavia — 然而", "nonostante — 尽管", "presupposto — 前提", "conseguenza — 后果"),
            listOf("È possibile che… — 有可能……", "Nonostante ciò… — 尽管如此……", "A condizione che… — 条件是……"),
            "请按 B2 教授深入讨论与论证。以原创工作或社会议题示范论点、证据、让步和结论，解释虚拟式在观点与不确定性中的作用，再让我组织一段论证。", listOf(
                q("“尽管如此”是？", listOf("Nonostante ciò", "Per esempio", "A causa di"), 0, "Nonostante ciò 用于让步后引出转折。"),
                q("表达不确定判断“有可能他今天来”应使用？", listOf("È possibile che venga oggi.", "È possibile che viene oggi.", "È possibile che venire oggi."), 0, "È possibile che 后常用 congiuntivo：venga。"),
                q("“前提”是？", listOf("conseguenza", "presupposto", "esperienza"), 1, "presupposto 表示前提。")
            )),
        lesson("b2_u2", "B2", 2, "正式表达与细致协商", "正式沟通、权衡方案并协商条件",
            listOf("使用正式语域", "比较方案利弊", "提出条件并达成共识"),
            "条件句、被动/无人称表达、正式衔接语",
            listOf("accordo — 协议/共识", "vantaggio — 优势", "svantaggio — 劣势", "valutare — 评估"),
            listOf("Alla luce di… — 鉴于……", "Da un lato… dall'altro… — 一方面……另一方面……", "Sarebbe opportuno… — ……会比较妥当。"),
            "请按 B2 教授正式表达与协商。用原创商务/公共服务情境练习权衡利弊、提出条件和达成共识，指出语域差异并让我完成一段正式表达。", listOf(
                q("“一方面……另一方面……”是？", listOf("Da un lato… dall'altro…", "A poco a poco", "Di solito"), 0, "用于组织对比论证。"),
                q("更正式地说“这样做比较妥当”是？", listOf("Sarebbe opportuno procedere così.", "È bello così.", "Facciamo così subito!"), 0, "Sarebbe opportuno 是较正式、委婉的建议。"),
                q("“评估”是？", listOf("valutare", "abitare", "svegliarsi"), 0, "valutare 表示评估或衡量。")
            ))
    )

    fun progressPercent(progress: Map<String, ItalianCourseProgress>): Int {
        if (lessons.isEmpty()) return 0
        return (lessons.count { progress[it.id]?.mastered == true } * 100) / lessons.size
    }

    fun isUnlocked(lessonId: String, progress: Map<String, ItalianCourseProgress>): Boolean {
        val index = lessons.indexOfFirst { it.id == lessonId }
        if (index < 0) return false
        return lessons.take(index).all { progress[it.id]?.mastered == true }
    }

    fun isMastered(lessonId: String, progress: Map<String, ItalianCourseProgress>): Boolean =
        progress[lessonId]?.mastered == true

    /** First available lesson in the strictly ordered course path. */
    fun currentLesson(progress: Map<String, ItalianCourseProgress>): ItalianCurriculumLesson? =
        lessons.firstOrNull { !isMastered(it.id, progress) && isUnlocked(it.id, progress) }

    private fun lesson(
        id: String, level: String, unit: Int, title: String, theme: String,
        objectives: List<String>, grammar: String, vocabulary: List<String>,
        patterns: List<String>, prompt: String, questions: List<ItalianCurriculumQuestion>
    ) = ItalianCurriculumLesson(id, level, unit, title, theme, objectives, grammar, vocabulary, patterns, prompt, questions)

    private fun q(prompt: String, options: List<String>, answer: Int, explanation: String) =
        ItalianCurriculumQuestion(prompt, options, answer, explanation)
}
