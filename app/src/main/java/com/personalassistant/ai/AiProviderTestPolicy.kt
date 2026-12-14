package com.personalassistant.ai

/** Frozen synthetic prompts and conservative answer checks for AI-T01..AI-T05. */
internal data class AiProviderTestCase(val id:String,val title:String,val prompt:String,val requiredMarkerGroups:List<List<String>>)
internal data class AiProviderTestEvaluation(val passed:Boolean,val matchedGroups:Int,val requiredGroups:Int,val reason:String)
internal object AiProviderTestPolicy {
    val cloudCases=listOf(
        AiProviderTestCase("AI-T01","固定用例：翻译","请把意大利语句子“Vorrei prenotare un tavolo per due persone alle sette.”自然地翻译成中文。必须保留预订、人数和时间三个信息，不要只逐词直译。",
            listOf(listOf("预订","订位","订桌","预约"),listOf("两位","两个人","两人","二人"),listOf("七点","19点","晚上七点"))),
        AiProviderTestCase("AI-T02","固定用例：语法解释","请用中文解释意大利语 passato prossimo 和 imperfetto 的核心区别，并用“ieri”分别造一个简短例句。不要只翻译术语。",
            listOf(listOf("passato prossimo","复合过去时","近过去时"),listOf("imperfetto","未完成过去时","过去未完成时"),listOf("习惯","背景","持续","一次完成","完成的动作"))),
        AiProviderTestCase("AI-T03","固定用例：纠错","学习者写了意大利语句子：“Io andare al supermercato ieri.” 请保留原意，给出自然正确的意大利语版本，并用中文简要指出关键错误。",
            listOf(listOf("sono andato","sono andata"),listOf("al supermercato"))),
        AiProviderTestCase("AI-T04","固定用例：上下文保持","请记住这段本轮上下文：Mi chiamo Luca. Vivo a Bologna. Domani visiterò Firenze con mia sorella. 现在只用中文回答：Luca 明天要去哪里？和谁一起去？",
            listOf(listOf("firenze","佛罗伦萨"),listOf("sorella","姐妹","姐姐","妹妹")))
    )
    val offlineCase=AiProviderTestCase("AI-T05","固定用例：离线回答","请用中文解释意大利语短语“Buongiorno, vorrei un caffè”的意思，并给出一个简短的餐厅点单例句。",
        listOf(listOf("咖啡"),listOf("早上好","上午好","早安","你好"),listOf("想要","想喝","请给我","我想要")))
    fun evaluate(caseId:String,response:String):AiProviderTestEvaluation {
        val testCase=(cloudCases+offlineCase).firstOrNull{it.id==caseId}
            ?:return AiProviderTestEvaluation(false,0,0,"未知的 AI 固定用例。")
        val normalized=response.lowercase(java.util.Locale.ROOT).replace('\u3000',' ').replace(Regex("\\s+")," ").trim()
        if(normalized.length<12)return AiProviderTestEvaluation(false,0,testCase.requiredMarkerGroups.size,"模型回复过短，无法验证固定用例要求。")
        val matched=testCase.requiredMarkerGroups.count{group->group.any{marker->normalized.contains(marker.lowercase(java.util.Locale.ROOT))}}
        val passed=matched==testCase.requiredMarkerGroups.size
        val reason=if(passed)"回复包含该固定用例要求的全部关键内容（"+matched+"/"+testCase.requiredMarkerGroups.size+"）。"
            else "回复未覆盖全部关键内容（"+matched+"/"+testCase.requiredMarkerGroups.size+"）；这不是主观教学质量评分。"
        return AiProviderTestEvaluation(passed,matched,testCase.requiredMarkerGroups.size,reason)
    }
}
