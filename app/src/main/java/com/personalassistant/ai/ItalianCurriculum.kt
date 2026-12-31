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
    val lastAttemptAt: Long = 0L,
    /**
     * True when a lesson inserted after the original 8-per-level curriculum was
     * inferred complete for a legacy learner who had already advanced past it.
     * It carries no quiz score; a real attempt on the lesson clears the marker.
     */
    val legacyInferred: Boolean = false
)

/**
 * Original CEFR-aligned curriculum. It follows a textbook-like progression
 * (input, language focus, controlled practice, real-life transfer) without copying
 * protected lesson text from any commercial textbook.
 */
object ItalianCurriculum {
    /** Minimum rounded quiz percentage required to master a lesson (2/3 = 67%). */
    const val MASTERY_THRESHOLD_PERCENT = 67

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
                q("礼貌地说“我想要一杯咖啡”是？", listOf("Voglio caffè subito.", "Vorrei un caffè.", "Sono un caffè."), 1, "Vorrei 是 volere 的条件式礼貌表达，点单常用。"),
                q("“请问多少钱？”是？", listOf("Quanto costa?", "Dove abiti?", "Come ti chiami?"), 0, "Quanto costa? 用于询问单价。"),
                q("“账单，谢谢”是？", listOf("Il tavolo, grazie.", "Il conto, per favore.", "La casa, grazie."), 1, "il conto 是账单；per favore 表示请。")
            )),
        lesson("a1_u3", "A1", 3, "家庭与日常生活", "介绍家人、房间和日常物品",
            listOf("介绍家庭成员", "描述房间和物品", "使用简单形容词和所有格"),
            "所有格形容词 mio/tuo/suo、c'è/ci sono、形容词性数配合",
            listOf("madre — 母亲", "fratello — 兄弟", "camera — 房间", "tavolo — 桌子", "vicino — 附近的"),
            listOf("Questa è mia sorella. — 这是我姐姐/妹妹。", "Nella camera c'è un letto. — 房间里有一张床。", "Ci sono due sedie. — 有两把椅子。"),
            "请按 A1 教授家庭与日常生活。用图片式场景描述房间和家人，讲解 mio/tuo 与 c'è/ci sono；先示范，再让我介绍自己的家庭和房间。", listOf(
                q("“这是我的兄弟”是？", listOf("Questo è mio fratello.", "Questa è mio fratello.", "Sono mio fratello."), 0, "fratello 是阳性单数，使用 questo 和 mio。"),
                q("“房间里有一张床”是？", listOf("Nella camera c'è un letto.", "Nella camera sono un letto.", "Camera ha un letto."), 0, "c'è 表示有一个；ci sono 表示有多个。"),
                q("“有两把椅子”是？", listOf("C'è due sedie.", "Ci sono due sedie.", "Sono due sedia."), 1, "复数名词 sedie 前使用 ci sono。")
            )),
        lesson("a1_u4", "A1", 4, "问路与城市交通", "在城市中询问地点和方向",
            listOf("询问地点在哪里", "理解左转、右转和直行", "使用简单介词描述位置"),
            "地点介词 a/in/da、方位表达、命令式固定用语",
            listOf("stazione — 车站", "fermata — 站点", "destra — 右边", "sinistra — 左边", "dritto — 直走"),
            listOf("Dov'è la stazione? — 车站在哪里？", "Giri a destra. — 请向右转。", "È vicino alla piazza. — 它在广场附近。"),
            "请按 A1 教授问路与城市交通。使用简单地图模拟问路，讲解 a destra、a sinistra、sempre dritto 和地点介词，让我完成从车站到目的地的问路对话。", listOf(
                q("“车站在哪里？”是？", listOf("Dov'è la stazione?", "Quando è la stazione?", "Chi è la stazione?"), 0, "Dov'è 是 dove è 的缩合，询问地点。"),
                q("“向左转”是？", listOf("Giri a destra.", "Giri a sinistra.", "Vada dritto."), 1, "a sinistra 表示向左；a destra 表示向右。"),
                q("“一直直走”是？", listOf("Sempre dritto.", "Sempre dietro.", "A destra."), 0, "sempre dritto 表示一直直走。")
            )),
        lesson("a1_u5", "A1", 5, "超市购物与数量", "在超市寻找商品、询问数量和价格",
            listOf("识别常见食品和日用品", "询问数量与价格", "使用简单数量表达完成购物"),
            "部分冠词、数量表达、quanto/quanta、礼貌请求",
            listOf("latte — 牛奶", "uova — 鸡蛋", "frutta — 水果", "chilo — 公斤", "prezzo — 价格"),
            listOf("Vorrei mezzo chilo di… — 我想要半公斤……", "Quanto viene in tutto? — 一共多少钱？", "Ne prendo due. — 我要两个。"),
            "请按 A1 教授超市购物。用货架和商品价格模拟购物，讲解数量表达、部分冠词和 ne 的初步用法；让我独立完成购物清单和结账对话。", listOf(
                q("“半公斤苹果”是？", listOf("mezzo chilo di mele", "mezza mele", "mezzo mele"), 0, "mezzo chilo di + 名词表示半公斤……。"),
                q("“一共多少钱？”是？", listOf("Quanto viene in tutto?", "Dove viene?", "Quanti anni hai?"), 0, "Quanto viene in tutto? 用于询问总价。"),
                q("“我想要一些面包”更自然的是？", listOf("Vorrei del pane.", "Vorrei pane del.", "Sono pane."), 0, "del 是阳性单数部分冠词，表示一些。")
            )),
        lesson("a1_u6", "A1", 6, "饮食与餐桌", "描述食物偏好并在餐厅点餐",
            listOf("说出常见食物和饮品", "表达喜欢、不喜欢和过敏", "理解简单菜单并提出点餐请求"),
            "piacere 的基本结构、定冠词、否定句和礼貌点餐",
            listOf("colazione — 早餐", "pranzo — 午餐", "cena — 晚餐", "verdura — 蔬菜", "allergia — 过敏"),
            listOf("Mi piace la pasta. — 我喜欢意大利面。", "Non mangio… — 我不吃……", "Sono allergico/a a… — 我对……过敏。"),
            "请按 A1 教授饮食与餐桌。围绕早餐、午餐和餐厅菜单练习，解释 mi piace/mi piacciono 的区别，并练习清楚说明不吃的食物或过敏情况。", listOf(
                q("“我喜欢蔬菜”是？", listOf("Mi piace la verdura.", "Mi piacciono la verdura.", "Sono piace verdura."), 0, "verdura 在这里作单数集合名词，使用 mi piace。"),
                q("“晚餐”是？", listOf("colazione", "cena", "pranzo"), 1, "cena 表示晚餐。"),
                q("“我对坚果过敏”可以说？", listOf("Sono allergico/a alla frutta secca.", "Mi piace la frutta secca.", "Ho una cena secca."), 0, "essere allergico/a a 表示对……过敏。")
            )),
        lesson("a1_u7", "A1", 7, "工作与每日安排", "介绍职业、工作地点和简单日程",
            listOf("介绍职业和工作地点", "说出工作时间", "描述简单的每日安排"),
            "冠词与职业名词、现在时规则动词、时间表达",
            listOf("cameriere/a — 服务员", "collega — 同事", "turno — 班次", "iniziare — 开始", "finire — 结束"),
            listOf("Lavoro come… — 我从事……工作。", "Inizio alle nove. — 我九点开始。", "Oggi faccio il turno di sera. — 今天我上晚班。"),
            "请按 A1 教授工作与每日安排。用餐厅、商店和办公室等场景介绍职业，练习工作时间和班次表达；让我介绍自己的工作日。", listOf(
                q("“同事”是？", listOf("collega", "colazione", "biglietto"), 0, "collega 可以指男同事或女同事。"),
                q("“我九点开始工作”是？", listOf("Inizio alle nove.", "Finisco alle nove.", "Sono nove inizio."), 0, "iniziare 的第一人称是 inizio；alle nove 表示九点。"),
                q("“我从事服务员工作”是？", listOf("Lavoro come cameriere/a.", "Sono lavoro cameriere.", "Lavoro a cameriere."), 0, "lavorare come + 职业表示从事某种工作。")
            )),
        lesson("a1_u8", "A1", 8, "住房与日常服务", "描述住所并处理简单生活需求",
            listOf("描述住所和基本家具", "说明物品位置", "询问水电网络等基本服务"),
            "c'è/ci sono 复习、位置介词、avere bisogno di",
            listOf("affitto — 租金；租赁", "bolletta — 账单", "riscaldamento — 暖气", "ascensore — 电梯", "guasto — 故障"),
            listOf("L'appartamento è al secondo piano. — 公寓在二楼。", "Ho un problema con… — 我的……出了问题。", "C'è l'ascensore? — 有电梯吗？"),
            "请按 A1 教授住房与日常服务。通过看房和报修对话练习房间、楼层、家具及基本设施；让我询问房屋条件并报告一个简单故障。", listOf(
                q("“电梯”是？", listOf("ascensore", "riscaldamento", "affitto"), 0, "ascensore 表示电梯。"),
                q("“我的暖气出了问题”可以说？", listOf("Ho un problema con il riscaldamento.", "Sono un riscaldamento.", "Il problema ha caldo."), 0, "avere un problema con 表示……有问题。"),
                q("“公寓在二楼”是？", listOf("L'appartamento è al secondo piano.", "L'appartamento ha secondo.", "Sono appartamento piano."), 0, "al secondo piano 表示在二楼。")
            )),
        lesson("a1_u9", "A1", 9, "餐厅服务与餐桌用语", "入座、点单与上菜的基础服务用语",
            listOf("听懂并使用入座、递菜单、询问点单和上菜的基础服务用语", "识别餐桌物品并礼貌招呼顾客", "用 Lei 礼貌形式完成简短服务对话"),
            "Lei 礼貌命令式、定冠词与不可数名词、desiderare/vorrei 礼貌表达",
            listOf("cameriere/a — 服务员", "cliente — 顾客", "menu — 菜单", "tavolo — 桌子", "ordinare — 点餐；订购"),
            listOf("Buonasera! Benvenuti. — 晚上好！欢迎光临。", "Posso portarvi il menu? — 我给您拿菜单吗？", "Siete pronti per ordinare? — 可以点餐了吗？"),
            "请按 A1 教授餐厅基础服务用语。模拟迎客入座、递菜单、询问点单和上菜的简短对话，讲解 vi 礼貌复数形式和 desiderare/vorrei 的礼貌用法；一次只推进一句，让我完成一轮服务对话。", listOf(
                q("“我给您拿菜单吗？”是？", listOf("Posso portarvi il menu?", "Il menu è chiuso?", "Voglio il menu io."), 0, "portare il menu 表示递上菜单；posso 是礼貌请求。"),
                q("顾客就座后询问是否可以点餐，应说？", listOf("Siete pronti per ordinare?", "Quanto costa il conto?", "Abito vicino al ristorante."), 0, "ordinare 表示点餐；这句话询问顾客是否准备好点单。"),
                q("招呼多位顾客时，礼貌的第二人称复数代词是？", listOf("vi", "io", "tu"), 0, "vi 是第二人称复数礼貌形式，用于招呼一桌客人。")
            )),
        lesson("a1_u10", "A1", 10, "周末购物与日常出行", "在商店选购衣物并安排简单出行",
            listOf("说出常见衣物和随身物品名称", "询问价格、尺码并完成简单购买", "使用简单交通工具表达描述出行路线"),
            "名词阴阳性与复数、dovere/potere 动词、地点与交通介词",
            listOf("maglia — 针织衫", "scarpa — 鞋", "portafoglio — 钱包", "centro — 市中心；中心", "corriere — 快递员；信使"),
            listOf("Quanto costa questa maglia? — 这件针织衫多少钱？", "Prendo l'autobus per il centro. — 我坐公交车去市中心。", "Vorrei provare queste scarpe. — 我想试一下这双鞋。"),
            "请按 A1 教授周末购物与日常出行。模拟在服装店询问尺码、价格和付款，再用公交车或步行描述一段简单路线；先示范词汇和句型，再让我完成一段购物与出行对话。", listOf(
                q("“针织衫”是？", listOf("maglia", "scarpa", "portafoglio"), 0, "maglia 指针织衫；scarpa 是鞋，portafoglio 是钱包。"),
                q("“我坐公交车去市中心”是？", listOf("Prendo l'autobus per il centro.", "Vado a scarpe con autobus.", "Ho un centro in autobus."), 0, "prendere l'autobus 表示乘坐公交车；per il centro 表示去市中心。"),
                q("“我想试一下这双鞋”是？", listOf("Vorrei provare queste scarpe.", "Vorrei comprare le scarpe ieri.", "Sono scarpe provare."), 0, "vorrei + 动词原形礼貌表达想要；provare 在这里表示试穿。")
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
        lesson("a2_u3", "A2", 3, "身体健康与预约", "描述简单身体状况并预约服务",
            listOf("描述常见身体不适", "向医生或服务人员说明情况", "预约并确认日期时间"),
            "stare/avere 的健康表达、代词 mi/ti、时间和日期复习",
            listOf("mal di testa — 头痛", "febbre — 发烧", "farmacia — 药店", "visita — 就诊；体检", "prenotare — 预约"),
            listOf("Ho mal di testa. — 我头痛。", "Vorrei prenotare una visita. — 我想预约就诊。", "È possibile domani mattina? — 明天上午可以吗？"),
            "请按 A2 教授身体健康与预约场景。用日常轻微不适的例子讲解表达方式和预约时间，避免作医疗诊断；让我练习向前台说明情况并确认预约。", listOf(
                q("“我头痛”是？", listOf("Ho mal di testa.", "Sono mal di testa.", "Faccio mal di testa."), 0, "意大利语常用 avere mal di + 身体部位表达疼痛。"),
                q("“我想预约一次就诊”是？", listOf("Vorrei prenotare una visita.", "Vorrei visitare un prenotare.", "Sono una visita."), 0, "prenotare una visita 表示预约就诊。"),
                q("“药店”是？", listOf("farmacia", "stazione", "ufficio"), 0, "farmacia 是药店。")
            )),
        lesson("a2_u4", "A2", 4, "旅行与住宿", "预订住宿、办理入住并描述旅行",
            listOf("询问房间设施和价格", "办理入住与退房", "使用近过去时描述旅行"),
            "直接宾语代词 lo/la、礼貌请求、passato prossimo 复习",
            listOf("prenotazione — 预订", "camera singola — 单人间", "soggiornare — 住宿", "chiave — 钥匙", "partenza — 出发"),
            listOf("Ho una prenotazione a nome… — 我有一个……名字的预订。", "La colazione è inclusa? — 包含早餐吗？", "A che ora devo lasciare la camera? — 我几点需要退房？"),
            "请按 A2 教授旅行与住宿。模拟酒店前台办理入住，讲解预订、房型、早餐和退房时间；最后让我描述一次过去的旅行。", listOf(
                q("“我有一个预订”是？", listOf("Ho una prenotazione.", "Sono una prenotazione.", "Faccio prenotazione ieri."), 0, "avere una prenotazione 表示有预订。"),
                q("“包含早餐吗？”是？", listOf("La colazione è inclusa?", "La camera è partita?", "Il conto è lontano?"), 0, "inclusa 与阴性 colazione 配合，表示包含在内。"),
                q("“钥匙”是？", listOf("chiave", "partenza", "soggiorno"), 0, "chiave 是钥匙。")
            )),
        lesson("a2_u5", "A2", 5, "公共交通与出行", "购买车票、理解班次并处理出行变化",
            listOf("询问班次、站台和车票", "说明出发与到达时间", "理解延误并询问替代方案"),
            "直接/间接宾语代词初步、时间介词、近过去时",
            listOf("biglietto — 车票", "binario — 站台", "ritardo — 延误", "coincidenza — 换乘", "partire — 出发"),
            listOf("A che binario parte? — 在几号站台出发？", "Il treno è in ritardo. — 火车晚点了。", "Devo cambiare a… — 我需要在……换乘。"),
            "请按 A2 教授公共交通。模拟在车站购票、查站台和处理晚点，练习询问替代路线；最后让我解释一次出行安排。", listOf(
                q("“站台”是？", listOf("binario", "biglietto", "ritardo"), 0, "binario 在火车站语境中表示站台/股道。"),
                q("“火车晚点了”是？", listOf("Il treno è in ritardo.", "Il treno ha binario.", "Il treno parte ieri."), 0, "essere in ritardo 表示晚点。"),
                q("“我需要在佛罗伦萨换乘”是？", listOf("Devo cambiare a Firenze.", "Cambio Firenze ieri.", "Sono cambiare a Firenze."), 0, "dovere + 动词原形表达必须；cambiare a + 城市表示在某地换乘。")
            )),
        lesson("a2_u6", "A2", 6, "工作沟通与任务安排", "说明工作任务、请求帮助并确认安排",
            listOf("描述正在进行的工作", "请求同事协助", "确认任务和截止时间"),
            "stare + gerundio、dovere/potere、时间与顺序表达",
            listOf("mansione — 工作职责", "consegna — 提交；交付", "urgente — 紧急的", "aiutare — 帮助", "riunione — 会议"),
            listOf("Di cosa ti occupi? — 你负责什么？", "Puoi darmi una mano? — 你能帮我一下吗？", "Devo finirlo entro oggi. — 我必须今天之内完成它。"),
            "请按 A2 教授工作沟通。通过同事交接任务练习职责、请求帮助、说明紧急程度和截止时间；让我复述任务并确认下一步。", listOf(
                q("“紧急的”是？", listOf("urgente", "comodo", "lontano"), 0, "urgente 表示紧急的。"),
                q("“你能帮我一下吗？”是？", listOf("Puoi darmi una mano?", "Mi dai una riunione?", "Devo una mano."), 0, "dare una mano 是“帮忙”的常用表达。"),
                q("stare + gerundio 通常表示？", listOf("正在进行的动作", "过去完成的动作", "命令"), 0, "stare + gerundio 用于强调动作正在进行。")
            )),
        lesson("a2_u7", "A2", 7, "天气、休闲与计划", "谈论天气、兴趣和周末活动",
            listOf("描述天气和季节", "表达兴趣与偏好", "邀请他人并回应邀请"),
            "天气无人称表达、piacere 复习、近未来计划",
            listOf("nuvoloso — 多云的", "temporale — 雷雨", "passeggiata — 散步", "libero — 有空的", "invitare — 邀请"),
            listOf("Che tempo fa? — 天气怎么样？", "Ti va di…? — 你想不想……？", "Mi piacerebbe venire. — 我很想来。"),
            "请按 A2 教授天气与休闲计划。结合天气预报安排周末活动，练习邀请、接受和婉拒；让我和朋友商量一个备用计划。", listOf(
                q("“雷雨”是？", listOf("temporale", "passeggiata", "nuvoloso"), 0, "temporale 表示雷雨或雷暴。"),
                q("“你想去散步吗？”可以说？", listOf("Ti va di fare una passeggiata?", "Sei una passeggiata?", "Vai tempo passeggiata?"), 0, "Ti va di + 动词原形是自然的邀请表达。"),
                q("“我很想来”是？", listOf("Mi piacerebbe venire.", "Mi piaceva venire ieri.", "Sono piacere venire."), 0, "mi piacerebbe 是 piacere 的条件式，表达愿望。")
            )),
        lesson("a2_u8", "A2", 8, "电话、消息与日常沟通", "打电话、留言并确认信息",
            listOf("开始和结束电话交流", "请求重复或放慢语速", "留下简短消息并确认信息"),
            "直接/间接宾语代词、礼貌命令式、间接疑问句初步",
            listOf("chiamata — 电话；来电", "messaggio — 消息", "richiamare — 回电话", "ripetere — 重复", "lentamente — 慢慢地"),
            listOf("Può ripetere, per favore? — 您能重复一下吗？", "Le lascio un messaggio. — 我给您留个消息。", "La richiamo più tardi. — 我晚些时候给您回电话。"),
            "请按 A2 教授电话与消息沟通。模拟预约电话、未接来电和留言，练习礼貌请求重复与确认姓名、时间和号码；让我完成一通电话。", listOf(
                q("“您能重复一下吗？”是？", listOf("Può ripetere, per favore?", "Puoi ripetuto?", "Ripete io?"), 0, "Può + 动词原形是对陌生人或正式场合的礼貌请求。"),
                q("“回电话”是？", listOf("richiamare", "ripetere", "invitare"), 0, "richiamare 表示回电话。"),
                q("“我晚些时候给您回电话”是？", listOf("La richiamo più tardi.", "Le chiamo ieri.", "Sono richiamo tardi."), 0, "La richiamo 是礼貌形式“我给您回电话”。")
            )),
        lesson("a2_u9", "A2", 9, "服务问题与补救沟通", "等待、上错菜、替换与结账流程",
            listOf("说明等待时间并为延误道歉", "听懂上错菜等常见问题并提出替换", "用近过去时描述刚发生的服务情况"),
            "passato prossimo（avere/essere 助动词）、dovere/potere、道歉与补救表达",
            listOf("ritardo — 延误；迟到", "lamentela — 投诉；抱怨", "sostituire — 替换", "asporto — 外带；打包", "rimedio — 补救办法；对策"),
            listOf("Mi dispiace per l'attesa. — 抱歉让您久等了。", "Posso cambiarlo? — 我可以换一份吗？", "Lo vuole da asporto? — 要打包带走吗？"),
            "请按 A2 教授餐厅服务问题与补救。围绕等待、上错菜、替换和打包模拟对话，讲解 passato prossimo 的助动词选择和 dovere/potere 的礼貌用法；让我先安抚顾客，再提出一项补救办法。", listOf(
                q("“抱歉让您久等了”是？", listOf("Mi dispiace per l'attesa.", "Ho preso il treno.", "Il tavolo è libero."), 0, "Mi dispiace per l'attesa 是服务场景中为等待道歉的固定表达。"),
                q("想表达“我可以换一份吗？”，替换动词应使用？", listOf("Posso sostituirlo?", "Posso sostenerlo?", "Posso sceglierlo?"), 0, "sostituire 表示替换；sostenere 是支持，scegliere 是选择。"),
                q("“我把账单拿来了”正确的近过去时是？", listOf("Ho portato il conto.", "Sono portato il conto.", "Porto il conto ieri."), 0, "portare 与 avere 构成 passato prossimo：ho portato。")
            )),
        lesson("a2_u10", "A2", 10, "餐厅预订与外卖安排", "预订座位、安排外卖并确认订单细节",
            listOf("电话或到店预订座位并说明人数", "询问外卖菜品、配送时间和支付方式", "用近过去时描述刚完成的预订或下单"),
            "passato prossimo 复习、直接宾语代词、礼貌请求与时间确认表达",
            listOf("tavolo per quattro — 四人桌", "consegna a domicilio — 外卖配送", "pacchetto — 包裹；一份套餐", "carta di credito — 信用卡", "ritiro — 自取；领取"),
            listOf("Vorrei prenotare un tavolo per quattro. — 我想预订一张四人桌。", "La consegna a domicilio impiega mezz'ora. — 外送大约需要半小时。", "Posso pagare con la carta di credito? — 我可以用信用卡付款吗？"),
            "请按 A2 教授餐厅预订与外卖安排。模拟电话订位、到店入座、外卖下单和自取确认，讲解近过去时助动词选择、宾语代词和礼貌时间表达；让我先确认人数与时间，再完成一次订单沟通。", listOf(
                q("“外卖配送”是？", listOf("consegna a domicilio", "ritiro del pacchetto", "carta di credito"), 0, "consegna a domicilio 指送货上门；ritiro 是自取。"),
                q("“我想预订一张四人桌”是？", listOf("Vorrei prenotare un tavolo per quattro.", "Ho prenotato quattro tavoli ieri.", "Sono un tavolo per quattro."), 0, "prenotare un tavolo per + 人数表示预订对应人数的餐桌。"),
                q("“自取；领取”是？", listOf("ritiro", "consegna", "prenotazione"), 0, "ritiro 表示自己取件或取餐；consegna 是配送，prenotazione 是预订。")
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
        lesson("b1_u3", "B1", 3, "计划、目标与假设", "说明未来计划并讨论可能情况",
            listOf("说明个人和工作目标", "讨论现实条件下的可能结果", "提出假设并解释原因"),
            "futuro semplice、periodo ipotetico della realtà、目的表达",
            listOf("obiettivo — 目标", "prevedere — 预料/计划", "possibilità — 可能性", "raggiungere — 达成", "impegno — 承诺/投入"),
            listOf("Il mio obiettivo è… — 我的目标是……", "Se avrò tempo, verrò. — 如果我有时间，我会来。", "Ho intenzione di… — 我打算……"),
            "请按 B1 教授计划、目标与现实假设。对比现在时和将来时在计划中的用法，讲解真实条件句，让我谈自己的目标并讨论不同可能结果。", listOf(
                q("“如果我有时间，我会来”是？", listOf("Se avrò tempo, verrò.", "Se tempo, sono venire.", "Quando tempo, venivo."), 0, "真实条件句可用 se + futuro 与 futuro 表达未来条件和结果。"),
                q("“目标”是？", listOf("obiettivo", "impegno", "possibilità"), 0, "obiettivo 表示目标。"),
                q("“我打算学习更多”是？", listOf("Ho intenzione di studiare di più.", "Sono intenzione studiare.", "Intendo di studio ieri."), 0, "avere intenzione di + 动词原形表示打算做某事。")
            )),
        lesson("b1_u4", "B1", 4, "媒体信息与事实核查", "概括新闻内容并区分事实和观点",
            listOf("概括一段新闻或通知", "转述他人说法", "区分事实、推测和个人评价"),
            "间接引语基础、si impersonale、报道动词和信息来源表达",
            listOf("notizia — 新闻", "fonte — 来源", "confermare — 确认", "secondo — 根据；按照", "sembrare — 似乎"),
            listOf("Secondo la fonte… — 根据该来源……", "È stato confermato che… — 已确认……", "L'articolo sostiene che… — 文章认为……"),
            "请按 B1 教授媒体信息与事实核查。用虚构的日常公告练习概括、转述和标注信息来源，提醒我区分已确认事实与推测，不把未经证实的内容当事实。", listOf(
                q("“根据这个来源”是？", listOf("Secondo questa fonte", "A causa questa fonte", "Sotto questa fonte"), 0, "secondo + 名词表示根据……。"),
                q("“确认”是？", listOf("confermare", "sembrare", "raggiungere"), 0, "confermare 表示确认。"),
                q("si impersonale 常用于？", listOf("泛指一般人或不特定主体", "只表示第一人称复数", "只表示过去时"), 0, "si impersonale 可表达一般性行为或观点。")
            )),
        lesson("b1_u5", "B1", 5, "人际沟通与表达感受", "描述人际关系、误会并进行得体沟通",
            listOf("表达赞同、疑虑和感受", "解释误会的原因", "提出澄清和解决办法"),
            "反身动词复习、间接引语基础、情绪与原因表达",
            listOf("rapporto — 关系", "malinteso — 误会", "chiarire — 澄清", "fidarsi — 信任", "reazione — 反应"),
            listOf("Non volevo dire questo. — 我不是这个意思。", "Forse c'è stato un malinteso. — 可能发生了误会。", "Vorrei chiarire una cosa. — 我想澄清一件事。"),
            "请按 B1 教授人际沟通与误会处理。用同事或朋友之间的原创对话练习解释意图、表达感受和澄清误会；让我用平和语气解决一个沟通问题。", listOf(
                q("“误会”是？", listOf("malinteso", "rapporto", "reazione"), 0, "malinteso 表示误会或误解。"),
                q("“我想澄清一件事”是？", listOf("Vorrei chiarire una cosa.", "Vorrei chiudere una cosa.", "Sono chiaro una cosa."), 0, "chiarire 表示澄清、说明清楚。"),
                q("“信任某人”是？", listOf("fidarsi di qualcuno", "dipendere qualcuno", "sembrare qualcuno"), 0, "fidarsi di 是“信任……”的固定结构。")
            )),
        lesson("b1_u6", "B1", 6, "学习方法与个人发展", "讨论学习经验、困难和改进策略",
            listOf("描述学习习惯和学习困难", "比较不同学习方法", "提出可执行的改进计划"),
            "比较级复习、目的表达、stare per 与 riuscire a",
            listOf("abitudine — 习惯", "miglioramento — 改进", "concentrarsi — 集中注意力", "riuscire — 能够做到", "obiettivo — 目标"),
            listOf("Faccio fatica a… — 我做……有困难。", "Mi sono reso/a conto che… — 我意识到……", "Per migliorare, cerco di… — 为了进步，我尽量……"),
            "请按 B1 教授学习方法与个人发展。比较听、说、读、写的练习方式，讲解 riuscire a、fare fatica a 和目的表达；让我制定一个现实的学习计划。", listOf(
                q("“我做听力有困难”是？", listOf("Faccio fatica ad ascoltare.", "Sono fatica ascoltare.", "Faccio difficile ascolto."), 0, "fare fatica a + 动词原形表示做某事有困难。"),
                q("“集中注意力”是？", listOf("concentrarsi", "chiarire", "fidarsi"), 0, "concentrarsi 表示集中注意力。"),
                q("riuscire a + 动词原形表示？", listOf("成功做到某事", "开始某事", "禁止某事"), 0, "riuscire a 表示有能力并成功做到某事。")
            )),
        lesson("b1_u7", "B1", 7, "环境、社区与公共生活", "讨论社区问题并提出实际建议",
            listOf("描述社区设施和公共问题", "说明环境影响", "提出可行的个人或社区行动"),
            "si impersonale 复习、义务表达、因果连接词",
            listOf("quartiere — 街区", "raccolta differenziata — 垃圾分类", "inquinamento — 污染", "risorsa — 资源", "partecipare — 参与"),
            listOf("Nel mio quartiere… — 在我居住的街区……", "Sarebbe utile… — ……会很有帮助。", "Dipende anche da noi. — 这也取决于我们自己。"),
            "请按 B1 教授环境与社区生活。围绕垃圾分类、公共交通和社区设施讨论问题及原因；让我提出两项具体且可执行的建议。", listOf(
                q("“污染”是？", listOf("inquinamento", "miglioramento", "malinteso"), 0, "inquinamento 表示污染。"),
                q("“参与”是？", listOf("partecipare", "prevedere", "ripetere"), 0, "partecipare 表示参与，常与 a 连用。"),
                q("“垃圾分类”是？", listOf("raccolta differenziata", "raccolta urgente", "risorsa pubblica"), 0, "raccolta differenziata 是垃圾分类回收。")
            )),
        lesson("b1_u8", "B1", 8, "文化活动与观点交流", "介绍文化体验并比较不同观点",
            listOf("介绍电影、展览和活动体验", "概括作品主题", "比较观点并给出理由"),
            "关系代词 che/cui、观点表达、过去时叙述复习",
            listOf("spettacolo — 演出", "mostra — 展览", "recensione — 评论；影评", "trama — 情节", "consigliare — 推荐"),
            listOf("Vale la pena di… — 值得……", "Mi ha colpito soprattutto… — 尤其让我印象深刻的是……", "Lo consiglierei a chi… — 我会把它推荐给……的人。"),
            "请按 B1 教授文化活动与观点交流。用原创电影或展览评论练习概括主题、表达感受和推荐理由；让我介绍一次文化体验并回应不同意见。", listOf(
                q("“展览”是？", listOf("mostra", "trama", "quartiere"), 0, "mostra 表示展览。"),
                q("“值得一看”可以说？", listOf("Vale la pena di vederlo.", "Costa la pena vedere.", "È pena di vedere."), 0, "valere la pena di + 动词原形表示值得做某事。"),
                q("“影评/评论”是？", listOf("recensione", "reazione", "risorsa"), 0, "recensione 可指书评、影评或产品评论。")
            )),
        lesson("b1_u9", "B1", 9, "顾客需求与忌口沟通", "偏好、过敏忌口与食材说明",
            listOf("询问并记录顾客偏好与忌口", "说明菜品食材并解释常见过敏原", "用委婉条件式提出建议与替代方案"),
            "imperfetto 与 passato prossimo 对比、piacere/gradire、礼貌请求与建议表达",
            listOf("allergia — 过敏", "intolleranza — 不耐受；忌口", "ingrediente — 食材；配料", "preferenza — 偏好；喜好", "consigliare — 建议；推荐"),
            listOf("Ha allergie o intolleranze? — 您有过敏或忌口吗？", "Vi consiglio il salmone, è molto fresco. — 我推荐三文鱼，很新鲜。", "Posso chiedere alla cucina di prepararlo senza glutine? — 我可以让厨房不放麸质吗？"),
            "请按 B1 教授顾客需求与忌口沟通。模拟点单时询问偏好、说明食材和过敏原，并提出替代菜品；讲解 imperfetto 与 passato prossimo 的分工以及条件式委婉建议；让我完成一轮照顾顾客忌口的服务对话。", listOf(
                q("“您有过敏或忌口吗？”是？", listOf("Ha allergie o intolleranze?", "Quanto costa il pesce?", "Dove abiti?"), 0, "allergia 是过敏，intolleranza 是食物不耐受；该句用于点单时主动询问。"),
                q("“食材；配料”是？", listOf("ingrediente", "preferenza", "rapporto"), 0, "ingrediente 指一道菜的食材或配料；preferenza 是偏好。"),
                q("委婉地说“我推荐三文鱼”应使用？", listOf("Vi consiglio il salmone.", "Io mangio il salmone.", "Il salmone è mio."), 0, "consigliare 表示推荐；vi 是礼貌复数宾语。")
            )),
        lesson("b1_u10", "B1", 10, "职场协作与任务跟进", "说明工作任务、跟进进度并协调同事分工",
            listOf("描述岗位职责与当前任务进展", "向同事请求信息、协助或反馈", "用条件式和连接词协调分工并确认下一步"),
            "condizionale presente、间接宾语代词、因果与顺序连接词、工作场景词汇",
            listOf("compito — 任务", "scrivania — 办公桌", "promemoria — 备忘；提醒事项", "feedback — 反馈", "relazione di lavoro — 工作汇报"),
            listOf("Potresti inviarmi il promemoria del progetto? — 你能把项目备忘发给我吗？", "Il mio compito è coordinare le consegne. — 我的任务是协调配送。", "Diamo priorità alle richieste urgenti. — 我们优先处理紧急请求。"),
            "请按 B1 教授职场协作与任务跟进。模拟同事之间交接任务、询问进度、请求反馈和安排分工，讲解条件式委婉请求、间接宾语代词以及先后顺序表达；让我复述一项任务并确认下一步责任人。", listOf(
                q("“任务”是？", listOf("compito", "scrivania", "promemoria"), 0, "compito 指任务或职责；scrivania 是办公桌，promemoria 是备忘。"),
                q("委婉地请求“你能把备忘发给我吗？”应使用？", listOf("Potresti inviarmi il promemoria?", "Mandami il promemoria subito!", "Il promemoria è mio ieri."), 0, "potresti 是 potere 的条件式，用于委婉请求；inviarmi 含间接宾语 mi。"),
                q("“工作汇报”是？", listOf("relazione di lavoro", "feedback", "scrivania"), 0, "relazione di lavoro 指工作汇报；feedback 是反馈。")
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
            )),
        lesson("b2_u3", "B2", 3, "行政事务与正式书面沟通", "理解通知、提交材料并撰写正式请求",
            listOf("理解正式通知中的要求", "说明材料和办理进度", "撰写礼貌、结构清晰的正式请求"),
            "正式语域、被动结构、条件式礼貌请求、因果与目的从句",
            listOf("documentazione — 文件材料", "allegare — 附上", "scadenza — 截止日期", "istanza — 正式申请", "procedura — 程序"),
            listOf("In allegato trasmetto… — 随函附上……", "La invito a… — 敬请您……", "In riferimento alla pratica… — 关于该申请……"),
            "请按 B2 教授行政事务与正式书面沟通。使用原创的办事通知和邮件范例，讲解正式称谓、附件、截止日期与礼貌请求；让我写一封简短正式邮件。", listOf(
                q("“截止日期”是？", listOf("scadenza", "documentazione", "procedura"), 0, "scadenza 表示期限或截止日期。"),
                q("正式邮件中“随函附上文件”可说？", listOf("In allegato trasmetto i documenti.", "I documenti sono allegro.", "Trasmetto allegato ieri."), 0, "in allegato 表示作为附件；trasmettere 是正式的发送/提交。"),
                q("“正式申请”是？", listOf("istanza", "fonte", "obiettivo"), 0, "istanza 是正式申请或请求。")
            )),
        lesson("b2_u4", "B2", 4, "复杂议题与平衡论证", "比较多方立场并提出有条件的结论",
            listOf("呈现不同立场及其依据", "使用让步和限制结构", "提出审慎、条件明确的结论"),
            "congiuntivo imperfetto、条件句进阶、让步与限定表达",
            listOf("prospettiva — 视角", "obiezione — 反对意见", "valutazione — 评估", "implicazione — 影响/含义", "equilibrato — 平衡的"),
            listOf("Pur riconoscendo che… — 尽管承认……", "Da questa prospettiva… — 从这个角度……", "A meno che non… — 除非……"),
            "请按 B2 教授复杂议题与平衡论证。使用原创议题展示如何陈述不同观点、回应反对意见并限定结论，解释虚拟式和让步结构，再让我完成一段有论据的讨论。", listOf(
                q("“尽管承认……”可用？", listOf("Pur riconoscendo che…", "A causa di…", "In seguito a…"), 0, "pur + gerundio 可用于让步表达。"),
                q("“反对意见”是？", listOf("obiezione", "prospettiva", "scadenza"), 0, "obiezione 表示反对意见。"),
                q("“除非……”常见表达是？", listOf("A meno che non…", "A titolo di…", "In termini di…"), 0, "a meno che non 引导例外条件，后接虚拟式。")
            )),
        lesson("b2_u5", "B2", 5, "专业沟通与项目协作", "汇报进展、处理分歧并协调工作",
            listOf("结构化汇报项目进展", "解释风险和资源限制", "协商责任分工与下一步"),
            "被动语态复习、正式条件句、名词化表达",
            listOf("avanzamento — 进展", "scadenziario — 时间节点表", "rispettare — 遵守；按时完成", "risorsa — 资源", "criticità — 关键问题"),
            listOf("Per quanto riguarda lo stato dei lavori… — 关于工作进展……", "Occorre tenere conto di… — 需要考虑……", "Propongo di rivedere le priorità. — 我建议重新审视优先级。"),
            "请按 B2 教授专业沟通与项目协作。模拟项目进度会议，练习汇报、风险说明、责任分工和有依据的建议；让我完成一段正式进度汇报。", listOf(
                q("“进展”是？", listOf("avanzamento", "obiezione", "trama"), 0, "avanzamento 表示进展或推进情况。"),
                q("“需要考虑时间限制”可以说？", listOf("Occorre tenere conto dei tempi.", "Occorre fare conto i tempi.", "I tempi sono tenere."), 0, "tenere conto di 表示考虑到。"),
                q("“关键问题/薄弱点”是？", listOf("criticità", "vantaggio", "mostra"), 0, "criticità 表示关键问题、风险点或困难。")
            )),
        lesson("b2_u6", "B2", 6, "谈判、妥协与冲突解决", "在利益不同的情况下寻找可接受方案",
            listOf("阐明各方立场和底线", "提出让步与替代方案", "总结协议条件并确认共识"),
            "条件式过去时、让步从句、协商语域",
            listOf("negoziato — 谈判", "concessione — 让步", "compromesso — 妥协", "vincolo — 约束", "controproposta — 反提案"),
            listOf("Siamo disposti a… — 我们愿意……", "A patto che… — 条件是……", "Potremmo trovare un compromesso. — 我们或许能找到折中方案。"),
            "请按 B2 教授谈判与冲突解决。使用原创服务协商或工作排班案例，练习表达底线、让步、提出替代方案并总结协议；让我完成一次双向协商。", listOf(
                q("“妥协方案”是？", listOf("compromesso", "conseguenza", "avanzamento"), 0, "compromesso 表示妥协或折中方案。"),
                q("“条件是……”可以说？", listOf("A patto che…", "A seguito di…", "In quanto tale…"), 0, "a patto che 引导条件从句，后接虚拟式。"),
                q("“反提案”是？", listOf("controproposta", "concessione", "vincolo"), 0, "controproposta 表示反提案或替代提议。")
            )),
        lesson("b2_u7", "B2", 7, "数字信息与批判性阅读", "评估网络信息、数据和论证的可靠性",
            listOf("区分论据、证据和结论", "识别夸大或误导性表述", "审慎引用数据和来源"),
            "间接引语进阶、假设语气、让步与限定表达",
            listOf("attendibilità — 可信度", "affermazione — 说法；主张", "evidenza — 证据", "dato — 数据", "fuorviante — 误导性的"),
            listOf("I dati non bastano a dimostrare che… — 这些数据不足以证明……", "La fonte non specifica… — 该来源没有明确说明……", "Occorre verificare se… — 有必要核实是否……"),
            "请按 B2 教授数字信息与批判性阅读。用原创的网页声明和数据摘要练习核对来源、证据和推论，识别相关性不等于因果关系；让我写出审慎的结论。", listOf(
                q("“可信度”是？", listOf("attendibilità", "affermazione", "concessione"), 0, "attendibilità 表示可信度或可靠性。"),
                q("“误导性的”是？", listOf("fuorviante", "equilibrato", "urgente"), 0, "fuorviante 表示容易造成错误理解的、误导性的。"),
                q("“证据”是？", listOf("evidenza", "conseguenza", "risorsa"), 0, "evidenza 表示证据或明显事实。")
            )),
        lesson("b2_u8", "B2", 8, "社会议题与多角度论述", "比较复杂议题中的不同立场并形成审慎结论",
            listOf("概括不同利益相关方的观点", "分析政策或社会选择的影响", "用限定语表达有条件的结论"),
            "congiuntivo 复习、虚拟条件句、限定与强调结构",
            listOf("interlocutore — 交谈对象；对话者", "parte interessata — 利益相关方", "ripercussione — 影响；后果", "preservare — 保护；维护", "disuguaglianza — 不平等"),
            listOf("Da una parte…, dall'altra… — 一方面……另一方面……", "Non si può escludere che… — 不能排除……", "La questione è più complessa di quanto sembri. — 问题比看起来更复杂。"),
            "请按 B2 教授社会议题与多角度论述。选取原创的城市生活或公共服务议题，分析不同群体的利益、可能影响和限制条件；让我提出平衡且有证据支持的结论。", listOf(
                q("“不平等”是？", listOf("disuguaglianza", "attendibilità", "concessione"), 0, "disuguaglianza 表示不平等。"),
                q("“保护、维护”是？", listOf("preservare", "rispettare", "ripetere"), 0, "preservare 表示保护、保存或维护。"),
                q("“不能排除……”可以说？", listOf("Non si può escludere che…", "Non si può allegare che…", "Non si può partire che…"), 0, "escludere 表示排除；该结构常用于审慎表达可能性。")
            )),
        lesson("b2_u9", "B2", 9, "运营协调与正式服务协商", "预订、容量、排班与正式投诉处理",
            listOf("正式说明预订、座位容量与排班安排", "协调服务分工并回应正式投诉", "使用虚拟式、条件式和正式语域提出条件与共识"),
            "congiuntivo presente、condizionale presente、正式被动/无人称表达、协商条件句",
            listOf("prenotazione — 预订", "coordinare — 协调；统筹", "capienza — 容纳人数；容量", "reclamo — 正式投诉", "accordo — 协议；一致"),
            listOf("Abbiamo una prenotazione a nome… — 我们有一个……名字的预订。", "Siamo disposti a… — 我们愿意……", "A patto che… — 条件是……"),
            "请按 B2 教授餐饮运营协调与正式服务协商。模拟预订确认、座位容量核对、排班分工和正式投诉回应，讲解虚拟式在条件从句中的用法、条件式委婉让步以及正式称谓；让我完成一段结构清晰的正式协商对话。", listOf(
                q("“协调；统筹”是？", listOf("coordinare", "raggiungere", "chiarire"), 0, "coordinare 表示协调多方安排；raggiungere 是达成，chiarire 是澄清。"),
                q("“容纳人数；容量”是？", listOf("capienza", "criticità", "mostra"), 0, "capienza 指场所可容纳的人数或容量；criticità 是关键问题。"),
                q("引导协商条件、后接虚拟式的表达是？", listOf("A patto che…", "A causa di…", "In seguito a…"), 0, "a patto che 引导条件从句，后接 congiuntivo；其余两项表示原因或随后。")
            )),
        lesson("b2_u10", "B2", 10, "服务方案评估与正式协商", "评估服务方案、权衡条件并达成书面共识",
            listOf("比较不同服务方案的成本、风险与可行性", "用正式语域提出条件、限制和备选方案", "总结协商要点并确认责任与时间节点"),
            "congiuntivo presente、condizionale passato、正式被动/无人称表达、条件与让步从句",
            listOf("preventivo — 报价单；预算方案", "fattibilità — 可行性", "vincolo contrattuale — 合同约束", "clausola — 条款", "verbale d'accordo — 会议纪要；协议记录"),
            listOf("Alla luce del preventivo, valutiamo la fattibilità del servizio. — 参照报价单，我们评估服务可行性。", "A condizione che venga rispettata la scadenza, possiamo procedere. — 只要按期完成，我们可以推进。", "Il verbale d'accordo riepiloga compiti e tempi. — 协议纪要汇总任务与时间节点。"),
            "请按 B2 教授服务方案评估与正式协商。使用原创的服务采购或排班案例，练习比较方案利弊、提出合同条件与备选条款，并以纪要形式总结共识；讲解虚拟式在条件从句中的用法、条件式过去时和正式衔接表达；让我完成一段结构清晰的正式协商陈述。", listOf(
                q("“报价单；预算方案”是？", listOf("preventivo", "clausola", "verbale d'accordo"), 0, "preventivo 指报价或预算方案；clausola 是条款，verbale d'accordo 是协议纪要。"),
                q("“可行性”是？", listOf("fattibilità", "priorità", "consegna"), 0, "fattibilità 表示方案可行与否；priorità 是优先事项。"),
                q("“合同约束”是？", listOf("vincolo contrattuale", "feedback di progetto", "promemoria di lavoro"), 0, "vincolo contrattuale 指合同上的约束条件；其余两项属于工作沟通词汇。")
            ))
    )

    /** Count only the mastered prefix; later lessons cannot count past a missing prerequisite. */
    fun masteredPrefixLength(progress: Map<String, ItalianCourseProgress>): Int =
        lessons.takeWhile { progress[it.id]?.mastered == true }.size

    fun hasConsistentMasteryProgress(progress: Map<String, ItalianCourseProgress>): Boolean =
        masteredPrefixLength(progress) == lessons.count { progress[it.id]?.mastered == true }

    fun progressPercent(progress: Map<String, ItalianCourseProgress>): Int {
        if (lessons.isEmpty()) return 0
        return (masteredPrefixLength(progress) * 100) / lessons.size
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
