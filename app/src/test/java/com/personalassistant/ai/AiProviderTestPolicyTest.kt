package com.personalassistant.ai
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class AiProviderTestPolicyTest {
    @Test fun cloudSuiteMatchesFrozenAiT01ToT04Cases(){assertEquals(listOf("AI-T01","AI-T02","AI-T03","AI-T04"),AiProviderTestPolicy.cloudCases.map{it.id})}
    @Test fun offlineCaseIsAiT05AndSeparateFromCloudSuite(){assertEquals("AI-T05",AiProviderTestPolicy.offlineCase.id);assertFalse(AiProviderTestPolicy.cloudCases.any{it.id=="AI-T05"})}
    @Test fun translationRequiresAllThreeMeaningGroups(){assertTrue(AiProviderTestPolicy.evaluate("AI-T01","我想预订一张两位的桌子，时间是晚上七点。").passed);assertFalse(AiProviderTestPolicy.evaluate("AI-T01","我想预订一张桌子。").passed)}
    @Test fun grammarRequiresBothTensesAndUsageContrast(){assertTrue(AiProviderTestPolicy.evaluate("AI-T02","Passato prossimo（复合过去时）表示已完成的动作；imperfetto（未完成过去时）常描述过去习惯或背景。").passed)}
    @Test fun correctionRequiresCorrectVerbAndDestination(){assertTrue(AiProviderTestPolicy.evaluate("AI-T03","正确说法：Ieri sono andato al supermercato.").passed);assertFalse(AiProviderTestPolicy.evaluate("AI-T03","Ieri io andare supermercato.").passed)}
    @Test fun contextRequiresPlaceAndCompanion(){assertTrue(AiProviderTestPolicy.evaluate("AI-T04","Luca 明天去 Firenze，和他的 sorella 一起。").passed);assertFalse(AiProviderTestPolicy.evaluate("AI-T04","Luca 明天去 Firenze。").passed)}
    @Test fun offlineRequiresMeaningAndOrderPhrase(){assertTrue(AiProviderTestPolicy.evaluate("AI-T05","Buongiorno 是早上好；vorrei un caffè 表示我想要一杯咖啡。点单可以说：Vorrei un caffè, per favore.").passed);assertFalse(AiProviderTestPolicy.evaluate("AI-T05","Buongiorno!").passed)}
}
