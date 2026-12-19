package com.personalassistant.ai

/**
 * Android-free data model for the restaurant (sushi waiter) role-play scenario pack.
 *
 * The pack mirrors the local markdown scenario file and holds no Android View,
 * database or network references, so every grouping and Italian–Chinese mapping
 * can be verified by plain JVM unit tests. Catalog vocabulary lives separately
 * in [VocabularyCatalog]; this object supplies role-play phrases, ingredient and
 * allergen words, and Anki-style front/back cards for review or later export.
 */
object RestaurantScenarioPack {

    /** A single service phrase: Italian line, Chinese meaning, and usage note. */
    data class ScenarioPhrase(
        val italian: String,
        val chinese: String,
        val note: String
    )

    /** One role-play stage in the restaurant service flow. */
    data class ScenarioStage(
        val key: String,
        val label: String,
        val phrases: List<ScenarioPhrase>
    )

    /** A menu ingredient or allergen headword. */
    data class ScenarioWord(
        val italian: String,
        val chinese: String
    )

    /** An Anki-style card: Chinese front, Italian back. No pronunciation field. */
    data class ScenarioCard(
        val frontChinese: String,
        val backItalian: String
    )

    const val TOPIC: String = "餐厅工作"

    /** Stable service-flow order: welcome → order → recommend → allergy → serve → wait → bill → complaint → takeaway. */
    val stageKeys: List<String> = listOf(
        "welcome", "ordering", "recommendation", "allergies", "serving",
        "waiting", "bill", "complaint", "takeaway"
    )

    val stages: List<ScenarioStage> = listOf(
        ScenarioStage(
            key = "welcome",
            label = "迎客入座",
            phrases = listOf(
                ScenarioPhrase("Buonasera! Benvenuti.", "晚上好！欢迎光临。", "客人进门"),
                ScenarioPhrase("Avete prenotato?", "您预订了吗？", "询问是否有预订"),
                ScenarioPhrase("Vi accomodate, prego.", "请坐。", "引导入座（对多人用 vi）"),
                ScenarioPhrase("Si accomodi, prego.", "请坐。", "对单人礼貌说法"),
                ScenarioPhrase("Posso portarvi il menu?", "我给您拿菜单吗？", "入座后"),
                ScenarioPhrase("Gradite qualcosa da bere mentre guardate il menu?", "看菜单时想喝点什么吗？", "递菜单时")
            )
        ),
        ScenarioStage(
            key = "ordering",
            label = "点单",
            phrases = listOf(
                ScenarioPhrase("Siete pronti per ordinare?", "可以点餐了吗？", "回到桌边"),
                ScenarioPhrase("Posso prendere il vostro ordine?", "我可以记一下您的点单吗？", "正式点单"),
                ScenarioPhrase("Cosa desidera?", "您想要什么？", "询问点单（单人）"),
                ScenarioPhrase("Desiderate altro?", "还需要别的吗？", "点完后确认（多人）"),
                ScenarioPhrase("È tutto?", "就这些吗？", "确认点单"),
                ScenarioPhrase("Vi porto subito il menu.", "我马上把菜单拿来。", "客人还没决定")
            )
        ),
        ScenarioStage(
            key = "recommendation",
            label = "推荐与当日特餐",
            phrases = listOf(
                ScenarioPhrase("Il piatto del giorno è…", "今日特餐是……", "推荐当日菜"),
                ScenarioPhrase("La specialità della casa è…", "本店招牌是……", "推荐招牌"),
                ScenarioPhrase("Vi consiglio il salmone, è molto fresco.", "我推荐三文鱼，很新鲜。", "推荐食材"),
                ScenarioPhrase("Abbiamo anche il sashimi misto.", "我们也有混合刺身。", "介绍刺身"),
                ScenarioPhrase("Questo roll è piccante.", "这个卷是辣的。", "提醒口味")
            )
        ),
        ScenarioStage(
            key = "allergies",
            label = "忌口与过敏",
            phrases = listOf(
                ScenarioPhrase("Ha allergie o intolleranze?", "您有过敏或忌口吗？", "点单时主动问"),
                ScenarioPhrase("Contiene glutine, lattosio, pesce, crostacei, soia o sesamo.", "含有麸质、乳糖、鱼、甲壳类、大豆或芝麻。", "说明过敏原"),
                ScenarioPhrase("Posso chiedere alla cucina di prepararlo senza glutine?", "我可以让厨房不放麸质吗？", "顾客忌口"),
                ScenarioPhrase("Il pesce crudo è stato abbattuto a -22 gradi.", "生鱼经过 -22°C 低温杀菌处理。", "解释生鱼安全"),
                ScenarioPhrase("Senza salsa di soia, per favore.", "请不要酱油。", "顾客要求")
            )
        ),
        ScenarioStage(
            key = "serving",
            label = "上菜",
            phrases = listOf(
                ScenarioPhrase("Ecco a voi.", "请慢用。", "上菜"),
                ScenarioPhrase("Ecco il vostro ordine.", "这是您点的。", "端上桌"),
                ScenarioPhrase("Buon appetito!", "祝您用餐愉快！", "上菜后"),
                ScenarioPhrase("Scusi, questo è il…", "不好意思，这是……", "核对菜品")
            )
        ),
        ScenarioStage(
            key = "waiting",
            label = "等待与催菜",
            phrases = listOf(
                ScenarioPhrase("Ci vuole circa venti minuti.", "大约需要二十分钟。", "告知等待时间"),
                ScenarioPhrase("Mi dispiace per l'attesa.", "抱歉让您久等了。", "上菜慢时"),
                ScenarioPhrase("Arriva subito, mi scusi.", "马上就来，抱歉。", "客人催菜"),
                ScenarioPhrase("Posso portarvi un po' d'acqua nel frattempo?", "等待时给您添点水吗？", "安抚客人")
            )
        ),
        ScenarioStage(
            key = "bill",
            label = "结账",
            phrases = listOf(
                ScenarioPhrase("Posso portarvi il conto?", "我给您拿账单吗？", "客人示意结账"),
                ScenarioPhrase("Come desidera pagare?", "您想怎么付款？", "结账时"),
                ScenarioPhrase("Accettate la carta?", "可以刷卡吗？", "顾客问（客人说）"),
                ScenarioPhrase("Il servizio è incluso?", "服务费包含在内吗？", "顾客问"),
                ScenarioPhrase("Vuole il resto?", "需要找零吗？", "收现金时"),
                ScenarioPhrase("Grazie, arrivederci!", "谢谢，再见！", "送客")
            )
        ),
        ScenarioStage(
            key = "complaint",
            label = "问题与投诉",
            phrases = listOf(
                ScenarioPhrase("Mi dispiace, provvedo subito.", "抱歉，我马上处理。", "客人不满"),
                ScenarioPhrase("Mi scusi, controllo subito.", "抱歉，我马上核对。", "上错菜"),
                ScenarioPhrase("Posso cambiarlo?", "我可以换一份吗？", "补救"),
                ScenarioPhrase("Questo non è ciò che ho ordinato.", "这不是我点的。", "顾客投诉（听懂即可）")
            )
        ),
        ScenarioStage(
            key = "takeaway",
            label = "打包与送客",
            phrases = listOf(
                ScenarioPhrase("Lo vuole da asporto?", "要打包带走吗？", "剩菜"),
                ScenarioPhrase("Posso impacchettarlo?", "我帮您打包吗？", "打包"),
                ScenarioPhrase("Grazie e arrivederci, buona serata!", "谢谢，再见，祝晚上愉快！", "送客")
            )
        )
    )

    val ingredients: List<ScenarioWord> = listOf(
        ScenarioWord("nigiri", "握寿司"),
        ScenarioWord("sashimi", "刺身"),
        ScenarioWord("maki / hosomaki", "卷寿司 / 细卷"),
        ScenarioWord("uramaki", "里卷（海苔在内）"),
        ScenarioWord("gunkan", "军舰寿司"),
        ScenarioWord("temaki", "手卷"),
        ScenarioWord("wasabi", "山葵（芥末）"),
        ScenarioWord("zenzero", "腌姜片"),
        ScenarioWord("salsa di soia", "酱油"),
        ScenarioWord("bacchette", "筷子"),
        ScenarioWord("alga nori", "海苔"),
        ScenarioWord("riso", "米饭"),
        ScenarioWord("salmone", "三文鱼"),
        ScenarioWord("tonno", "金枪鱼"),
        ScenarioWord("gambero", "虾"),
        ScenarioWord("avocado", "牛油果"),
        ScenarioWord("philadelphia", "奶油奶酪"),
        ScenarioWord("teriyaki", "照烧酱"),
        ScenarioWord("tobiko", "飞鱼籽"),
        ScenarioWord("ikura", "鲑鱼籽"),
        ScenarioWord("unagi", "鳗鱼"),
        ScenarioWord("tartare", "生鱼泥（鞑靼）"),
        ScenarioWord("tataki", "炙烤"),
        ScenarioWord("tempura", "天妇罗"),
        ScenarioWord("all you can eat / no-stop", "自助畅吃"),
        ScenarioWord("menu alla carta", "单点菜单"),
        ScenarioWord("coperto", "餐位费")
    )

    val allergens: List<ScenarioWord> = listOf(
        ScenarioWord("glutine", "麸质（小麦、大麦、燕麦等）"),
        ScenarioWord("lattosio / latte", "乳糖 / 牛奶"),
        ScenarioWord("pesce", "鱼"),
        ScenarioWord("crostacei", "甲壳类（虾、蟹）"),
        ScenarioWord("uova", "鸡蛋"),
        ScenarioWord("soia", "大豆"),
        ScenarioWord("sesamo", "芝麻"),
        ScenarioWord("frutta a guscio", "坚果（杏仁、核桃、开心果等）"),
        ScenarioWord("arachidi", "花生"),
        ScenarioWord("senape", "芥末"),
        ScenarioWord("sedano", "芹菜"),
        ScenarioWord("molluschi", "软体动物（贝类）"),
        ScenarioWord("anidride solforosa e solfiti", "二氧化硫 / 亚硫酸盐")
    )

    val ankiCards: List<ScenarioCard> = listOf(
        ScenarioCard("晚上好！欢迎光临。", "Buonasera! Benvenuti."),
        ScenarioCard("您预订了吗？", "Avete prenotato?"),
        ScenarioCard("请坐。", "Vi accomodate, prego."),
        ScenarioCard("我给您拿菜单吗？", "Posso portarvi il menu?"),
        ScenarioCard("可以点餐了吗？", "Siete pronti per ordinare?"),
        ScenarioCard("我可以记一下您的点单吗？", "Posso prendere il vostro ordine?"),
        ScenarioCard("您想要什么？", "Cosa desidera?"),
        ScenarioCard("还需要别的吗？", "Desiderate altro?"),
        ScenarioCard("就这些吗？", "È tutto?"),
        ScenarioCard("今日特餐是……", "Il piatto del giorno è…"),
        ScenarioCard("本店招牌是……", "La specialità della casa è…"),
        ScenarioCard("我推荐三文鱼，很新鲜。", "Vi consiglio il salmone, è molto fresco."),
        ScenarioCard("您有过敏或忌口吗？", "Ha allergie o intolleranze?"),
        ScenarioCard("含有麸质、乳糖、鱼、甲壳类、大豆或芝麻。", "Contiene glutine, lattosio, pesce, crostacei, soia o sesamo."),
        ScenarioCard("我可以让厨房不放麸质吗？", "Posso chiedere alla cucina di prepararlo senza glutine?"),
        ScenarioCard("生鱼经过 -22°C 低温杀菌处理。", "Il pesce crudo è stato abbattuto a -22 gradi."),
        ScenarioCard("请慢用。", "Ecco a voi."),
        ScenarioCard("祝您用餐愉快！", "Buon appetito!"),
        ScenarioCard("大约需要二十分钟。", "Ci vuole circa venti minuti."),
        ScenarioCard("抱歉让您久等了。", "Mi dispiace per l'attesa."),
        ScenarioCard("马上就来，抱歉。", "Arriva subito, mi scusi."),
        ScenarioCard("我给您拿账单吗？", "Posso portarvi il conto?"),
        ScenarioCard("您想怎么付款？", "Come desidera pagare?"),
        ScenarioCard("需要找零吗？", "Vuole il resto?"),
        ScenarioCard("抱歉，我马上处理。", "Mi dispiace, provvedo subito."),
        ScenarioCard("我可以换一份吗？", "Posso cambiarlo?"),
        ScenarioCard("要打包带走吗？", "Lo vuole da asporto?"),
        ScenarioCard("我帮您打包吗？", "Posso impacchettarlo?"),
        ScenarioCard("谢谢，再见，祝晚上愉快！", "Grazie e arrivederci, buona serata!"),
        ScenarioCard("酱油 / 山葵 / 腌姜片 / 筷子", "salsa di soia / wasabi / zenzero / bacchette"),
        ScenarioCard("握寿司 / 刺身 / 卷寿司 / 军舰 / 手卷", "nigiri / sashimi / maki / gunkan / temaki"),
        ScenarioCard("三文鱼 / 金枪鱼 / 虾 / 牛油果 / 奶油奶酪", "salmone / tonno / gambero / avocado / philadelphia")
    )

    fun stageByKey(key: String): ScenarioStage? = stages.firstOrNull { it.key == key }

    /** All Italian phrases grouped by stage, used by tests to verify the flow mapping. */
    fun phrasesByStage(): Map<String, List<ScenarioPhrase>> =
        stages.associate { stage -> stage.key to stage.phrases }
}
