package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OfflineAsrReleaseDigestTest {
    private val digest = "2b6f5ae42c26155cddb4d588da61b70140d93f4047470e2be5eab54b0eee8a1f"

    @Test
    fun resolvesDigestFromExactChecksumAsset() {
        assertEquals(
            digest,
            OfflineAsrModelManager.parseManifestAssetDigest(
                listOf(
                    "model.tar.bz2" to "sha256:" + "a".repeat(64),
                    "checksum.txt" to "sha256:$digest"
                )
            )
        )
    }

    @Test
    fun rejectsMissingOrMalformedDigest() {
        assertThrows(IllegalStateException::class.java) {
            OfflineAsrModelManager.parseManifestAssetDigest(
                listOf("checksum.txt" to "sha1:$digest")
            )
        }
    }

    @Test
    fun rejectsAmbiguousChecksumAssets() {
        assertThrows(IllegalStateException::class.java) {
            OfflineAsrModelManager.parseManifestAssetDigest(
                listOf(
                    "checksum.txt" to "sha256:$digest",
                    "checksum.txt" to "sha256:" + "a".repeat(64)
                )
            )
        }
    }
}
