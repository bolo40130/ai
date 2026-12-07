package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun parsesExactValidContentRangeForResumedArchive() {
        val range = OfflineAsrModelManager.parseContentRange("bytes 1048576-116204860/116204861")
        assertEquals(1_048_576L, range?.start)
        assertEquals(116_204_860L, range?.endInclusive)
        assertEquals(116_204_861L, range?.total)
    }

    @Test
    fun rejectsMissingMalformedAndImpossibleContentRanges() {
        listOf(
            null,
            "",
            "bytes */116204861",
            "bytes 0-99/*",
            "bytes 100-99/1000",
            "bytes 0-1000/1000",
            "bytes -1-99/1000",
            "bytes 0-99/not-a-number",
            "items 0-99/1000"
        ).forEach { header ->
            assertNull("Should reject Content-Range: $header", OfflineAsrModelManager.parseContentRange(header))
        }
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
    fun parsesOnlyTheExactArchiveFilenameFromManifest() {
        val archiveSha = "a".repeat(64)
        assertEquals(
            archiveSha,
            OfflineAsrModelManager.parseExpectedSha256(
                "$archiveSha  sherpa-onnx-whisper-tiny.tar.bz2\n",
                OfflineAsrModelManager.ARCHIVE_NAME
            )
        )
    }

    @Test
    fun rejectsDuplicateArchiveEntriesInManifest() {
        val manifest = "a".repeat(64) + "  " + OfflineAsrModelManager.ARCHIVE_NAME + "\n" +
            "b".repeat(64) + "  " + OfflineAsrModelManager.ARCHIVE_NAME
        assertThrows(IllegalStateException::class.java) {
            OfflineAsrModelManager.parseExpectedSha256(manifest, OfflineAsrModelManager.ARCHIVE_NAME)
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
