package com.personalassistant.ai

/**
 * Recognizes only exact legacy catalog definitions that were intentionally split
 * into separate sense cards. Learner-edited meanings must not be overwritten.
 */
internal object VocabularyCatalogMigrationPolicy {
    private val legacyCombinedMeanings = mapOf(
        "cefr_A1_tempo" to "时间；天气",
        "cefr_A1_cucina" to "厨房；烹饪",
        "cefr_A1_macchina" to "汽车；机器",
        "cefr_A1_paese" to "国家；城镇",
        "cefr_A2_ricetta" to "处方；食谱",
        "cefr_A2_binario" to "站台；轨道",
        "cefr_A2_ricordare" to "记得；提醒",
        "cefr_A1_piatto" to "盘子；菜肴",
        "cefr_A2_resto" to "找零；剩余",
        "cefr_A2_consegna" to "交付；截止时间",
        "cefr_A2_visita" to "访问；就诊",
        "cefr_A2_mancare" to "缺少；想念",
        "cefr_B2_sostenere" to "支持；主张",
        "cefr_B2_riconoscere" to "承认；认出",
        "cefr_B2_prevedere" to "预见；预计；规定",
        "cefr_A2_provare" to "尝试；试穿",
        "cefr_B1_esperienza" to "经历；经验",
        "cefr_B1_raggiungere" to "到达；实现",
        "cefr_A1_perch_" to "因为；为什么",
        "cefr_A1_prendere" to "拿；乘坐；点（餐）",
        "cefr_A2_servire" to "需要；服务",
        "cefr_B1_comune" to "常见的；共同的",
        "cefr_B2_assumere" to "承担；采取；假定",
        "cefr_A2_disponibile" to "有空的；可用的",
        "cefr_A2_libero" to "有空的；自由的",
        "cefr_B1_condizione" to "条件；状况",
        "cefr_B1_disponibilit_" to "可用性；意愿",
        "cefr_B1_confronto" to "比较；讨论",
        "cefr_B1_occasione" to "机会；场合",
        "cefr_B1_ragione" to "理由；道理"
    )

    fun matches(
        entryId: String,
        currentItalian: String,
        currentChinese: String,
        catalogItalian: String
    ): Boolean {
        val legacyChinese = legacyCombinedMeanings[entryId] ?: return false
        return currentItalian == catalogItalian && currentChinese == legacyChinese
    }
}
