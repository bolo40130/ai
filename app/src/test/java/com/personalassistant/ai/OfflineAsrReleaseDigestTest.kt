package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class OfflineAsrReleaseDigestTest {
    @Test
    fun parsesExactArchiveFilenameFromManifest() {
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
    fun parsesExactContentRangeForResumedArchive() {
        assertEquals(
            ParsedContentRange(start = 1024L, endInclusive = 4095L, total = 4096L),
            OfflineAsrModelManager.parseContentRange("bytes 1024-4095/4096")
        )
    }

    @Test
    fun rejectsMalformedOrInconsistentContentRanges() {
        listOf(
            null,
            "",
            "bytes */4096",
            "bytes 0-4096/4096",
            "bytes 10-9/4096",
            "bytes 0-10/*",
            "bytes 0-10/10",
            "bytes 0-10/4096 extra"
        ).forEach { header ->
            assertNull(OfflineAsrModelManager.parseContentRange(header))
        }
    }
}
