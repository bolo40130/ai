package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAssetManifestTest {
    @Test
    fun zonosAssetsShareOneImmutableSourceRevision() {
        val revision = TtsModelStore.SOURCE_REVISION

        assertTrue(TtsModelStore.backbone.url.contains("/resolve/$revision/"))
        assertTrue(TtsModelStore.decoder.url.contains("/resolve/$revision/"))
        assertEquals(663_150_624L, TtsModelStore.backbone.bytes)
        assertEquals(452_325_440L, TtsModelStore.decoder.bytes)
        assertEquals(
            "66fceb6d73a8c30bde80249e4112bb308380ab7f3384fa11c8e4048115e4ceec",
            TtsModelStore.backbone.sha256
        )
        assertEquals(
            "834e5b70b88294afc3c702a478487e0664dcc6b574c16fc6167d72444aabeafd",
            TtsModelStore.decoder.sha256
        )
    }
}
