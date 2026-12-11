package com.personalassistant.ai

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineWhisperEngineTest {
    @Test
    fun recognitionModesKeepLanguageHintsIndependent() {
        assertEquals("zh,it", SpeechRecognitionMode.AUTO_MIXED.languageHint)
        assertEquals("zh", SpeechRecognitionMode.CHINESE.languageHint)
        assertEquals("it", SpeechRecognitionMode.ITALIAN.languageHint)
    }

    @Test
    fun modelCatalogRejectsMissingDirectory() {
        val missing = File(System.getProperty("java.io.tmpdir"), "missing-whisper-model-dir")
        assertThrows(IllegalArgumentException::class.java) {
            WhisperModelFiles.fromDirectory(missing)
        }
    }

    @Test
    fun modelCatalogRejectsPartialModel() {
        val directory = Files.createTempDirectory("whisper-partial-").toFile()
        try {
            File(directory, OfflineAsrModelManager.ENCODER_NAME).writeBytes(byteArrayOf(1))
            assertThrows(IllegalArgumentException::class.java) {
                WhisperModelFiles.fromDirectory(directory)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun modelCatalogAcceptsCompleteModelFiles() {
        val directory = Files.createTempDirectory("whisper-complete-").toFile()
        try {
            listOf(
                OfflineAsrModelManager.ENCODER_NAME,
                OfflineAsrModelManager.DECODER_NAME,
                OfflineAsrModelManager.TOKENS_NAME
            ).forEach { File(directory, it).writeBytes(byteArrayOf(1, 2, 3)) }
            assertEquals(directory, WhisperModelFiles.fromDirectory(directory).directory)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun releaseMetadataParserUsesCurrentAssetDigestSizeAndDownloadUrl() {
        val manifestSha = "a".repeat(64)
        val unrelatedSha = "c".repeat(64)
        val json = """{
            "tag_name":"asr-models",
            "assets":[
                {
                    "name":"checksum.txt",
                    "state":"uploaded",
                    "size":69806,
                    "digest":"sha256:$manifestSha",
                    "browser_download_url":"https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/checksum.txt"
                },
                {
                    "name":"${OfflineAsrModelManager.ARCHIVE_NAME}",
                    "state":"uploaded",
                    "size":123456789,
                    "digest":null,
                    "browser_download_url":"https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/${OfflineAsrModelManager.ARCHIVE_NAME}"
                },
                {
                    "name":"unrelated-model.tar.bz2",
                    "state":"uploaded",
                    "size":10,
                    "digest":"sha256:$unrelatedSha",
                    "browser_download_url":"https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/other.tar.bz2"
                }
            ]
        }""".trimIndent()

        val assets = OfflineAsrModelManager.parseReleaseAssets(json)

        assertEquals(2, assets.size)
        val manifest = assets.single { it.name == OfflineAsrModelManager.CHECKSUM_ASSET_NAME }
        val archive = assets.single { it.name == OfflineAsrModelManager.ARCHIVE_NAME }
        assertEquals(manifestSha, manifest.sha256)
        assertEquals(69_806L, manifest.sizeBytes)
        assertEquals(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/checksum.txt",
            manifest.downloadUrl
        )
        assertEquals("", archive.sha256)
        assertEquals(123_456_789L, archive.sizeBytes)
        assertTrue(archive.downloadUrl.endsWith(OfflineAsrModelManager.ARCHIVE_NAME))
    }

    @Test
    fun releaseMetadataParserRejectsMissingDuplicateOrUnexpectedReleaseAssets() {
        val digest = "d".repeat(64)
        val checksum = """{"name":"checksum.txt","state":"uploaded","size":10,"digest":"sha256:$digest","browser_download_url":"https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/checksum.txt"}"""
        val archive = """{"name":"${OfflineAsrModelManager.ARCHIVE_NAME}","state":"uploaded","size":20,"digest":"sha256:$digest","browser_download_url":"https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/${OfflineAsrModelManager.ARCHIVE_NAME}"}"""
        val validPrefix = """{"tag_name":"asr-models","assets":["""
        assertThrows(IllegalArgumentException::class.java) {
            OfflineAsrModelManager.parseReleaseAssets(validPrefix + checksum + "]}")
        }
        assertThrows(IllegalArgumentException::class.java) {
            OfflineAsrModelManager.parseReleaseAssets(validPrefix + checksum + "," + archive + "," + archive + "]}")
        }
        assertThrows(IllegalArgumentException::class.java) {
            OfflineAsrModelManager.parseReleaseAssets("""{"tag_name":"other-tag","assets":[$checksum,$archive]}""")
        }
    }

    @Test
    fun checksumParserRequiresMatchingFileAndDigest() {
        val manifest = "abc".padEnd(64, '0') + "  other.tar.bz2\n" +
            "c".padEnd(64, '1') + "  sherpa-onnx-whisper-tiny.tar.bz2"
        assertEquals("c".padEnd(64, '1'), OfflineAsrModelManager.parseExpectedSha256(
            manifest, OfflineAsrModelManager.ARCHIVE_NAME
        ))
        assertThrows(IllegalStateException::class.java) {
            OfflineAsrModelManager.parseExpectedSha256(manifest, "missing.tar.bz2")
        }
        assertThrows(IllegalStateException::class.java) {
            OfflineAsrModelManager.parseExpectedSha256(manifest, "other.tar")
        }
        assertThrows(IllegalStateException::class.java) {
            OfflineAsrModelManager.parseExpectedSha256(
                manifest + "\n" + "d".padEnd(64, '2') + "  sherpa-onnx-whisper-tiny.tar.bz2",
                OfflineAsrModelManager.ARCHIVE_NAME
            )
        }
    }

    @Test
    fun checksumParserAcceptsExactUpstreamTabSeparatedManifestFormat() {
        val digest = "a".padEnd(64, 'b')
        val manifest = "\uFEFFother-model.tar.bz2\t" + "c".padEnd(64, 'd') + "\r\n" +
            OfflineAsrModelManager.ARCHIVE_NAME + "\t" + digest + "\r\n"
        assertEquals(
            digest,
            OfflineAsrModelManager.parseExpectedSha256(
                manifest,
                OfflineAsrModelManager.ARCHIVE_NAME
            )
        )
    }

    @Test
    fun checksumParserAcceptsUpstreamManifestPathPrefixAndRejectsDuplicateTarget() {
        val digest = "e".padEnd(64, 'f')
        val manifest = "release-assets/" + OfflineAsrModelManager.ARCHIVE_NAME + "\t" + digest
        assertEquals(
            digest,
            OfflineAsrModelManager.parseExpectedSha256(
                manifest,
                OfflineAsrModelManager.ARCHIVE_NAME
            )
        )
        assertThrows(IllegalStateException::class.java) {
            OfflineAsrModelManager.parseExpectedSha256(
                manifest + "\n" + OfflineAsrModelManager.ARCHIVE_NAME + "\t" + digest,
                OfflineAsrModelManager.ARCHIVE_NAME
            )
        }
    }

    @Test
    fun failedWhisperPublicationRestoresPreviousVerifiedDirectory() {
        val root = Files.createTempDirectory("whisper-publish-rollback-").toFile()
        try {
            val target = File(root, "whisper-tiny")
            val staging = File(root, "whisper-tiny.staging")
            val previous = File(root, "whisper-tiny.previous")
            target.mkdirs()
            staging.mkdirs()
            File(target, "old-model.bin").writeText("known-good")
            File(staging, "new-model.bin").writeText("candidate")

            assertThrows(IllegalStateException::class.java) {
                VerifiedDirectoryPublisher.publish(staging, target, previous) { false }
            }

            assertTrue(File(target, "old-model.bin").isFile)
            assertEquals("known-good", File(target, "old-model.bin").readText())
            assertTrue(!File(target, "new-model.bin").exists())
            assertTrue(!previous.exists())
            assertTrue(!staging.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun cancelledWhisperPublicationRestoresPreviousVerifiedDirectory() {
        val root = Files.createTempDirectory("whisper-publish-cancel-").toFile()
        try {
            val target = File(root, "whisper-tiny")
            val staging = File(root, "whisper-tiny.staging")
            val previous = File(root, "whisper-tiny.previous")
            target.mkdirs()
            staging.mkdirs()
            File(target, "old-model.bin").writeText("known-good")
            File(staging, "new-model.bin").writeText("candidate")

            assertThrows(InterruptedException::class.java) {
                VerifiedDirectoryPublisher.publish(staging, target, previous) {
                    throw InterruptedException("cancelled before publish commit")
                }
            }

            assertEquals("known-good", File(target, "old-model.bin").readText())
            assertTrue(!File(target, "new-model.bin").exists())
            assertTrue(!previous.exists())
            assertTrue(!staging.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun failedFirstWhisperPublicationDoesNotLeaveCandidateDirectoryBehind() {
        val root = Files.createTempDirectory("whisper-first-install-rollback-").toFile()
        try {
            val target = File(root, "whisper-tiny")
            val staging = File(root, "whisper-tiny.staging")
            val previous = File(root, "whisper-tiny.previous")
            staging.mkdirs()
            File(staging, "candidate.bin").writeText("not verified")

            assertThrows(IllegalStateException::class.java) {
                VerifiedDirectoryPublisher.publish(staging, target, previous) { false }
            }

            assertTrue(!target.exists())
            assertTrue(!previous.exists())
            assertTrue(!staging.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun successfulWhisperPublicationRemovesPreviousBackupOnlyAfterVerification() {
        val root = Files.createTempDirectory("whisper-publish-success-").toFile()
        try {
            val target = File(root, "whisper-tiny")
            val staging = File(root, "whisper-tiny.staging")
            val previous = File(root, "whisper-tiny.previous")
            target.mkdirs()
            staging.mkdirs()
            File(target, "old-model.bin").writeText("known-good")
            File(staging, "new-model.bin").writeText("verified")

            VerifiedDirectoryPublisher.publish(staging, target, previous) {
                File(target, "new-model.bin").readText() == "verified"
            }

            assertTrue(File(target, "new-model.bin").isFile)
            assertTrue(!File(target, "old-model.bin").exists())
            assertTrue(!previous.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun contentRangeParserRejectsMalformedAndImpossibleRanges() {
        // Fixture only: production code reads this size from current Release metadata.
        val expectedBytes = 116_204_861L
        val valid = OfflineAsrModelManager.parseContentRange(
            "Bytes 1024-${expectedBytes - 1L}/${expectedBytes}"
        )
        assertEquals(1024L, valid?.start)
        assertEquals(expectedBytes - 1L, valid?.endInclusive)
        assertEquals(expectedBytes, valid?.total)

        assertTrue(OfflineAsrModelManager.parseContentRange(null) == null)
        assertTrue(OfflineAsrModelManager.parseContentRange("bytes nope-100/200") == null)
        assertTrue(OfflineAsrModelManager.parseContentRange("bytes 100-50/200") == null)
        assertTrue(OfflineAsrModelManager.parseContentRange("bytes 100-200/200") == null)
    }

    @Test
    fun checksumParserAcceptsCommonChecksumManifestFormatsAndBom() {
        val digest = "a".padEnd(64, 'b')
        val digestFirst = "\uFEFF" + digest + "  *sherpa-onnx-whisper-tiny.tar.bz2\r\n"
        val bsd = "SHA256 (folder/sherpa-onnx-whisper-tiny.tar.bz2) = " + digest
        val digestLast = "folder/sherpa-onnx-whisper-tiny.tar.bz2 " + digest
        assertEquals(digest, OfflineAsrModelManager.parseExpectedSha256(
            digestFirst, OfflineAsrModelManager.ARCHIVE_NAME
        ))
        assertEquals(digest, OfflineAsrModelManager.parseExpectedSha256(
            bsd, OfflineAsrModelManager.ARCHIVE_NAME
        ))
        assertEquals(digest, OfflineAsrModelManager.parseExpectedSha256(
            digestLast, OfflineAsrModelManager.ARCHIVE_NAME
        ))
    }

    @Test
    fun checksumParserRejectsPathLikeExpectedFilename() {
        val manifest = "c".padEnd(64, '1') + "  sherpa-onnx-whisper-tiny.tar.bz2"
        assertThrows(IllegalArgumentException::class.java) {
            OfflineAsrModelManager.parseExpectedSha256(manifest, "../sherpa-onnx-whisper-tiny.tar.bz2")
        }
        assertThrows(IllegalArgumentException::class.java) {
            OfflineAsrModelManager.parseExpectedSha256(manifest, "folder\\\\sherpa-onnx-whisper-tiny.tar.bz2")
        }
    }

    @Test
    fun cancelledModelInstallStopsBeforeCreatingStorageDirectories() {
        val root = Files.createTempDirectory("whisper-cancel-before-start-").toFile()
        try {
            val modelDirectory = File(root, "asr/whisper-tiny")
            val manager = OfflineAsrModelManager(modelDirectory)
            manager.cancel()

            assertThrows(InterruptedException::class.java) {
                manager.install()
            }
            assertTrue(!File(root, "asr").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun cancellationCanBeResetForAnExplicitRetry() {
        val root = Files.createTempDirectory("whisper-cancel-reset-").toFile()
        try {
            val manager = OfflineAsrModelManager(File(root, "asr/whisper-tiny"))
            manager.cancel()
            assertTrue(manager.isCancelled())
            manager.resetCancellation()
            assertTrue(!manager.isCancelled())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun retainedWhisperArchiveIsDetectedForResume() {
        val root = Files.createTempDirectory("whisper-resume-").toFile()
        try {
            val modelDirectory = File(root, "asr/whisper-tiny")
            val archive = File(modelDirectory.parentFile, OfflineAsrModelManager.ARCHIVE_NAME + ".part")
            archive.parentFile?.mkdirs()
            val manager = OfflineAsrModelManager(modelDirectory)

            assertTrue(!manager.hasPendingArchive())
            archive.writeBytes(byteArrayOf(1, 2, 3))
            assertTrue(manager.hasPendingArchive())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun silenceDoesNotProduceSpeechChunks() {
        assertTrue(OfflineSpeechChunker.split(FloatArray(16_000)).isEmpty())
    }

    @Test
    fun vadRejectsOnlyShortTransientNoise() {
        val samples = FloatArray(16_000)
        // A 20 ms click exceeds the energy floor but is too short to be speech.
        for (i in 4_000 until 4_320) {
            samples[i] = if (i % 2 == 0) 0.9f else -0.9f
        }
        assertTrue(OfflineSpeechChunker.split(samples).isEmpty())
    }

    @Test
    fun vadFindsSpeechAndDropsLongSilence() {
        val samples = FloatArray(16_000 * 4)
        for (i in 8_000 until 24_000) {
            samples[i] = (if (i % 2 == 0) 0.22f else -0.22f)
        }
        val chunks = OfflineSpeechChunker.split(samples)
        assertEquals(1, chunks.size)
        assertTrue(chunks.first().size < samples.size)
        assertTrue(chunks.first().isNotEmpty())
    }

    @Test
    fun vadPreservesShortRepliesAlongsideLongerSpeech() {
        val samples = FloatArray(16_000 * 4)
        // A short 200 ms reply ("sì"/"no") followed by a longer utterance.
        for (i in 4_800 until 8_000) {
            samples[i] = if (i % 2 == 0) 0.22f else -0.22f
        }
        for (i in 24_000 until 40_000) {
            samples[i] = if (i % 2 == 0) 0.22f else -0.22f
        }

        val chunks = OfflineSpeechChunker.split(samples)

        assertEquals("The short first reply must not be discarded", 2, chunks.size)
        assertTrue(chunks.first().size >= 120 * 16)
        assertTrue(chunks.last().size >= 420 * 16)
    }

    @Test
    fun vadDoesNotLetOneLoudTransientMaskQuieterSpeech() {
        val samples = FloatArray(16_000 * 3)
        // One 20 ms loud click, followed by a quieter 800 ms spoken phrase.
        for (i in 8_000 until 8_320) {
            samples[i] = if (i % 2 == 0) 0.9f else -0.9f
        }
        for (i in 24_000 until 36_800) {
            samples[i] = if (i % 2 == 0) 0.04f else -0.04f
        }

        val chunks = OfflineSpeechChunker.split(samples)

        assertTrue("The quieter phrase must survive a loud transient", chunks.isNotEmpty())
        assertTrue(chunks.any { chunk -> chunk.any { kotlin.math.abs(it) in 0.039f..0.041f } })
    }

    @Test
    fun vadSplitsLongContinuousSpeechIntoBoundedChunks() {
        val samples = FloatArray(16_000 * 20) { index ->
            if (index % 2 == 0) 0.18f else -0.18f
        }
        val chunks = OfflineSpeechChunker.split(samples)
        assertTrue(chunks.size >= 3)
        assertTrue(chunks.all { it.size <= 16_000 * 8 })
    }

    @Test
    fun chunkStitcherPreservesRepeatedWordsAcrossNonOverlappingChunks() {
        assertEquals("Ciao mondo mondo你好", OfflineSpeechChunker.stitch(listOf("Ciao mondo", "mondo你好")))
    }

    @Test
    fun chunkStitcherAddsReadableSpaceAtChineseItalianBoundaries() {
        assertEquals("你好 Ciao", OfflineSpeechChunker.stitch(listOf("你好", "Ciao")))
        assertEquals("Ciao 你好", OfflineSpeechChunker.stitch(listOf("Ciao", "你好")))
    }

    @Test
    fun chunkStitcherDoesNotInsertSpacesBetweenChineseChunks() {
        assertEquals("你好世界", OfflineSpeechChunker.stitch(listOf("你好", "世界")))
    }

    @Test
    fun chunkStitcherKeepsSeparateSentencesReadable() {
        val result = OfflineSpeechChunker.stitch(listOf("Buongiorno", "come stai?"))
        assertTrue(result.contains("Buongiorno"))
        assertTrue(result.contains("come stai?"))
        assertTrue(result.contains("Buongiorno come stai?"))
    }
    @Test
    fun asrInferenceGateRejectsDestroyedBackgroundAndCancelledSessions() {
        assertTrue(AsrInferenceGate.shouldEnqueue(false, true, false))
        assertTrue(!AsrInferenceGate.shouldEnqueue(true, true, false))
        assertTrue(!AsrInferenceGate.shouldEnqueue(false, false, false))
        assertTrue(!AsrInferenceGate.shouldEnqueue(false, true, true))
    }

    @Test
    fun clonedPlaybackWaitEndsWhenAudioCompletesStopsOrIsCancelled() {
        assertTrue(
            AudioPlaybackWaitPolicy.shouldWait(7L, 7L, true, 100L, 200L)
        )
        assertTrue(
            !AudioPlaybackWaitPolicy.shouldWait(7L, 7L, true, 200L, 200L)
        )
        assertTrue(
            !AudioPlaybackWaitPolicy.shouldWait(7L, 7L, false, 100L, 200L)
        )
        assertTrue(
            !AudioPlaybackWaitPolicy.shouldWait(7L, 8L, false, 0L, 200L)
        )
    }

    @Test
    fun mixedVoiceTextUsesIndependentChineseAndItalianSegments() {
        val segments = VoiceLanguageSegmenter.split("你好， Ciao come stai?")
        assertEquals(listOf("zh", "it"), segments.map { it.language })
        assertEquals("你好， ", segments.first().text)
        assertEquals("Ciao come stai?", segments.last().text)
    }

    @Test
    fun mixedVoiceTextKeepsNumbersAndPunctuationWithTheirLanguageRun() {
        val segments = VoiceLanguageSegmenter.split("Ciao 2026！你好。")
        assertEquals(listOf("it", "zh"), segments.map { it.language })
        assertEquals("Ciao 2026！", segments.first().text)
        assertEquals("你好。", segments.last().text)
    }

    @Test
    fun vadRangesMatchMaterializedChunkBoundaries() {
        val samples = FloatArray(16_000 * 4)
        for (i in 8_000 until 24_000) {
            samples[i] = if (i % 2 == 0) 0.22f else -0.22f
        }
        val ranges = OfflineSpeechChunker.splitRanges(samples)
        val chunks = OfflineSpeechChunker.split(samples)

        assertEquals(chunks.size, ranges.size)
        ranges.forEachIndexed { index, range ->
            assertEquals(chunks[index].size, range.last - range.first + 1)
            assertTrue(range.first >= 0)
            assertTrue(range.last < samples.size)
        }
    }

    @Test
    fun vadRejectsNonFiniteAndOutOfRangePcm() {
        assertThrows(IllegalArgumentException::class.java) {
            OfflineSpeechChunker.split(floatArrayOf(Float.NaN))
        }
        assertThrows(IllegalArgumentException::class.java) {
            OfflineSpeechChunker.split(floatArrayOf(1.2f))
        }
    }

}
