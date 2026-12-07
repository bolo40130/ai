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
    fun acceptsOnlyTheExactPartialRangeForTheCurrentResumeOffset() {
        val total = 116_204_861L
        val offset = 1_048_576L
        assertEquals(
            offset,
            OfflineAsrModelManager.resolveArchiveResumeOffset(
                offset,
                java.net.HttpURLConnection.HTTP_PARTIAL,
                "bytes $offset-${total - 1}/$total",
                total
            )
        )
    }

    @Test
    fun restartsFromZeroWhenServerIgnoresRangeAndReturnsOk() {
        assertEquals(
            0L,
            OfflineAsrModelManager.resolveArchiveResumeOffset(
                1_048_576L,
                java.net.HttpURLConnection.HTTP_OK,
                null,
                116_204_861L
            )
        )
    }

    @Test
    fun rejectsPartialResponsesWithWrongStartEndOrTotal() {
        val total = 116_204_861L
        val offset = 1_048_576L
        listOf(
            "bytes 0-${total - 1}/$total",
            "bytes $offset-${total - 2}/$total",
            "bytes $offset-${total - 1}/${total + 1}"
        ).forEach { header ->
            assertThrows(IllegalArgumentException::class.java) {
                OfflineAsrModelManager.resolveArchiveResumeOffset(
                    offset,
                    java.net.HttpURLConnection.HTTP_PARTIAL,
                    header,
                    total
                )
            }
        }
    }

    @Test
    fun rejectsPartialResponseWhenStartingFromZeroAndReturnsNullForOtherHttpStatuses() {
        assertNull(
            OfflineAsrModelManager.resolveArchiveResumeOffset(
                0L,
                java.net.HttpURLConnection.HTTP_PARTIAL,
                "bytes 0-99/116204861",
                116_204_861L
            )
        )
        assertNull(
            OfflineAsrModelManager.resolveArchiveResumeOffset(
                1_048_576L,
                java.net.HttpURLConnection.HTTP_NOT_FOUND,
                null,
                116_204_861L
            )
        )
    }

    @Test
    fun rejectsInvalidArchiveOffsets() {
        assertThrows(IllegalArgumentException::class.java) {
            OfflineAsrModelManager.resolveArchiveResumeOffset(
                116_204_861L,
                java.net.HttpURLConnection.HTTP_OK,
                null,
                116_204_861L
            )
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
    fun acceptsFilenameFirstAndBsdChecksumManifestFormats() {
        val archive = OfflineAsrModelManager.ARCHIVE_NAME
        val archiveSha = "c".repeat(64)
        assertEquals(
            archiveSha,
            OfflineAsrModelManager.parseExpectedSha256(
                "$archive $archiveSha\\n",
                archive
            )
        )
        assertEquals(
            archiveSha,
            OfflineAsrModelManager.parseExpectedSha256(
                "SHA256 ($archive) = $archiveSha\\n",
                archive
            )
        )
        assertEquals(
            archiveSha,
            OfflineAsrModelManager.parseExpectedSha256(
                "$archiveSha  ./models/$archive\\n",
                archive
            )
        )
    }

    @Test
    fun doesNotMatchLongerFilenameWithTheSamePrefix() {
        val archive = OfflineAsrModelManager.ARCHIVE_NAME
        val manifest = "d".repeat(64) + "  $archive.sha256\\n"
        assertThrows(IllegalStateException::class.java) {
            OfflineAsrModelManager.parseExpectedSha256(manifest, archive)
        }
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
