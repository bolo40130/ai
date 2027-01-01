package com.personalassistant.ai

/**
 * Local, original practice exercises attached to the v1.1.3 course lessons.
 *
 * Exercises are additive to [ItalianCurriculumLesson.questions]; the legacy
 * multiple-choice quiz and its persisted mistake records keep working exactly
 * as before. Answers and sentences here are original Italian for daily life,
 * restaurant service, shopping/transport and workplace communication; no
 * third-party subtitles, audio or textbook text is reused.
 */
object ItalianLessonExerciseCatalog {

    val exercises: List<ItalianLessonExercise> = buildList {
        // a1_u10 — 周末购物与日常出行（日常 + 购物出行）
        add(blank(
            id = "a1_u10_ex1", lessonId = "a1_u10",
            prompt = "Completa la frase: “Questa ____ è di lana e mi sta bene.” (针织衫)",
            answer = "maglia", accepted = listOf("maglia"),
            explanation = "maglia 指针织衫；scarpa 是鞋，portafoglio 是钱包。",
            hint = "以 m 开头，指上衣。"
        ))
        add(blank(
            id = "a1_u10_ex2", lessonId = "a1_u10",
            prompt = "Completa la frase: “Prendo l'autobus per il ____.” (市中心)",
            answer = "centro", accepted = listOf("centro"),
            explanation = "centro 最常见的语境是“市中心、中心区域”；题干 per il centro 表示乘公交前往市中心这一目的地。表示“去市中心”的常用习语是 andare in centro（in + il centro 缩合为 in centro），例如 Vado in centro。al centro（a + il centro）可表示“在/到某个中心（区域或设施）”，如 al centro commerciale（在购物中心）、al centro della città（在市中心）；它也能指城市中心区域，并非只用于具体建筑设施，但“去市中心”最常用的搭配仍是 andare in centro。",
            hint = "以 c 开头。"
        ))
        add(transform(
            id = "a1_u10_ex3", lessonId = "a1_u10",
            prompt = "Coniuga il verbo al presente: “Io ____ (camminare) verso la stazione.”",
            answer = "cammino", accepted = listOf("cammino"),
            explanation = "camminare 的第一人称单数现在时为 cammino。",
            hint = "规则 -are 动词，词尾 -o。"
        ))

        // a2_u10 — 餐厅预订与外卖安排（餐厅服务）
        add(blank(
            id = "a2_u10_ex1", lessonId = "a2_u10",
            prompt = "Completa la frase: “Vorrei un ____ per quattro persone.” (四人桌；预订用桌)",
            answer = "tavolo", accepted = listOf("tavolo"),
            explanation = "tavolo per quattro 指四人桌；prenotare un tavolo 即预订餐桌。",
            hint = "桌子。"
        ))
        add(blank(
            id = "a2_u10_ex2", lessonId = "a2_u10",
            prompt = "Completa la frase: “La ____ a domicilio impiega mezz'ora.” (外卖配送)",
            answer = "consegna", accepted = listOf("consegna"),
            explanation = "consegna a domicilio 指送货上门、外卖配送。",
            hint = "consegnare 的名词形式。"
        ))
        add(transform(
            id = "a2_u10_ex3", lessonId = "a2_u10",
            prompt = "Trasforma al passato prossimo: “Io ____ (prenotare) un tavolo per stasera.”",
            // prenotare uses avere. With no preceding direct-object pronoun the
            // past participle is invariable (ho prenotato). It agrees with a
            // preceding direct-object pronoun (e.g. la prenotazione? L'ho
            // prenotata). essere auxiliary agreement is illustrated with
            // arrivare/partire (sono arrivata/sono partita), since prenotare
            // does not take essere. "ho prenotata" without a pronoun is wrong.
            answer = "ho prenotato", accepted = listOf("ho prenotato"),
            explanation = "prenotare 用 avere 作助动词；没有前置直接宾语代词时，过去分词不随主语性数变化，正确形式为 ho prenotato，因此无代词的 ho prenotata 是错误的。例外：当前置直接宾语代词时，过去分词要与该代词性数配合，例如指代阴性的 la prenotazione 可说 L'ho prenotata。若句子改用 essere 作助动词，过去分词才通常与主语配合，例如 Sono arrivata（我（女）到了）、Sono partita（我（女）出发了）；注意 prenotare 本身用 avere，不能用 essere 形式表示“我预订了”。",
            hint = "助动词 avere + 过去分词。"
        ))

        // b1_u10 — 职场协作与任务跟进（工作沟通）
        add(blank(
            id = "b1_u10_ex1", lessonId = "b1_u10",
            prompt = "Completa la frase: “Il mio ____ è coordinare le consegne del progetto.” (任务；职责)",
            answer = "compito", accepted = listOf("compito"),
            explanation = "compito 指交办的任务或职责；incarico 近义，本课核心词为 compito。",
            hint = "以 c 开头。"
        ))
        add(blank(
            id = "b1_u10_ex2", lessonId = "b1_u10",
            prompt = "Completa la frase: “Scrivo un ____ per non dimenticare la riunione.” (备忘；提醒事项)",
            answer = "promemoria", accepted = listOf("promemoria"),
            explanation = "promemoria 指备忘或提醒事项，单复数同形。",
            hint = "借自拉丁语的复合名词。"
        ))
        add(transform(
            id = "b1_u10_ex3", lessonId = "b1_u10",
            prompt = "Coniuga al condizionale presente: “Tu ____ (potere) inviarmi il promemoria?”",
            answer = "potresti", accepted = listOf("potresti"),
            explanation = "potere 的条件式第二人称单数为 potresti，用于委婉请求。",
            hint = "条件式 -resti 词尾。"
        ))

        // b2_u10 — 服务方案评估与正式协商（工作沟通 + 正式协商）
        add(blank(
            id = "b2_u10_ex1", lessonId = "b2_u10",
            prompt = "Completa la frase: “Il ____ del servizio include materiali e manodopera.” (报价单；预算方案)",
            answer = "preventivo", accepted = listOf("preventivo"),
            explanation = "preventivo 指报价单或预算方案；fattibilità 是可行性。",
            hint = "商业报价文件。"
        ))
        add(blank(
            id = "b2_u10_ex2", lessonId = "b2_u10",
            prompt = "Completa la frase: “La ____ descrive le condizioni di recesso del contratto.” (条款)",
            answer = "clausola", accepted = listOf("clausola"),
            explanation = "clausola 指合同条款；vincolo contrattuale 是合同约束。",
            hint = "法律文件中的单一条款。"
        ))
        add(orderSentence(
            id = "b2_u10_ex3", lessonId = "b2_u10",
            prompt = "Metti in ordine le parole per formare la frase: del servizio / valutiamo / la fattibilità",
            segments = listOf("valutiamo", "la fattibilità", "del servizio"),
            answer = "valutiamo la fattibilità del servizio",
            explanation = "del servizio 是 di + il servizio 的缩合形式，作修饰名词 fattibilità 的限定/所属补语（第二格），表示“该服务的可行性”；整句意为“我们评估该服务的可行性”，并非简单的“动词+直接宾语+定语”。"
        ))
    }

    fun forLesson(lessonId: String): List<ItalianLessonExercise> =
        exercises.filter { it.lessonId == lessonId }

    private fun blank(
        id: String, lessonId: String, prompt: String, answer: String,
        accepted: List<String>, explanation: String, hint: String = ""
    ) = ItalianLessonExercise(
        id = id, lessonId = lessonId, kind = ExerciseKind.FILL_BLANK,
        prompt = prompt, answer = answer, acceptedAnswers = accepted,
        explanation = explanation, hint = hint
    )

    private fun transform(
        id: String, lessonId: String, prompt: String, answer: String,
        accepted: List<String>, explanation: String, hint: String = ""
    ) = ItalianLessonExercise(
        id = id, lessonId = lessonId, kind = ExerciseKind.TRANSFORM,
        prompt = prompt, answer = answer, acceptedAnswers = accepted,
        explanation = explanation, hint = hint
    )

    private fun orderSentence(
        id: String, lessonId: String, prompt: String, segments: List<String>,
        answer: String, explanation: String
    ) = ItalianLessonExercise(
        id = id, lessonId = lessonId, kind = ExerciseKind.ORDER_SENTENCE,
        prompt = prompt, answer = answer, acceptedAnswers = listOf(answer),
        explanation = explanation, segments = segments
    )
}
