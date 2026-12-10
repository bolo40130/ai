package com.personalassistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VocabularyCatalogMigrationPolicyTest {
    @Test
    fun recognizesExactLegacyDefinitionsForSplitCatalogCards() {
        assertTrue(
            VocabularyCatalogMigrationPolicy.matches(
                "cefr_A1_tempo", "tempo", "时间；天气", "tempo"
            )
        )
        assertTrue(
            VocabularyCatalogMigrationPolicy.matches(
                "cefr_A1_prendere", "prendere", "拿；乘坐；点（餐）", "prendere"
            )
        )
        assertTrue(
            VocabularyCatalogMigrationPolicy.matches(
                "cefr_B1_disponibilit_", "disponibilità", "可用性；意愿", "disponibilità"
            )
        )
    }

    @Test
    fun doesNotMigrateUserEditedOrUnrecognizedDefinitions() {
        assertFalse(
            VocabularyCatalogMigrationPolicy.matches(
                "cefr_A1_tempo", "tempo", "时间", "tempo"
            )
        )
        assertFalse(
            VocabularyCatalogMigrationPolicy.matches(
                "cefr_A1_tempo", "tempo", "我自己的解释", "tempo"
            )
        )
        assertFalse(
            VocabularyCatalogMigrationPolicy.matches(
                "custom_card", "tempo", "时间；天气", "tempo"
            )
        )
        assertFalse(
            VocabularyCatalogMigrationPolicy.matches(
                "cefr_A1_tempo", "meteo", "时间；天气", "tempo"
            )
        )
    }
}
