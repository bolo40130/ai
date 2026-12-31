package com.personalassistant.ai

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaMetadataRetriever
import android.provider.OpenableColumns
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import android.os.Build
import android.os.StatFs
import android.os.SystemClock
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class MainActivity : Activity() {
    private lateinit var conversation: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var input: EditText
    private var refreshChatComposerAction: (() -> Unit)? = null
    private lateinit var modeButton: Button
    private lateinit var learningModeButton: Button
    private lateinit var learningFocusButton: Button
    private lateinit var learningLevelButton: Button
    private lateinit var downloadButton: Button
    private lateinit var speakerEncoderButton: Button
    private lateinit var ttsModelButton: Button
    private lateinit var cancelButton: Button
    private lateinit var navigateToChatTab: () -> Unit
    // Tools sub-page navigation state lives in a pure JVM policy so duplicate page
    // entries and one-level-back behavior are covered by unit tests.
    private val toolsNavStack = NavigationStackPolicy()
    private lateinit var showCategoryPage: (String) -> Unit
    private lateinit var showToolHomePage: () -> Unit
    private lateinit var toolsScrollView: ScrollView
    private lateinit var engineStatus: TextView
    private lateinit var voiceStatus: TextView
    private lateinit var chineseVoiceProfileStatus: TextView
    private lateinit var italianVoiceProfileStatus: TextView
    private var voiceImportInProgress: Boolean
        get() = AppStorageCoordinator.voiceImportInProgress
        set(value) { AppStorageCoordinator.voiceImportInProgress = value }
    private var voicePrepareInProgress: Boolean
        get() = AppStorageCoordinator.voicePrepareInProgress
        set(value) { AppStorageCoordinator.voicePrepareInProgress = value }
    private var selectedVoiceLanguage = "it"
    private val voicePrefs by lazy { getSharedPreferences("voice_reference", Context.MODE_PRIVATE) }
    private val voiceVault by lazy { VoiceSampleVault(applicationContext) }
    private val voiceSettingsPrefs by lazy { getSharedPreferences("voice_settings", Context.MODE_PRIVATE) }
    private val appearancePrefs by lazy { getSharedPreferences("appearance_settings", Context.MODE_PRIVATE) }
    private var italianMode = true
    private val learningPrefs by lazy { getSharedPreferences("italian_learning", Context.MODE_PRIVATE) }
    private val lessonSessionPrefs by lazy { getSharedPreferences("italian_lesson_session", Context.MODE_PRIVATE) }
    private var suppressChatDraftPersistence = false
    private var chatDraftWritePending = false
    private var learningModeEnabled = false
    private var learningFocus = "餐厅工作"
    private var learningLevel = "A1"
    private var lastAssistantReply = ""
    @Volatile private var streamingVoiceEnabled = false
    @Volatile private var currentStreamStartedAt = 0L
    @Volatile private var firstAudioReported = false
    @Volatile private var streamEpoch = 0L
    @Volatile private var nativeSpeechGenerationId = NativeVoiceEngine.nextSpeechGenerationId()
    // Two pending segments maximum; synthesis and playback share one paced worker.
    private val speechQueueExecutor = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue<Runnable>(2)
    )
    @Volatile private var activeSpeechBuffer: StringBuilder? = null
    @Volatile private var activeSpeechFlushRequested: AtomicBoolean? = null
    @Volatile private var activeSpeechSequenceGate: SpeechSequenceGate? = null
    private val audioTrackLock = Any()
    @Volatile private var clonedAudioTrack: AudioTrack? = null
    private var nativeTtsReady: Boolean
        get() = AppStorageCoordinator.nativeTtsRuntimeReady
        set(value) { AppStorageCoordinator.nativeTtsRuntimeReady = value }
    private var nativeTtsLoadInProgress: Boolean
        get() = AppStorageCoordinator.nativeTtsLoadInProgress
        set(value) { AppStorageCoordinator.nativeTtsLoadInProgress = value }
    private val pendingTtsAssetVerificationIds = ConcurrentHashMap.newKeySet<Long>()
    private val verifiedTtsAssetIds = ConcurrentHashMap.newKeySet<String>()
    private var activeRecognizer: SpeechRecognizer? = null
    private var pendingBackupPassword: CharArray? = null
    private var pendingBackupRestore = false
    private var backupBusy: Boolean
        get() = AppStorageCoordinator.backupRestoreInProgress || AppStorageCoordinator.restoreRecoveryInProgress
        set(value) { AppStorageCoordinator.backupRestoreInProgress = value }
    private var nativeTtsBusy: Boolean
        get() = AppStorageCoordinator.nativeTtsInProgress
        set(value) { AppStorageCoordinator.nativeTtsInProgress = value }
    private var lastSeenRestoreGeneration = 0L
    private var lastSeenConversationRevision = 0L
    private var initialMemoryLoaded = false
    private var initialMemoryLoadQueued = false
    private var conversationRefreshQueued = false
    private var pendingConversationRefresh = false
    private val restoreListener: () -> Unit = {
        if (!AppStorageCoordinator.restoreRecoveryInProgress &&
            !AppStorageCoordinator.backupRecoveryFailed &&
            !AppStorageCoordinator.backupRestoreInProgress) {
            listOf("zh", "it").forEach { language ->
                recoverInterruptedVoiceProfileInvalidation(language)
                VoiceTemporaryFileCleanup.cleanupOrphanedImportedSources(
                    voiceDirectory,
                    language,
                    importedVoiceFile(language)?.name
                )
            }
            cleanupInactivePreparedVoiceSlotsOnce()
            reconcileOrphanVoiceEmbeddingFiles()
        }
        refreshVoiceSampleStatus()
        refreshRestoredConversationIfNeeded()
        // addRestoreListener may fire before onCreate restores DownloadManager IDs;
        // post the continuation so the durable download state is initialized first.
        mainHandler.post { resumePendingSpeakerWorkflow() }
    }
    private val conversationListener: () -> Unit = {
        runOnUiThread { onConversationHistoryChanged() }
    }
    private lateinit var asrStatus: TextView
    private lateinit var asrRuntimeStatus: TextView
    private lateinit var asrProgressBar: ProgressBar
    private lateinit var asrDownloadButton: Button
    private lateinit var asrCancelButton: Button
    private lateinit var asrModeButton: Button
    private lateinit var speechInputButton: Button
    private lateinit var dictationButton: Button
    private var systemSpeechSessionId = 0
    private lateinit var stopVoiceConversationButton: Button
    private lateinit var tutorImageButton: Button
    private lateinit var tutorImagePreview: ImageView
    private lateinit var tutorImageEditRow: LinearLayout
    private lateinit var tutorImageRotateButton: Button
    private lateinit var tutorImageCropButton: Button
    private lateinit var tutorImageRemoveButton: Button
    private var tutorImagePreviewBitmap: Bitmap? = null
    @Volatile private var pendingTutorImage: PreparedTutorImage? = null
    @Volatile private var tutorOcrImage: PreparedTutorImage? = null
    @Volatile private var tutorOcrText: String = ""
    @Volatile private var tutorOcrInProgress = false
    @Volatile private var tutorOcrSendPending = false
    @Volatile private var tutorOcrRequestImage: PreparedTutorImage? = null
    @Volatile private var tutorImageEditing = false
    @Volatile private var tutorImageOperationGeneration = 0L
    private var tutorImagePreparationInProgress = false
    private var pendingTutorCameraFile: File? = null
    private val tutorImageExecutor = Executors.newSingleThreadExecutor()
    private val asrRecorder by lazy {
        OfflineAsrRecorder(
            hasRecordPermission = {
                checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
            },
            vadDetectorFactory = { TenVadDetector.createIfInstalled(applicationContext) },
            audioSessionFactory = { stopCapture ->
                VoiceAudioSession(applicationContext) {
                    // Losing focus (for example, an incoming call) must discard the
                    // partial utterance rather than silently submit it to Whisper.
                    asrFocusLost = true
                    asrCancelled = true
                    stopCapture()
                }
            }
        )
    }
    private val asrExecutor = Executors.newSingleThreadExecutor()
    private val asrModelManager by lazy { AppStorageCoordinator.asrModelManager(File(filesDir, "asr/whisper-tiny")) }
    private val asrPrefs by lazy { getSharedPreferences("offline_asr", Context.MODE_PRIVATE) }
    @Volatile private var asrBusy = false
    @Volatile private var offlineAsrLease: AppWorkGate.Lease? = null
    @Volatile private var activeChatLease: AppWorkGate.Lease? = null
    @Volatile private var chatRequestGeneration = 0L
    @Volatile private var chatContextPreparationInProgress = false
    private var pendingChatRequest: AppWorkGate.Request? = null
    private var queuedChatLease: AppWorkGate.Lease? = null
    private var queuedChatMessage: String? = null
    private var cancelChatOnGrant = false
    @Volatile private var pendingAsrRequest: AppWorkGate.Request? = null
    private var pendingAsrInstallRequest: AppWorkGate.Request? = null
    @Volatile private var cancelAsrInstallOnGrant = false
    private var queuedAsrLease: AppWorkGate.Lease? = null
    private var cancelAsrOnGrant = false
    private var pendingTtsRequest: AppWorkGate.Request? = null
    private var pendingTtsModelLoadRequest: AppWorkGate.Request? = null
    @Volatile private var pendingBackgroundTtsEvictionRequest: AppWorkGate.Request? = null
    private var queuedTtsLease: AppWorkGate.Lease? = null
    private var cancelTtsOnGrant = false
    @Volatile private var asrCancelled = false
    @Volatile private var asrFocusLost = false
    @Volatile private var asrActivityForeground = true
    @Volatile private var voiceConversationTurnActive = false
    @Volatile private var voiceConversationAwaitingReply = false
    @Volatile private var voiceConversationPreviousStreaming = false
    private var asrMode = SpeechRecognitionMode.AUTO_MIXED
    @Volatile private var asrEngine: OfflineWhisperEngine? = null
    private val asrEngineLock = Any()
    private val asrIdleEvictionRunnable = Runnable {
        if (!activityDestroyed && asrActivityForeground &&
            pendingAsrRequest == null && !asrBusy &&
            !asrRecorder.isCaptureActive() && offlineAsrLease == null
        ) {
            try {
                asrExecutor.execute {
                    // Re-check after queueing: an ASR request can receive its lease
                    // between the main-thread timer firing and this worker running.
                    // Never close Whisper underneath a newly admitted decode.
                    if (!activityDestroyed && asrActivityForeground &&
                        pendingAsrRequest == null && !asrBusy &&
                        !asrRecorder.isCaptureActive() && offlineAsrLease == null
                    ) {
                        closeAsrEngineSynchronously()
                    }
                }
            } catch (_: java.util.concurrent.RejectedExecutionException) {
                // Activity teardown owns the final recognizer cleanup.
            }
        }
    }
    private val ttsAutoLoadResumeRunnable = object : Runnable {
        override fun run() {
            if (activityDestroyed || !asrActivityForeground) return
            if (nativeTtsReady) {
                voicePrefs.edit().putBoolean("tts_auto_load_pending", false).apply()
                if (::ttsModelButton.isInitialized) {
                    ttsModelButton.isEnabled = true
                    ttsModelButton.text = "本地语音模型已加载"
                    engineStatus.text = "ZONOS3 本地语音合成已就绪。"
                }
                return
            }
            val autoLoadPending = voicePrefs.getBoolean("tts_auto_load_pending", false)
            if (!autoLoadPending && !nativeTtsLoadInProgress) {
                if (::ttsModelButton.isInitialized) {
                    ttsModelButton.isEnabled = true
                    ttsModelButton.text = when {
                        activeBackboneDownloadId >= 0L || activeDecoderDownloadId >= 0L -> "语音模型下载中…"
                        TtsModelStore.file(this@MainActivity, TtsModelStore.backbone).isFile &&
                            TtsModelStore.file(this@MainActivity, TtsModelStore.decoder).isFile -> "检查并加载本地语音模型"
                        else -> "下载语音合成模型（约 1.12 GB）"
                    }
                }
                return
            }
            if (nativeTtsLoadInProgress || (::ttsModelButton.isInitialized && !ttsModelButton.isEnabled)) {
                mainHandler.postDelayed(this, 750L)
                return
            }
            if (autoLoadPending) installTtsModels()
        }
    }
    private val asrInstallUiRefreshRunnable = object : Runnable {
        override fun run() {
            if (activityDestroyed || !asrActivityForeground) return
            if (AppStorageCoordinator.asrModelInstallInProgress) {
                if (::asrStatus.isInitialized) {
                    AppStorageCoordinator.asrModelInstallStatus.takeIf { it.isNotBlank() }?.let {
                        asrStatus.text = it
                    }
                }
                if (::asrProgressBar.isInitialized) {
                    asrProgressBar.visibility = View.VISIBLE
                    if (asrProgressBar.progress == 0) asrProgressBar.isIndeterminate = true
                }
                mainHandler.postDelayed(this, 750L)
                return
            }
            if (::asrDownloadButton.isInitialized && ::asrStatus.isInitialized) {
                if (asrModelManager.isInstalled()) {
                    asrDownloadButton.isEnabled = true
                    asrDownloadButton.text = "离线模型已安装"
                    asrCancelButton.visibility = View.GONE
                    asrProgressBar.visibility = View.GONE
                    asrStatus.text = "离线 Whisper 模型已完成校验。现在可以选择语言并开始本地录音识别。录音不会上传。"
                } else {
                    val resumableArchive = asrModelManager.hasPendingArchive()
                    asrDownloadButton.isEnabled = true
                    asrDownloadButton.text = if (resumableArchive) {
                        "继续下载 / 安装离线模型"
                    } else {
                        "重试下载离线模型"
                    }
                    asrCancelButton.visibility = View.GONE
                    asrCancelButton.isEnabled = true
                    asrCancelButton.text = "取消下载"
                    asrProgressBar.visibility = View.GONE
                    asrStatus.text = AppStorageCoordinator.asrModelInstallStatus.ifBlank {
                        if (resumableArchive) {
                            "检测到上次保留的下载文件；点击继续即可断点恢复并自动安装。"
                        } else {
                            "离线模型尚未安装，可重新下载。"
                        }
                    }
                }
            }
        }
    }
    private lateinit var localEngine: LocalModelEngine
    private lateinit var cloudProviderCredentialStore: CloudProviderCredentialStore
    private lateinit var cloudTutorProviderClient: CloudTutorProviderClient
    private lateinit var memoryStore: LocalMemoryStore
    private lateinit var downloadManager: DownloadManager
    private var activeDownloadId = -1L
    private var lastChatDownloadBytes = -1L
    private var lastChatDownloadSampleAtMs = 0L
    private var chatDownloadMissingCount = 0
    private val downloadPrefs by lazy { getSharedPreferences("model_downloads", Context.MODE_PRIVATE) }
    @Volatile private var modelVerificationInProgress = false
    @Volatile private var modelVerificationRetryScheduled = false
    private var pendingModelLoadRequest: AppWorkGate.Request? = null
    private var queuedModelLoadLease: AppWorkGate.Lease? = null
    @Volatile private var modelLoadInProgress = false
    @Volatile private var activeModelLoadLease: AppWorkGate.Lease? = null
    private data class DownloadUiSnapshot(
        val text: String,
        val active: Boolean,
        val successful: Boolean = false,
        val failed: Boolean = false
    )
    private val downloadUiSamples = mutableMapOf<Long, Pair<Long, Long>>()
    private val downloadUiMissingCounts = mutableMapOf<Long, Int>()
    private var activeSpeakerEncoderDownloadId = -1L
    @Volatile private var speakerVerificationInProgress = false
    private var activeBackboneDownloadId = -1L
    private var activeDecoderDownloadId = -1L
    private var receiverRegistered = false
    @Volatile private var pendingMemoryError: String? = null
    @Volatile private var activityDestroyed = false
    @Volatile private var modelPerformanceTestInProgress = false
    @Volatile private var modelPerformanceTestCancelled = false
    @Volatile private var modelPerformanceProbeGenerationId: Long? = null
    @Volatile private var testCenterAsrLanguageCancellation: java.util.concurrent.atomic.AtomicBoolean? = null
    @Volatile private var testCenterAsrModelLoadCancellation: java.util.concurrent.atomic.AtomicBoolean? = null
    @Volatile private var testCenterPendingAsrLanguage: String? = null
    @Volatile private var testCenterTtsCancellation: java.util.concurrent.atomic.AtomicBoolean? = null
    @Volatile private var testCenterTtsGenerationId: Long? = null
    @Volatile private var testCenterOcrCancellation: java.util.concurrent.atomic.AtomicBoolean? = null
    @Volatile private var testCenterLocalModelCancellation: java.util.concurrent.atomic.AtomicBoolean? = null
    @Volatile private var activeTestCenterOrchestrator: TestCenterOrchestrator? = null
    @Volatile private var testCenterCloudCancellation: CloudTutorProviderClient.RequestHandle? = null
    @Volatile private var testCenterCloudLease: AppWorkGate.Lease? = null
    private val modelActivationProbeInProgress = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var testCenterStabilityCancellation: java.util.concurrent.atomic.AtomicBoolean? = null
    @Volatile private var testCenterStabilityLifecycleCancelled: java.util.concurrent.atomic.AtomicBoolean? = null
    @Volatile private var voiceProfilePcmProbeLanguage: String? = null
    @Volatile private var voiceProfilePcmProbeGenerationId: Long? = null
    private var memorySendInProgress = false
    private var automaticSummaryInProgress = false
    @Volatile private var rollingSummaryLease: AppWorkGate.Lease? = null
    @Volatile private var pendingUserSendAfterSummary = false
    @Volatile private var pendingUserSendAfterModelLoad = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val chatDraftPersistRunnable = Runnable {
        chatDraftWritePending = false
        if (!activityDestroyed && ::input.isInitialized && ::memoryStore.isInitialized) {
            val draft = input.text.toString()
            memoryExecutor.execute({ memoryStore.setPendingChatDraft(draft) }) { }
        }
    }
    private val automaticSummaryRunnable = Runnable {
        if (!activityDestroyed && asrActivityForeground && ::localEngine.isInitialized && localEngine.isReady) {
            if (localEngine.isGenerating || memorySendInProgress || asrBusy || nativeTtsBusy ||
                backupBusy || voiceImportInProgress || voicePrepareInProgress
            ) {
                scheduleAutomaticSummary(60_000L)
            } else {
                generateRollingSummary(automatic = true)
            }
        }
    }
    private lateinit var memoryExecutor: SerialMemoryExecutor
    private val verifyExecutor = Executors.newSingleThreadExecutor()
    // Speaker-encoder extraction runs on its own single-thread worker, separate from
    // the model-verification queue. It never shares the LLM chat worker: chat requests
    // are served by LocalModelEngine's dedicated worker; this worker only holds the
    // encoder native runtime and an AppWorkGate EXCLUSIVE lease for the extraction span.
    private val speakerProfileExecutor = Executors.newSingleThreadExecutor()
    private val speakerProfileCancelRequested = AtomicBoolean(false)
    private val modelFile: File
        get() = File(getExternalFilesDir(null), MODEL_FILE_NAME)
    private val modelIntegrityCache by lazy { ModelIntegrityCache(modelFile, EXPECTED_SHA256) }
    private val speakerEncoderFile: File
        get() = File(getExternalFilesDir("voice_models"), SPEAKER_ENCODER_FILE_NAME)
    private val speakerEncoderIntegrityCache by lazy {
        ModelIntegrityCache(speakerEncoderFile, SPEAKER_ENCODER_SHA256)
    }
    private val voiceSampleFile: File
        get() = File(File(filesDir, "voice"), "my_voice_reference.wav")
    private val voiceDirectory: File
        get() = File(filesDir, "voice")

    private fun cleanupInterruptedVoiceWorkFilesOnce() {
        val shouldClean = synchronized(voiceTempCleanupLock) {
            if (voiceTempCleanupDone) false
            else {
                voiceTempCleanupDone = true
                true
            }
        }
        if (shouldClean) {
            VoiceTemporaryFileCleanup.cleanupInterrupted(voiceDirectory)
            // Backup export/restore work directories can contain decrypted voice
            // samples if Android kills the process before the normal finally block.
            // Restore recovery is journaled in voiceDirectory and does not depend
            // on these cache work trees.
            File(cacheDir, "portable-backup-create").deleteRecursively()
            File(cacheDir, "portable-backup-restore").deleteRecursively()
            File(cacheDir, "portable-backup-transfer.paib").delete()
            File(cacheDir, "portable-backup-transfer.paib.tmp").delete()
        }
    }

    private fun importedVoiceFile(language: String = selectedVoiceLanguage): File? {
        if (language !in setOf("zh", "it")) return null
        val name = voicePrefs.getString("imported_file_name_$language", null) ?: return null
        // Preferences are private, but a damaged or restored value must never turn a
        // voice-profile delete/decrypt operation into an arbitrary path operation.
        if (!VoiceProfileGenerationPolicy.isAllowedImportedSourceName(language, name) ||
            File(name).name != name
        ) return null
        val file = File(voiceDirectory, name)
        return if (file.isFile) file else null
    }
    private fun preparedVoiceSlotFile(language: String, slot: String): File =
        File(voiceDirectory, "voice_reference_${language}_prepared_${slot}.venc")

    private fun preparedVoiceFile(language: String = selectedVoiceLanguage): File =
        when (voicePrefs.getString("prepared_slot_$language", null)) {
            "a" -> preparedVoiceSlotFile(language, "a")
            "b" -> preparedVoiceSlotFile(language, "b")
            else -> File(voiceDirectory, "voice_reference_${language}_prepared.venc")
        }

    private fun ensurePreparedGenerationForExtraction(language: String): String {
        check(VoiceProfileGenerationPolicy.mayUseProfile(
            AppStorageCoordinator.restoreRecoveryInProgress,
            AppStorageCoordinator.backupRecoveryFailed,
            AppStorageCoordinator.backupRestoreInProgress
        )) {
            "本机备份或恢复尚未完成，暂时不能提取说话人特征。"
        }
        check(
            !voicePrefs.getBoolean("profile_invalidated_$language", false) &&
                !voicePrefs.getBoolean("profile_delete_pending_$language", false)
        ) {
            "声音档案正在更新或清理，请稍后重新准备参考音频。"
        }
        voicePrefs.getString("prepared_generation_$language", null)
            ?.takeIf { it.isNotBlank() }?.let { return it }
        check(voicePrefs.getString("prepared_slot_$language", null) == null) {
            "参考音频版本记录缺失，请重新准备参考音频。"
        }
        val prepared = preparedVoiceFile(language)
        require(prepared.isFile) { "请先准备参考音频。" }
        val legacyGeneration = "legacy-${prepared.length()}-${prepared.lastModified()}"
        val embedding = voiceEmbeddingFile(language)
        val legacyEmbeddingMatches = embedding.isFile &&
            VoiceProfileGenerationPolicy.canMigrateLegacy(prepared.lastModified(), embedding.lastModified())
        val editor = voicePrefs.edit()
            .putString("prepared_generation_$language", legacyGeneration)
        if (legacyEmbeddingMatches) {
            editor.putString("embedding_generation_$language", legacyGeneration)
        } else {
            editor.remove("embedding_generation_$language")
        }
        check(editor.commit()) { "无法保存参考音频版本记录。" }
        if (embedding.isFile && !legacyEmbeddingMatches) embedding.delete()
        return legacyGeneration
    }

    private fun hasUsableVoiceEmbedding(language: String): Boolean {
        if (!VoiceProfileGenerationPolicy.mayUseProfile(
                AppStorageCoordinator.restoreRecoveryInProgress,
                AppStorageCoordinator.backupRecoveryFailed,
                AppStorageCoordinator.backupRestoreInProgress
            )
        ) return false
        if (voicePrefs.getBoolean("profile_invalidated_$language", false) ||
            voicePrefs.getBoolean("profile_delete_pending_$language", false)
        ) return false
        val prepared = preparedVoiceFile(language)
        val embedding = voiceEmbeddingFile(language)
        if (!prepared.isFile || !embedding.isFile) return false
        var preparedGeneration = voicePrefs.getString("prepared_generation_$language", null)
        var embeddingGeneration = voicePrefs.getString("embedding_generation_$language", null)
        // One-time migration for existing 1.1 profiles created before generation metadata.
        if (preparedGeneration.isNullOrBlank() && embeddingGeneration.isNullOrBlank() &&
            voicePrefs.getString("prepared_slot_$language", null) == null
        ) {
            if (!VoiceProfileGenerationPolicy.canMigrateLegacy(
                    prepared.lastModified(), embedding.lastModified()
                )
            ) {
                // Older 1.1 flows could replace the prepared WAV and crash before
                // deleting the previous embedding. Never revive that stale pair.
                embedding.delete()
                return false
            }
            val legacyGeneration = "legacy-${prepared.length()}-${prepared.lastModified()}"
            val migrated = voicePrefs.edit()
                .putString("prepared_generation_$language", legacyGeneration)
                .putString("embedding_generation_$language", legacyGeneration)
                .commit()
            if (!migrated) return false
            preparedGeneration = legacyGeneration
            embeddingGeneration = legacyGeneration
        }
        return VoiceProfileGenerationPolicy.isUsable(
            preparedExists = prepared.isFile,
            embeddingExists = embedding.isFile,
            invalidationPending = voicePrefs.getBoolean("profile_invalidated_$language", false),
            preparedGeneration = preparedGeneration,
            embeddingGeneration = embeddingGeneration,
            deletionPending = voicePrefs.getBoolean("profile_delete_pending_$language", false)
        )
    }

    private fun loadVoiceEmbedding(language: String): FloatArray {
        require(hasUsableVoiceEmbedding(language)) {
            "当前${voiceLanguageLabel(language)}参考音频与说话人特征不匹配，请重新提取特征。"
        }
        val file = voiceEmbeddingFile(language)
        require(file.length() in 1L..2_048L) { "加密的说话人特征文件大小异常。" }
        val envelope = file.readBytes()
        val plaintext = try {
            voiceVault.decryptBytes(envelope, language, "embedding")
        } finally {
            envelope.fill(0)
        }
        val values = FloatArray(192)
        try {
            require(plaintext.size == 192 * 4) { "加密的说话人特征长度异常。" }
            ByteBuffer.wrap(plaintext).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(values)
            require(values.all { it.isFinite() }) { "说话人特征包含无效数值。" }
            return values
        } catch (error: Throwable) {
            values.fill(0f)
            throw error
        } finally {
            plaintext.fill(0)
        }
    }

    private fun invalidateVoiceProfileAssets(
        language: String,
        markerAlreadySet: Boolean = false,
        deleteProfile: Boolean = false
    ) {
        if (markerAlreadySet) {
            check(voicePrefs.getBoolean("profile_invalidated_${language}", false)) {
                "旧声音档案未能锁定；为避免使用过期特征，本次操作已停止。"
            }
        } else {
            val markerEditor = voicePrefs.edit().putBoolean("profile_invalidated_${language}", true)
            if (deleteProfile) markerEditor.putBoolean("profile_delete_pending_${language}", true)
            check(markerEditor.commit()) {
                "无法锁定旧声音档案；为避免使用过期特征，本次操作已停止。"
            }
        }
        val assets = listOf(
            File(voiceDirectory, "voice_reference_${language}_prepared.venc"),
            preparedVoiceSlotFile(language, "a"),
            preparedVoiceSlotFile(language, "b")
        ) + allVoiceEmbeddingFiles(language)
        val undeleted = assets.filter { it.exists() && !it.delete() }
        check(undeleted.isEmpty()) {
            "旧声音特征文件无法完整清理；档案已锁定，重新打开应用后会再次尝试清理。"
        }
        val editor = voicePrefs.edit()
            .remove("prepared_slot_${language}")
            .remove("prepared_generation_${language}")
            .remove("embedding_generation_${language}")
            .remove("embedding_file_id_${language}")
            .remove("prepared_duration_ms_${language}")
            .remove("prepared_start_seconds_${language}")
            .remove("prepared_voiced_ratio_${language}")
        if (!deleteProfile) editor.remove("profile_invalidated_${language}")
        check(editor.commit()) { "声音档案清理记录未能安全提交。" }
    }

    private fun recoverInterruptedVoiceProfileInvalidation(language: String) {
        if (!voicePrefs.getBoolean("profile_invalidated_${language}", false)) return
        val deletePending = voicePrefs.getBoolean("profile_delete_pending_${language}", false)
        val assets = mutableListOf(
            File(voiceDirectory, "voice_reference_${language}_prepared.venc"),
            preparedVoiceSlotFile(language, "a"),
            preparedVoiceSlotFile(language, "b")
        ).apply { addAll(allVoiceEmbeddingFiles(language)) }
        if (deletePending) {
            importedVoiceFile(language)?.let(assets::add)
            if (language == "it" && voiceSampleFile.isFile) assets.add(voiceSampleFile)
        }
        val undeleted = assets.filter { it.exists() && !it.delete() }
        if (undeleted.isNotEmpty()) return
        val editor = voicePrefs.edit()
            .remove("prepared_slot_${language}")
            .remove("prepared_generation_${language}")
            .remove("embedding_generation_${language}")
            .remove("embedding_file_id_${language}")
            .remove("prepared_duration_ms_${language}")
            .remove("prepared_start_seconds_${language}")
            .remove("prepared_voiced_ratio_${language}")
            .remove("profile_invalidated_${language}")
        if (deletePending) {
            editor.remove("imported_file_name_${language}")
                .remove("imported_display_name_${language}")
                .remove("imported_mime_type_${language}")
                .remove("imported_duration_ms_${language}")
                .remove("profile_delete_pending_${language}")
                .remove("speaker_auto_extract_language")
                .remove("speaker_auto_prepare_language")
        }
        editor.commit()
    }

    /** Remove only unreferenced immutable embedding generations after restore recovery. */
    private fun reconcileOrphanVoiceEmbeddingFiles() {
        if (AppStorageCoordinator.restoreRecoveryInProgress ||
            AppStorageCoordinator.backupRecoveryFailed ||
            AppStorageCoordinator.backupRestoreInProgress
        ) return
        listOf("zh", "it").forEach { language ->
            if (voicePrefs.getBoolean("profile_invalidated_$language", false)) return@forEach
            val active = voiceEmbeddingFile(language)
            allVoiceEmbeddingFiles(language)
                .filter { it != active }
                .forEach { file ->
                    if (file.exists() && !file.delete()) {
                        android.util.Log.w("VoiceProfile", "Unable to remove orphaned encrypted embedding generation")
                    }
                }
        }
    }

    private fun cleanupInactivePreparedVoiceSlotsOnce() {
        listOf("zh", "it").forEach { language ->
            recoverInterruptedVoiceProfileInvalidation(language)
            if (voicePrefs.getBoolean("profile_invalidated_$language", false)) return@forEach
            when (voicePrefs.getString("prepared_slot_$language", null)) {
                "a" -> {
                    preparedVoiceSlotFile(language, "b").delete()
                    File(voiceDirectory, "voice_reference_${language}_prepared.venc").delete()
                }
                "b" -> {
                    preparedVoiceSlotFile(language, "a").delete()
                    File(voiceDirectory, "voice_reference_${language}_prepared.venc").delete()
                }
                else -> {
                    preparedVoiceSlotFile(language, "a").delete()
                    preparedVoiceSlotFile(language, "b").delete()
                }
            }
        }
    }

    private val downloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            if (id == activeDownloadId) verifyDownloadedModel()
            if (id == activeSpeakerEncoderDownloadId) verifyDownloadedSpeakerEncoder()
            if (id == activeBackboneDownloadId) verifyDownloadedTtsAsset(TtsModelStore.backbone, id)
            if (id == activeDecoderDownloadId) verifyDownloadedTtsAsset(TtsModelStore.decoder, id)
        }
    }

    private val progressCheck = object : Runnable {
        override fun run() {
            if (activityDestroyed || activeDownloadId < 0L) return
            try {
                val query = DownloadManager.Query().setFilterById(activeDownloadId)
                val cursor = downloadManager.query(query)
                if (cursor == null) {
                    handleChatDownloadQueryMiss("下载服务暂时无法查询状态")
                    return
                }
                cursor.use {
                    if (!it.moveToFirst()) {
                        handleChatDownloadQueryMiss("下载记录暂时不可用")
                        return
                    }
                    chatDownloadMissingCount = 0
                    val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            mainHandler.removeCallbacks(this)
                            verifyDownloadedModel()
                            return
                        }
                        DownloadManager.STATUS_FAILED -> {
                            val reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                            mainHandler.removeCallbacks(this)
                            activeDownloadId = -1L
                            downloadPrefs.edit().remove("chat_download_id").apply()
                            lastChatDownloadBytes = -1L
                            lastChatDownloadSampleAtMs = 0L
                            downloadButton.isEnabled = true
                            downloadButton.text = "重新下载本地模型"
                            engineStatus.text = "聊天模型下载失败（错误码 $reason），可重新下载。"
                            return
                        }
                    }
                    val downloaded = it.getLong(it.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR
                    ))
                    val total = it.getLong(it.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_TOTAL_SIZE_BYTES
                    ))
                    if (total > 0L) {
                        val now = System.nanoTime() / 1_000_000L
                        val elapsed = now - lastChatDownloadSampleAtMs
                        val speedBytes = if (lastChatDownloadBytes >= 0L && elapsed > 0L && downloaded >= lastChatDownloadBytes) {
                            (downloaded - lastChatDownloadBytes) * 1000L / elapsed
                        } else 0L
                        lastChatDownloadBytes = downloaded
                        lastChatDownloadSampleAtMs = now
                        val percent = (downloaded * 100L / total).toInt().coerceIn(0, 100)
                        val downloadedMb = downloaded / (1024L * 1024L)
                        val totalMb = total / (1024L * 1024L)
                        val speedText = TransferRateFormatter.speed(speedBytes)
                        val speedLabel = if (speedText.isNotEmpty()) " · $speedText" else ""
                        val remainingSeconds = if (speedBytes > 0L) (total - downloaded).coerceAtLeast(0L) / speedBytes else 0L
                        val etaText = TransferRateFormatter.eta(remainingSeconds)
                        val etaLabel = if (etaText.isNotEmpty()) " · $etaText" else ""
                        val progressText = "聊天模型下载中 · $percent% · $downloadedMb / $totalMb MB$speedLabel$etaLabel"
                        engineStatus.text = progressText
                        downloadButton.text = progressText
                    } else {
                        val progressText = "聊天模型下载中 · 正在获取文件大小…"
                        engineStatus.text = progressText
                        downloadButton.text = progressText
                    }
                }
            } catch (error: Exception) {
                handleChatDownloadQueryMiss("下载状态检查暂时失败：${error.message ?: "未知错误"}")
                return
            }
            if (!activityDestroyed && activeDownloadId >= 0L) mainHandler.postDelayed(this, 1_000L)
        }
    }

    private fun handleChatDownloadQueryMiss(message: String) {
        chatDownloadMissingCount += 1
        if (chatDownloadMissingCount < 3) {
            engineStatus.text = "$message，正在重试（$chatDownloadMissingCount/3）…"
            mainHandler.postDelayed(progressCheck, 1_000L)
            return
        }
        mainHandler.removeCallbacks(progressCheck)
        reconcilePrimaryDownloads()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val darkTheme = AppDesignSystem.resolveTheme(this)
        setTheme(if (darkTheme) R.style.AppThemeDark else R.style.AppTheme)
        super.onCreate(savedInstanceState)
        cleanupInterruptedVoiceWorkFilesOnce()
        streamingVoiceEnabled = voicePrefs.getBoolean("streaming_voice_enabled", false)
        italianMode = voiceSettingsPrefs.getBoolean("italian_mode", true)
        clearRetiredCloudflareState()
        localEngine = LocalModelEngine(this)
        cloudProviderCredentialStore = CloudProviderCredentialStore(this)
        cloudTutorProviderClient = CloudTutorProviderClient()
        memoryStore = LocalMemoryStore(this)
        memoryExecutor = SerialMemoryExecutor.processWide(
            callbackExecutor = java.util.concurrent.Executor { command -> mainHandler.post(command) }
        )
        learningModeEnabled = learningPrefs.getBoolean("enabled", false)
        asrMode = runCatching { SpeechRecognitionMode.valueOf(asrPrefs.getString("mode", SpeechRecognitionMode.AUTO_MIXED.name) ?: SpeechRecognitionMode.AUTO_MIXED.name) }.getOrDefault(SpeechRecognitionMode.AUTO_MIXED)
        learningFocus = ItalianLearningPolicy.normalizeTopic(learningPrefs.getString("focus", "餐厅工作"))
        learningLevel = ItalianLearningLevel.normalize(learningPrefs.getString("level", "A1"))
        // Load encrypted memory asynchronously after the UI is ready; never block startup.
        localEngine.configureLearningMode(learningModeEnabled, learningFocus, "", level = learningLevel) { }
        downloadManager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager

        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        // Match system bars to the selected semantic palette without changing layout flags.
        window.statusBarColor = AppDesignSystem.Colors.canvas
        window.navigationBarColor = AppDesignSystem.Colors.surface
        val lightSystemBarFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        window.decorView.systemUiVisibility = if (AppDesignSystem.isDark) {
            window.decorView.systemUiVisibility and lightSystemBarFlags.inv()
        } else {
            window.decorView.systemUiVisibility or lightSystemBarFlags
        }
        // Handle Android 15 edge-to-edge and the IME explicitly. adjustResize alone
        // is not sufficient on every OEM keyboard: the composer must remain above it.
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val systemBars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())
            view.setPadding(
                dp(18) + systemBars.left,
                dp(12) + systemBars.top,
                dp(18) + systemBars.right,
                dp(12) + maxOf(systemBars.bottom, ime.bottom)
            )
            insets
        }

        val appHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(AppDesignSystem.Spacing.xs), dp(AppDesignSystem.Spacing.xs), dp(AppDesignSystem.Spacing.xs), dp(AppDesignSystem.Spacing.sm))
        }
        val appTitleGroup = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        appTitleGroup.addView(TextView(this).apply {
            text = "Italiano"
            textSize = AppDesignSystem.Typography.pageTitleSp + 3f
            setTextColor(AppDesignSystem.Colors.textPrimary)
            typeface = android.graphics.Typeface.create("sans-serif-semibold", android.graphics.Typeface.NORMAL)
        })
        appTitleGroup.addView(TextView(this).apply {
            text = "AI 意大利语学习伙伴"
            textSize = AppDesignSystem.Typography.captionSp
            setTextColor(AppDesignSystem.Colors.textSecondary)
            setPadding(0, dp(1), 0, 0)
        })
        appHeader.addView(appTitleGroup)
        appHeader.addView(TextView(this).apply {
            text = "A1 — B2"
            textSize = AppDesignSystem.Typography.captionSp
            setTextColor(AppDesignSystem.Colors.accentStrong)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setPadding(dp(AppDesignSystem.Spacing.md), dp(8), dp(AppDesignSystem.Spacing.md), dp(8))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity,
                AppDesignSystem.Radius.pillDp,
                AppDesignSystem.Colors.accentSoft,
                AppDesignSystem.Colors.border
            )
        })
        root.addView(appHeader)

        val navigation = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(AppDesignSystem.Spacing.xxs), dp(AppDesignSystem.Spacing.xxs), dp(AppDesignSystem.Spacing.xxs), dp(AppDesignSystem.Spacing.xxs))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity,
                AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.surfaceSoft,
                AppDesignSystem.Colors.border
            )
        }
        fun createNavigationTab(label: String): TextView = TextView(this).apply {
            text = label
            textSize = AppDesignSystem.Typography.bodySmallSp
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            minHeight = dp(44)
            setPadding(dp(AppDesignSystem.Spacing.xs), dp(7), dp(AppDesignSystem.Spacing.xs), dp(7))
            isClickable = true
            isFocusable = true
        }
        val chatTabButton = createNavigationTab("对话")
        val learningTabButton = createNavigationTab("学习")
        val toolsTabButton = createNavigationTab("工具")
        listOf<TextView>(chatTabButton, learningTabButton, toolsTabButton).forEach { tab ->
            navigation.addView(tab, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            })
        }
        navigation.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(9) }
        root.addView(navigation)
        engineStatus = TextView(this).apply {
            text = "本地 AI：尚未安装模型"
            textSize = 11.5f
            setTextColor(AppDesignSystem.Colors.textSecondary)
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.surfaceMuted, AppDesignSystem.Colors.border
            )
        }
        pendingMemoryError?.let { engineStatus.text = it }

        val contentFrame = FrameLayout(this)
        val chatScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(AppDesignSystem.Colors.surfaceSoft)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        // A compact editorial heading identifies the tutor without competing
        // with the conversation or taking space away from the message composer.
        val chatHeader = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(5), dp(10), dp(7))
        }
        chatHeader.addView(TextView(this).apply {
            text = "AI ITALIANO  /  意大利语学习"
            textSize = AppDesignSystem.Typography.captionSp
            letterSpacing = 0.1f
            setTextColor(AppDesignSystem.Colors.accentStrong)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        })
        chatHeader.addView(TextView(this).apply {
            text = "AI 意大利语教师"
            textSize = 19f
            setTextColor(AppDesignSystem.Colors.textPrimary)
            typeface = android.graphics.Typeface.create("sans-serif-semibold", android.graphics.Typeface.NORMAL)
            setPadding(0, dp(2), 0, dp(1))
        })
        chatHeader.addView(TextView(this).apply {
            text = "中文解释 · 意大利语表达 · 真实场景练习"
            textSize = AppDesignSystem.Typography.captionSp
            setTextColor(AppDesignSystem.Colors.textSecondary)
        })
        chatScreen.addView(chatHeader, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        // Keep runtime feedback with the conversation instead of consuming space on every tab.
        chatScreen.addView(engineStatus, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(2)
            bottomMargin = dp(5)
        })
        val toolsScroll = ScrollView(this).apply {
            isFillViewport = true
            visibility = View.GONE
        }
        toolsScrollView = toolsScroll
        val learningScroll = ScrollView(this).apply {
            isFillViewport = true
            visibility = View.GONE
        }
        val learningContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(14), dp(10), dp(30))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val learningOverview = TextView(this).apply {
            text = "正在读取学习进度…"
            textSize = 14f
            setTextColor(AppDesignSystem.Colors.textPrimary)
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity,
                AppDesignSystem.Radius.cardDp,
                AppDesignSystem.Colors.surfaceMuted,
                AppDesignSystem.Colors.border
            )
        }
        val learningHero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                dp(AppDesignSystem.Spacing.xs), dp(AppDesignSystem.Spacing.md),
                dp(AppDesignSystem.Spacing.xs), dp(AppDesignSystem.Spacing.md)
            )
            elevation = 0f
        }
        learningHero.addView(TextView(this).apply {
            text = "IL TUO PERCORSO  /  学习路径"
            textSize = AppDesignSystem.Typography.captionSp
            letterSpacing = 0.12f
            setTextColor(AppDesignSystem.Colors.accentStrong)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        })
        learningHero.addView(TextView(this).apply {
            text = "意大利语学习中心"
            textSize = 27f
            setTextColor(AppDesignSystem.Colors.textPrimary)
            typeface = android.graphics.Typeface.create("sans-serif-semibold", android.graphics.Typeface.NORMAL)
            setPadding(0, dp(5), 0, dp(4))
        })
        learningHero.addView(TextView(this).apply {
            text = "从 A1 到 B2，循序练习词汇、语法、阅读、口语与真实生活表达。中文用于辅助理解。"
            textSize = AppDesignSystem.Typography.bodySmallSp
            setTextColor(AppDesignSystem.Colors.textSecondary)
        })
        learningContent.addView(learningHero)
        learningOverview.apply {
            textSize = 13f
            setTextColor(AppDesignSystem.Colors.accentStrong)
            setPadding(dp(AppDesignSystem.Spacing.md), dp(AppDesignSystem.Spacing.sm), dp(AppDesignSystem.Spacing.md), dp(AppDesignSystem.Spacing.sm))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(AppDesignSystem.Colors.accentSoft)
                cornerRadius = dp(AppDesignSystem.Radius.cardDp).toFloat()
                setStroke(dp(1), AppDesignSystem.Colors.border)
            }
        }
        learningContent.addView(learningOverview)
        fun addLearningAction(title: String, description: String, action: () -> Unit) {
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(13), dp(8), dp(13))
                minimumHeight = dp(72)
                isClickable = true
                isFocusable = true
                contentDescription = "$title。$description"
                foreground = android.util.TypedValue().let { value ->
                    if (this@MainActivity.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)) {
                        this@MainActivity.getDrawable(value.resourceId)
                    } else null
                }
                setOnClickListener { action() }
            }
            val copy = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            copy.addView(TextView(this).apply {
                text = title
                textSize = 16f
                setTextColor(AppDesignSystem.Colors.textPrimary)
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            })
            copy.addView(TextView(this).apply {
                text = description
                textSize = AppDesignSystem.Typography.captionSp
                setTextColor(AppDesignSystem.Colors.textSecondary)
                setPadding(0, dp(4), 0, 0)
            })
            tile.addView(copy)
            tile.addView(TextView(this).apply {
                text = "›"
                textSize = 27f
                gravity = Gravity.CENTER
                setTextColor(AppDesignSystem.Colors.accentStrong)
                contentDescription = "打开"
            }, LinearLayout.LayoutParams(dp(32), dp(40)))
            learningContent.addView(tile, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            learningContent.addView(View(this).apply {
                setBackgroundColor(AppDesignSystem.Colors.border)
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)
            ).apply {
                marginStart = dp(12)
                marginEnd = dp(12)
            })
        }
        addLearningAction("A1 — B2 分级词汇", "按等级和主题学习单词，查看释义、例句并进行答题练习") {
            showVocabularyNotebook()
        }
        addLearningAction("循序渐进课程", "按 A1–B2 单元学习；完成课程和小测后解锁下一课") {
            showItalianCurriculum()
        }
        addLearningAction("今日到期复习", "根据实际记忆计划列出已经学过且到期的词汇") {
            showDueVocabulary()
        }
        addLearningAction("错词本", "复习答错词汇；连续答对后自动解除错词标记") {
            showVocabularyMistakes()
        }
        addLearningAction("课程测验错题", "查看 A1–B2 单元测验中答错的题目、正确答案和解释") {
            showItalianCourseQuizMistakes()
        }
        addLearningAction("学习数据总览", "查看词汇练习与语法纠错记录") {
            showItalianLearningDashboard()
        }
        addLearningAction("今日学习计划", "查看每日目标和任务完成情况") {
            showItalianStudyPlan()
        }
        fun prepareLearningPrompt(prompt: String) {
            // Build a small, evidence-based learner profile from encrypted local practice history.
            // One isolated mistake is not enough to label a topic as a weakness.
            runMemoryTask(
                operation = {
                    ItalianLearningAdaptation.buildContext(
                        memoryStore.vocabulary(),
                        memoryStore.italianCourseQuizMistakes(),
                        memoryStore.italianGrammarCorrections(limit = ItalianLearningAdaptation.GRAMMAR_HISTORY_LIMIT)
                    )
                },
                onSuccess = { adaptation ->
                    chatTabButton.performClick()
                    input.setText(ItalianLearningAdaptation.appendContext(prompt, adaptation))
                    input.setSelection(input.text.length)
                    engineStatus.text = if (adaptation.isBlank()) {
                        "练习内容已准备好。检查后点击发送，即可开始意大利语练习。"
                    } else {
                        "已结合本机学习记录调整练习重点。检查内容后点击发送即可开始。"
                    }
                }
            )
        }
        addLearningAction("情景角色扮演", "在餐厅、商店、交通和日常生活中进行逐轮意大利语对话") {
            prepareLearningPrompt("请和我进行意大利语情景角色扮演。根据 A1–B2 学习者水平逐步调整难度。你先扮演真实场景中的对话对象，每次只说一句自然的意大利语，等我回答后再继续；发现错误时先给出自然表达，再用中文简短解释。")
        }
        addLearningAction("语法讲解与纠错", "用意大利语例句说明语法；确认后可手动保存纠错记录") {
            prepareLearningPrompt("请进行意大利语语法教学。先给我一道适合初中级学习者的题目，等我回答后指出错误、给出正确表达和中文解释，并补充一个生活化例句。一次只练一个知识点。结束时整理原句、修正句和解释，并提醒我可在学习总览中手动保存；不要声称已自动保存。")
        }
        addLearningAction("阅读与写作练习", "阅读短篇意大利语文本，练习理解、造句和表达") {
            prepareLearningPrompt("请安排一组意大利语阅读与写作练习。先给我一段原创、难度适中的短文，不要立刻给中文翻译；随后一次问我一个理解问题，再让我写一句自己的意大利语表达，最后逐项纠正并用中文解释。")
        }
        addLearningAction("本地语音口语练习", "使用本机语音识别和语音回复进行意大利语交流") {
            chatTabButton.performClick()
            startVoiceConversationTurn()
        }
        addLearningAction("图片识字与场景学习", "拍摄菜单、路牌或商品标签，识别并学习真实意大利语") {
            chatTabButton.performClick()
            chooseTutorImage()
        }
        learningScroll.addView(learningContent)
        val toolsContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(12), dp(8), dp(28))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val toolsHero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                dp(AppDesignSystem.Spacing.xs),
                dp(AppDesignSystem.Spacing.sm),
                dp(AppDesignSystem.Spacing.xs),
                dp(AppDesignSystem.Spacing.md)
            )
            elevation = 0f
        }
        toolsHero.addView(TextView(this).apply {
            text = "STRUMENTI  /  PERSONALIZZA"
            textSize = AppDesignSystem.Typography.captionSp
            letterSpacing = 0.12f
            setTextColor(AppDesignSystem.Colors.accentStrong)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        })
        toolsHero.addView(TextView(this).apply {
            text = "工具中心"
            textSize = 27f
            setTextColor(AppDesignSystem.Colors.textPrimary)
            typeface = android.graphics.Typeface.create("sans-serif-semibold", android.graphics.Typeface.NORMAL)
            setPadding(0, dp(5), 0, dp(3))
        })
        toolsHero.addView(TextView(this).apply {
            text = "管理 AI、语音、图片识别与设备设置。"
            textSize = AppDesignSystem.Typography.bodySmallSp
            setTextColor(AppDesignSystem.Colors.textSecondary)
        })
        toolsContent.addView(toolsHero)
        toolsScroll.addView(toolsContent)
        contentFrame.addView(chatScreen, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        contentFrame.addView(toolsScroll, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        contentFrame.addView(learningScroll, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        root.addView(contentFrame, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        // Keep all destinations visually consistent; the selected tab uses a soft tint.
        fun updateNavigation(selectedTab: String) {
            val tabs: List<Pair<TextView, String>> = listOf(
                chatTabButton to "chat",
                learningTabButton to "learning",
                toolsTabButton to "tools"
            )
            tabs.forEach { (tab, key) ->
                val selected = selectedTab == key
                tab.background = AppDesignSystem.roundedSurface(
                    this@MainActivity,
                    AppDesignSystem.Radius.controlDp,
                    if (selected) AppDesignSystem.Colors.surfaceSelected else android.graphics.Color.TRANSPARENT,
                    if (selected) AppDesignSystem.Colors.border else null
                )
                tab.setTextColor(if (selected) AppDesignSystem.Colors.accentStrong else AppDesignSystem.Colors.textSecondary.toInt())
                tab.typeface = android.graphics.Typeface.create(
                    "sans-serif-medium", android.graphics.Typeface.NORMAL
                )
            }
        }
        fun showMainTab(tab: String) {
            chatScreen.visibility = if (tab == "chat") View.VISIBLE else View.GONE
            learningScroll.visibility = if (tab == "learning") View.VISIBLE else View.GONE
            toolsScroll.visibility = if (tab == "tools") View.VISIBLE else View.GONE
            updateNavigation(tab)
            if (tab == "learning") {
                runMemoryTask(
                    operation = {
                        memoryStore.ensureVocabularyCatalog(VocabularyCatalog.entries)
                        val cards = memoryStore.vocabulary()
                        val now = System.currentTimeMillis()
                        val due = cards.count { VocabularyReview.isDueForReview(it, now) }
                        val mistakes = cards.count { it.mistakeActive }
                        val practiced = cards.count { it.repetitions > 0 || it.lapses > 0 }
                        "${cards.size} 个词条 · 已练习 $practiced · 待复习 $due · 错词 $mistakes"
                    },
                    onSuccess = { learningOverview.text = it },
                    onFailure = { learningOverview.text = "学习数据暂时无法读取，请稍后重试。" }
                )
            }
        }
        updateNavigation("chat")
        chatTabButton.setOnClickListener { showMainTab("chat") }
        navigateToChatTab = { chatTabButton.performClick() }
        learningTabButton.setOnClickListener { showMainTab("learning") }
        toolsTabButton.setOnClickListener { showMainTab("tools") }

        modeButton = Button(this).apply {
            text = if (italianMode) "语音识别默认语言：意大利语" else "语音识别默认语言：中文"
            contentDescription = "切换系统语音识别默认语言；克隆朗读会自动按文本选择对应语言的声音档案，离线 Whisper 识别语言请在离线语音识别设置中单独选择"
            setOnClickListener {
                italianMode = !italianMode
                voiceSettingsPrefs.edit().putBoolean("italian_mode", italianMode).apply()
                text = if (italianMode) "语音识别默认语言：意大利语" else "语音识别默认语言：中文"
            }
        }
        toolsContent.addView(TextView(this).apply { text = "应用设置"; textSize = 16f; setPadding(0, dp(8), 0, dp(4)) })
        toolsContent.addView(modeButton)
        val appearanceModeButton = Button(this).apply {
            fun refreshLabel() {
                val label = when (appearancePrefs.getString("theme_mode", "light")) {
                    "dark" -> "深色"
                    "system" -> "跟随系统"
                    else -> "浅色"
                }
                text = "界面主题：$label"
                contentDescription = "当前界面主题：$label。点击更改浅色、深色或跟随系统。"
            }
            refreshLabel()
            setOnClickListener {
                val modes = arrayOf("浅色", "深色", "跟随系统")
                val values = arrayOf("light", "dark", "system")
                val selected = values.indexOf(appearancePrefs.getString("theme_mode", "light")).coerceAtLeast(0)
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("选择界面主题")
                    .setSingleChoiceItems(modes, selected) { dialog, which ->
                        val hasActiveWork = localEngine.isGenerating ||
                            memorySendInProgress || backupBusy || pendingBackupRestore ||
                            asrBusy || asrRecorder.isCaptureActive() ||
                            voiceImportInProgress || voicePrepareInProgress ||
                            nativeTtsBusy || nativeTtsLoadInProgress ||
                            AppStorageCoordinator.asrModelInstallInProgress ||
                            activeTestCenterOrchestrator?.isRunning() == true ||
                            activeChatLease != null || offlineAsrLease != null ||
                            activeBackboneDownloadId >= 0L || activeDecoderDownloadId >= 0L ||
                            clonedAudioTrack?.playState == AudioTrack.PLAYSTATE_PLAYING ||
                            speechQueueExecutor.activeCount > 0
                        if (hasActiveWork) {
                            engineStatus.text = "当前有语音、模型、AI、备份或测试任务正在运行。为避免中断，请等待任务结束后再切换主题。"
                            dialog.dismiss()
                            return@setSingleChoiceItems
                        }
                        appearancePrefs.edit().putString("theme_mode", values[which]).apply()
                        dialog.dismiss()
                        recreate()
                    }
                    .setNegativeButton("取消", null)
                    .show()
            }
        }
        toolsContent.addView(appearanceModeButton)

        learningModeButton = Button(this).apply {
            text = if (learningModeEnabled) "学习模式：开启" else "学习模式：关闭"
            setOnClickListener {
                if (localEngine.isGenerating || memorySendInProgress || backupBusy || AppStorageCoordinator.storageOperationsBlocked) {
                    engineStatus.text = "请等待当前回复或记忆操作完成后再切换学习模式。"
                    return@setOnClickListener
                }
                learningModeEnabled = !learningModeEnabled
                learningPrefs.edit().putBoolean("enabled", learningModeEnabled).apply()
                text = if (learningModeEnabled) "学习模式：开启" else "学习模式：关闭"
                learningFocusButton.isEnabled = learningModeEnabled
                runMemoryTask(
                    operation = { memoryStore.contextForModel() },
                    onSuccess = { context ->
                        localEngine.configureLearningMode(
                            learningModeEnabled, learningFocus, context, level = learningLevel
                        ) { status -> runOnUiThread { if (!activityDestroyed) engineStatus.text = status } }
                    },
                    onFailure = {
                        localEngine.configureLearningMode(learningModeEnabled, learningFocus, "", level = learningLevel) { }
                    }
                )
            }
        }
        learningFocusButton = Button(this).apply {
            text = "主题：$learningFocus"
            isEnabled = learningModeEnabled
            setOnClickListener {
                if (localEngine.isGenerating || memorySendInProgress || backupBusy || AppStorageCoordinator.storageOperationsBlocked) {
                    engineStatus.text = "请等待当前回复或记忆操作完成后再更换学习主题。"
                    return@setOnClickListener
                }
                val topics = ItalianLearningPolicy.topics.toTypedArray()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("选择意大利语学习主题")
                    .setItems(topics) { _, which ->
                        learningFocus = topics[which]
                        learningPrefs.edit().putString("focus", learningFocus).apply()
                        text = "主题：$learningFocus"
                        if (learningModeEnabled) {
                            runMemoryTask(
                                operation = { memoryStore.contextForModel() },
                                onSuccess = { context ->
                                    localEngine.configureLearningMode(
                                        true, learningFocus, context, level = learningLevel
                                    ) { status -> runOnUiThread { if (!activityDestroyed) engineStatus.text = status } }
                                },
                                onFailure = {
                                    localEngine.configureLearningMode(true, learningFocus, "", level = learningLevel) { }
                                }
                            )
                        }
                    }
                    .setNegativeButton("取消", null)
                    .show()
            }
        }
        toolsContent.addView(TextView(this).apply {
            text = "意大利语学习"
            textSize = 18f
            setPadding(0, 4, 0, 4)
        })
        val learningControls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        learningControls.addView(learningModeButton, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ))
        learningControls.addView(learningFocusButton, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ))
        learningLevelButton = Button(this).apply {
            text = "等级：$learningLevel"
            contentDescription = "选择本地和云端意大利语教师等级 A1、A2、B1 或 B2"
            setOnClickListener {
                if (localEngine.isGenerating || cloudTutorProviderClient.isGenerating || memorySendInProgress || backupBusy || AppStorageCoordinator.storageOperationsBlocked
                ) {
                    engineStatus.text = "请等待当前教学或记忆操作完成后再调整学习等级。"
                    return@setOnClickListener
                }
                val levels = ItalianLearningLevel.ALL.toTypedArray()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("选择意大利语学习等级")
                    .setItems(levels) { _, which ->
                        learningLevel = ItalianLearningLevel.normalize(levels[which])
                        learningPrefs.edit().putString("level", learningLevel).apply()
                        text = "等级：$learningLevel"
                        if (learningModeEnabled) {
                            localEngine.configureLearningMode(
                                learningModeEnabled, learningFocus, level = learningLevel
                            ) { status -> runOnUiThread { if (!activityDestroyed) engineStatus.text = status } }
                        } else {
                            engineStatus.text = "已保存学习等级 $learningLevel；开启学习模式后，本地教师和云端教师都会按该等级调整教学难度。"
                        }
                    }
                    .setNegativeButton("取消", null)
                    .show()
            }
        }
        // Keep the level selector on its own row so Chinese labels remain readable
        // on narrow phones instead of squeezing three controls into one line.
        toolsContent.addView(learningControls)
        toolsContent.addView(learningLevelButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(6)
        })

        toolsContent.addView(TextView(this).apply {
            text = "本地模型"
            textSize = 16f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(AppDesignSystem.Colors.surface.toInt())
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), AppDesignSystem.Colors.border.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
                bottomMargin = dp(4)
            }
        })
        downloadButton = Button(this).apply {
            text = "下载本地模型（约 614 MB）"
            setOnClickListener { installModel() }
        }
        toolsContent.addView(downloadButton)

        // New BYOK settings are isolated from the retired managed/legacy provider UI.
        toolsContent.addView(TextView(this).apply {
            text = "个人云端模型"
            textSize = 16f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setPadding(dp(14), dp(14), dp(14), dp(6))
        })
        toolsContent.addView(TextView(this).apply {
            text = "Gemini 主力 · Groq 备用 · 本地 Qwen 兜底。聊天已接入本地路由：按独立授权使用云端模型，云端不可用时回退本地 Qwen。未配置或未授权的云端服务不会收到对话。"
            textSize = 12.5f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            setPadding(dp(14), 0, dp(14), dp(6))
        })
        toolsContent.addView(Button(this).apply {
            text = "管理 Gemini / Groq 设置"
            contentDescription = "打开 Gemini 和 Groq API 密钥、隐私授权、免费方案确认和连接测试"
            AppDesignSystem.styleToolButton(this@MainActivity, this, primary = true)
            setOnClickListener {
                startActivity(Intent(this@MainActivity, CloudProviderSettingsActivity::class.java))
            }
        })

        toolsContent.addView(TextView(this).apply { text = "离线语音识别"; textSize = 16f; setPadding(0, dp(8), 0, dp(4)) })
        val asrCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(AppDesignSystem.Colors.surface.toInt())
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), AppDesignSystem.Colors.border.toInt())
            }
        }
        asrCard.addView(TextView(this).apply {
            text = "VOICE INPUT  ·  LOCAL ONLY"
            textSize = 10f
            letterSpacing = 0.08f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        })
        asrCard.addView(TextView(this).apply {
            text = "离线语音识别"
            textSize = 19f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-semibold", android.graphics.Typeface.NORMAL)
            setPadding(0, dp(4), 0, dp(1))
        })
        asrCard.addView(TextView(this).apply {
            text = "Whisper tiny · 意大利语（中文辅助输入可选）"
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary)
        })
        asrStatus = TextView(this).apply {
            textSize = 13f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            text = if (asrModelManager.isInstalled()) "模型已安装并校验，录音只在本机处理。" else "首次使用需下载约 116 MB；安装后支持断网识别。"
            setPadding(0, dp(9), 0, dp(9))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        asrCard.addView(asrStatus)
        asrRuntimeStatus = TextView(this).apply {
            textSize = 11f
            setTextColor(AppDesignSystem.Colors.textSecondary)
            setPadding(0, 0, 0, dp(8))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        asrCard.addView(asrRuntimeStatus)
        asrProgressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            isIndeterminate = false
            visibility = View.GONE
            progressTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.accent.toInt())
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.surfaceMuted.toInt())
            contentDescription = "离线语音模型下载进度"
        }
        asrCard.addView(asrProgressBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(7)
        ).apply { bottomMargin = dp(10) })
        val asrControls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        asrModeButton = Button(this).apply {
            text = asrModeLabel(asrMode)
            isAllCaps = false
            setTextColor(AppDesignSystem.Colors.accentStrong.toInt())
            backgroundTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.accentSoft.toInt())
            setOnClickListener { chooseAsrMode() }
        }
        asrControls.addView(asrModeButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f))
        asrDownloadButton = Button(this).apply {
            text = when { asrModelManager.isInstalled() -> "模型已安装"; asrModelManager.hasPendingArchive() -> "继续下载"; else -> "下载模型" }
            isAllCaps = false
            setTextColor(AppDesignSystem.Colors.surface.toInt())
            backgroundTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.accent.toInt())
            setOnClickListener { installOfflineAsrModel() }
        }
        asrControls.addView(asrDownloadButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f))
        asrCard.addView(asrControls)
        asrCancelButton = Button(this).apply {
            text = "取消下载"
            visibility = View.GONE
            setOnClickListener {
                val pending = pendingAsrInstallRequest
                if (pending != null) {
                    pending.cancel()
                    pendingAsrInstallRequest = null
                    if (pending.isGranted) {
                        // The grant callback is queued on the main thread; mark it
                        // for cancellation before it can start the actual transfer.
                        cancelAsrInstallOnGrant = true
                        asrCancelButton.isEnabled = false
                        asrCancelButton.text = "正在取消…"
                        asrDownloadButton.isEnabled = false
                        asrStatus.text = "正在取消等待设备资源的安装请求…"
                        return@setOnClickListener
                    }
                    asrCancelButton.visibility = View.GONE
                    asrCancelButton.isEnabled = true
                    asrCancelButton.text = "取消下载"
                    asrDownloadButton.isEnabled = true
                    asrDownloadButton.text = if (asrModelManager.hasPendingArchive()) {
                        "继续下载 / 安装离线模型"
                    } else {
                        "下载离线识别模型"
                    }
                    asrStatus.text = "已取消等待设备资源。"
                    asrProgressBar.visibility = View.GONE
                } else if (AppStorageCoordinator.asrModelInstallInProgress) {
                    isEnabled = false
                    text = "正在取消…"
                    asrModelManager.cancel()
                    asrStatus.text = "正在中断网络并保留已下载部分。"
                }
            }
        }
        asrCard.addView(asrCancelButton.apply {
            isAllCaps = false
            setTextColor(AppDesignSystem.Colors.danger.toInt())
            backgroundTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.dangerSoft)
        })
        toolsContent.addView(asrCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })

        val voiceCenterCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.cardDp,
                AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
            )
            elevation = 0f
        }
        voiceCenterCard.addView(TextView(this).apply {
            text = "VOICE CENTER  ·  PRIVATE ON-DEVICE PROFILES"
            textSize = 10f
            letterSpacing = 0.08f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        })
        voiceCenterCard.addView(TextView(this).apply {
            text = "我的声音"
            textSize = 20f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-semibold", android.graphics.Typeface.NORMAL)
            setPadding(0, dp(4), 0, dp(3))
        })
        voiceCenterCard.addView(TextView(this).apply {
            text = "请仅导入你本人或已获明确授权的清晰人声音频。中文与意大利语档案独立保存；朗读只使用对应的克隆声音，缺少档案时会停止，不切换系统声音。音频仅保存在本机，无需在应用内录音。"
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
        })
        voiceStatus = TextView(this).apply {
            textSize = 13f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            text = "尚未导入声音文件"
            setPadding(0, dp(10), 0, dp(8))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        voiceCenterCard.addView(voiceStatus)

        fun addLanguageVoiceControls(language: String, title: String) {
            val profileCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(11), dp(12), dp(11))
                background = AppDesignSystem.roundedSurface(
                    this@MainActivity, AppDesignSystem.Radius.controlDp,
                    AppDesignSystem.Colors.surfaceSoft.toInt(), AppDesignSystem.Colors.border.toInt()
                )
                elevation = 0f
            }
            profileCard.addView(TextView(this).apply {
                text = "${title}声音档案"
                textSize = 15f
                setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            })
            profileCard.addView(TextView(this).apply {
                text = if (language == "zh") "用于中文朗读和中文辅助解释" else "用于意大利语朗读"
                textSize = 11f
                setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
                setPadding(0, dp(2), 0, dp(8))
            })
            val profileStatus = TextView(this).apply {
                text = voiceSampleStatusText(language)
                textSize = 12f
                setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
                setPadding(0, 0, 0, dp(8))
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            }
            if (language == "zh") chineseVoiceProfileStatus = profileStatus
            else italianVoiceProfileStatus = profileStatus
            profileCard.addView(profileStatus)
            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            actions.addView(Button(this).apply {
                text = "导入并创建档案"
                contentDescription = "导入本人或已获授权的${title}语音参考音频并创建声音档案"
                AppDesignSystem.styleToolButton(this@MainActivity, this, primary = true)
                setOnClickListener {
                    selectedVoiceLanguage = language
                    refreshVoiceSampleStatus()
                    chooseVoiceAudioFile(language)
                }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f))
            actions.addView(Button(this).apply {
                text = "删除"
                contentDescription = "删除已保存的${title}声音档案"
                AppDesignSystem.styleToolButton(this@MainActivity, this, destructive = true)
                setOnClickListener {
                    selectedVoiceLanguage = language
                    refreshVoiceSampleStatus()
                    deleteVoiceSample(language)
                }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.65f).apply {
                marginStart = dp(8)
            })
            profileCard.addView(actions)
            voiceCenterCard.addView(profileCard, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) })
        }
        // Mixed speech selects the matching zh/it embedding at language-segment boundaries.
        // The user imports one source audio file for each language; no in-app voice recording is needed.
        addLanguageVoiceControls("zh", "中文")
        addLanguageVoiceControls("it", "意大利语")
        voiceCenterCard.addView(Button(this).apply {
            text = "声音音色对照试听（CFG 1.0 / 1.5）"
            contentDescription = "使用同一声音档案、文本和随机种子，先后试听两种合成参数"
            AppDesignSystem.styleToolButton(this@MainActivity, this)
            setOnClickListener {
                val languages = listOf("zh", "it").filter { hasUsableVoiceEmbedding(it) }
                if (languages.isEmpty()) {
                    AlertDialog.Builder(this@MainActivity)
                        .setMessage("没有可用于对照试听的中文或意大利语声音档案。请先导入音频并完成特征提取。")
                        .setPositiveButton("关闭", null).show()
                } else {
                    val labels = languages.map { voiceLanguageLabel(it) }.toTypedArray()
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("选择声音档案")
                        .setItems(labels) { _, index ->
                            val language = languages[index]
                            AlertDialog.Builder(this@MainActivity)
                                .setTitle("确认进行参数对照试听")
                                .setMessage("将使用同一段" + labels[index] +
                                    "文本和固定随机种子，依次生成并播放 CFG 1.0 与 CFG 1.5 两段声音。不会录音、联网或保存生成音频。请在安静环境中试听。")
                                .setNegativeButton("取消", null)
                                .setPositiveButton("开始试听") { _, _ ->
                                    runSpeakerCfgAbComparison(language)
                                }
                                .show()
                        }
                        .setNegativeButton("取消", null)
                        .show()
                }
            }
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })
        toolsContent.addView(voiceCenterCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })

        val voiceModelCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.cardDp,
                AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
            )
            elevation = 0f
        }
        voiceModelCard.addView(TextView(this).apply {
            text = "MODEL LIFECYCLE"
            textSize = 10f
            letterSpacing = 0.08f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
        })
        voiceModelCard.addView(TextView(this).apply {
            text = "语音模型"
            textSize = 17f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-semibold", android.graphics.Typeface.NORMAL)
            setPadding(0, dp(3), 0, dp(3))
        })
        voiceModelCard.addView(TextView(this).apply {
            text = "说话人特征模型用于创建档案；ZONOS3 模型用于本机克隆语音合成。两者可分别管理。"
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            setPadding(0, 0, 0, dp(8))
        })
        speakerEncoderButton = Button(this).apply {
            text = if (speakerEncoderFile.isFile) "检查说话人特征模型" else "下载说话人特征模型（约 45 MB）"
            contentDescription = "检查或下载说话人特征提取模型，约 45 MB"
            AppDesignSystem.styleToolButton(this@MainActivity, this)
            setOnClickListener { installSpeakerEncoder() }
        }
        voiceModelCard.addView(speakerEncoderButton)
        ttsModelButton = Button(this).apply {
            val backboneExists = TtsModelStore.file(this@MainActivity, TtsModelStore.backbone).isFile
            val decoderExists = TtsModelStore.file(this@MainActivity, TtsModelStore.decoder).isFile
            text = if (backboneExists && decoderExists) "检查并加载本地语音模型" else "下载语音合成模型（约 1.12 GB）"
            contentDescription = "检查、加载或下载 ZONOS3 本地语音合成模型，约 1.12 GB"
            AppDesignSystem.styleToolButton(this@MainActivity, this, primary = true)
            setOnClickListener { installTtsModels() }
        }
        voiceModelCard.addView(ttsModelButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })
        voiceModelCard.addView(Button(this).apply {
            text = "模型管理 · 查看空间 / 删除 / 重新下载"
            contentDescription = "打开模型管理，查看占用空间、删除或重新下载模型"
            AppDesignSystem.styleToolButton(this@MainActivity, this)
            setOnClickListener { showModelManagement() }
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })
        toolsContent.addView(voiceModelCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })

        toolsContent.addView(TextView(this).apply {
            text = "长期记忆与总结"
            textSize = 16f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(AppDesignSystem.Colors.surface.toInt())
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), AppDesignSystem.Colors.border.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
                bottomMargin = dp(4)
            }
        })
        toolsContent.addView(Button(this).apply {
            text = "查看 / 管理长期记忆"
            setOnClickListener { showLongTermMemories() }
        })
        toolsContent.addView(Button(this).apply {
            text = "阶段总结 · 查看 / 新建 / 更新"
            setOnClickListener { showStageSummaries() }
        })
        toolsContent.addView(Button(this).apply {
            text = "自动滚动摘要 · 生成 / 更新"
            setOnClickListener { generateRollingSummary() }
        })
        toolsContent.addView(TextView(this).apply { text = "对话历史"; textSize = 15f; setPadding(0, dp(8), 0, dp(4)) })
        toolsContent.addView(Button(this).apply {
            text = "对话历史 · 搜索 / 删除 / 新对话"
            setOnClickListener { showConversationHistory() }
        })
        toolsContent.addView(TextView(this).apply { text = "备份与恢复"; textSize = 15f; setPadding(0, dp(8), 0, dp(4)) })
        toolsContent.addView(Button(this).apply {
            text = "学习数据加密备份 / 恢复（词汇、课程进度、阶段记录、错题、学习计划）"
            setOnClickListener { showPortableBackupMenu() }
        })
        toolsContent.addView(TextView(this).apply { text = "统一性能与测试中心"; textSize = 15f; setPadding(0, dp(8), 0, dp(4)) })
        toolsContent.addView(Button(this).apply {
            text = "性能与测试中心"
            setOnClickListener { showDevicePerformanceDiagnostics() }
        })
        toolsContent.addView(TextView(this).apply { text = "本机数据管理"; textSize = 15f; setPadding(0, dp(8), 0, dp(4)) })
        toolsContent.addView(Button(this).apply {
            text = "清除本机记忆"
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("清除本机记忆？")
                    .setMessage("这会删除本机对话历史、长期记忆和阶段总结；保留词汇本及复习记录、课程进度与阶段记录、课程测验错题、学习计划、语法纠错、声音档案和已下载模型。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("清除") { _, _ ->
                        if (localEngine.isGenerating || cloudTutorProviderClient.isGenerating || memorySendInProgress || backupBusy || AppStorageCoordinator.storageOperationsBlocked
                        ) {
                            engineStatus.text = "请等待当前 AI 回复、备份恢复或记忆操作完成后，再清除记忆。"
                            return@setPositiveButton
                        }
                        engineStatus.text = "正在安全清除本机记忆…"
                        runMemoryTask(
                            operation = {
                                // Clear only conversation/facts/summaries. Keep all learning
                                // records in the same encrypted store.
                                memoryStore.forget("")
                                memoryStore.contextForModel()
                            },
                            onSuccess = { context ->
                                localEngine.resetConversation(context) { status ->
                                    runOnUiThread { engineStatus.text = status }
                                }
                                conversation.removeAllViews()
                                lastAssistantReply = ""
                                addViewMessage("对话历史、长期记忆和阶段总结已清除；词汇与学习进度均已保留。", false)
                            }
                        )
                    }
                    .show()
            }
        })

        // Capture existing feature cards before rebuilding the Tool Center navigation.
        // Their controls are styled once and then moved into their destination pages.
        val toolItems = (0 until toolsContent.childCount).map { toolsContent.getChildAt(it) }
        fun styleToolButtons(view: View) {
            if (view === asrCard) return
            if (view is Button) {
                val label = view.text?.toString().orEmpty()
                AppDesignSystem.styleToolButton(
                    this, view,
                    primary = label.startsWith("下载本地模型") || label.contains("导入并准备"),
                    destructive = label.contains("清除本机记忆")
                )
            } else if (view is ViewGroup) {
                for (index in 0 until view.childCount) styleToolButtons(view.getChildAt(index))
            }
        }
        toolItems.forEach(::styleToolButtons)
        toolsContent.removeAllViews()
        toolsContent.orientation = LinearLayout.VERTICAL
        toolsContent.setPadding(
            dp(AppDesignSystem.Spacing.xxs), dp(AppDesignSystem.Spacing.sm),
            dp(AppDesignSystem.Spacing.xxs), dp(AppDesignSystem.Spacing.xl)
        )
        toolsContent.setBackgroundColor(AppDesignSystem.Colors.canvas)

        // Keep this list aligned with the actual legacy headings above: Tool Center feature
        // cards resolve their content by these exact titles, not by the displayed feature name.
        val sectionTitles = setOf(
            "应用设置", "意大利语学习", "本地模型", "联网 AI（免费额度优先）", "个人云端模型",
            "离线语音识别", "我的声音（仅保存在本机）", "语音模型管理",
            "长期记忆与总结", "对话历史", "备份与恢复", "性能与测试中心", "本机数据管理"
        )
        val sectionCards = linkedMapOf<String, LinearLayout>()
        var activeCard: LinearLayout? = null
        fun newSection(title: String) {
            activeCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(
                    dp(AppDesignSystem.Spacing.md), dp(AppDesignSystem.Spacing.sm),
                    dp(AppDesignSystem.Spacing.md), dp(AppDesignSystem.Spacing.md)
                )
                background = AppDesignSystem.roundedSurface(
                    this@MainActivity, AppDesignSystem.Radius.cardDp,
                    AppDesignSystem.Colors.surface, AppDesignSystem.Colors.border
                )
                elevation = 0f
            }
            sectionCards[title] = activeCard!!
            activeCard!!.addView(TextView(this).apply {
                text = title
                textSize = AppDesignSystem.Typography.sectionTitleSp
                setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                setPadding(0, 0, 0, dp(AppDesignSystem.Spacing.xs))
            })
        }
        toolItems.forEach { child ->
            if (child === toolsHero) return@forEach
            val heading = (child as? TextView)?.text?.toString()
            if (heading != null && heading in sectionTitles) {
                newSection(heading)
                return@forEach
            }
            if (activeCard == null) newSection("应用设置")
            if (child is Button) {
                child.apply {
                    isAllCaps = false
                    textSize = AppDesignSystem.Typography.bodySp
                    minHeight = dp(44)
                    setPadding(
                        dp(AppDesignSystem.Spacing.md), dp(AppDesignSystem.Spacing.xs),
                        dp(AppDesignSystem.Spacing.md), dp(AppDesignSystem.Spacing.xs)
                    )
                    val destructive = text?.toString()?.contains("清除") == true
                    setTextColor(if (destructive) AppDesignSystem.Colors.danger.toInt()
                        else AppDesignSystem.Colors.accentStrong.toInt())
                    backgroundTintList = android.content.res.ColorStateList.valueOf(
                        if (destructive) AppDesignSystem.Colors.dangerSoft
                        else AppDesignSystem.Colors.surfaceMuted.toInt()
                    )
                    stateListAnimator = null
                    elevation = 0f
                }
            }
            if (child is CheckBox) {
                child.apply {
                    textSize = AppDesignSystem.Typography.bodySmallSp
                    setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
                    minHeight = dp(48)
                    buttonTintList = android.content.res.ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(AppDesignSystem.Colors.accentStrong.toInt(), AppDesignSystem.Colors.border.toInt())
                    )
                }
            }
            val params = child.layoutParams as? LinearLayout.LayoutParams
                ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            params.topMargin = maxOf(params.topMargin, dp(2))
            params.bottomMargin = maxOf(params.bottomMargin, dp(3))
            activeCard!!.addView(child, params)
        }

        data class ToolFeature(val title: String, val description: String, val section: LinearLayout?)
        val categoryPages = linkedMapOf<String, LinearLayout>()
        val featurePages = linkedMapOf<String, LinearLayout>()
        val categoryFeatures = linkedMapOf<String, List<ToolFeature>>()
        fun sectionFeature(section: String, title: String, description: String) =
            ToolFeature(title, description, sectionCards[section])

        categoryFeatures["AI 与模型"] = listOf(
            sectionFeature("本地模型", "本地 AI 模型", "下载、校验和管理本地教学模型。"),
            sectionFeature("个人云端模型", "云端 AI 服务", "管理 Gemini、Groq 授权和服务状态。")
        )
        categoryFeatures["语音中心"] = listOf(
            sectionFeature("离线语音识别", "离线语音识别", "管理 Whisper 模型与中文、意大利语识别。"),
            sectionFeature("我的声音（仅保存在本机）", "声音克隆", "管理中文和意大利语声音档案。"),
            sectionFeature("语音模型管理", "语音模型管理", "管理说话人编码器和语音合成模型。")
        )
        categoryFeatures["数据与存储"] = listOf(
            sectionFeature("长期记忆与总结", "长期记忆与总结", "查看记忆、阶段总结和自动摘要。"),
            sectionFeature("对话历史", "对话历史", "搜索、管理和删除本机对话。"),
            sectionFeature("备份与恢复", "备份与恢复", "创建或恢复加密学习数据备份。"),
            sectionFeature("本机数据管理", "本机数据管理", "管理本机记忆与数据清理。")
        )
        categoryFeatures["应用设置"] = listOf(
            sectionFeature("应用设置", "通用与语音偏好", "调整默认语音语言及应用内学习偏好。"),
            sectionFeature("意大利语学习", "学习模式设置", "调整学习模式、主题和 CEFR 难度。")
        )
        categoryFeatures["性能与测试中心"] = listOf(
            sectionFeature("性能与测试中心", "系统测试与诊断报告", "查看设备资源、模型驻留和运行诊断。")
        )
        val ocrFeaturePage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(20))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.cardDp,
                AppDesignSystem.Colors.surface, AppDesignSystem.Colors.border
            )
            addView(TextView(this@MainActivity).apply {
                text = "复用聊天中的图片识别流程，不重复建立第二套 OCR 引擎。"
                textSize = AppDesignSystem.Typography.bodySmallSp
                setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            })
            addView(Button(this@MainActivity).apply {
                text = "打开图片识别"
                contentDescription = "打开聊天中的图片选择和 OCR 识别流程"
                setOnClickListener {
                    navigateToChatTab()
                    showTutorAttachmentMenu()
                }
            })
        }
        categoryFeatures["图片与 OCR"] = listOf(
            ToolFeature("图片识别", "图片与 OCR", ocrFeaturePage)
        )

        fun makePageHeader(backLabel: String, action: () -> Unit): View {
            return Button(this).apply {
                text = "‹  $backLabel"
                isAllCaps = false
                contentDescription = "返回$backLabel"
                minHeight = dp(44)
                setTextColor(AppDesignSystem.Colors.accentStrong.toInt())
                background = AppDesignSystem.roundedSurface(
                    this@MainActivity, AppDesignSystem.Radius.controlDp,
                    AppDesignSystem.Colors.surfaceMuted, AppDesignSystem.Colors.border
                )
                stateListAnimator = null
                elevation = 0f
                setOnClickListener { action() }
            }
        }
        fun makeFeaturePage(category: String, feature: ToolFeature): LinearLayout {
            val page = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(10), dp(10), dp(24))
                setBackgroundColor(AppDesignSystem.Colors.canvas)
            }
            page.addView(makePageHeader(category) { showCategoryPage(category) })
            page.addView(TextView(this).apply {
                text = feature.title
                textSize = AppDesignSystem.Typography.pageTitleSp
                setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                typeface = android.graphics.Typeface.create("sans-serif-semibold", android.graphics.Typeface.NORMAL)
                setPadding(dp(3), dp(14), dp(3), dp(4))
            })
            page.addView(TextView(this).apply {
                text = feature.description
                textSize = AppDesignSystem.Typography.bodySmallSp
                setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
                setPadding(dp(3), 0, dp(3), dp(12))
            })
            feature.section?.let { content ->
                page.addView(content, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) })
            }
            return page
        }
        fun showFeature(category: String, feature: ToolFeature) {
            toolsNavStack.open("feature/" + category + "/" + feature.title)
            val key = category + "/" + feature.title
            val page = featurePages[key] ?: makeFeaturePage(category, feature).also { featurePages[key] = it }
            toolsContent.removeAllViews()
            toolsContent.addView(page)
            toolsScroll.post { toolsScroll.scrollTo(0, 0) }
        }
        fun makeCategoryPage(category: String, subtitle: String, features: List<ToolFeature>): LinearLayout {
            val page = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(10), dp(10), dp(24))
                setBackgroundColor(AppDesignSystem.Colors.canvas)
            }
            page.addView(makePageHeader("工具中心") { showToolHomePage() })
            page.addView(TextView(this).apply {
                text = category
                textSize = AppDesignSystem.Typography.pageTitleSp
                setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                typeface = android.graphics.Typeface.create("sans-serif-semibold", android.graphics.Typeface.NORMAL)
                setPadding(dp(3), dp(14), dp(3), dp(4))
            })
            page.addView(TextView(this).apply {
                text = subtitle
                textSize = AppDesignSystem.Typography.bodySmallSp
                setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
                setPadding(dp(3), 0, dp(3), dp(12))
            })
            features.forEachIndexed { index, feature ->
                val entry = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    isClickable = true
                    isFocusable = true
                    contentDescription = feature.title + "。" + feature.description
                    setPadding(dp(10), dp(15), dp(8), dp(15))
                    foreground = android.util.TypedValue().let { value ->
                        if (this@MainActivity.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)) {
                            this@MainActivity.getDrawable(value.resourceId)
                        } else null
                    }
                    setOnClickListener { showFeature(category, feature) }
                }
                val copy = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                copy.addView(TextView(this).apply {
                    text = feature.title
                    textSize = 16f
                    setTextColor(AppDesignSystem.Colors.textPrimary)
                    typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                })
                copy.addView(TextView(this).apply {
                    text = feature.description
                    textSize = AppDesignSystem.Typography.bodySmallSp
                    setTextColor(AppDesignSystem.Colors.textSecondary)
                    setPadding(0, dp(4), 0, 0)
                })
                entry.addView(copy)
                entry.addView(TextView(this).apply {
                    text = "›"
                    textSize = 27f
                    gravity = Gravity.CENTER
                    setTextColor(AppDesignSystem.Colors.accentStrong)
                    contentDescription = "打开"
                }, LinearLayout.LayoutParams(dp(32), dp(40)))
                page.addView(entry, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ))
                if (index < features.lastIndex) {
                    page.addView(View(this).apply {
                        setBackgroundColor(AppDesignSystem.Colors.border)
                    }, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1)
                    ).apply {
                        marginStart = dp(10)
                        marginEnd = dp(10)
                    })
                }
            }
            return page
        }
        val homePage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(24))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
            addView(toolsHero, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) })
        }
        showCategoryPage = { category ->
            toolsNavStack.open("category/" + category)
            val page = categoryPages[category]
            if (page != null) {
                toolsContent.removeAllViews()
                toolsContent.addView(page)
                toolsScroll.post { toolsScroll.scrollTo(0, 0) }
            }
        }
        showToolHomePage = {
            toolsNavStack.reset(TOOLS_HOME_KEY)
            toolsContent.removeAllViews()
            toolsContent.addView(homePage)
            toolsScroll.post { toolsScroll.scrollTo(0, 0) }
        }
        val categoryDefinitions = listOf(
            Triple("AI 与模型", "AI 服务和本地模型", "ai"),
            Triple("语音中心", "识别、合成和声音克隆", "voice"),
            Triple("图片与 OCR", "图片文字识别与讲解", "image"),
            Triple("数据与存储", "记忆、历史和加密备份", "data"),
            Triple("应用设置", "外观、语言和学习偏好", "settings"),
            Triple("性能与测试中心", "设备状态和系统测试", "test")
        )
        categoryDefinitions.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
            }
            pair.forEach { (category, subtitle, iconName) ->
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.START
                    isClickable = true
                    isFocusable = true
                    contentDescription = "$category。$subtitle"
                    minimumHeight = dp(154)
                    setPadding(dp(16), dp(16), dp(14), dp(14))
                    background = AppDesignSystem.roundedSurface(
                        this@MainActivity, AppDesignSystem.Radius.cardDp,
                        AppDesignSystem.Colors.surface, AppDesignSystem.Colors.border
                    )
                    foreground = android.util.TypedValue().let { value ->
                        if (theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)) {
                            getDrawable(value.resourceId)
                        } else null
                    }
                    elevation = 0f
                    setOnClickListener { showCategoryPage(category) }
                }
                tile.addView(ToolCategoryIconView(this, iconName), LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                    bottomMargin = dp(13)
                })
                tile.addView(TextView(this).apply {
                    text = category
                    textSize = 16f
                    setTextColor(AppDesignSystem.Colors.textPrimary)
                    typeface = android.graphics.Typeface.create("sans-serif-semibold", android.graphics.Typeface.NORMAL)
                    maxLines = 2
                })
                tile.addView(TextView(this).apply {
                    text = subtitle
                    textSize = AppDesignSystem.Typography.captionSp
                    setTextColor(AppDesignSystem.Colors.textSecondary)
                    maxLines = 2
                    setPadding(0, dp(5), 0, 0)
                })
                row.addView(tile, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (row.childCount == 0) marginEnd = dp(7) else marginStart = dp(7)
                })
            }
            homePage.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) })
            // Re-align the row after every layout pass. This also runs when the Tools
            // tab first becomes visible, so hidden startup views are not measured as zero.
            row.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                var rowCardHeight = 0
                for (index in 0 until row.childCount) {
                    rowCardHeight = maxOf(rowCardHeight, row.getChildAt(index).measuredHeight)
                }
                if (rowCardHeight > 0) {
                    for (index in 0 until row.childCount) {
                        val card = row.getChildAt(index)
                        if (card.minimumHeight < rowCardHeight) {
                            card.minimumHeight = rowCardHeight
                        }
                    }
                }
            }
        }
        categoryDefinitions.forEach { (category, subtitle, _) ->
            categoryPages[category] = makeCategoryPage(category, subtitle, categoryFeatures[category].orEmpty())
        }
        showToolHomePage()

        chatScroll = ScrollView(this).apply {
            isFillViewport = false
            isSmoothScrollingEnabled = true
            clipToPadding = false
        }
        // IME resize changes the viewport without necessarily changing input focus.
        // Re-anchor the latest conversation content after the resized layout settles.
        chatScroll.addOnLayoutChangeListener { view, left, top, right, bottom,
                                               oldLeft, oldTop, oldRight, oldBottom ->
            val heightChanged = (bottom - top) != (oldBottom - oldTop)
            if (heightChanged && ::input.isInitialized && input.hasFocus()) {
                view.post { (view as? ScrollView)?.fullScroll(View.FOCUS_DOWN) }
            }
        }
        conversation = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(5), dp(16), dp(5), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.surfaceSoft)
        }
        chatScroll.addView(conversation)
        chatScreen.addView(chatScroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(9), dp(8), dp(9), dp(8))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.composerDp,
                AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
            )
            elevation = 0f
            clipToPadding = false
        }
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
        }
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, 0)
        }
        input = EditText(this).apply {
            hint = "输入消息…"
            minLines = 1
            maxLines = 4
            minHeight = dp(48)
            setHorizontallyScrolling(false)
            includeFontPadding = false
            gravity = Gravity.TOP or Gravity.START
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND or
                android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
            isVerticalScrollBarEnabled = true
            textSize = 16f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            setHintTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            setPadding(dp(15), dp(12), dp(15), dp(12))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.cardDp,
                AppDesignSystem.Colors.surfaceSoft.toInt(), AppDesignSystem.Colors.border.toInt()
            )
        }
        lateinit var sendButton: android.widget.ImageButton
        val updateComposerAction = {
            val hasText = input.text?.toString()?.isNotBlank() == true
            val hasImage = pendingTutorImage != null
            val hasPayload = hasText || hasImage
            sendButton.setImageResource(
                if (hasPayload) R.drawable.ic_send_arrow_minimal else R.drawable.ic_voice_chat_minimal
            )
            sendButton.contentDescription = when {
                hasText && hasImage -> "发送文字和图片给 AI"
                hasImage -> "发送已选图片给 AI"
                hasText -> "发送当前文字给 AI"
                else -> "启动语音聊天"
            }
            sendButton.imageTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE)
        }
        refreshChatComposerAction = updateComposerAction
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) {
                updateComposerAction()
                if (suppressChatDraftPersistence) return
                chatDraftWritePending = true
                mainHandler.removeCallbacks(chatDraftPersistRunnable)
                mainHandler.postDelayed(chatDraftPersistRunnable, 450L)
            }
        })
        input.setOnEditorActionListener { _, actionId, event ->
            val sendAction = actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            val enterSend = event != null &&
                event.keyCode == android.view.KeyEvent.KEYCODE_ENTER &&
                event.action == android.view.KeyEvent.ACTION_UP && !event.isShiftPressed
            if (sendAction || enterSend) {
                sendMessage()
                true
            } else false
        }
        input.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
        }
        val attachmentButton = Button(this).apply {
            text = ""
            contentDescription = "添加图片或拍摄学习内容"
            gravity = Gravity.CENTER
            minWidth = dp(44)
            minHeight = dp(44)
            setPadding(0, 0, 0, 0)
            background = AppDesignSystem.roundedSurface(
                this@MainActivity,
                AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.surfaceMuted.toInt()
            )
            stateListAnimator = null
            elevation = 0f
            compoundDrawableTintList = android.content.res.ColorStateList.valueOf(
                AppDesignSystem.Colors.textSecondary.toInt()
            )
            setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_plus_minimal, 0, 0, 0)
            setOnClickListener { showTutorAttachmentMenu() }
        }
        inputRow.addView(attachmentButton, LinearLayout.LayoutParams(dp(44), dp(44)).apply {
            marginEnd = dp(5)
        })
        inputRow.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        dictationButton = Button(this).apply {
            text = ""
            contentDescription = "语音听写：点按开始或结束录音，识别文字填入输入框"
            gravity = Gravity.CENTER
            background = AppDesignSystem.roundedSurface(
                this@MainActivity,
                AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.surfaceMuted.toInt()
            )
            stateListAnimator = null
            elevation = 0f
            compoundDrawableTintList = android.content.res.ColorStateList.valueOf(
                AppDesignSystem.Colors.textSecondary.toInt()
            )
            setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_mic_minimal, 0, 0, 0)
            minWidth = dp(44)
            minHeight = dp(44)
            setPadding(0, 0, 0, 0)
            setOnClickListener { toggleSpeechDictation() }
        }
        inputRow.addView(dictationButton, LinearLayout.LayoutParams(dp(44), dp(44)).apply {
            marginStart = dp(4)
        })
        sendButton = android.widget.ImageButton(this).apply {
            contentDescription = "启动语音聊天"
            scaleType = ImageView.ScaleType.CENTER
            setPadding(0, 0, 0, 0)
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(AppDesignSystem.Colors.chatSendBlue)
            }
            stateListAnimator = null
            elevation = 0f
            imageTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE)
            setOnClickListener {
                if (input.text?.toString()?.isNotBlank() == true || pendingTutorImage != null) {
                    sendMessage()
                } else {
                    startVoiceConversationTurn()
                }
            }
        }
        updateComposerAction()
        inputRow.addView(sendButton, LinearLayout.LayoutParams(dp(44), dp(44)).apply {
            marginStart = dp(5)
        })
        cancelButton = Button(this).apply {
            text = "停止"
            isEnabled = false
            visibility = View.GONE
            contentDescription = "停止当前 AI 回复或语音播放"
            setOnClickListener { cancelCurrentResponse() }
        }
        inputRow.addView(cancelButton)

        tutorImageButton = Button(this).apply {
            text = "📷 识别图片"
            contentDescription = "Choose a photo of Italian text or a real-world sign for AI explanation"
            setOnClickListener {
                if (pendingTutorImage != null) {
                    removeTutorImageAttachment()
                } else {
                    chooseTutorImage()
                }
            }
        }
        // The image action is now grouped under the composer's plus button.
        tutorImageButton.visibility = View.GONE
        speechInputButton = Button(this).apply {
            text = "◉ 语音聊天"
            isAllCaps = false
            textSize = 13f
            setTextColor(AppDesignSystem.Colors.accentStrong.toInt())
            setPadding(dp(14), dp(9), dp(14), dp(9))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.surfaceMuted.toInt(), AppDesignSystem.Colors.border.toInt()
            )
            elevation = 0f
            contentDescription = "连续语音聊天：自动识别并发送、朗读 AI 回复，然后继续监听"
            setOnClickListener { startVoiceConversationTurn() }
        }
        // The microphone in the composer starts voice chat. Keep this legacy
        // controller hidden; long-press on the microphone still offers dictation.
        stopVoiceConversationButton = Button(this).apply {
            text = "结束语音"
            isAllCaps = false
            textSize = 13f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(AppDesignSystem.Colors.surfaceMuted.toInt())
                cornerRadius = dp(16).toFloat()
            }
            elevation = 0f
            contentDescription = "结束连续语音对话并停止本地麦克风监听"
            visibility = View.GONE
            setOnClickListener { stopVoiceConversation() }
        }
        actionRow.addView(stopVoiceConversationButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        actionRow.visibility = View.GONE
        controls.addView(inputRow)
        controls.addView(actionRow)
        tutorImagePreview = ImageView(this).apply {
            visibility = View.GONE
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            contentDescription = "待发送图片预览"
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(AppDesignSystem.Colors.surfaceSoft.toInt())
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), AppDesignSystem.Colors.border.toInt())
            }
            clipToOutline = true
        }
        controls.addView(tutorImagePreview, LinearLayout.LayoutParams(dp(116), dp(88)).apply {
            topMargin = dp(7)
        })
        tutorImageRotateButton = Button(this).apply {
            text = "旋转 90°"
            setOnClickListener { rotateTutorImage() }
        }
        tutorImageCropButton = Button(this).apply {
            text = "裁剪图片"
            setOnClickListener { chooseTutorImageCrop() }
        }
        tutorImageRemoveButton = Button(this).apply {
            text = "移除图片"
            contentDescription = "移除待发送图片并取消其识别或编辑"
            setOnClickListener { removeTutorImageAttachment() }
        }
        tutorImageEditRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            visibility = View.GONE
            addView(tutorImageRotateButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(tutorImageCropButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(4)
            })
            addView(tutorImageRemoveButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(4)
            })
        }
        controls.addView(tutorImageEditRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(2) })
        val composerParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(6)
            bottomMargin = dp(4)
        }
        chatScreen.addView(controls, composerParams)

        fun styleButtonsRecursively(view: View) {
            if (view is Button && view !== toolsTabButton && view !== learningTabButton) {
                val label = view.text?.toString().orEmpty()
                val isPrimary = label == "发送" || label.contains("开始学习") ||
                    label.contains("开始复习") || label.contains("继续下载 / 安装")
                val isDestructive = label.contains("删除") || label.contains("清除")
                val isStop = label == "停止" || label.contains("取消")
                view.isAllCaps = false
                view.textSize = AppDesignSystem.Typography.bodySmallSp
                view.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                view.maxLines = 2
                view.ellipsize = android.text.TextUtils.TruncateAt.END
                view.minHeight = dp(44)
                view.setPadding(dp(AppDesignSystem.Spacing.md), dp(AppDesignSystem.Spacing.sm), dp(AppDesignSystem.Spacing.md), dp(AppDesignSystem.Spacing.sm))
                view.setTextColor(when {
                    isPrimary -> AppDesignSystem.Colors.surface.toInt()
                    isDestructive -> AppDesignSystem.Colors.danger.toInt()
                    else -> AppDesignSystem.Colors.textPrimary.toInt()
                })
                view.background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(when {
                        isPrimary -> AppDesignSystem.Colors.accentStrong.toInt()
                        isDestructive -> AppDesignSystem.Colors.dangerSoft
                        isStop -> AppDesignSystem.Colors.stopSoft
                        else -> AppDesignSystem.Colors.surfaceSoft.toInt()
                    })
                    cornerRadius = dp(AppDesignSystem.Radius.controlDp).toFloat()
                    if (!isPrimary) setStroke(dp(1), when {
                        isDestructive -> AppDesignSystem.Colors.dangerBorder
                        isStop -> AppDesignSystem.Colors.stopBorder
                        else -> AppDesignSystem.Colors.surfaceMuted.toInt()
                    })
                }
                view.elevation = 0f
            }
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) styleButtonsRecursively(view.getChildAt(index))
            }
        }
        styleButtonsRecursively(root)
        // Keep the composer controls visually distinct: attachment and dictation
        // are quiet icon actions, Send is primary, and continuous voice is separate.
        attachmentButton.apply {
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            background = android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
            stateListAnimator = null
            elevation = 0f
        }
        dictationButton.apply {
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            background = android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
            stateListAnimator = null
            elevation = 0f
        }
        sendButton.apply {
            imageTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(AppDesignSystem.Colors.chatSendBlue)
            }
            stateListAnimator = null
            elevation = 0f
        }
        speechInputButton.apply {
            textSize = 13f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.surfaceMuted.toInt(), AppDesignSystem.Colors.border.toInt()
            )
        }
        setContentView(root)
        androidx.core.view.ViewCompat.requestApplyInsets(root)
        if (AppStorageCoordinator.beginRestoreRecovery()) {
            try {
                memoryExecutor.execute({
                    PortableAppBackup(cacheDir, voiceDirectory, memoryStore, voicePrefs, voiceVault)
                        .recoverInterruptedRestore()
                }) { result ->
                    result.fold(
                        onSuccess = { recovered ->
                            AppStorageCoordinator.backupRecoveryFailed = false
                            AppStorageCoordinator.completeRestoreRecovery(recovered)
                        },
                        onFailure = { error ->
                            AppStorageCoordinator.backupRecoveryFailed = true
                            AppStorageCoordinator.completeRestoreRecovery(false)
                            if (!activityDestroyed) {
                                engineStatus.text = "检测到上次恢复未完成，自动回滚失败。请勿修改记忆和声音档案。原因：" +
                                    (error.message ?: "未知错误")
                            }
                        }
                    )
                }
            } catch (error: Exception) {
                AppStorageCoordinator.backupRecoveryFailed = true
                AppStorageCoordinator.completeRestoreRecovery(false)
                engineStatus.text = "无法启动恢复检查，数据操作已锁定：" + (error.message ?: "未知错误")
            }
        }
        AppStorageCoordinator.addRestoreListener(restoreListener)
        AppStorageCoordinator.addConversationListener(conversationListener)
        refreshRestoredConversationIfNeeded()
        refreshVoiceSampleStatus()
        if (speakerEncoderFile.exists()) {
            speakerEncoderButton.text = "校验说话人特征模型（约 45 MB）"
        }
        activeBackboneDownloadId = voicePrefs.getLong("tts_download_backbone", -1L)
        activeDecoderDownloadId = voicePrefs.getLong("tts_download_decoder", -1L)
        activeDownloadId = downloadPrefs.getLong("chat_download_id", -1L)
        activeSpeakerEncoderDownloadId = downloadPrefs.getLong("speaker_download_id", -1L)

        // Initial encrypted history/context loading is queued after restore recovery completes.

        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        // DownloadManager 的下载完成广播属于受保护系统广播；NOT_EXPORTED 阻止其他应用伪造完成事件。
        ContextCompat.registerReceiver(
            this,
            downloadReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
        reconcilePrimaryDownloads()
        reconcileTtsDownloads()

        if (modelFile.exists() && modelFile.length() > 0L) {
            engineStatus.text = "检测到本地模型文件，正在校验…"
            verifyDownloadedModel()
        }
    }

    /**
     * Evicts incompatible native runtimes while the caller holds AppWorkGate.
     * Residency is chosen from current memory and thermal readings; TTS may
     * coexist with chat and Whisper only when the device has sufficient headroom.
     */
    private fun prepareRuntimeFor(
        target: RuntimeResidencyPolicy.Target,
        onReady: () -> Unit,
        onFailure: (String) -> Unit,
        onProgress: (String) -> Unit = {}
    ) {
        val initialSnapshot = captureModelDeviceSnapshot()
        val evictions = RuntimeResidencyPolicy.evictionsFor(target, initialSnapshot).toMutableList()
        var memoryPressurePolicyApplied = false
        fun evictAt(index: Int) {
            if (target == RuntimeResidencyPolicy.Target.SPEAKER_ENCODER &&
                !RuntimeResidencyPolicy.mayContinueSpeakerPreparation(activityDestroyed, asrActivityForeground)
            ) {
                onFailure("应用已切到后台，已暂停说话人特征准备；返回前台后可以重新提取。")
                return
            }
            if (target == RuntimeResidencyPolicy.Target.TTS &&
                !RuntimeResidencyPolicy.mayContinueTtsPreparation(activityDestroyed, asrActivityForeground)
            ) {
                onFailure("应用已切到后台，已停止后续 ZONOS3 模型准备；返回前台后可重新加载。")
                return
            }
            if (target == RuntimeResidencyPolicy.Target.ASR &&
                !RuntimeResidencyPolicy.mayContinueAsrPreparation(
                    activityDestroyed,
                    asrActivityForeground,
                    asrCancelled
                )
            ) {
                onFailure("应用已切到后台或本轮离线识别已取消，已停止后续模型准备。")
                return
            }
            if (target == RuntimeResidencyPolicy.Target.CHAT &&
                !RuntimeResidencyPolicy.mayContinueChatLoad(activityDestroyed, asrActivityForeground)
            ) {
                onFailure("应用已切到后台，已暂停聊天模型加载。返回前台后可重新加载。")
                return
            }
            if (activityDestroyed) {
                onFailure("应用正在关闭")
                return
            }
            if (target == RuntimeResidencyPolicy.Target.SPEAKER_ENCODER) {
                if (index < evictions.size) {
                    val stage = when (evictions[index]) {
                        RuntimeResidencyPolicy.Runtime.CHAT -> "聊天模型"
                        RuntimeResidencyPolicy.Runtime.TTS -> "ZONOS3 语音模型"
                        RuntimeResidencyPolicy.Runtime.ASR -> "Whisper 离线识别模型"
                    }
                    onProgress("正在释放$stage（${index + 1}/${evictions.size}）…")
                } else {
                    onProgress("其他模型已释放，正在准备说话人编码器…")
                }
            }
            if (index >= evictions.size) {
                if (!memoryPressurePolicyApplied &&
                    (target == RuntimeResidencyPolicy.Target.CHAT || target == RuntimeResidencyPolicy.Target.ASR)
                ) {
                    memoryPressurePolicyApplied = true
                    // Initial evictions have completed. Read live memory again before
                    // deciding whether chat and Whisper can safely coexist on this device.
                    val snapshot = captureModelDeviceSnapshot()
                    val additionalEvictions = RuntimeResidencyPolicy.memoryPressureEvictionsFor(target, snapshot)
                    if (additionalEvictions.isNotEmpty()) {
                        engineStatus.text = "系统内存余量${ModelPerformanceAdvisor.memoryLabel(snapshot)}，正在轮流加载模型以避免内存压力…"
                        evictions.addAll(additionalEvictions)
                        evictAt(index)
                        return
                    }
                }
                onReady()
                return
            }
            when (evictions[index]) {
                RuntimeResidencyPolicy.Runtime.CHAT -> {
                    if (!localEngine.isReady) {
                        evictAt(index + 1)
                    } else {
                        try {
                            localEngine.unload { unloaded ->
                                mainHandler.post {
                                    if (!unloaded) {
                                        onFailure("聊天模型仍在运行或无法释放")
                                    } else {
                                        if (::downloadButton.isInitialized && modelFile.exists()) {
                                            downloadButton.text = "本地模型已下载（未加载）"
                                        }
                                        evictAt(index + 1)
                                    }
                                }
                            }
                        } catch (error: Exception) {
                            onFailure("无法卸载聊天模型：" + (error.message ?: "未知错误"))
                        }
                    }
                }
                RuntimeResidencyPolicy.Runtime.TTS -> {
                    if (!nativeTtsReady) {
                        evictAt(index + 1)
                    } else {
                        try {
                            verifyExecutor.execute {
                                val unloadResult = runCatching {
                                    if (target == RuntimeResidencyPolicy.Target.SPEAKER_ENCODER &&
                                        !RuntimeResidencyPolicy.mayContinueSpeakerPreparation(activityDestroyed, asrActivityForeground)
                                    ) {
                                        throw java.util.concurrent.CancellationException(
                                            "应用已切到后台，已停止后续模型释放。"
                                        )
                                    }
                                    if (!NativeVoiceEngine.ensureLibraryLoaded()) {
                                        throw IllegalStateException(NativeVoiceEngine.errorMessage())
                                    }
                                    NativeVoiceEngine.nativeUnloadTtsRuntime()
                                    true
                                }
                                val unloaded = unloadResult.getOrDefault(false)
                                if (unloaded) nativeTtsReady = false
                                mainHandler.post {
                                    if (!unloaded) {
                                        val failure = unloadResult.exceptionOrNull()
                                        onFailure(
                                            if (failure is java.util.concurrent.CancellationException) {
                                                failure.message ?: "应用已切到后台，已停止后续模型释放。"
                                            } else {
                                                "ZONOS3 语音运行时释放失败：" + (failure?.message ?: "未知错误")
                                            }
                                        )
                                    } else {
                                        if (::ttsModelButton.isInitialized) {
                                            ttsModelButton.text = "重新加载本地语音模型"
                                        }
                                        evictAt(index + 1)
                                    }
                                }
                            }
                        } catch (error: java.util.concurrent.RejectedExecutionException) {
                            onFailure("无法启动 ZONOS3 释放任务：" + (error.message ?: "任务队列已关闭"))
                        }
                    }
                }
                RuntimeResidencyPolicy.Runtime.ASR -> {
                    if (asrEngine == null) {
                        evictAt(index + 1)
                    } else {
                        mainHandler.removeCallbacks(asrIdleEvictionRunnable)
                        try {
                            asrExecutor.execute {
                                val unloaded = closeAsrEngineSynchronously()
                                mainHandler.post {
                                    if (!unloaded) {
                                        onFailure("离线识别模型仍在使用或无法释放")
                                    } else {
                                        evictAt(index + 1)
                                    }
                                }
                            }
                        } catch (error: java.util.concurrent.RejectedExecutionException) {
                            onFailure("无法释放离线识别模型：" + (error.message ?: "任务队列已关闭"))
                        }
                    }
                }
            }
        }
        evictAt(0)
    }

    private fun loadLocalModelWithLease(memoryContext: String, onStatus: (String) -> Unit) {
        if (modelLoadInProgress || localEngine.isReady) {
            queuedModelLoadLease?.close()
            queuedModelLoadLease = null
            return
        }
        if (pendingModelLoadRequest != null) {
            onStatus("聊天模型正在等待设备资源。")
            return
        }
        val lease = queuedModelLoadLease.also { queuedModelLoadLease = null }
            ?: AppWorkGate.tryAcquire(AppWorkGate.Task.MODEL_LOAD)
        if (lease == null) {
            onStatus("聊天模型正在等待设备资源，空闲后会自动加载…")
            pendingModelLoadRequest = AppWorkGate.request(
                task = AppWorkGate.Task.MODEL_LOAD,
                onGranted = { grantedLease ->
                    mainHandler.post {
                        pendingModelLoadRequest = null
                        if (!RuntimeResidencyPolicy.mayContinueChatLoad(activityDestroyed, asrActivityForeground)) {
                            grantedLease.close()
                        } else {
                            queuedModelLoadLease = grantedLease
                            loadLocalModelWithLease(memoryContext, onStatus)
                        }
                    }
                },
                onRejected = {
                    mainHandler.post {
                        pendingModelLoadRequest = null
                        if (!activityDestroyed) onStatus("等待设备资源超时或队列已满，请稍后重新加载模型。")
                    }
                }
            )
            return
        }
        modelLoadInProgress = true
        activeModelLoadLease = lease
        prepareRuntimeFor(
            target = RuntimeResidencyPolicy.Target.CHAT,
            onReady = {
                if (!RuntimeResidencyPolicy.mayContinueChatLoad(activityDestroyed, asrActivityForeground)) {
                    modelLoadInProgress = false
                    if (activeModelLoadLease === lease) activeModelLoadLease = null
                    lease.close()
                    if (!activityDestroyed) onStatus("应用已切到后台，聊天模型加载已暂停；返回前台后可重新加载。")
                } else {
                    try {
                        val deviceSnapshot = captureModelDeviceSnapshot()
                        // Real preflight: scan the accessible native dir for bundled
                        // QNN/Hexagon runtime libraries and accept any SDK-declared NPU
                        // backend. SoC identity is telemetry only and never enables the
                        // probe by itself. The engine's native load is the real activation;
                        // a retryable NPU failure falls back to GPU then CPU.
                        val npuCapability = NpuCapabilityDetector.detect(
                            nativeLibraryDir = java.io.File(applicationInfo.nativeLibraryDir),
                            hardware = android.os.Build.HARDWARE,
                            socModel = if (android.os.Build.VERSION.SDK_INT >= 31) {
                                android.os.Build.SOC_MODEL
                            } else {
                                null
                            }
                        )
                        val probeContext = NpuProbePolicy.DeviceProbeContext(
                            supportedBackends = npuCapability.supportedBackends,
                            nativeLibraryDirPresent = npuCapability.nativeLibraryDirPresent,
                            lowMemory = deviceSnapshot.lowMemory,
                            availableMemoryMb = deviceSnapshot.availableMemoryMb,
                            thermalStatus = deviceSnapshot.thermalStatus,
                            otherRuntimesResident = deviceSnapshot.asrResident || deviceSnapshot.ttsResident
                        )
                        localEngine.load(
                            modelPath = modelFile.absolutePath,
                            memoryContext = memoryContext,
                            probeContext = probeContext,
                            onStatus = { status ->
                                onStatus(status)
                                if (status.startsWith("本地 AI 已就绪")) {
                                    mainHandler.postDelayed(
                                        { runModelActivationSmokeChecks(status) },
                                        500L
                                    )
                                }
                                if (!status.contains("正在加载本地模型")) {
                                    modelLoadInProgress = false
                                    if (!activityDestroyed && !asrActivityForeground && localEngine.isReady) {
                                        // A native load that already started cannot be interrupted safely.
                                        // Keep the MODEL_LOAD lease until the serialized worker unloads it.
                                        localEngine.unload { unloaded ->
                                            mainHandler.post {
                                                if (!activityDestroyed) {
                                                    engineStatus.text = if (unloaded) {
                                                        "应用在后台完成了模型加载，已释放模型内存；返回后可重新加载。"
                                                    } else {
                                                        "应用在后台完成模型加载，但未能确认释放；模型状态请重新检查。"
                                                    }
                                                    if (::downloadButton.isInitialized && unloaded) {
                                                        downloadButton.text = "本地模型已下载（未加载）"
                                                    }
                                                }
                                                lease.close()
                                                if (activeModelLoadLease === lease) activeModelLoadLease = null
                                            }
                                        }
                                    } else if (!activityDestroyed) {
                                        lease.close()
                                        if (activeModelLoadLease === lease) activeModelLoadLease = null
                                        resumePendingUserSendAfterModelLoad()
                                    }
                                }
                            }
                        )
                    } catch (error: Exception) {
                        modelLoadInProgress = false
                        lease.close()
                        if (activeModelLoadLease === lease) activeModelLoadLease = null
                        onStatus("无法启动本地模型加载：" + (error.message ?: "未知错误"))
                    }
                }
            },
            onFailure = { reason ->
                modelLoadInProgress = false
                lease.close()
                if (activeModelLoadLease === lease) activeModelLoadLease = null
                if (!activityDestroyed) onStatus("加载聊天模型前无法释放其他模型：" + reason)
            }
        )
    }

    private fun reconcilePrimaryDownloads() {
        fun reconcile(id: Long, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
            if (id < 0L) return
            try {
                val cursor = downloadManager.query(DownloadManager.Query().setFilterById(id))
                if (cursor == null) {
                    // A transient DownloadManager query failure is not proof that the
                    // persisted transfer was deleted. Keep its ID for the next resume.
                    engineStatus.text = "下载服务暂时无法查询状态；任务记录已保留，稍后会重新检查。"
                    return
                }
                cursor.use {
                    if (!it.moveToFirst()) {
                        onFailure("下载记录已不存在，请重新下载。")
                    } else when (it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                        DownloadManager.STATUS_SUCCESSFUL -> onSuccess()
                        DownloadManager.STATUS_FAILED -> onFailure(
                            "下载失败（错误码 ${it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))}），可重试。"
                        )
                        DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PENDING, DownloadManager.STATUS_PAUSED -> {
                            mainHandler.post(progressCheck)
                            mainHandler.removeCallbacks(downloadStatusRunnable)
                            mainHandler.post(downloadStatusRunnable)
                        }
                    }
                }
            } catch (error: Exception) {
                // Do not discard a resumable DownloadManager ID on a transient query error.
                engineStatus.text = "恢复下载状态暂时失败；任务记录已保留。"
            }
        }
        reconcile(activeDownloadId, { verifyDownloadedModel() }, { message ->
            activeDownloadId = -1L
            downloadPrefs.edit().remove("chat_download_id").apply()
            downloadButton.isEnabled = true
            downloadButton.text = "重新下载本地模型"
            engineStatus.text = message
        })
        reconcile(activeSpeakerEncoderDownloadId, { verifyDownloadedSpeakerEncoder() }, { message ->
            activeSpeakerEncoderDownloadId = -1L
            downloadPrefs.edit().remove("speaker_download_id").apply()
            voicePrefs.edit().remove("speaker_auto_extract_language").remove("speaker_auto_prepare_language").apply()
            speakerEncoderButton.isEnabled = true
            voiceStatus.text = message + " 声音克隆自动流程已暂停，原有有效档案保留。"
        })
    }

    private fun hasStorageForModelDownload(destination: File, estimatedBytes: Long, safetyMarginBytes: Long = DOWNLOAD_STORAGE_SAFETY_MARGIN_BYTES): Boolean {
        return try {
            val storagePath = destination.parentFile?.absolutePath ?: filesDir.absolutePath
            val availableBytes = StatFs(storagePath).availableBytes
            val requiredBytes = ModelDownloadStoragePolicy.requiredBytes(estimatedBytes, safetyMarginBytes)
            if (ModelDownloadStoragePolicy.hasEnoughSpace(availableBytes, estimatedBytes, safetyMarginBytes)) {
                true
            } else {
                val requiredMb = requiredBytes / (1024L * 1024L)
                val availableMb = availableBytes / (1024L * 1024L)
                engineStatus.text = "可用存储空间不足：需要约 ${requiredMb} MB（含安全余量），当前约 ${availableMb} MB。清理空间后再试。"
                false
            }
        } catch (error: Exception) {
            engineStatus.text = "无法检查模型存储空间：${error.message ?: "未知错误"}。为避免下载中断，本次暂不开始下载。"
            false
        }
    }

    private fun installModel() {
        if (localEngine.isReady) {
            engineStatus.text = "本地 AI 已就绪"
            return
        }
        if (activeDownloadId >= 0L) {
            engineStatus.text = "模型正在下载，请稍候…"
            return
        }
        if (modelFile.exists()) {
            verifyDownloadedModel()
            return
        }

        if (!hasStorageForModelDownload(modelFile, CHAT_MODEL_DOWNLOAD_ESTIMATE_BYTES)) return

        try {
            // A new DownloadManager transfer must never inherit an old verification marker.
            modelIntegrityCache.invalidate()
            val request = DownloadManager.Request(Uri.parse(MODEL_URL))
                .setTitle("Personal AI 本地模型")
                .setDescription("下载 Qwen3-0.6B LiteRT-LM（约 614 MB）")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(this, null, MODEL_FILE_NAME)
            activeDownloadId = downloadManager.enqueue(request)
            chatDownloadMissingCount = 0
            lastChatDownloadBytes = -1L
            lastChatDownloadSampleAtMs = 0L
            downloadPrefs.edit().putLong("chat_download_id", activeDownloadId).apply()
            downloadButton.isEnabled = false
            engineStatus.text = "已开始下载。建议使用 Wi-Fi，并保持手机有足够存储空间。"
            mainHandler.post(progressCheck)
        } catch (error: Exception) {
            engineStatus.text = "无法开始下载：${error.message ?: "未知错误"}"
        }
    }

    private fun verifyDownloadedModel() {
        mainHandler.removeCallbacks(progressCheck)
        val verifyingDownloadId = activeDownloadId
        if (modelVerificationInProgress) return
        val verifyLease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        if (verifyLease == null) {
            if (!modelVerificationRetryScheduled) {
                modelVerificationRetryScheduled = true
                mainHandler.postDelayed({
                    modelVerificationRetryScheduled = false
                    if (!activityDestroyed && activeDownloadId == verifyingDownloadId) {
                        verifyDownloadedModel()
                    }
                }, 1_000L)
            }
            return
        }
        modelVerificationInProgress = true
        engineStatus.text = "模型下载完成，正在校验文件完整性…"
        try {
            verifyExecutor.execute {
                val valid = runCatching {
                    if (!modelFile.isFile || modelFile.length() != MODEL_FILE_BYTES) {
                        false
                    } else if (modelIntegrityCache.isVerified()) {
                        true
                    } else {
                        val actualSha = sha256(modelFile)
                        val matches = actualSha.equals(EXPECTED_SHA256, ignoreCase = true)
                        if (matches) modelIntegrityCache.markVerified(actualSha)
                        matches
                    }
                }.getOrDefault(false)
                runOnUiThread {
                    modelVerificationInProgress = false
                    verifyLease.close()
                    if (activityDestroyed) return@runOnUiThread
                    // A user may cancel while the checksum worker is running. Ignore
                    // its late result so it cannot load a cancelled transfer.
                    if (activeDownloadId != verifyingDownloadId) {
                        // A replacement transfer may already be running. Resume its
                        // progress watcher instead of dropping its completion event.
                        if (activeDownloadId >= 0L) mainHandler.post(progressCheck)
                        return@runOnUiThread
                    }
                    activeDownloadId = -1L
                    chatDownloadMissingCount = 0
                    lastChatDownloadBytes = -1L
                    lastChatDownloadSampleAtMs = 0L
                    downloadPrefs.edit().remove("chat_download_id").apply()
                    downloadButton.isEnabled = true
                    if (!valid) {
                        modelFile.delete()
                        modelIntegrityCache.invalidate()
                        pendingUserSendAfterModelLoad = false
                        queuedChatMessage = null
                        downloadButton.text = "重新下载本地模型"
                        engineStatus.text = "模型文件校验失败。请重新下载。"
                        return@runOnUiThread
                    }
                    engineStatus.text = "文件校验通过，正在启动本地模型…"
                    downloadButton.text = "本地模型已下载"
                    runMemoryTask(
                        operation = { memoryStore.contextForModel() },
                        onSuccess = { context ->
                            loadLocalModelWithLease(context) { status ->
                                runOnUiThread {
                                    if (!activityDestroyed) {
                                        engineStatus.text = status
                                        if (localEngine.isReady) {
                                            downloadButton.text = "本地模型已就绪"
                                            scheduleAutomaticSummary()
                                            resumePendingUserSendAfterModelLoad()
                                        }
                                    }
                                }
                            }
                        },
                        onFailure = {
                            loadLocalModelWithLease("") { status ->
                                runOnUiThread {
                                    if (!activityDestroyed) {
                                        engineStatus.text = "$status（本机记忆暂不可用，本次不注入历史记忆）"
                                        if (localEngine.isReady) {
                                            downloadButton.text = "本地模型已就绪"
                                            scheduleAutomaticSummary()
                                            resumePendingUserSendAfterModelLoad()
                                        }
                                    }
                                }
                            }
                        }
                    )
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            modelVerificationInProgress = false
            verifyLease.close()
            downloadButton.isEnabled = true
            downloadButton.text = "重新检查模型文件"
            engineStatus.text = "无法启动模型校验：" + (error.message ?: "任务队列已关闭")
        }
    }

    private fun resumePendingUserSendAfterModelLoad() {
        if (!pendingUserSendAfterModelLoad || !localEngine.isReady || activityDestroyed) return
        pendingUserSendAfterModelLoad = false
        mainHandler.post {
            if (!activityDestroyed && localEngine.isReady) sendMessage()
        }
    }

    private fun installSpeakerEncoder() {
        if (activeSpeakerEncoderDownloadId >= 0L) {
            voiceStatus.text = "说话人特征模型正在下载，请稍候…"
            return
        }
        if (speakerEncoderFile.exists()) {
            verifyDownloadedSpeakerEncoder()
            return
        }
        if (!hasStorageForModelDownload(speakerEncoderFile, SPEAKER_ENCODER_BYTES)) {
            voicePrefs.edit().remove("speaker_auto_extract_language").remove("speaker_auto_prepare_language").apply()
            return
        }
        try {
            speakerEncoderIntegrityCache.invalidate()
            val request = DownloadManager.Request(Uri.parse(SPEAKER_ENCODER_URL))
                .setTitle("Personal AI 说话人特征模型")
                .setDescription("下载 ZONOS3 MECT-B2 speaker encoder（约 45 MB）")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(this, "voice_models", SPEAKER_ENCODER_FILE_NAME)
            activeSpeakerEncoderDownloadId = downloadManager.enqueue(request)
            downloadPrefs.edit().putLong("speaker_download_id", activeSpeakerEncoderDownloadId).apply()
            mainHandler.removeCallbacks(downloadStatusRunnable)
            mainHandler.post(downloadStatusRunnable)
            speakerEncoderButton.isEnabled = false
            speakerEncoderButton.text = "正在下载说话人特征模型…"
            voiceStatus.text = "正在下载约 45 MB 的说话人编码模型。下载并校验后即可提取声音特征。"
        } catch (error: Exception) {
            voicePrefs.edit().remove("speaker_auto_extract_language").remove("speaker_auto_prepare_language").apply()
            voiceStatus.text = "无法开始下载说话人模型：${error.message ?: "未知错误"}"
        }
    }

    private fun verifyDownloadedSpeakerEncoder() {
        val verifyingDownloadId = activeSpeakerEncoderDownloadId
        if (speakerVerificationInProgress) return
        speakerVerificationInProgress = true
        speakerEncoderButton.isEnabled = false
        speakerEncoderButton.text = "正在校验说话人特征模型…"
        try {
            verifyExecutor.execute {
            val valid = try {
                if (!speakerEncoderFile.isFile ||
                    speakerEncoderFile.length() != SPEAKER_ENCODER_BYTES
                ) {
                    false
                } else if (speakerEncoderIntegrityCache.isVerified()) {
                    true
                } else {
                    val actualSha = sha256(speakerEncoderFile)
                    val matches = actualSha.equals(SPEAKER_ENCODER_SHA256, ignoreCase = true)
                    if (matches) speakerEncoderIntegrityCache.markVerified(actualSha)
                    matches
                }
            } catch (_: Exception) { false }
            runOnUiThread {
                speakerVerificationInProgress = false
                if (activityDestroyed) return@runOnUiThread
                // Cancellation invalidates this transfer while the background
                // checksum may still be running; do not publish its stale result.
                if (activeSpeakerEncoderDownloadId != verifyingDownloadId) {
                    // A replacement download may have completed while this checksum
                    // was running. Reconcile its DownloadManager state after release.
                    if (activeSpeakerEncoderDownloadId >= 0L) reconcilePrimaryDownloads()
                    return@runOnUiThread
                }
                activeSpeakerEncoderDownloadId = -1L
                downloadPrefs.edit().remove("speaker_download_id").apply()
                speakerEncoderButton.isEnabled = true
                if (valid) {
                    speakerEncoderButton.text = "说话人模型已安装并校验"
                    val pendingLanguage = voicePrefs.getString("speaker_auto_extract_language", null)
                    if (pendingLanguage == "zh" || pendingLanguage == "it") {
                        // Keep the durable continuation marker until extraction has
                        // encrypted, read back and committed the matching 192D profile.
                        // If foreground/resource checks pause the work, onResume can retry.
                        voiceStatus.text = "MECT-B2 已校验通过，正在自动继续${voiceLanguageLabel(pendingLanguage)}声音特征提取…"
                        extractVoiceEmbedding(pendingLanguage)
                    } else {
                        voiceStatus.text = "MECT-B2 说话人模型已校验通过。现在可以分别准备中文和意大利语音频并提取声音特征；中意混合对话会按语言片段自动选择对应档案。"
                    }
                } else {
                    speakerEncoderFile.delete()
                    speakerEncoderIntegrityCache.invalidate()
                    voicePrefs.edit().remove("speaker_auto_extract_language").remove("speaker_auto_prepare_language").apply()
                    speakerEncoderButton.text = "重新下载说话人特征模型（约 45 MB）"
                    voiceStatus.text = "说话人模型校验失败，文件已删除，请重新下载。声音克隆流程已暂停，原有有效档案不会被覆盖。"
                }
            }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            speakerVerificationInProgress = false
            if (!activityDestroyed) {
                speakerEncoderButton.isEnabled = true
                speakerEncoderButton.text = "重新检查说话人特征模型"
                voiceStatus.text = "无法启动说话人模型校验：" + (error.message ?: "任务队列已关闭")
            }
        }
    }



    private fun queryDownloadUiSnapshot(id: Long, label: String): DownloadUiSnapshot? {
        if (id < 0L) return null
        return try {
            val cursor = downloadManager.query(DownloadManager.Query().setFilterById(id)) ?: return null
            cursor.use {
                if (!it.moveToFirst()) return@use null
                val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        downloadUiSamples.remove(id)
                        DownloadUiSnapshot("$label · 100% · 正在校验…", active = false, successful = true)
                    }
                    DownloadManager.STATUS_FAILED -> {
                        val reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                        downloadUiSamples.remove(id)
                        DownloadUiSnapshot("$label · 下载失败（错误码 $reason）", active = false, failed = true)
                    }
                    else -> {
                        val downloaded = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        val now = System.nanoTime() / 1_000_000L
                        val previous = downloadUiSamples[id]
                        val elapsed = previous?.let { now - it.second } ?: 0L
                        val speedBytes = if (previous != null && elapsed > 0L && downloaded >= previous.first) {
                            (downloaded - previous.first) * 1000L / elapsed
                        } else 0L
                        downloadUiSamples[id] = downloaded to now
                        val phase = when (status) {
                            DownloadManager.STATUS_PENDING -> "等待下载"
                            DownloadManager.STATUS_PAUSED -> "下载暂停"
                            else -> "下载中"
                        }
                        val detail = if (total > 0L) {
                            val percent = (downloaded * 100L / total).toInt().coerceIn(0, 100)
                            val speedText = TransferRateFormatter.speed(speedBytes)
                            val etaSeconds = if (speedBytes > 0L) (total - downloaded).coerceAtLeast(0L) / speedBytes else 0L
                            val etaText = TransferRateFormatter.eta(etaSeconds)
                            val speedLabel = if (speedText.isNotEmpty()) " · $speedText" else ""
                            val etaLabel = if (etaText.isNotEmpty()) " · $etaText" else ""
                            "$percent% · ${downloaded / (1024L * 1024L)} / ${total / (1024L * 1024L)} MB$speedLabel$etaLabel"
                        } else {
                            "正在获取文件大小…"
                        }
                        DownloadUiSnapshot("$label · $phase · $detail", active = true)
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private val downloadStatusRunnable = object : Runnable {
        override fun run() {
            if (activityDestroyed) return
            var hasActiveDownload = false
            fun refresh(id: Long, label: String, target: TextView, onSuccess: (Long) -> Unit, onFailure: () -> Unit) {
                if (id < 0L) return
                val snapshot = queryDownloadUiSnapshot(id, label)
                if (snapshot == null) {
                    val misses = (downloadUiMissingCounts[id] ?: 0) + 1
                    downloadUiMissingCounts[id] = misses
                    if (misses >= 3) {
                        downloadUiMissingCounts.remove(id)
                        downloadUiSamples.remove(id)
                        onFailure()
                    } else {
                        hasActiveDownload = true
                    }
                    return
                }
                downloadUiMissingCounts.remove(id)
                target.text = snapshot.text
                if (snapshot.successful) onSuccess(id)
                if (snapshot.failed) onFailure()
                if (snapshot.active) hasActiveDownload = true
            }
            refresh(
                activeSpeakerEncoderDownloadId,
                "说话人特征模型",
                speakerEncoderButton,
                { _ -> verifyDownloadedSpeakerEncoder() },
                { reconcilePrimaryDownloads() }
            )
            refresh(
                activeBackboneDownloadId,
                "ZONOS3 主模型",
                engineStatus,
                { completedId -> verifyDownloadedTtsAsset(TtsModelStore.backbone, completedId) },
                { reconcileTtsDownloads() }
            )
            refresh(
                activeDecoderDownloadId,
                "ZONOS3 解码器",
                ttsModelButton,
                { completedId -> verifyDownloadedTtsAsset(TtsModelStore.decoder, completedId) },
                { reconcileTtsDownloads() }
            )
            if (hasActiveDownload) mainHandler.postDelayed(this, 1_000L)
        }
    }

    private fun reconcileTtsDownloads() {
        val pending = listOf(
            TtsModelStore.backbone to activeBackboneDownloadId,
            TtsModelStore.decoder to activeDecoderDownloadId
        )
        pending.forEach { (asset, id) ->
            if (id < 0L) return@forEach
            try {
                val cursor = downloadManager.query(DownloadManager.Query().setFilterById(id))
                if (cursor == null) {
                    // A null cursor can be a transient system-service failure. Preserve
                    // the task ID so a later onResume reconciliation can recover it.
                    ttsModelButton.isEnabled = true
                    ttsModelButton.text = "重新检查语音模型下载"
                    engineStatus.text = "暂时无法查询语音模型下载状态；下载记录已保留，请稍后重新检查。"
                    return@forEach
                }
                cursor.use {
                    if (!it.moveToFirst()) {
                        // A completed DownloadManager row can disappear independently
                        // of the destination file. Verify the file before discarding
                        // the persisted ID; it may be a complete asset awaiting its
                        // post-download checksum step (for example after process death).
                        verifyDownloadedTtsAsset(asset, id)
                        return@use
                    }
                    when (it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                        DownloadManager.STATUS_SUCCESSFUL -> verifyDownloadedTtsAsset(asset, id)
                        DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PENDING, DownloadManager.STATUS_PAUSED -> {
                            mainHandler.removeCallbacks(downloadStatusRunnable)
                            mainHandler.post(downloadStatusRunnable)
                        }
                        DownloadManager.STATUS_FAILED -> {
                            val reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                            if (asset.id == "backbone") {
                                activeBackboneDownloadId = -1L
                                voicePrefs.edit().remove("tts_download_backbone").apply()
                            } else {
                                activeDecoderDownloadId = -1L
                                voicePrefs.edit().remove("tts_download_decoder").apply()
                            }
                            val otherTransferActive = if (asset.id == "backbone") {
                                activeDecoderDownloadId >= 0L
                            } else {
                                activeBackboneDownloadId >= 0L
                            }
                            ttsModelButton.isEnabled = true
                            ttsModelButton.text = if (otherTransferActive) {
                                "另一个语音模型仍在下载…"
                            } else {
                                "重新下载语音合成模型"
                            }
                            engineStatus.text = if (otherTransferActive) {
                                "${asset.fileName} 下载失败（错误码 $reason）；另一个模型仍在下载，完成后可单独重试失败项。"
                            } else {
                                "${asset.fileName} 下载失败（错误码 $reason），可以重新下载。"
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Keep the persisted download id; the next onResume can retry the check.
                ttsModelButton.isEnabled = true
                ttsModelButton.text = "重新检查语音模型下载"
                engineStatus.text = "语音模型下载状态暂时不可用；原下载任务记录已保留。"
            }
        }
    }

    private fun installTtsModels(existingLease: AppWorkGate.Lease? = null) {
        if (activeBackboneDownloadId >= 0L || activeDecoderDownloadId >= 0L) {
            existingLease?.close()
            voicePrefs.edit().putBoolean("tts_auto_load_pending", false).apply()
            ttsModelButton.isEnabled = true
            ttsModelButton.text = "语音模型下载中…"
            engineStatus.text = "ZONOS3 主模型或解码器仍在下载，完成后会自动校验并加载。"
            return
        }
        if (nativeTtsReady) {
            existingLease?.close()
            voicePrefs.edit().putBoolean("tts_auto_load_pending", false).apply()
            ttsModelButton.isEnabled = true
            ttsModelButton.text = "本地语音模型已加载"
            engineStatus.text = "ZONOS3 本地语音模型已经加载，无需重复占用内存加载。"
            return
        }
        if (nativeTtsLoadInProgress) {
            existingLease?.close()
            return
        }
        val bothAssetsPresent =
            TtsModelStore.file(this, TtsModelStore.backbone).isFile &&
                TtsModelStore.file(this, TtsModelStore.decoder).isFile
        if (bothAssetsPresent) {
            voicePrefs.edit().putBoolean("tts_auto_load_pending", true).apply()
        }
        val checkLease = existingLease ?: AppWorkGate.tryAcquire(AppWorkGate.Task.MODEL_LOAD)
        if (checkLease == null) {
            if (pendingTtsModelLoadRequest != null) return
            ttsModelButton.isEnabled = false
            ttsModelButton.text = "等待设备资源…"
            engineStatus.text = "正在等待设备资源，空闲后会自动检查并加载语音模型…"
            pendingTtsModelLoadRequest = AppWorkGate.request(
                task = AppWorkGate.Task.MODEL_LOAD,
                onGranted = { grantedLease ->
                    mainHandler.post {
                        pendingTtsModelLoadRequest = null
                        if (activityDestroyed || !asrActivityForeground) {
                            // Keep the auto-load flag set; onResume will request the lease again.
                            grantedLease.close()
                        } else installTtsModels(grantedLease)
                    }
                },
                onRejected = {
                    mainHandler.post {
                        pendingTtsModelLoadRequest = null
                        if (!activityDestroyed) {
                            voicePrefs.edit().putBoolean("tts_auto_load_pending", false).apply()
                            ttsModelButton.isEnabled = true
                            ttsModelButton.text = "重新检查语音模型"
                            engineStatus.text = "等待设备资源超时或队列已满；模型文件仍保留，可稍后重试。"
                        }
                    }
                }
            )
            return
        }
        val backboneFile = TtsModelStore.file(this, TtsModelStore.backbone)
        val decoderFile = TtsModelStore.file(this, TtsModelStore.decoder)
        ttsModelButton.isEnabled = false
        ttsModelButton.text = "正在检查语音模型…"
        try {
            verifyExecutor.execute {
                val validation = runCatching {
                    val backboneValid = TtsModelStore.isValid(backboneFile, TtsModelStore.backbone)
                    val decoderValid = TtsModelStore.isValid(decoderFile, TtsModelStore.decoder)
                    if (backboneValid) verifiedTtsAssetIds.add("backbone") else {
                        verifiedTtsAssetIds.remove("backbone")
                        backboneFile.delete()
                    }
                    if (decoderValid) verifiedTtsAssetIds.add("decoder") else {
                        verifiedTtsAssetIds.remove("decoder")
                        decoderFile.delete()
                    }
                    val requiredBytes =
                        (if (backboneValid) 0L else TtsModelStore.backbone.bytes) +
                        (if (decoderValid) 0L else TtsModelStore.decoder.bytes) +
                        200L * 1024L * 1024L
                    val storagePath = backboneFile.parentFile?.absolutePath ?: filesDir.absolutePath
                    val availableBytes = StatFs(storagePath).availableBytes
                    Triple(backboneValid to decoderValid, requiredBytes, availableBytes)
                }
                runOnUiThread {
                    if (activityDestroyed || !asrActivityForeground) {
                        // Do not continue model validation/loading after the Activity backgrounds.
                        // A complete local pair can be retried automatically from onResume.
                        if (!activityDestroyed && bothAssetsPresent) {
                            voicePrefs.edit().putBoolean("tts_auto_load_pending", true).apply()
                        }
                        checkLease.close()
                        return@runOnUiThread
                    }
                    val (validity, requiredBytes, availableBytes) = validation.getOrElse {
                        voicePrefs.edit().putBoolean("tts_auto_load_pending", false).apply()
                        checkLease.close()
                        ttsModelButton.isEnabled = true
                        ttsModelButton.text = "重新检查语音模型"
                        engineStatus.text = "语音模型校验失败：" + (it.message ?: "未知错误")
                        return@runOnUiThread
                    }
                    val (backboneValid, decoderValid) = validity
                    if (backboneValid && decoderValid) {
                        voicePrefs.edit().putBoolean("tts_auto_load_pending", true).apply()
                        loadNativeTtsModels(backboneFile, decoderFile, checkLease)
                    } else {
                        voicePrefs.edit().putBoolean("tts_auto_load_pending", false).apply()
                        checkLease.close()
                        if (availableBytes < requiredBytes) {
                            ttsModelButton.isEnabled = true
                            ttsModelButton.text = "下载语音合成模型"
                            engineStatus.text = "可用空间不足：至少需要 ${requiredBytes / (1024L * 1024L)} MB 可用空间（含 200 MB 安全余量）。请清理存储后重试。"
                        } else {
                            val failedToStart = mutableListOf<String>()
                            if (!backboneValid && !enqueueTtsAsset(TtsModelStore.backbone)) {
                                failedToStart += TtsModelStore.backbone.fileName
                            }
                            if (!decoderValid && !enqueueTtsAsset(TtsModelStore.decoder)) {
                                failedToStart += TtsModelStore.decoder.fileName
                            }
                            val hasActiveTransfer =
                                activeBackboneDownloadId >= 0L || activeDecoderDownloadId >= 0L
                            ttsModelButton.isEnabled = true
                            ttsModelButton.text = when {
                                failedToStart.isNotEmpty() && hasActiveTransfer -> "部分语音模型下载中…"
                                failedToStart.isNotEmpty() -> "重试语音模型下载"
                                else -> "正在下载语音合成模型…"
                            }
                            engineStatus.text = buildString {
                                if (hasActiveTransfer) {
                                    append("ZONOS3 语音模型下载任务已启动；完成后会自动校验。")
                                } else {
                                    append("没有语音模型下载任务成功启动。请检查系统下载服务和存储空间后重试。")
                                }
                                if (failedToStart.isNotEmpty()) {
                                    append("\n无法启动：")
                                    append(failedToStart.joinToString("、"))
                                }
                                if (hasActiveTransfer) {
                                    append(" 可在系统下载通知中查看进度。")
                                }
                            }
                        }
                    }
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            voicePrefs.edit().putBoolean("tts_auto_load_pending", false).apply()
            checkLease.close()
            ttsModelButton.isEnabled = true
            ttsModelButton.text = "重新检查语音模型"
            engineStatus.text = "无法启动语音模型校验：" + (error.message ?: "任务队列已关闭")
        }
    }

    private fun enqueueTtsAsset(asset: TtsModelStore.Asset): Boolean {
        val existingId = if (asset.id == "backbone") activeBackboneDownloadId else activeDecoderDownloadId
        if (existingId >= 0L) return true
        val destination = TtsModelStore.file(this, asset)
        verifiedTtsAssetIds.remove(asset.id)
        ModelIntegrityCache(destination, asset.sha256).invalidate()
        try {
            if (destination.exists() && !destination.delete()) {
                engineStatus.text = "无法清理旧模型文件 ${asset.fileName}；请检查存储权限和剩余空间。"
                return false
            }
            val request = DownloadManager.Request(Uri.parse(asset.url))
                .setTitle("Personal AI · ${asset.fileName}")
                .setDescription("下载 ZONOS3 本地语音模型")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(this, "voice_models", asset.fileName)
            val id = downloadManager.enqueue(request)
            if (asset.id == "backbone") {
                activeBackboneDownloadId = id
                voicePrefs.edit().putLong("tts_download_backbone", id).apply()
            } else {
                activeDecoderDownloadId = id
                voicePrefs.edit().putLong("tts_download_decoder", id).apply()
            }
            mainHandler.removeCallbacks(downloadStatusRunnable)
            mainHandler.post(downloadStatusRunnable)
            return true
        } catch (error: Exception) {
            engineStatus.text = "无法开始下载 ${asset.fileName}：${error.message ?: "未知错误"}"
            return false
        }
    }

    private fun verifyDownloadedTtsAsset(asset: TtsModelStore.Asset, downloadId: Long) {
        val currentDownloadId = if (asset.id == "backbone") activeBackboneDownloadId else activeDecoderDownloadId
        if (currentDownloadId != downloadId || !pendingTtsAssetVerificationIds.add(downloadId)) return
        val verifyLease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        if (verifyLease == null) {
            mainHandler.postDelayed({
                pendingTtsAssetVerificationIds.remove(downloadId)
                if (!activityDestroyed) verifyDownloadedTtsAsset(asset, downloadId)
            }, 1_000L)
            return
        }
        ttsModelButton.isEnabled = false
        ttsModelButton.text = "正在校验 ${asset.fileName}…"
        try {
            verifyExecutor.execute {
                val file = TtsModelStore.file(this, asset)
                val valid = runCatching { TtsModelStore.isValid(file, asset) }.getOrDefault(false)
                val otherAsset = if (asset.id == "backbone") TtsModelStore.decoder else TtsModelStore.backbone
                val otherFile = TtsModelStore.file(this, otherAsset)
                // Never trust the in-memory set as proof: a DownloadManager removal
                // or external file change can make a previously verified asset stale.
                // TtsModelStore.isValid uses the persisted SHA/size/mtime marker to
                // avoid re-hashing unchanged large files.
                val otherValid = runCatching {
                    TtsModelStore.isValid(otherFile, otherAsset)
                }.getOrDefault(false)
                val bothValid = valid && otherValid
                runOnUiThread {
                    verifyLease.close()
                    pendingTtsAssetVerificationIds.remove(downloadId)
                    if (activityDestroyed) return@runOnUiThread
                    val stillCurrent = if (asset.id == "backbone") {
                        activeBackboneDownloadId == downloadId
                    } else {
                        activeDecoderDownloadId == downloadId
                    }
                    if (!stillCurrent) {
                        if (activeBackboneDownloadId >= 0L || activeDecoderDownloadId >= 0L) {
                            reconcileTtsDownloads()
                        }
                        return@runOnUiThread
                    }
                    // Publish in-memory verification state only after confirming
                    // that this callback still belongs to the active transfer.
                    if (valid) verifiedTtsAssetIds.add(asset.id)
                    else verifiedTtsAssetIds.remove(asset.id)
                    if (otherValid) verifiedTtsAssetIds.add(otherAsset.id)
                    else verifiedTtsAssetIds.remove(otherAsset.id)
                    if (asset.id == "backbone" && activeBackboneDownloadId == downloadId) {
                        activeBackboneDownloadId = -1L
                        voicePrefs.edit().remove("tts_download_backbone").apply()
                    }
                    if (asset.id == "decoder" && activeDecoderDownloadId == downloadId) {
                        activeDecoderDownloadId = -1L
                        voicePrefs.edit().remove("tts_download_decoder").apply()
                    }
                    if (!valid) {
                        file.delete()
                        ttsModelButton.isEnabled = true
                        ttsModelButton.text = "重新下载语音合成模型"
                        engineStatus.text = "${asset.fileName} 完整性校验失败，文件已删除，请重新下载。"
                    } else if (bothValid) {
                        val backboneFile = TtsModelStore.file(this@MainActivity, TtsModelStore.backbone)
                        val decoderFile = TtsModelStore.file(this@MainActivity, TtsModelStore.decoder)
                        voicePrefs.edit().putBoolean("tts_auto_load_pending", true).apply()
                        engineStatus.text = "两个语音模型均已校验通过，正在自动安装并加载…"
                        loadNativeTtsModels(backboneFile, decoderFile)
                    } else {
                        val otherTransferActive = if (otherAsset.id == "backbone") {
                            activeBackboneDownloadId >= 0L
                        } else {
                            activeDecoderDownloadId >= 0L
                        }
                        ttsModelButton.isEnabled = !otherTransferActive
                        ttsModelButton.text = if (otherTransferActive) {
                            "语音模型下载中…"
                        } else {
                            "继续下载缺失语音模型"
                        }
                        engineStatus.text = if (otherTransferActive) {
                            "${asset.fileName} 已校验通过，正在等待另一个模型下载完成。"
                        } else {
                            "${asset.fileName} 已校验通过；另一个模型未安装或下载已取消，点击按钮可继续下载。"
                        }
                    }
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            verifyLease.close()
            pendingTtsAssetVerificationIds.remove(downloadId)
            ttsModelButton.isEnabled = true
            ttsModelButton.text = "重新检查语音模型"
            engineStatus.text = "无法启动语音模型校验：" + (error.message ?: "任务队列已关闭")
        }
    }

    private fun loadNativeTtsModels(
        backbone: File,
        decoder: File,
        existingLease: AppWorkGate.Lease? = null
    ) {
        if (nativeTtsReady) {
            existingLease?.close()
            voicePrefs.edit().putBoolean("tts_auto_load_pending", false).apply()
            ttsModelButton.isEnabled = true
            ttsModelButton.text = "本地语音模型已加载"
            return
        }
        if (nativeTtsLoadInProgress) {
            existingLease?.close()
            return
        }
        val loadLease = existingLease ?: AppWorkGate.tryAcquire(AppWorkGate.Task.MODEL_LOAD)
        if (loadLease == null) {
            if (pendingTtsModelLoadRequest != null) {
                ttsModelButton.isEnabled = false
                ttsModelButton.text = "等待设备资源…"
                engineStatus.text = "语音模型正在等待设备资源，空闲后会自动加载…"
                return
            }
            ttsModelButton.isEnabled = false
            ttsModelButton.text = "等待设备资源…"
            engineStatus.text = "语音模型正在等待设备资源，空闲后会自动加载…"
            pendingTtsModelLoadRequest = AppWorkGate.request(
                task = AppWorkGate.Task.MODEL_LOAD,
                onGranted = { grantedLease ->
                    mainHandler.post {
                        pendingTtsModelLoadRequest = null
                        if (activityDestroyed || !asrActivityForeground) {
                            // Keep the auto-load flag set; onResume will request the lease again.
                            grantedLease.close()
                        } else {
                            loadNativeTtsModels(backbone, decoder, grantedLease)
                        }
                    }
                },
                onRejected = {
                    mainHandler.post {
                        pendingTtsModelLoadRequest = null
                        if (!activityDestroyed) {
                            voicePrefs.edit().putBoolean("tts_auto_load_pending", false).apply()
                            ttsModelButton.isEnabled = true
                            ttsModelButton.text = "重新加载本地语音模型"
                            engineStatus.text = "等待设备资源超时或队列已满；模型文件仍已保存，可稍后重试。"
                        }
                    }
                }
            )
            return
        }
        nativeTtsLoadInProgress = true
        ttsModelButton.isEnabled = false
        ttsModelButton.text = "正在准备语音模型内存…"
        val initialTtsSnapshot = captureModelDeviceSnapshot()
        if (!ModelPerformanceAdvisor.canAttemptTtsLoad(initialTtsSnapshot)) {
            nativeTtsLoadInProgress = false
            voicePrefs.edit().putBoolean("tts_auto_load_pending", false).apply()
            loadLease.close()
            ttsModelButton.isEnabled = true
            ttsModelButton.text = "稍后重试本地语音模型"
            engineStatus.text = "当前可用内存或设备温度不适合加载 ZONOS3。请释放内存或等待设备冷却后重试。"
            return
        }
        engineStatus.text = "正在检查设备内存与温度，并决定是否需要释放其他模型…"
        prepareRuntimeFor(
            target = RuntimeResidencyPolicy.Target.TTS,
            onReady = {
                if (activityDestroyed || !asrActivityForeground) {
                    // Runtime preparation may finish after onStop; defer native loading until onResume.
                    nativeTtsLoadInProgress = false
                    loadLease.close()
                } else if (!ModelPerformanceAdvisor.canStartTtsLoad(captureModelDeviceSnapshot())) {
                    nativeTtsLoadInProgress = false
                    voicePrefs.edit().putBoolean("tts_auto_load_pending", false).apply()
                    loadLease.close()
                    ttsModelButton.isEnabled = true
                    ttsModelButton.text = "稍后重试本地语音模型"
                    engineStatus.text = "释放其他模型后，可用内存或设备温度仍不符合 ZONOS3 加载条件；请稍后重试。"
                } else {
                    ttsModelButton.text = "正在加载语音模型…"
                    engineStatus.text = "正在将 ZONOS3 模型加载到手机内存。首次加载可能需要较长时间。"
                    try {
                        verifyExecutor.execute {
                            var nativeLoadFailure: String? = null
                            var result = try {
                                val libraryReady = NativeVoiceEngine.ensureLibraryLoaded()
                                if (!libraryReady) {
                                    nativeLoadFailure = NativeVoiceEngine.errorMessage()
                                    false
                                } else {
                                    val loaded = NativeVoiceEngine.nativeLoadTtsRuntime(
                                        backbone.absolutePath, decoder.absolutePath
                                    )
                                    if (!loaded) {
                                        nativeLoadFailure = runCatching {
                                            NativeVoiceEngine.nativeGetTtsLoadError()
                                        }.getOrNull()?.takeIf { it.isNotBlank() }
                                            ?: "原生引擎未能初始化模型，请查看设备内存和模型文件"
                                        runCatching { NativeVoiceEngine.nativeUnloadTtsRuntime() }
                                    }
                                    loaded
                                }
                            } catch (error: Throwable) {
                                nativeLoadFailure = error.message ?: error.javaClass.simpleName
                                runCatching { NativeVoiceEngine.nativeUnloadTtsRuntime() }
                                false
                            }
                            if (result) {
                                val postLoadSnapshot = captureModelDeviceSnapshot()
                                if (!ModelPerformanceAdvisor.canKeepTtsResident(postLoadSnapshot)) {
                                    val released = runCatching { NativeVoiceEngine.nativeUnloadTtsRuntime() }.isSuccess
                                    if (released) {
                                        result = false
                                        nativeLoadFailure = "模型加载后内存余量或温度不符合驻留条件，已自动释放 ZONOS3；可稍后重试。"
                                    } else {
                                        nativeLoadFailure = "模型加载后检测到内存或温度压力，但无法确认释放状态。请先停止其他模型操作并重启应用。"
                                    }
                                }
                            }
                            // Publish readiness before releasing the gate so queued TTS
                            // work cannot observe a stale runtime state.
                            nativeTtsReady = result
                            if ((activityDestroyed || !asrActivityForeground) && result) {
                                // Do not keep a newly loaded runtime resident if the Activity
                                // went to background while native loading was in progress.
                                val released = runCatching { NativeVoiceEngine.nativeUnloadTtsRuntime() }.isSuccess
                                nativeTtsReady = !released
                                if (!activityDestroyed) {
                                    voicePrefs.edit().putBoolean("tts_auto_load_pending", true).apply()
                                }
                            } else if (activityDestroyed || !asrActivityForeground) {
                                if (!activityDestroyed) {
                                    voicePrefs.edit().putBoolean("tts_auto_load_pending", true).apply()
                                }
                            } else {
                                voicePrefs.edit().putBoolean("tts_auto_load_pending", false).apply()
                            }
                            nativeTtsLoadInProgress = false
                            loadLease.close()
                            runOnUiThread {
                                if (activityDestroyed) return@runOnUiThread
                                ttsModelButton.isEnabled = true
                                ttsModelButton.text = when {
                                    result && nativeTtsReady && nativeLoadFailure != null -> "本地语音模型已加载（请检查内存）"
                                    result && nativeTtsReady -> "本地语音模型已加载"
                                    else -> "重新加载本地语音模型"
                                }
                                engineStatus.text = if (result && nativeTtsReady) {
                                    mainHandler.post { runPendingVoiceProfilePcmValidations() }
                                    val snapshot = captureModelDeviceSnapshot()
                                    val resident = buildList {
                                        if (snapshot.chatResident) add("聊天")
                                        if (snapshot.asrResident) add("Whisper")
                                        if (snapshot.ttsResident) add("ZONOS3")
                                    }.joinToString("、")
                                    "ZONOS3 本地语音合成已就绪。当前驻留：${resident.ifBlank { "ZONOS3" }}。" +
                                        (nativeLoadFailure?.let { "\n注意：$it" } ?: "")
                                } else {
                                    "原生模型加载失败：" + (nativeLoadFailure ?: "未返回具体原因") +
                                        "。模型文件仍保留且已通过校验；可查看设备剩余内存后重试。"
                                }
                            }
                        }
                    } catch (error: java.util.concurrent.RejectedExecutionException) {
                        nativeTtsLoadInProgress = false
                        if (!activityDestroyed) voicePrefs.edit().putBoolean("tts_auto_load_pending", false).apply()
                        loadLease.close()
                        ttsModelButton.isEnabled = true
                        ttsModelButton.text = "重新加载本地语音模型"
                        engineStatus.text = "无法启动语音模型加载：" + (error.message ?: "任务队列已关闭")
                    }
                }
            },
            onFailure = { reason ->
                nativeTtsLoadInProgress = false
                if (!activityDestroyed) {
                    // A background lifecycle stop is a pause, not a user cancellation.
                    voicePrefs.edit().putBoolean("tts_auto_load_pending", !asrActivityForeground).apply()
                }
                loadLease.close()
                if (!activityDestroyed && asrActivityForeground) {
                    ttsModelButton.isEnabled = true
                    ttsModelButton.text = "重新加载本地语音模型"
                    engineStatus.text = "加载语音模型前无法释放聊天模型：" + reason
                }
            }
        )
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { stream ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun clearRetiredCloudflareState() {
        // Remove only the retired Cloudflare credential artifact, preferences and its
        // dedicated Keystore alias. Gemini/Groq data and all learning/chat data are separate.
        java.io.File(filesDir, "cloud_ai_credentials.enc").delete()
        val retiredPreferences = getSharedPreferences("cloud_ai_settings", MODE_PRIVATE)
        val currentProviderPreferences = getSharedPreferences("cloud_provider_preferences", MODE_PRIVATE)
        if (retiredPreferences.contains("fallback_to_local") && !currentProviderPreferences.contains("fallback_to_local")) {
            currentProviderPreferences.edit()
                .putBoolean("fallback_to_local", retiredPreferences.getBoolean("fallback_to_local", false))
                .apply()
        }
        retiredPreferences.edit().clear().apply()
        runCatching {
            java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.let { keyStore ->
                val alias = "personal_ai_cloud_ai_credentials_v1"
                if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
            }
        }
    }

    private fun showTutorAttachmentMenu() {
        if (activeChatLease != null || localEngine.isGenerating ||
            cloudTutorProviderClient.isGenerating ||
            memorySendInProgress
        ) {
            engineStatus.text = "当前消息仍在处理中，完成后再更换或移除图片。"
            return
        }
        val hasImage = pendingTutorImage != null
        val options = if (hasImage) {
            arrayOf("📷 更换图片（拍摄）", "🖼 更换图片（相册）", "移除已选图片")
        } else {
            arrayOf("📷 拍摄学习图片", "🖼 从相册选择图片")
        }
        AlertDialog.Builder(this)
            .setTitle("添加学习内容")
            .setItems(options) { _, which ->
                if (hasImage && which == 2) {
                    removeTutorImageAttachment()
                } else {
                    // Attachment is local-only until Send. sendMessage() verifies Gemini
                    // consent, enablement and quota before any image can leave the device.
                    if (which == 0) captureTutorImage() else chooseTutorGalleryImage()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun chooseTutorImage() {
        // Let the user select or capture an image even before configuring Gemini.
        // The image stays local; sendMessage() enforces Gemini authorization before upload.
        AlertDialog.Builder(this)
            .setTitle("添加学习图片")
            .setItems(arrayOf("📷 现在拍摄", "🖼 从相册选择")) { _, choice ->
                if (choice == 0) captureTutorImage() else chooseTutorGalleryImage()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun chooseTutorGalleryImage() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/jpeg", "image/png", "image/webp", "image/gif"))
        }
        try {
            startActivityForResult(intent, TUTOR_IMAGE_PICK_REQUEST)
        } catch (_: Exception) {
            engineStatus.text = "无法打开系统图片选择器。"
        }
    }

    private fun captureTutorImage() {
        val captureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        if (captureIntent.resolveActivity(packageManager) == null) {
            engineStatus.text = "当前设备没有可用的相机应用。"
            return
        }
        val captureDirectory = File(cacheDir, "tutor-captures")
        if (!captureDirectory.exists() && !captureDirectory.mkdirs()) {
            engineStatus.text = "无法创建临时拍摄空间，请稍后重试。"
            return
        }
        var outputFile: File? = null
        try {
            outputFile = File.createTempFile("tutor-", ".jpg", captureDirectory)
            val outputUri = FileProvider.getUriForFile(
                this, "${packageName}.fileprovider", outputFile
            )
            captureIntent.putExtra(MediaStore.EXTRA_OUTPUT, outputUri)
            captureIntent.clipData = ClipData.newRawUri("tutor-capture", outputUri)
            captureIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            pendingTutorCameraFile?.delete()
            pendingTutorCameraFile = outputFile
            startActivityForResult(captureIntent, TUTOR_CAMERA_CAPTURE_REQUEST)
        } catch (error: Exception) {
            outputFile?.delete()
            pendingTutorCameraFile = null
            engineStatus.text = error.message ?: "无法启动相机，请稍后重试。"
        }
    }

    /**
     * Remove the selected image and reset every UI/worker gate associated with it.
     * A transform already running on the serial image executor may finish later;
     * its identity check will discard the stale result without wedging the next image.
     */
    private fun removeTutorImageAttachment() {
        if (activeChatLease != null || localEngine.isGenerating ||
            cloudTutorProviderClient.isGenerating ||
            memorySendInProgress
        ) {
            engineStatus.text = "图片正在随消息处理，完成后才能移除。"
            return
        }
        tutorImageOperationGeneration += 1L
        tutorImagePreparationInProgress = false
        pendingTutorImage?.clear()
        pendingTutorImage = null
        invalidateTutorOcrState()
        tutorImageEditing = false
        if (::tutorImageButton.isInitialized) {
            tutorImageButton.isEnabled = true
            tutorImageButton.text = "📷 识别图片"
        }
        if (::tutorImageRotateButton.isInitialized) tutorImageRotateButton.isEnabled = true
        if (::tutorImageCropButton.isInitialized) tutorImageCropButton.isEnabled = true
        if (::tutorImageRemoveButton.isInitialized) tutorImageRemoveButton.isEnabled = true
        clearTutorImagePreview()
        if (::engineStatus.isInitialized) engineStatus.text = "已移除待识别图片。"
    }

    /** Invalidates in-flight OCR ownership so stale callbacks cannot publish results. */
    private fun invalidateTutorOcrState() {
        tutorOcrImage = null
        tutorOcrText = ""
        tutorOcrRequestImage = null
        tutorOcrInProgress = false
        tutorOcrSendPending = false
    }

    private fun clearTutorImagePreview() {
        val previous = tutorImagePreviewBitmap
        tutorImagePreviewBitmap = null
        if (previous != null && !previous.isRecycled) previous.recycle()
        if (::tutorImagePreview.isInitialized) {
            tutorImagePreview.setImageDrawable(null)
            tutorImagePreview.visibility = View.GONE
        }
        if (::tutorImageEditRow.isInitialized) tutorImageEditRow.visibility = View.GONE
        refreshChatComposerAction?.invoke()
    }

    private fun showTutorImagePreview(image: PreparedTutorImage) {
        val decoded = BitmapFactory.decodeByteArray(image.bytes, 0, image.bytes.size) ?: return
        val scale = minOf(320f / decoded.width, 240f / decoded.height, 1f)
        val preview = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            ).also { if (it !== decoded) decoded.recycle() }
        } else decoded
        clearTutorImagePreview()
        tutorImagePreviewBitmap = preview
        tutorImagePreview.setImageBitmap(preview)
        tutorImagePreview.visibility = View.VISIBLE
        if (::tutorImageEditRow.isInitialized) tutorImageEditRow.visibility = View.VISIBLE
        refreshChatComposerAction?.invoke()
    }

    private fun rotateTutorImage() {
        transformPendingTutorImage("正在旋转图片…") { source ->
            TutorImageEditor.rotate(source, 90)
        }
    }

    private fun chooseTutorImageCrop() {
        if (pendingTutorImage == null || tutorImageEditing) return
        val ratios = arrayOf("正方形 1:1（中心裁剪）", "横向 4:3（中心裁剪）", "宽幅 16:9（中心裁剪）", "纵向 3:4（中心裁剪）")
        val values = floatArrayOf(1f, 4f / 3f, 16f / 9f, 3f / 4f)
        AlertDialog.Builder(this)
            .setTitle("裁剪图片")
            .setItems(ratios) { _, which ->
                if (which in values.indices) {
                    val ratio = values[which]
                    transformPendingTutorImage("正在按 ${ratios[which]} 裁剪…") { source ->
                        TutorImageEditor.cropCenter(source, ratio)
                    }
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun transformPendingTutorImage(
        progressText: String,
        transform: (Bitmap) -> Bitmap
    ) {
        val source = pendingTutorImage ?: return
        if (tutorImageEditing) return
        val operationGeneration = ++tutorImageOperationGeneration
        invalidateTutorOcrState()
        tutorImageEditing = true
        tutorImageButton.isEnabled = false
        tutorImageRotateButton.isEnabled = false
        tutorImageCropButton.isEnabled = false
        engineStatus.text = progressText
        try {
            tutorImageExecutor.execute {
                var decoded: Bitmap? = null
                var transformed: Bitmap? = null
                var prepared: PreparedTutorImage? = null
                try {
                    decoded = BitmapFactory.decodeByteArray(source.bytes, 0, source.bytes.size)
                        ?: throw IllegalStateException("无法读取待编辑图片，请重新选择。")
                    val result = transform(decoded!!)
                    if (result !== decoded) transformed = result
                    prepared = TutorImagePreprocessor.prepare(result)
                    val readyImage = prepared
                    prepared = null
                    runOnUiThread {
                        val replacement = readyImage
                        if (activityDestroyed || operationGeneration != tutorImageOperationGeneration ||
                            pendingTutorImage !== source || replacement == null
                        ) {
                            replacement?.clear()
                            return@runOnUiThread
                        }
                        pendingTutorImage = replacement
                        source.clear()
                        showTutorImagePreview(replacement)
                        tutorImageButton.text = "图片已选 · 点击移除"
                        tutorImageButton.isEnabled = true
                        tutorImageRotateButton.isEnabled = true
                        tutorImageCropButton.isEnabled = true
                        tutorImageEditing = false
                        engineStatus.text = "图片编辑完成（${replacement.width}×${replacement.height}）。点击“发送”后才会上传；也可继续旋转、裁剪或移除。"
                    }
                } catch (error: Exception) {
                    runOnUiThread {
                        if (!activityDestroyed && operationGeneration == tutorImageOperationGeneration) {
                            tutorImageEditing = false
                            tutorImageButton.isEnabled = true
                            tutorImageRotateButton.isEnabled = true
                            tutorImageCropButton.isEnabled = true
                            tutorImageRemoveButton.isEnabled = true
                            engineStatus.text = error.message ?: "图片编辑失败，原图仍保留。"
                        }
                    }
                } finally {
                    prepared?.clear()
                    if (transformed != null && transformed !== decoded && !transformed!!.isRecycled) transformed!!.recycle()
                    if (decoded != null && !decoded!!.isRecycled) decoded!!.recycle()
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            if (operationGeneration == tutorImageOperationGeneration) {
                tutorImageEditing = false
                tutorImageButton.isEnabled = true
                tutorImageRotateButton.isEnabled = true
                tutorImageCropButton.isEnabled = true
                tutorImageRemoveButton.isEnabled = true
                engineStatus.text = "图片编辑队列暂不可用，请稍后重试。"
            }
        }
    }

    private fun prepareTutorImage(uri: Uri, sourceFileToDelete: File? = null) {
        val operationGeneration = ++tutorImageOperationGeneration
        pendingTutorImage?.clear()
        pendingTutorImage = null
        invalidateTutorOcrState()
        // A previous image may have been removed while its transform was still
        // finishing on the serial executor. Reset that stale UI gate before
        // preparing the replacement so the new image can be edited and sent.
        tutorImageEditing = false
        if (::tutorImageRotateButton.isInitialized) tutorImageRotateButton.isEnabled = true
        if (::tutorImageCropButton.isInitialized) tutorImageCropButton.isEnabled = true
        if (::tutorImageRemoveButton.isInitialized) tutorImageRemoveButton.isEnabled = true
        clearTutorImagePreview()
        tutorImagePreparationInProgress = true
        tutorImageButton.isEnabled = false
        tutorImageButton.text = "正在处理图片…"
        engineStatus.text = "正在安全读取图片尺寸并压缩；原图不会保存到应用目录。"
        try {
            tutorImageExecutor.execute {
                var decoded: Bitmap? = null
                var oriented: Bitmap? = null
                try {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, bounds)
                    } ?: throw IllegalStateException("无法读取所选图片。")
                    val width = bounds.outWidth
                    val height = bounds.outHeight
                    require(width > 0 && height > 0) { "所选文件不是可识别的图片。" }
                    require(width.toLong() * height.toLong() <= TutorImageSizing.MAX_SOURCE_PIXELS) {
                        "图片分辨率过高，请先裁剪或选择较小的图片。"
                    }
                    var sampleSize = 1
                    val longest = maxOf(width, height)
                    while (longest / (sampleSize * 2) >= TutorImageSizing.MAX_EDGE_PIXELS) {
                        sampleSize *= 2
                    }
                    val decodeOptions = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    decoded = contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, decodeOptions)
                    } ?: throw IllegalStateException("图片解码失败，请换一张图片。")

                    val sourceBitmap = decoded ?: throw IllegalStateException("图片解码失败，请重新选择。")
                    val orientation = contentResolver.openInputStream(uri)?.use { stream ->
                        ExifInterface(stream).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    } ?: ExifInterface.ORIENTATION_NORMAL
                    val matrix = Matrix()
                    when (orientation) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                    }
                    oriented = if (matrix.isIdentity) sourceBitmap else {
                        Bitmap.createBitmap(sourceBitmap, 0, 0, sourceBitmap.width, sourceBitmap.height, matrix, true)
                    }
                    val prepared = TutorImagePreprocessor.prepare(oriented!!)
                    if (oriented !== decoded && !oriented!!.isRecycled) oriented!!.recycle()
                    oriented = null
                    if (decoded != null && !decoded!!.isRecycled) decoded!!.recycle()
                    decoded = null
                    runOnUiThread {
                        if (activityDestroyed || operationGeneration != tutorImageOperationGeneration) {
                            prepared.clear()
                            return@runOnUiThread
                        }
                        tutorImagePreparationInProgress = false
                        pendingTutorImage?.clear()
                        pendingTutorImage = prepared
                        runCatching { showTutorImagePreview(prepared) }
                        tutorImageButton.isEnabled = true
                        tutorImageButton.text = "图片已选 · 点击移除"
                        tutorImageEditRow.visibility = View.VISIBLE
                        tutorImageRotateButton.isEnabled = true
                        tutorImageCropButton.isEnabled = true
                        tutorImageRemoveButton.isEnabled = true
                        engineStatus.text = "图片已压缩为 ${prepared.width}×${prepared.height} JPEG（不超过 1.8 MB）。点击“发送”后才会上传；发送前可旋转、裁剪或移除。"
                    }
                } catch (error: Exception) {
                    runOnUiThread {
                        if (!activityDestroyed && operationGeneration == tutorImageOperationGeneration) {
                            tutorImagePreparationInProgress = false
                            tutorImageButton.isEnabled = true
                            tutorImageButton.text = "📷 识别图片"
                            engineStatus.text = error.message ?: "图片处理失败，请重新选择。"
                        }
                    }
                } finally {
                    if (oriented != null && oriented !== decoded && !oriented!!.isRecycled) oriented!!.recycle()
                    if (decoded != null && !decoded!!.isRecycled) decoded!!.recycle()
                    sourceFileToDelete?.delete()
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            sourceFileToDelete?.delete()
            if (operationGeneration == tutorImageOperationGeneration) {
                tutorImagePreparationInProgress = false
                tutorImageButton.isEnabled = true
                tutorImageButton.text = "📷 识别图片"
                engineStatus.text = "图片处理队列暂不可用，请稍后重试。"
            }
        }
    }

    private fun sendMessage() {
        if (tutorImageEditing) {
            engineStatus.text = "图片仍在编辑，请稍候再发送。"
            finishVoiceConversationTurn()
            return
        }
        if (tutorImagePreparationInProgress) {
            engineStatus.text = "图片仍在处理中，请等图片准备完成后再发送。"
            finishVoiceConversationTurn()
            return
        }
        if (localEngine.isGenerating || cloudTutorProviderClient.isGenerating || memorySendInProgress) {
            queuedChatLease?.close()
            queuedChatLease = null
            refreshCancelButtonState()
            if (automaticSummaryInProgress) {
                pendingUserSendAfterSummary = true
                mainHandler.removeCallbacks(automaticSummaryRunnable)
                if (localEngine.isGenerating) localEngine.cancelGeneration()
                engineStatus.text = "收到新消息，正在让自动摘要让位给聊天…"
                return
            }
            engineStatus.text = if (backupBusy || AppStorageCoordinator.storageOperationsBlocked)
                "加密备份或恢复检查尚未完成，暂时无法发送消息。"
            else "上一条回复或记忆操作仍在处理中，请稍候。"
            finishVoiceConversationTurn()
            return
        }
        // Do not consume or overwrite the first draft while its model download,
        // verification, or load is still pending. A second draft remains in the
        // composer and can be sent after the queued message resumes.
        if (pendingUserSendAfterModelLoad) {
            engineStatus.text = "当前消息已排队，正在等待本地模型就绪；输入框中的新消息已保留，请稍后再发送。"
            finishVoiceConversationTurn()
            return
        }
        mainHandler.removeCallbacks(automaticSummaryRunnable)
        if (pendingChatRequest != null) {
            engineStatus.text = "消息已排队，设备资源空闲后会自动开始。"
            finishVoiceConversationTurn()
            return
        }
        val selectedTutorImage = pendingTutorImage
        if (selectedTutorImage != null && tutorOcrImage !== selectedTutorImage) {
            if (tutorOcrInProgress && tutorOcrRequestImage === selectedTutorImage) {
                engineStatus.text = "正在进行本地离线文字识别，请稍候…"
                return
            }
            tutorOcrInProgress = true
            tutorOcrSendPending = true
            tutorOcrRequestImage = selectedTutorImage
            engineStatus.text = "正在本机识别图片文字（离线 OCR）…"
            try {
                tutorImageExecutor.execute {
                    val recognized = runCatching {
                        TutorOfflineOcr.recognize(selectedTutorImage.bytes)
                    }.getOrElse { error ->
                        android.util.Log.w("TutorOfflineOcr", "On-device OCR failed; continuing with visual tutor.", error)
                        ""
                    }
                    mainHandler.post {
                        // Only the currently-owned request may publish OCR text or
                        // restart chat. Removal, replacement, editing, or teardown
                        // invalidates ownership before this callback can run.
                        // A backgrounded Activity still owns this image request. Store its
                        // result so it cannot remain stuck in "recognizing" forever; defer
                        // automatic chat dispatch until the Activity returns to foreground.
                        if (!TutorOcrRequestPolicy.ownsRequest(
                                requestedImage = selectedTutorImage,
                                activeRequestImage = tutorOcrRequestImage,
                                pendingImage = pendingTutorImage,
                                activityDestroyed = activityDestroyed
                            )) return@post
                        tutorOcrRequestImage = null
                        tutorOcrInProgress = false
                        if (!activityDestroyed && pendingTutorImage === selectedTutorImage) {
                            tutorOcrImage = selectedTutorImage
                            tutorOcrText = recognized
                            if (asrActivityForeground) {
                                tutorOcrSendPending = false
                                engineStatus.text = if (recognized.isBlank()) {
                                    "本地 OCR 未识别到文字，将继续使用图片视觉分析。"
                                } else {
                                    "本地 OCR 已提取文字，正在交给意大利语教师分析…"
                                }
                                sendMessage()
                            } else {
                                tutorOcrSendPending = true
                            }
                        }
                    }
                }
            } catch (error: java.util.concurrent.RejectedExecutionException) {
                if (tutorOcrRequestImage === selectedTutorImage) {
                    tutorOcrRequestImage = null
                    tutorOcrInProgress = false
                    tutorOcrSendPending = false
                    tutorOcrImage = selectedTutorImage
                    tutorOcrText = ""
                    engineStatus.text = "本地 OCR 暂不可用，将继续使用图片视觉分析。"
                }
            }
            if (tutorOcrImage !== selectedTutorImage) return
        }
        val typedMessage = queuedChatMessage?.also { queuedChatMessage = null }
            ?: input.text.toString().trim()
        val message = if (typedMessage.isBlank() && selectedTutorImage != null) {
            "请分析这张图片：先识别可见文字并忠实翻译，再解释它在当前场景中的含义；指出模糊或不确定处，整理关键词、重要语法和可直接使用的意大利语表达。若图片不是文字类，请说明可观察到的信息及判断限制。"
        } else typedMessage
        val messageWithOcr = if (selectedTutorImage != null && tutorOcrImage === selectedTutorImage &&
            tutorOcrText.isNotBlank()
        ) {
            "$message\n\n[设备端离线 OCR 识别结果，仅作参考；请结合原图校正识别错误，并明确标出不确定内容]\n$tutorOcrText"
        } else message
        if (messageWithOcr.isEmpty()) {
            queuedChatLease?.close()
            queuedChatLease = null
            refreshCancelButtonState()
            finishVoiceConversationTurn()
            return
        }
        val chatLease = queuedChatLease.also { queuedChatLease = null }
            ?: AppWorkGate.tryAcquire(AppWorkGate.Task.CHAT)
        if (chatLease == null) {
            queuedChatMessage = message
            engineStatus.text = "正在等待设备资源，获得资源后会自动发送…"
            pendingChatRequest = AppWorkGate.request(
                task = AppWorkGate.Task.CHAT,
                onGranted = { grantedLease ->
                    mainHandler.post {
                        pendingChatRequest = null
                        if (activityDestroyed || cancelChatOnGrant) {
                            cancelChatOnGrant = false
                            queuedChatMessage = null
                            grantedLease.close()
                            refreshCancelButtonState()
                            if (!activityDestroyed) {
                                engineStatus.text = "已取消等待中的聊天消息。"
                                finishVoiceConversationTurn()
                            }
                        } else {
                            queuedChatLease = grantedLease
                            sendMessage()
                        }
                    }
                },
                onRejected = {
                    mainHandler.post {
                        pendingChatRequest = null
                        queuedChatMessage = null
                        cancelChatOnGrant = false
                        refreshCancelButtonState()
                        if (!activityDestroyed) {
                        engineStatus.text = "等待设备资源超时或队列已满，请稍后再发送。"
                        finishVoiceConversationTurn()
                    }
                    }
                }
            )
            refreshCancelButtonState()
            return
        }
        // All tutor requests use the provider-neutral Gemini/Groq/Qwen router.
        val cloudProviderState = runCatching { cloudProviderCredentialStore.remoteState(CloudTutorProvider.GEMINI) }
            .getOrElse { error ->
                closeChatLease(chatLease)
                engineStatus.text = error.message ?: "Gemini 配置读取失败；消息未发送。"
                refreshCancelButtonState()
                finishVoiceConversationTurn()
                return
            }
        val groqProviderState = runCatching { cloudProviderCredentialStore.remoteState(CloudTutorProvider.GROQ) }
            .getOrElse { error ->
                closeChatLease(chatLease)
                engineStatus.text = error.message ?: "Groq 配置读取失败；消息未发送。"
                refreshCancelButtonState()
                finishVoiceConversationTurn()
                return
            }
        val cloudTutorRoute = CloudAiRouterPolicy.select(
            gemini = cloudProviderState, groq = groqProviderState,
            localQwenReady = localEngine.isReady, imageAttached = selectedTutorImage != null
        )
        val cloudProviderRoute = cloudTutorRoute.provider
        if (selectedTutorImage != null && cloudProviderRoute != CloudTutorProvider.GEMINI) {
            closeChatLease(chatLease)
            engineStatus.text = "图片教学需要已启用并授权的 Gemini。图片不会发送给 Groq 或本地文本模型；图片已保留，可在启用 Gemini 后重试。"
            refreshCancelButtonState()
            finishVoiceConversationTurn()
            return
        }
        if (cloudProviderRoute == null && selectedTutorImage == null && !localEngine.isReady) {
            closeChatLease(chatLease)
            if (modelFile.isFile) {
                queuedChatMessage = message
                pendingUserSendAfterModelLoad = true
                engineStatus.text = "正在校验并恢复本地聊天模型，完成后会自动发送…"
                if (!modelVerificationInProgress && !modelLoadInProgress &&
                    pendingModelLoadRequest == null
                ) {
                    verifyDownloadedModel()
                }
            } else {
                // Keep the draft visible and resume the pending send after the
                // DownloadManager transfer, checksum verification, and model load.
                queuedChatMessage = message
                pendingUserSendAfterModelLoad = true
                engineStatus.text = "本地聊天模型尚未下载。消息已保留，下载并加载完成后会自动发送…"
                installModel()
            }
            refreshCancelButtonState()
            return
        }
        activeChatLease = chatLease
        if (selectedTutorImage != null) tutorImageButton.isEnabled = false
        refreshCancelButtonState()
        val requestStartedAt = SystemClock.elapsedRealtime()
        mainHandler.removeCallbacks(chatDraftPersistRunnable)
        chatDraftWritePending = false
        val visibleUserMessage = if (selectedTutorImage != null) {
            buildString {
                append("📷 图片识别：")
                append(message)
                // Keep device-side OCR distinct from the tutor's interpretation so
                // the learner can verify transcription errors against the source image.
                val ocrPreview = tutorOcrText.trim()
                if (tutorOcrImage === selectedTutorImage && ocrPreview.isNotBlank()) {
                    append("\n\n本地 OCR 原文（供核对，非 AI 结论）\n")
                    append(ocrPreview.take(1200))
                    if (ocrPreview.length > 1200) {
                        append("\n…（预览已截断；完整识别文本已用于本次分析）")
                    }
                }
            }
        } else message
        addViewMessage(visibleUserMessage, true)
        if (input.text.toString().trim() == message) {
            suppressChatDraftPersistence = true
            input.text.clear()
            suppressChatDraftPersistence = false
        }
        val pendingLessonPrompt = lessonSessionPrefs.getString("pending_prompt", null)
        val pendingLessonStage = if (ItalianLessonTeachingPlan.matchesPrompt(pendingLessonPrompt, message)) {
            val lessonId = lessonSessionPrefs.getString("lesson_id", null)
            val stage = lessonSessionPrefs.getString("stage", null)
                ?.let { name -> ItalianLessonStage.values().firstOrNull { it.name == name } }
            if (lessonId != null && stage != null) lessonId to stage else null
        } else {
            if (pendingLessonPrompt != null) lessonSessionPrefs.edit().clear().apply()
            null
        }

        val rememberPrefix = listOf("请记住：", "记住：", "remember:", "ricorda:")
            .firstOrNull { message.startsWith(it, ignoreCase = true) }
        if (rememberPrefix != null) {
            val fact = message.substring(rememberPrefix.length).trim()
            memorySendInProgress = true
            refreshCancelButtonState()
            runMemoryTask(
                operation = {
                    memoryStore.rememberAndAdd(fact, message)
                },
                onSuccess = { saved ->
                    memorySendInProgress = false
                    closeChatLease(chatLease)
                    finishVoiceConversationTurn()
                    refreshCancelButtonState()
                    addViewMessage(
                        if (saved) "已保存到本机长期记忆。你可以随时查看或删除。"
                        else "内容太短或已存在，没有重复保存。",
                        false
                    )
                },
                onFailure = {
                    memorySendInProgress = false
                    closeChatLease(chatLease)
                    finishVoiceConversationTurn()
                    addViewMessage("记忆保存失败，原数据已保留。请查看顶部状态提示。", false)
                }
            )
            return
        }

        val forgetPrefix = listOf("忘记：", "请忘记：", "forget:", "dimentica:")
            .firstOrNull { message.startsWith(it, ignoreCase = true) }
        if (forgetPrefix != null) {
            val query = message.substring(forgetPrefix.length).trim()
            memorySendInProgress = true
            refreshCancelButtonState()
            runMemoryTask(
                operation = {
                    val removed = memoryStore.forgetAndAdd(query, message)
                    removed to memoryStore.contextForModel()
                },
                onSuccess = { (removed, context) ->
                    localEngine.resetConversation(context) { status ->
                        runOnUiThread {
                            memorySendInProgress = false
                            closeChatLease(chatLease)
                            finishVoiceConversationTurn()
                            refreshCancelButtonState()
                            if (!activityDestroyed) engineStatus.text = status
                        }
                    }
                    addViewMessage(
                        if (removed > 0) "已从本机长期记忆中删除 $removed 条匹配内容，并刷新当前对话上下文。"
                        else "没有找到匹配的长期记忆。",
                        false
                    )
                },
                onFailure = {
                    memorySendInProgress = false
                    closeChatLease(chatLease)
                    finishVoiceConversationTurn()
                    refreshCancelButtonState()
                    addViewMessage("本机记忆操作失败，原加密数据已保留。请查看顶部状态提示。", false)
                }
            )
            return
        }

        val requestGeneration = chatRequestGeneration
        chatContextPreparationInProgress = true
        memorySendInProgress = true
        refreshCancelButtonState()
        engineStatus.text = "正在安全读取本机记忆…"
        val replyBubble = addViewMessage("正在准备对话上下文…", false)
        val memoryPreparationStartedAt = SystemClock.elapsedRealtime()
        runMemoryTask(
            operation = {
                memoryStore.addUserMessageForTurn(message)
                val memoryContext = if (cloudProviderRoute == CloudTutorProvider.GEMINI || cloudProviderRoute == CloudTutorProvider.GROQ) {
                    // Cloud requests receive only bounded recent context; long-term memory stays local.
                    memoryStore.recentConversationContextForModel(message)
                } else {
                    memoryStore.contextForModel(message)
                }
                val adaptation = if (learningModeEnabled || selectedTutorImage != null || voiceConversationTurnActive) {
                    ItalianLearningAdaptation.buildContext(
                        memoryStore.vocabulary(),
                        memoryStore.italianCourseQuizMistakes(),
                        memoryStore.italianGrammarCorrections(limit = ItalianLearningAdaptation.GRAMMAR_HISTORY_LIMIT)
                    )
                } else ""
                memoryContext to adaptation
            },
            onSuccess = { (memoryContext, adaptation) ->
                chatContextPreparationInProgress = false
                if (requestGeneration != chatRequestGeneration || activityDestroyed) {
                    memorySendInProgress = false
                    if (!activityDestroyed) {
                        drainPendingConversationRefresh()
                        if (input.text.isNullOrBlank()) input.setText(message)
                        replyBubble.text = "本轮请求已暂停，返回后可重新发送。"
                        refreshCancelButtonState()
                    }
                    closeChatLease(chatLease)
                    return@runMemoryTask
                }
                val tutorContext = ItalianLearningAdaptation.mergeWithMemoryContext(
                    memoryContext,
                    messageWithOcr,
                    adaptation
                )
                val contextReadyAt = SystemClock.elapsedRealtime()
                replyBubble.text = "正在生成回复…"
                startStreamingMessage(
                    messageWithOcr, tutorContext, replyBubble, requestStartedAt,
                    memoryPreparationStartedAt, contextReadyAt, chatLease, selectedTutorImage,
                    pendingLessonStage, cloudProviderRoute = cloudProviderRoute,
                    cloudRouteReason = cloudTutorRoute.reason
                )
            },
            onFailure = {
                chatContextPreparationInProgress = false
                if (requestGeneration != chatRequestGeneration || activityDestroyed) {
                    memorySendInProgress = false
                    if (!activityDestroyed) {
                        drainPendingConversationRefresh()
                        if (input.text.isNullOrBlank()) input.setText(message)
                        replyBubble.text = "本轮请求已暂停，返回后可重新发送。"
                        refreshCancelButtonState()
                    }
                    closeChatLease(chatLease)
                    return@runMemoryTask
                }
                val contextReadyAt = SystemClock.elapsedRealtime()
                replyBubble.text = "本机记忆暂不可用，正在不使用历史记忆继续对话。"
                startStreamingMessage(
                    messageWithOcr, "", replyBubble, requestStartedAt,
                    memoryPreparationStartedAt, contextReadyAt, chatLease, selectedTutorImage,
                    pendingLessonStage, cloudProviderRoute = cloudProviderRoute,
                    cloudRouteReason = cloudTutorRoute.reason
                )
            }
        )
    }

    private fun closeChatLease(lease: AppWorkGate.Lease) {
        lease.close()
        if (activeChatLease === lease) activeChatLease = null
    }

    private fun startStreamingMessage(
        message: String,
        memoryContext: String,
        replyBubble: TextView,
        requestStartedAt: Long,
        memoryPreparationStartedAt: Long,
        contextReadyAt: Long,
        chatLease: AppWorkGate.Lease,
        tutorImage: PreparedTutorImage? = null,
        pendingLessonStage: Pair<String, ItalianLessonStage>? = null,
        cloudProviderRoute: CloudTutorProvider? = null,
        cloudRouteReason: String? = null
    ) {
        val routeStatus = when {
            cloudProviderRoute == CloudTutorProvider.GEMINI -> "Gemini 意大利语教师正在生成…"
            cloudProviderRoute == CloudTutorProvider.GROQ -> "Groq 备用教师正在生成…"
            else -> "本地模型正在生成…"
        }
        engineStatus.text = listOfNotNull(routeStatus, cloudRouteReason?.takeIf { it.isNotBlank() })
            .joinToString(" · ")
        val answer = StringBuilder()
        val speechBuffer = StringBuilder()
        val speechFlushRequested = AtomicBoolean(false)
        activeSpeechBuffer = speechBuffer
        activeSpeechFlushRequested = speechFlushRequested
        var lastUiUpdateAt = 0L
        val firstChunkAt = AtomicLong(0L)
        currentStreamStartedAt = requestStartedAt
        firstAudioReported = false
        val responseEpoch = streamEpoch
        val speechSequenceGate = SpeechSequenceGate()
        activeSpeechSequenceGate = speechSequenceGate
        val pendingSpeechTasks = java.util.concurrent.atomic.AtomicInteger(0)
        val speechGenerationFinished = AtomicBoolean(false)
        val chatLeaseReleased = AtomicBoolean(false)
        // A voice session remains active across successful answer/playback turns.
        // Errors, cancellation, and explicit user stop still close the session.
        val voiceResponseSucceeded = AtomicBoolean(false)
        val releaseChatLeaseWhenSpeechIdle = {
            if (!activityDestroyed && speechGenerationFinished.get() && pendingSpeechTasks.get() == 0 &&
                chatLeaseReleased.compareAndSet(false, true)
            ) {
                if (activeSpeechSequenceGate === speechSequenceGate) {
                    activeSpeechSequenceGate = null
                    activeSpeechBuffer = null
                    activeSpeechFlushRequested = null
                }
                mainHandler.post {
                    memorySendInProgress = false
                    closeChatLease(chatLease)
                    val continueVoiceSession = voiceConversationTurnActive &&
                        voiceConversationAwaitingReply && voiceResponseSucceeded.get() &&
                        asrActivityForeground && !activityDestroyed
                    if (continueVoiceSession) {
                        voiceConversationAwaitingReply = false
                        if (::speechInputButton.isInitialized) {
                            speechInputButton.isEnabled = true
                            speechInputButton.text = "🎙 正在准备下一轮"
                        }
                        asrStatus.text = "上一轮回复已完成。请继续说话；检测到静音后会自动识别并发送下一轮。点击“结束语音”可退出连续对话。"
                        updateVoiceStatusFromAsr()
                        startOfflineAsrRecording()
                    } else {
                        finishVoiceConversationTurn()
                    }
                    refreshCancelButtonState()
                }
            }
        }
        cancelButton.isEnabled = true

        val onChunk: (String) -> Unit = { chunk ->
            val now = SystemClock.elapsedRealtime()
            var isFirstToken = false
            var visibleText: String? = null
            synchronized(answer) {
                isFirstToken = answer.isEmpty()
                answer.append(chunk)
                if (isFirstToken || now - lastUiUpdateAt >= 50L) {
                    lastUiUpdateAt = now
                    visibleText = answer.toString()
                }
            }
            if (isFirstToken) firstChunkAt.compareAndSet(0L, now)
            val firstTokenMs = firstChunkAt.get().takeIf { it > 0L }
                ?.minus(currentStreamStartedAt)?.coerceAtLeast(0L)
            visibleText?.let { snapshot ->
                runOnUiThread {
                    if (activityDestroyed) return@runOnUiThread
                    val contentBeforeUpdate = chatScroll.getChildAt(0)
                    val wasNearBottom = contentBeforeUpdate == null ||
                        chatScroll.scrollY + chatScroll.height >=
                        contentBeforeUpdate.height - (96 * resources.displayMetrics.density).toInt()
                    replyBubble.text = snapshot
                    if (wasNearBottom) {
                        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
                    }
                    engineStatus.text = firstTokenMs?.let {
                        "首字耗时：${it} ms · 正在生成回复…"
                    } ?: "正在生成回复…"
                }
            }
            if (streamingVoiceEnabled && responseEpoch == streamEpoch && speechSequenceGate.canContinue()) {
                synchronized(speechBuffer) { speechBuffer.append(chunk) }
                drainSpeechSegments(
                    speechBuffer, flush = false, epoch = responseEpoch,
                    flushRequested = speechFlushRequested,
                    sequenceGate = speechSequenceGate,
                    pendingTasks = pendingSpeechTasks,
                    onIdle = releaseChatLeaseWhenSpeechIdle
                )
            }
        }

        val remoteProvider = cloudProviderRoute == CloudTutorProvider.GEMINI || cloudProviderRoute == CloudTutorProvider.GROQ
        val activeCloudProvider = java.util.concurrent.atomic.AtomicReference(cloudProviderRoute)
        val geminiFailoverAllowed = AtomicBoolean(false)
        val imageAttached = tutorImage != null
        val cloudTutorPrompt = if (cloudProviderRoute != null) TutorPromptPolicy.build(
            userMessage = message, depth = TutorDepth.FAST, learnerLevel = learningLevel,
            focus = learningFocus, memoryContext = memoryContext, imageTask = imageAttached
        ) else null
        if (imageAttached) tutorImageButton.isEnabled = false
        val releaseTutorImage = {
            tutorImage?.clear()
            if (pendingTutorImage === tutorImage) pendingTutorImage = null
            if (tutorOcrImage === tutorImage) invalidateTutorOcrState()
            mainHandler.post {
                if (!activityDestroyed && ::tutorImageButton.isInitialized) {
                    clearTutorImagePreview()
                    tutorImageButton.isEnabled = true
                    tutorImageButton.text = "📷 识别图片"
                }
            }
        }
        // A failed or cancelled image request keeps the selected bitmap alive so
        // the learner can retry without reopening the gallery or camera. Successful
        // completion still clears it through releaseTutorImage().
        val retainTutorImageForRetry = {
            if (tutorImage != null && !activityDestroyed) {
                if (pendingTutorImage == null) pendingTutorImage = tutorImage
                if (pendingTutorImage === tutorImage) {
                    mainHandler.post {
                        if (!activityDestroyed && ::tutorImageButton.isInitialized) {
                            tutorImageButton.isEnabled = true
                            tutorImageButton.text = "📷 图片已保留，可重试"
                        }
                    }
                }
            }
        }
        val localFallbackStarted = AtomicBoolean(false)

        val onDone: () -> Unit = {
            val complete = synchronized(answer) { answer.toString().trim() }
            val displayComplete = complete
            // A transport-level completion can still contain no usable model answer.
            // Keep the selected image attached in that case so the visible retry action
            // really retries the same image instead of silently degrading to text-only.
            if (imageAttached) {
                if (complete.isNotBlank()) releaseTutorImage() else retainTutorImageForRetry()
            }
            if (streamingVoiceEnabled && responseEpoch == streamEpoch && speechSequenceGate.canContinue()) {
                drainSpeechSegments(
                    speechBuffer, flush = true, epoch = responseEpoch,
                    flushRequested = speechFlushRequested,
                    sequenceGate = speechSequenceGate,
                    pendingTasks = pendingSpeechTasks,
                    onIdle = releaseChatLeaseWhenSpeechIdle
                )
            }
            if (complete.isNotBlank() && responseEpoch == streamEpoch) {
                // Capture only explicit Italian–Chinese pairs from normal tutor replies.
                // This works in lessons, translations and ordinary chat without guessing
                // meanings from arbitrary prose or uploading anything to a server.
                val captureLevel = learningLevel
                runMemoryTask(
                    operation = {
                        // A lesson stage is considered started only after the tutor has
                        // produced a complete, non-empty answer. Failed/cancelled requests
                        // keep their draft and cannot unlock a false completion path.
                        val lessonStageStarted = pendingLessonStage?.let { (lessonId, stage) ->
                            memoryStore.completeChatTurnAndStartItalianLessonStage(
                                assistantContent = complete,
                                expectedUserMessage = message,
                                lessonId = lessonId,
                                stage = stage
                            )
                        } ?: run {
                            memoryStore.completeChatTurn(complete, message)
                            false
                        }
                        val captured = ItalianLearningCapture.extract(complete).count { candidate ->
                            memoryStore.addVocabulary(
                                italian = candidate.italian,
                                chinese = candidate.chinese,
                                example = candidate.example,
                                level = captureLevel,
                                category = candidate.category,
                                partOfSpeech = candidate.partOfSpeech
                            )
                        }
                        lessonStageStarted to captured
                    },
                    onSuccess = { (lessonStageStarted, captured) ->
                        if (pendingLessonStage != null) {
                            lessonSessionPrefs.edit().clear().apply()
                            val stage = pendingLessonStage.second
                            runOnUiThread {
                                if (!activityDestroyed) {
                                    engineStatus.text = if (lessonStageStarted) {
                                        "AI 已完成“${stage.title}”教学回复，并记录了学习开始；环节完成仍需你确认。"
                                    } else {
                                        "AI 回复已保存，但课程环节状态未能确认；请返回课程页检查前置进度。"
                                    }
                                }
                            }
                        }
                        scheduleAutomaticSummary()
                        if (captured > 0) {
                            runOnUiThread {
                                if (!activityDestroyed) {
                                    engineStatus.text = "本轮对话已自动收录 $captured 个意大利语词汇/句型，可在学习页复习。"
                                }
                            }
                        }
                    },
                    onFailure = {}
                )
                lastAssistantReply = complete
            }
            // Queue the final reply UI update before releasing the chat lease. If
            // this was a voice turn, the next microphone capture must not have its
            // listening status overwritten by the previous answer's completion UI.
            runOnUiThread {
                if (activityDestroyed) return@runOnUiThread
                val emptyReply = complete.isBlank()
                val emptyLessonReply = emptyReply && pendingLessonStage != null
                if (emptyReply) {
                    // An empty completion is not a successful turn. Restore the exact
                    // user draft and keep it available for retry after Activity recreation.
                    if (input.text.isNullOrBlank()) {
                        input.setText(message)
                        input.setSelection(input.text.length)
                    }
                    replyBubble.text = if (emptyLessonReply) {
                        "AI 本次没有返回有效内容。课程环节尚未开始，请检查模型状态后重新发送。"
                    } else {
                        "AI 本次没有返回有效内容，消息已保留，可以重新发送。"
                    }
                } else {
                    val richText = android.text.SpannableString(displayComplete)
                    android.text.util.Linkify.addLinks(richText, android.text.util.Linkify.WEB_URLS)
                    replyBubble.text = richText
                    replyBubble.movementMethod = android.text.method.LinkMovementMethod.getInstance()
                }
                chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
                memorySendInProgress = false
                refreshCancelButtonState()
                drainPendingConversationRefresh()
                val completionStatus = if (emptyReply) {
                    if (emptyLessonReply) "教学回复为空，已保留课程草稿；重新发送即可重试。"
                    else "AI 回复为空，已保留消息草稿；重新发送即可重试。"
                } else when {
                    localFallbackStarted.get() -> "本地 AI 已就绪"
                    activeCloudProvider.get() == CloudTutorProvider.GEMINI -> "Gemini 意大利语教师回复完成"
                    activeCloudProvider.get() == CloudTutorProvider.GROQ -> "Groq 备用模型回复完成"
                    else -> "本地 AI 已就绪"
                }
                val totalResponseMs = (SystemClock.elapsedRealtime() - requestStartedAt).coerceAtLeast(0L)
                val firstResponseMs = firstChunkAt.get().takeIf { it > 0L }
                    ?.minus(requestStartedAt)?.coerceAtLeast(0L)
                val responseCharsPerSecond = if (totalResponseMs > 0L) {
                    (complete.length * 1000.0 / totalResponseMs).toInt()
                } else 0
                val responseTiming = if (firstResponseMs != null) {
                    " · 首字 ${firstResponseMs} ms · 端到端 ${totalResponseMs} ms · ${complete.length} 字 · 端到端均速 ${responseCharsPerSecond} 字符/秒"
                } else {
                    " · 端到端 ${totalResponseMs} ms"
                }
                engineStatus.text = if (emptyReply) completionStatus else completionStatus + responseTiming
            }
            voiceResponseSucceeded.set(complete.isNotBlank() && responseEpoch == streamEpoch)
            speechGenerationFinished.set(true)
            releaseChatLeaseWhenSpeechIdle()
        }

        var onError: (Throwable) -> Unit = {}
        var onCancelled: () -> Unit = {}
        onError = onError@{ error ->
            if (imageAttached) retainTutorImageForRetry()
            val cloudPartial = synchronized(answer) { answer.toString().trim() }
            // Only a zero-token text failure may fail over to independently consented Groq.
            if (activeCloudProvider.get() == CloudTutorProvider.GEMINI && geminiFailoverAllowed.compareAndSet(true, false) && cloudPartial.isBlank() &&
                !imageAttached && !activityDestroyed && !localFallbackStarted.get()
            ) {
                val groqState = runCatching { cloudProviderCredentialStore.remoteState(CloudTutorProvider.GROQ) }.getOrNull()
                val groqKey = runCatching { cloudProviderCredentialStore.loadApiKey(CloudTutorProvider.GROQ) }.getOrNull()
                if (groqState?.isEligible() == true && !groqKey.isNullOrBlank() &&
                    activeCloudProvider.compareAndSet(CloudTutorProvider.GEMINI, CloudTutorProvider.GROQ)
                ) {
                    runOnUiThread { if (!activityDestroyed) engineStatus.text = "Gemini 暂不可用，正在按独立授权切换 Groq 备用模型…" }
                    cloudTutorProviderClient.stream(
                        provider = CloudTutorProvider.GROQ, apiKey = groqKey,
                        cancelPrevious = false,
                        prompt = cloudTutorPrompt ?: TutorPromptPolicy.build(
                            userMessage = message, depth = TutorDepth.FAST, learnerLevel = learningLevel,
                            focus = learningFocus, memoryContext = memoryContext
                        ),
                        callbacks = CloudTutorProviderClient.Callbacks(
                            onChunk = onChunk, onComplete = onDone,
                            onError = { failure ->
                                if (failure.quotaLimited) cloudProviderCredentialStore.markQuotaExhausted(CloudTutorProvider.GROQ)
                                onError(IllegalStateException(failure.message))
                            },
                            onCancelled = onCancelled,
                            onSettled = { mainHandler.post { refreshCancelButtonState() } }
                        )
                    )
                    return@onError
                }
            }
            // Permit the configured remote-to-local fallback when the router policy allows it.
            val fallbackEnabled = cloudProviderCredentialStore.shouldFallbackToLocal()
            if (RemoteFallbackPolicy.shouldFallback(
                    remoteProvider = remoteProvider,
                    imageAttached = imageAttached,
                    hasPartialResponse = cloudPartial.isNotBlank(),
                    fallbackEnabled = fallbackEnabled,
                    localModelReady = localEngine.isReady,
                    alreadyAttempted = localFallbackStarted.get()
                ) && localFallbackStarted.compareAndSet(false, true)
            ) {
                runOnUiThread {
                    if (!activityDestroyed) engineStatus.text = "云端不可用，正在使用本地模型继续回复…"
                }
                localEngine.sendStreaming(
                    message,
                    memoryContext = memoryContext,
                    requestStartedAtElapsedMs = requestStartedAt,
                    contextReadyAtElapsedMs = contextReadyAt,
                    memoryPreparationStartedAtElapsedMs = memoryPreparationStartedAt,
                    onChunk = onChunk,
                    onDone = onDone,
                    onError = onError,
                    onCancelled = onCancelled,
                    onMetrics = {}
                )
                return@onError
            }
            val partial = synchronized(answer) { answer.toString().trim() }
            if (streamingVoiceEnabled && responseEpoch == streamEpoch && speechSequenceGate.canContinue()) {
                drainSpeechSegments(
                    speechBuffer, flush = true, epoch = responseEpoch,
                    flushRequested = speechFlushRequested,
                    sequenceGate = speechSequenceGate,
                    pendingTasks = pendingSpeechTasks,
                    onIdle = releaseChatLeaseWhenSpeechIdle
                )
            }
            speechGenerationFinished.set(true)
            releaseChatLeaseWhenSpeechIdle()
            if (partial.isNotBlank() && responseEpoch == streamEpoch) {
                runMemoryTask(
                    operation = {
                        memoryStore.completeChatTurn(
                            assistantContent = "【未完成的部分回复】\n$partial",
                            expectedUserMessage = message,
                            clearPendingDraft = false
                        )
                        Unit
                    },
                    onSuccess = { scheduleAutomaticSummary() },
                    onFailure = {}
                )
                lastAssistantReply = partial
            }
            runOnUiThread {
                if (activityDestroyed) return@runOnUiThread
                memorySendInProgress = false
                drainPendingConversationRefresh()
                val failureMessage = when {
                    !remoteProvider -> "本地推理出错：${error.message ?: "未知错误"}"
                    localFallbackStarted.get() -> "本地回退失败：${error.message ?: "未知错误"}"
                    imageAttached -> "图片教学需要可用的 Gemini 云端服务；本地聊天模型不支持图片识别。图片未转交给 Groq 或本地文本模型。"
                    fallbackEnabled && !localEngine.isReady && modelFile.isFile -> "联网教学失败；本地模型文件存在但尚未就绪。请到工具页检查完整性并加载后重试。"
                    fallbackEnabled && !localEngine.isReady -> "联网教学失败；本地模型尚未下载。请到工具页下载并加载本地聊天模型后重试。"
                    !fallbackEnabled -> "联网教学请求失败；自动本地回退已关闭。可在工具页开启后重试。"
                    else -> "联网教学请求失败：${error.message ?: "未知错误"}"
                }
                if (input.text.isNullOrBlank()) {
                    input.setText(message)
                    input.setSelection(input.text.length)
                }
                replyBubble.text = if (partial.isBlank()) {
                    failureMessage
                } else {
                    "【未完成的部分回复】\n$partial\n\n" + failureMessage
                }
                chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
                refreshCancelButtonState()
                engineStatus.text = failureMessage
            }
        }

        onCancelled = {
            if (imageAttached) retainTutorImageForRetry()
            synchronized(speechBuffer) { speechBuffer.clear() }
            speechGenerationFinished.set(true)
            releaseChatLeaseWhenSpeechIdle()
            val partial = synchronized(answer) { answer.toString().trim() }
            if (partial.isNotBlank()) {
                runMemoryTask(
                    operation = {
                        memoryStore.completeChatTurn(
                            assistantContent = "【未完成的部分回复】\n$partial",
                            expectedUserMessage = message,
                            clearPendingDraft = false
                        )
                        Unit
                    },
                    onSuccess = { scheduleAutomaticSummary() },
                    onFailure = {}
                )
                lastAssistantReply = partial
            }
            runOnUiThread {
                if (activityDestroyed) return@runOnUiThread
                memorySendInProgress = false
                drainPendingConversationRefresh()
                if (input.text.isNullOrBlank()) {
                    input.setText(message)
                    input.setSelection(input.text.length)
                }
                replyBubble.text = if (partial.isNotBlank()) {
                    "【未完成的部分回复】\n$partial"
                } else {
                    "本次回复已停止，可以重新发送。"
                }
                chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
                refreshCancelButtonState()
                engineStatus.text = if (partial.isBlank()) "已停止本次回复" else "已停止生成，保留已生成内容"
            }
        }

        val onMetrics: (ModelPerformanceMetrics) -> Unit = { metrics ->
            runOnUiThread {
                if (!activityDestroyed) {
                    val first = metrics.timeToFirstChunkMs?.let { it.toString() + " ms" } ?: "无输出"
                    val pss = metrics.processPssKb?.let { " · PSS " + (it / 1024) + " MB" } ?: ""
                    val delta = metrics.processPssDeltaKb?.let {
                        val value = if (it >= 0) "+${it / 1024}" else (it / 1024).toString()
                        "（变化 " + value + " MB）"
                    } ?: ""
                    val peakPss = metrics.peakProcessPssKb?.let { " · 峰值 PSS " + (it / 1024) + " MB" } ?: ""
                    val memoryPrep = metrics.memoryPreparationMs?.let { " · 记忆准备 " + it + " ms" } ?: ""
                    val queueWait = metrics.workerQueueWaitMs?.let { " · 模型队列 " + it + " ms" } ?: ""
                    val inferenceFirst = metrics.inferenceTimeToFirstChunkMs?.let { " · 推理首段 " + it + " ms" } ?: ""
                    val backend = " · " + metrics.backendName
                    val loadTime = metrics.modelLoadMs?.let { " · 最近加载 " + it + " ms" } ?: ""
                    val promptSize = metrics.promptCharacterCount?.let { " · 本轮请求文本+记忆 " + it + " 字" } ?: ""
                    val endToEndMs = (SystemClock.elapsedRealtime() - requestStartedAt).coerceAtLeast(0L)
                    val endToEndCharactersPerSecond = if (endToEndMs > 0L) {
                        (metrics.characterCount * 1000.0 / endToEndMs).toInt()
                    } else 0
                    engineStatus.text = "本地模型" + backend + loadTime + promptSize +
                        " · 端到端总计 " + endToEndMs + " ms · 端到端首段 " + first +
                        memoryPrep + queueWait + inferenceFirst +
                        " · 推理总计 " + metrics.totalMs + " ms · " +
                        metrics.charactersPerSecond.toInt() + " 推理字符/秒 · 端到端均速 " +
                        endToEndCharactersPerSecond + " 字符/秒" + pss + delta + peakPss
                }
            }
        }

        if (cloudProviderRoute != null && cloudProviderRoute != CloudTutorProvider.LOCAL_QWEN) {
            val provider = cloudProviderRoute
            val apiKey = runCatching { cloudProviderCredentialStore.loadApiKey(provider) }.getOrNull()
            if (apiKey.isNullOrBlank()) {
                onError(IllegalStateException("云端 API Key 无法读取，请重新配置。"))
                return
            }
            cloudTutorProviderClient.stream(
                provider = provider, apiKey = apiKey,
                prompt = cloudTutorPrompt ?: error("Cloud tutor prompt missing"),
                image = if (provider == CloudTutorProvider.GEMINI) tutorImage else null,
                callbacks = CloudTutorProviderClient.Callbacks(
                    onChunk = onChunk,
                    onComplete = {
                        cloudProviderCredentialStore.clearQuotaBlockAfterSuccessfulRequest(activeCloudProvider.get() ?: provider)
                        onDone()
                    },
                    onError = { failure ->
                        if (failure.quotaLimited) cloudProviderCredentialStore.markQuotaExhausted(provider)
                        if (CloudProviderFailoverPolicy.mayFailoverToGroq(
                                failure = failure,
                                hasPartialResponse = synchronized(answer) { answer.isNotBlank() },
                                imageAttached = imageAttached
                            )
                        ) geminiFailoverAllowed.set(true)
                        onError(IllegalStateException(failure.message))
                    },
                    onCancelled = onCancelled,
                    onSettled = { mainHandler.post { refreshCancelButtonState() } }
                )
            )
        } else {
            localEngine.sendStreaming(
                message,
                memoryContext = memoryContext,
                requestStartedAtElapsedMs = requestStartedAt,
                contextReadyAtElapsedMs = contextReadyAt,
                memoryPreparationStartedAtElapsedMs = memoryPreparationStartedAt,
                onChunk = onChunk,
                onDone = onDone,
                onError = onError,
                onCancelled = onCancelled,
                onMetrics = onMetrics
            )
        }
    }

    private fun refreshCancelButtonState() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { refreshCancelButtonState() }
            return
        }
        if (activityDestroyed) return
        val engineGenerating = (::localEngine.isInitialized && localEngine.isGenerating) ||
            (::cloudTutorProviderClient.isInitialized && cloudTutorProviderClient.isGenerating)
        // A message waiting for model verification/download is cancellable too;
        // otherwise the Stop control stays disabled during the longest wait.
        val chatActive = pendingChatRequest != null || pendingUserSendAfterModelLoad ||
            engineGenerating || chatContextPreparationInProgress ||
            (activeChatLease != null && !memorySendInProgress)
        val speechActive = pendingTtsRequest != null || nativeTtsBusy
        cancelButton.isEnabled = chatActive || speechActive
        cancelButton.visibility = if (chatActive || speechActive) View.VISIBLE else View.GONE
    }

    private fun cancelCurrentResponse() {
        // Also invalidate a chat still preparing its memory context. Its completion
        // callback will release the lease instead of starting inference after Stop.
        chatRequestGeneration += 1L
        val hadQueuedRequest = pendingChatRequest != null || pendingTtsRequest != null ||
            pendingUserSendAfterModelLoad || chatContextPreparationInProgress ||
            (activeChatLease != null && !memorySendInProgress)
        val modelCancelled = localEngine.cancelGeneration()
        val providerCancelled = ::cloudTutorProviderClient.isInitialized && cloudTutorProviderClient.isGenerating
        if (::cloudTutorProviderClient.isInitialized) cloudTutorProviderClient.cancelActive()
        cancelSpeechPlayback()
        if (modelCancelled || providerCancelled) {
            engineStatus.text = when {
                providerCancelled -> "正在停止 Gemini/Groq 云端请求…"
                else -> "正在取消本地模型推理并恢复对话会话…"
            }
        } else if (hadQueuedRequest) {
            engineStatus.text = "已取消等待中的聊天请求。"
            refreshCancelButtonState()
        } else {
            refreshCancelButtonState()
            engineStatus.text = "已停止语音播放"
        }
    }

    /** Invalidate an in-flight ZONOS3 decode at its next generated-frame boundary. */
    private fun invalidateNativeSpeechGeneration() {
        val cancelledGenerationId = nativeSpeechGenerationId
        nativeSpeechGenerationId = NativeVoiceEngine.nextSpeechGenerationId()
        streamEpoch += 1L
        // nativeTtsReady is set only after the JNI library and runtime are loaded.
        // Avoid loading a native library synchronously from a Stop/lifecycle callback.
        if (nativeTtsReady) {
            runCatching { NativeVoiceEngine.nativeCancelSpeechGeneration(cancelledGenerationId) }
        }
    }

    /**
     * Stop audio output when the Activity leaves the foreground without cancelling
     * an unrelated chat generation. Pending TTS leases are cancelled as well, so
     * a queued manual read cannot begin speaking after the app is backgrounded.
     */
    private fun stopSpeechOutputForBackground() {
        if (pendingTtsRequest != null && pendingTtsRequest?.isPending == true) {
            pendingTtsRequest?.cancel()
            pendingTtsRequest = null
            cancelTtsOnGrant = false
        } else if (pendingTtsRequest != null) {
            pendingTtsRequest = null
            cancelTtsOnGrant = true
        }
        queuedTtsLease?.close()
        queuedTtsLease = null
        invalidateNativeSpeechGeneration()
        activeSpeechSequenceGate?.abort()
        activeSpeechSequenceGate = null
        activeSpeechBuffer = null
        activeSpeechFlushRequested = null
        val track = clonedAudioTrack
        try {
            track?.pause()
            track?.flush()
            track?.stop()
        } catch (_: IllegalStateException) {
            // The track may already be stopped or released.
        }
    }

    private fun cancelSpeechPlayback() {
        if (pendingUserSendAfterModelLoad) {
            pendingUserSendAfterModelLoad = false
            queuedChatMessage = null
            engineStatus.text = "已取消等待模型加载的聊天消息。"
        }
        if (pendingChatRequest != null && pendingChatRequest?.isPending == true) {
            pendingChatRequest?.cancel()
            pendingChatRequest = null
            queuedChatMessage = null
            cancelChatOnGrant = false
            refreshCancelButtonState()
            engineStatus.text = "已取消等待中的聊天消息。"
        } else if (pendingChatRequest != null) {
            pendingChatRequest = null
            queuedChatMessage = null
            cancelChatOnGrant = true
            refreshCancelButtonState()
            engineStatus.text = "正在取消资源交接中的聊天消息…"
        }
        queuedChatLease?.close()
        queuedChatLease = null
        if (pendingTtsRequest != null && pendingTtsRequest?.isPending == true) {
            pendingTtsRequest?.cancel()
            pendingTtsRequest = null
            cancelTtsOnGrant = false
            engineStatus.text = "已取消等待中的朗读。"
        } else if (pendingTtsRequest != null) {
            pendingTtsRequest = null
            cancelTtsOnGrant = true
            engineStatus.text = "正在取消资源交接中的朗读…"
        }
        queuedTtsLease?.close()
        queuedTtsLease = null
        invalidateNativeSpeechGeneration()
        activeSpeechSequenceGate?.abort()
        activeSpeechSequenceGate = null
        // Keep queued Runnables until they observe the new epoch and exit. Their
        // finally blocks release the stream's task counter, preventing a cancelled
        // response from leaking its CHAT lease or racing a new inference task.
        activeSpeechBuffer = null
        activeSpeechFlushRequested = null
        // AudioTrack.write() runs under audioTrackLock and may block while PCM is
        // consumed. Stop must not wait for that lock, otherwise a long segment
        // could finish before the Stop control takes effect.
        val track = clonedAudioTrack
        try {
            track?.pause()
            track?.flush()
            track?.stop()
        } catch (_: IllegalStateException) {
            // Track may already be stopped or released.
        }
        refreshCancelButtonState()
    }

    private fun addViewMessage(message: String, fromUser: Boolean): TextView {
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()
        val messageGroupTag = Any()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (fromUser) Gravity.END else Gravity.START
            tag = messageGroupTag
        }
        // Restore tappable web links for both live and locally restored messages.
        // Linkify only adds standard web URL spans; copied text remains unchanged.
        val richText = android.text.SpannableString(message)
        val hasWebLinks = android.text.util.Linkify.addLinks(
            richText,
            android.text.util.Linkify.WEB_URLS
        )
        val bubble = TextView(this).apply {
            text = richText
            if (hasWebLinks) {
                movementMethod = android.text.method.LinkMovementMethod.getInstance()
            }
            breakStrategy = android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY
            hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NORMAL
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            textSize = 15.5f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            setPadding(
                dp(14),
                dp(11),
                dp(14),
                dp(11)
            )
            maxWidth = (resources.displayMetrics.widthPixels * if (fromUser) 0.80f else 0.91f).toInt()
            includeFontPadding = false
            setLineSpacing(dp(3).toFloat(), 1.06f)
            background = if (fromUser) {
                android.graphics.drawable.GradientDrawable().apply {
                    setColor(AppDesignSystem.Colors.accentSoft.toInt())
                    cornerRadii = floatArrayOf(
                        dp(20).toFloat(), dp(20).toFloat(),
                        dp(20).toFloat(), dp(20).toFloat(),
                        dp(7).toFloat(), dp(7).toFloat(),
                        dp(20).toFloat(), dp(20).toFloat()
                    )
                }
            } else {
                AppDesignSystem.roundedSurface(
                    this@MainActivity,
                    AppDesignSystem.Radius.cardDp,
                    AppDesignSystem.Colors.surface.toInt(),
                    AppDesignSystem.Colors.border.toInt()
                )
            }
        }
        fun copyMessage() {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText(
                if (fromUser) "用户消息" else "AI 回复", bubble.text
            ))
            android.widget.Toast.makeText(this, "已复制", android.widget.Toast.LENGTH_SHORT).show()
        }
        bubble.setOnLongClickListener {
            copyMessage()
            true
        }
        bubble.contentDescription = if (fromUser) "你的消息，长按复制" else "AI 回复，长按复制"
        // Keep role identity outside the message surface so long conversations
        // remain easy to scan without turning every turn into a heavy card.
        val messageColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (fromUser) Gravity.END else Gravity.START
        }
        messageColumn.addView(TextView(this).apply {
            text = if (fromUser) "你" else "AI 意大利语教师"
            textSize = AppDesignSystem.Typography.captionSp
            setTextColor(
                if (fromUser) AppDesignSystem.Colors.textMuted
                else AppDesignSystem.Colors.accentStrong
            )
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setPadding(dp(3), 0, dp(3), dp(4))
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        messageColumn.addView(bubble)
        row.addView(messageColumn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(if (fromUser) 9 else 4)
            bottomMargin = dp(if (fromUser) 9 else 3)
            leftMargin = dp(8)
            rightMargin = dp(8)
            gravity = if (fromUser) Gravity.END else Gravity.START
        }
        conversation.addView(row, params)
        if (!fromUser) {
            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.START
                tag = messageGroupTag
                setPadding(dp(7), 0, 0, dp(5))
            }
            fun action(iconRes: Int, description: String, callback: () -> Unit) =
                android.widget.ImageButton(this).apply {
                    contentDescription = description
                    setImageResource(iconRes)
                    imageTintList = android.content.res.ColorStateList.valueOf(
                        AppDesignSystem.Colors.textSecondary.toInt()
                    )
                    scaleType = ImageView.ScaleType.CENTER
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    background = android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
                    stateListAnimator = null
                    elevation = 0f
                    isFocusable = true
                    setOnClickListener { callback() }
                }
            actions.addView(action(R.drawable.ic_copy_outline, "复制 AI 回复") { copyMessage() },
                LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(4) })
            actions.addView(action(R.drawable.ic_volume_up_outline, "朗读 AI 回复") {
                val reply = bubble.text?.toString().orEmpty()
                if (reply.isNotBlank()) speakText(reply)
            }, LinearLayout.LayoutParams(dp(44), dp(44)))
            conversation.addView(actions, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        // Keep the live view tree bounded during very long sessions. Remove a
        // message row and its action row together; the encrypted history remains intact.
        while (conversation.childCount > 200) {
            val oldestGroup = conversation.getChildAt(0)?.tag
            if (oldestGroup == null) {
                conversation.removeViewAt(0)
            } else {
                for (index in conversation.childCount - 1 downTo 0) {
                    if (conversation.getChildAt(index)?.tag === oldestGroup) {
                        conversation.removeViewAt(index)
                    }
                }
            }
        }
        return bubble
    }

    private fun drainSpeechSegments(
        buffer: StringBuilder,
        flush: Boolean,
        epoch: Long = streamEpoch,
        flushRequested: AtomicBoolean,
        sequenceGate: SpeechSequenceGate,
        pendingTasks: java.util.concurrent.atomic.AtomicInteger? = null,
        onIdle: (() -> Unit)? = null
    ) {
        if (flush) flushRequested.set(true)
        if (epoch != streamEpoch || !sequenceGate.canContinue()) return
        synchronized(buffer) {
            while (buffer.isNotEmpty() && speechQueueExecutor.queue.remainingCapacity() > 0) {
                if (epoch != streamEpoch || !sequenceGate.canContinue()) return
                val splitAt = SpeechSegmenter.nextSafeBoundary(buffer, flushRequested.get()) ?: 0
                if (splitAt <= 0) break
                val segment = buffer.substring(0, splitAt).trim()
                buffer.delete(0, splitAt)
                if (segment.isBlank()) continue
                pendingTasks?.incrementAndGet()
                try {
                    speechQueueExecutor.execute {
                        try {
                            if (epoch == streamEpoch && sequenceGate.canContinue()) {
                                if (!speakStreamingSegment(segment, epoch, sequenceGate)) {
                                    sequenceGate.abort()
                                }
                            }
                        } finally {
                            // A previous response may have occupied the worker when a
                            // new response began. Always wake the currently active buffer.
                            val currentBuffer = activeSpeechBuffer
                            val currentFlush = activeSpeechFlushRequested
                            val currentGate = activeSpeechSequenceGate
                            if (currentBuffer != null && currentFlush != null && currentGate?.canContinue() == true) {
                                drainSpeechSegments(
                                    currentBuffer, currentFlush.get(), streamEpoch, currentFlush,
                                    currentGate, pendingTasks, onIdle
                                )
                            }
                            if (pendingTasks != null && pendingTasks.decrementAndGet() == 0) onIdle?.invoke()
                        }
                    }
                } catch (_: java.util.concurrent.RejectedExecutionException) {
                    if (pendingTasks != null && pendingTasks.decrementAndGet() == 0) onIdle?.invoke()
                    break
                }
            }
        }
    }

    private fun speakStreamingSegment(
        text: String,
        epoch: Long,
        sequenceGate: SpeechSequenceGate
    ): Boolean {
        val generationId = nativeSpeechGenerationId
        if (epoch != streamEpoch || !sequenceGate.canContinue()) return false
        val segments = VoiceLanguageSegmenter.split(text)
        if (segments.size > 1) {
            for (segment in segments) {
                if (epoch != streamEpoch || !sequenceGate.canContinue()) return false
                if (!speakStreamingSegment(segment.text, epoch, sequenceGate)) {
                    sequenceGate.abort()
                    return false
                }
            }
            return true
        }
        val hasChinese = text.any { it.code in 0x4e00..0x9fff }
        val profile = if (hasChinese) "zh" else "it"
        try {
            if (nativeTtsReady && hasUsableVoiceEmbedding(profile)) {
                val embedding = loadVoiceEmbedding(profile)
                // Each language run uses its own speaker embedding.
                val languageCode = if (hasChinese) "cmn" else "it"
                val audio = try {
                    NativeVoiceEngine.nativeGenerateSpeech(text, embedding, languageCode, generationId)
                        ?: throw IllegalStateException("原生语音生成失败")
                } finally {
                    embedding.fill(0f)
                }
                if (epoch != streamEpoch || !sequenceGate.canContinue()) {
                    audio.fill(0f)
                    return false
                }
                if (!firstAudioReported) {
                    firstAudioReported = true
                    val firstAudioMs = SystemClock.elapsedRealtime() - currentStreamStartedAt
                    runOnUiThread { engineStatus.text = "首段语音生成耗时：${firstAudioMs} ms" }
                }
                var playbackSucceeded = true
                try {
                    NativeTtsPcmDiagnostics.validate(audio)
                    if (epoch == streamEpoch && sequenceGate.canContinue()) {
                        playClonedAudio(audio, waitUntilPlayed = true, expectedEpoch = epoch)
                    } else {
                        playbackSucceeded = false
                    }
                } catch (error: Throwable) {
                    if (error is OutOfMemoryError) throw error
                    playbackSucceeded = false
                    if (epoch == streamEpoch) {
                        reportCloneSpeechUnavailable(
                            if (hasChinese) "中文" else "意大利语",
                            epoch,
                            error.message ?: "克隆音频播放失败"
                        )
                    }
                } finally {
                    audio.fill(0f)
                }
                return playbackSucceeded && epoch == streamEpoch && sequenceGate.canContinue()
            } else {
                if (epoch == streamEpoch) {
                    reportCloneSpeechUnavailable(
                        if (hasChinese) "中文" else "意大利语",
                        epoch,
                        "对应语言的声音档案或语音模型未就绪"
                    )
                }
                return false
            }
        } catch (error: OutOfMemoryError) {
            // Avoid allocating any alternate speech pipeline under memory pressure;
            // abort this response's speech queue without cancelling its text reply.
            if (epoch == streamEpoch) runOnUiThread {
                engineStatus.text = "设备内存不足，已停止本段朗读。请稍后重试。"
            }
            return false
        } catch (error: Throwable) {
            if (epoch == streamEpoch) {
                reportCloneSpeechUnavailable(
                    if (hasChinese) "中文" else "意大利语",
                    epoch,
                    error.message ?: "语音生成失败"
                )
            }
            return false
        }
    }

    /** Clone-only policy: never substitute Android's default voice for failed native speech. */
    private fun reportCloneSpeechUnavailable(language: String, epoch: Long, reason: String) {
        if (epoch != streamEpoch || activityDestroyed) return
        runOnUiThread {
            if (epoch == streamEpoch && !activityDestroyed) {
                engineStatus.text = "${language}语音暂不可用：${reason}。已停止本次朗读。"
            }
        }
    }
    private fun showConversationHistory() {
        if (localEngine.isGenerating || memorySendInProgress || backupBusy) {
            engineStatus.text = "请等待当前回复或数据操作完成后再管理对话。"
            return
        }
        val search = EditText(this).apply {
            hint = "搜索对话内容（留空显示全部）"
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("本机对话历史")
            .setMessage("历史记录保存在本机加密记忆中。开始新对话会清空对话历史，但保留长期记忆、词汇本和学习进度。")
            .setView(search)
            .setPositiveButton("搜索") { _, _ ->
                showConversationHistoryResults(search.text.toString().trim())
            }
            .setNeutralButton("开始新对话") { _, _ ->
                AlertDialog.Builder(this)
                    .setTitle("清空对话历史并开始新对话？")
                    .setMessage("此操作只清除对话消息，不会删除长期记忆、词汇本、语法纠错记录或声音档案。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("开始") { _, _ ->
                        runMemoryTask(
                            operation = {
                                memoryStore.clearConversationHistory()
                                memoryStore.contextForModel()
                            },
                            onSuccess = { context ->
                                localEngine.resetConversation(context) { status ->
                                    runOnUiThread { if (!activityDestroyed) engineStatus.text = status }
                                }
                                conversation.removeAllViews()
                                lastAssistantReply = ""
                                addViewMessage("已开始新对话。长期记忆和学习资料仍然保留。", false)
                            }
                        )
                    }
                    .show()
            }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun showConversationHistoryResults(query: String) {
        runMemoryTask(
            operation = {
                memoryStore.history().mapIndexedNotNull { index, message ->
                    if (query.isBlank() || message.content.contains(query, ignoreCase = true)) {
                        index to message
                    } else null
                }
            },
            onSuccess = { results ->
                if (results.isEmpty()) {
                    AlertDialog.Builder(this)
                        .setTitle("对话搜索")
                        .setMessage("没有找到匹配的对话内容。")
                        .setPositiveButton("关闭", null)
                        .show()
                    return@runMemoryTask
                }
                val labels = results.map { (_, message) ->
                    val role = if (message.role == "user") "我" else "助手"
                    val preview = message.content.replace("\n", " ").take(64)
                    "$role：$preview"
                }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("对话历史 · ${results.size} 条")
                    .setItems(labels) { _, which ->
                        val (index, message) = results[which]
                        AlertDialog.Builder(this)
                            .setTitle(if (message.role == "user") "我的消息" else "助手回复")
                            .setMessage(message.content)
                            .setPositiveButton("关闭", null)
                            .setNeutralButton("删除此条") { _, _ ->
                                runMemoryTask(
                                    operation = {
                                        memoryStore.deleteConversationMessage(index)
                                        memoryStore.contextForModel()
                                    },
                                    onSuccess = { context ->
                                        localEngine.resetConversation(context) { status ->
                                            runOnUiThread { if (!activityDestroyed) engineStatus.text = status }
                                        }
                                        showConversationHistoryResults(query)
                                    }
                                )
                            }
                            .show()
                    }
                    .setNegativeButton("关闭", null)
                    .show()
            }
        )
    }

    private fun showLongTermMemories() {
        if (localEngine.isGenerating || memorySendInProgress) {
            engineStatus.text = "请等待当前回复或记忆操作完成后，再管理长期记忆。"
            return
        }
        engineStatus.text = "正在读取本机长期记忆…"
        runMemoryTask(
            operation = { memoryStore.facts() },
            onSuccess = { facts ->
                if (facts.isEmpty()) {
                    AlertDialog.Builder(this)
                        .setTitle("本机长期记忆")
                        .setMessage("目前没有长期记忆。你可以在聊天中输入“记住：……”来保存一条信息。")
                        .setPositiveButton("知道了", null)
                        .show()
                    return@runMemoryTask
                }
                val labels = facts.mapIndexed { index, fact -> "${index + 1}. $fact" }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("本机长期记忆（点击一条删除）")
                    .setItems(labels) { _, which ->
                        runMemoryTask(
                            operation = {
                                val removed = memoryStore.forget(facts[which])
                                removed to memoryStore.contextForModel()
                            },
                            onSuccess = { (removed, context) ->
                                localEngine.resetConversation(context) { status ->
                                    runOnUiThread {
                                        if (!activityDestroyed) {
                                            engineStatus.text = if (removed > 0) "已删除所选长期记忆；$status" else "未能删除该记忆"
                                        }
                                    }
                                }
                            }
                        )
                    }
                    .setNegativeButton("关闭", null)
                    .setNeutralButton("清除全部长期记忆") { _, _ ->
                        runMemoryTask(
                            operation = {
                                memoryStore.forget("")
                                memoryStore.contextForModel()
                            },
                            onSuccess = { context ->
                                localEngine.resetConversation(context) { status ->
                                    runOnUiThread {
                                        if (!activityDestroyed) engineStatus.text = "长期记忆已清除；$status"
                                    }
                                }
                            }
                        )
                    }
                    .show()
            }
        )
    }


    private fun scheduleAutomaticSummary(delayMs: Long = 120_000L) {
        if (activityDestroyed || !asrActivityForeground || !::localEngine.isInitialized || !localEngine.isReady) return
        mainHandler.removeCallbacks(automaticSummaryRunnable)
        mainHandler.postDelayed(automaticSummaryRunnable, delayMs)
    }

    private fun finishRollingSummary(
        automatic: Boolean,
        status: String,
        reschedule: Boolean = false
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runOnUiThread { finishRollingSummary(automatic, status, reschedule) }
            return
        }
        memorySendInProgress = false
        if (!activityDestroyed) {
            rollingSummaryLease?.close()
            rollingSummaryLease = null
        }
        if (automatic) automaticSummaryInProgress = false
        refreshCancelButtonState()
        if (status.isNotBlank() && !activityDestroyed) engineStatus.text = status
        if (reschedule && automatic && !pendingUserSendAfterSummary) scheduleAutomaticSummary()
        if (pendingUserSendAfterSummary) {
            pendingUserSendAfterSummary = false
            mainHandler.post { if (!activityDestroyed) sendMessage() }
        }
    }

    private fun generateRollingSummary(automatic: Boolean = false) {
        if (!localEngine.isReady) {
            if (!automatic) engineStatus.text = "请先加载本地聊天模型，再生成滚动摘要。"
            return
        }
        if (localEngine.isGenerating || memorySendInProgress || backupBusy || asrBusy ||
            nativeTtsBusy || voiceImportInProgress || voicePrepareInProgress
        ) {
            if (automatic) scheduleAutomaticSummary(60_000L)
            else engineStatus.text = "请先结束当前对话、录音或数据操作，再生成滚动摘要。"
            return
        }
        val summaryLease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        if (summaryLease == null) {
            if (automatic) scheduleAutomaticSummary(60_000L)
            else engineStatus.text = "另一个高负载任务正在使用设备资源，请稍后生成摘要。"
            return
        }
        rollingSummaryLease = summaryLease
        memorySendInProgress = true
        automaticSummaryInProgress = automatic
        refreshCancelButtonState()
        if (!automatic) engineStatus.text = "正在读取待整理的旧对话…"
        runMemoryTask(
            operation = { memoryStore.pendingConversationCompaction(maxMessages = 80, maxChars = 10000) },
            onSuccess = { batch ->
                if (automatic && (!asrActivityForeground || activityDestroyed)) {
                    finishRollingSummary(true, "")
                    return@runMemoryTask
                }
                if (automatic && pendingUserSendAfterSummary) {
                    finishRollingSummary(true, "")
                    return@runMemoryTask
                }
                if (batch == null) {
                    finishRollingSummary(
                        automatic,
                        if (automatic) "" else "目前没有足够的未摘要旧对话；最近对话会继续保留。"
                    )
                    return@runMemoryTask
                }
                if (!automatic) engineStatus.text = "正在整理旧对话；完成后会重建聊天会话，不保留摘要提示…"
                localEngine.generateConversationSummary(
                    batch = batch,
                    onComplete = { summary ->
                        runMemoryTask(
                            operation = { memoryStore.commitConversationCompaction(summary, batch.throughMessageId) },
                            onSuccess = { saved ->
                                finishRollingSummary(
                                    automatic,
                                    if (automatic) "" else if (saved) {
                                        "滚动摘要已安全保存；已整理 " + batch.messages.size + " 条旧消息，原始历史仍保留。"
                                    } else {
                                        "摘要未能提交，原始对话仍保留；请稍后重试。"
                                    },
                                    reschedule = saved
                                )
                            },
                            onFailure = {
                                finishRollingSummary(
                                    automatic,
                                    if (automatic) "" else "摘要保存失败；原始对话和上次摘要均未被覆盖。"
                                )
                            }
                        )
                    },
                    onError = { error ->
                        runOnUiThread {
                            finishRollingSummary(
                                automatic,
                                if (automatic) "" else "摘要生成失败，原始对话未更改：" + (error.message ?: "未知错误")
                            )
                        }
                    },
                    onCancelled = {
                        runOnUiThread {
                            finishRollingSummary(
                                automatic,
                                if (automatic) "" else "已取消摘要生成；原始对话和旧摘要均保留。"
                            )
                        }
                    },
                    shouldCancel = { automatic && pendingUserSendAfterSummary }
                )
                refreshCancelButtonState()
            },
            onFailure = {
                finishRollingSummary(
                    automatic,
                    if (automatic) "" else "无法读取待摘要对话；加密记忆仍保留。"
                )
            }
        )
    }

    private fun showStageSummaries() {
        if (localEngine.isGenerating || memorySendInProgress || backupBusy) {
            engineStatus.text = "请等待当前回复或数据操作完成后，再管理阶段总结。"
            return
        }
        engineStatus.text = "正在读取本机阶段总结…"
        runMemoryTask(
            operation = { memoryStore.stageSummaries() },
            onSuccess = { summaries ->
                val labels = summaries.mapIndexed { index, summary -> "${index + 1}. ${summary.title}" }.toTypedArray()
                val builder = AlertDialog.Builder(this)
                    .setTitle("本机阶段总结（独立加密保存）")
                    .setNegativeButton("关闭", null)
                    .setNeutralButton("新建总结") { _, _ -> showStageSummaryEditor() }
                if (summaries.isEmpty()) {
                    builder.setMessage("目前还没有阶段总结。可以把某个项目或学习阶段的目标、已完成事项、重要决定和下一步计划整理后保存。")
                } else {
                    builder.setItems(labels) { _, which ->
                        val selected = summaries[which]
                        AlertDialog.Builder(this)
                            .setTitle(selected.title)
                            .setMessage(selected.content + if (selected.tags.isEmpty()) "" else
                                "\n\n标签：${selected.tags.joinToString("、")}")
                            .setPositiveButton("编辑") { _, _ -> showStageSummaryEditor(selected) }
                            .setNeutralButton("删除") { _, _ ->
                                runMemoryTask(
                                    operation = { memoryStore.deleteStageSummary(selected.id) },
                                    onSuccess = { deleted ->
                                        engineStatus.text = if (deleted) "已删除阶段总结：${selected.title}" else "阶段总结已不存在。"
                                        showStageSummaries()
                                    }
                                )
                            }
                            .setNegativeButton("关闭", null)
                            .show()
                    }
                }
                builder.show()
            }
        )
    }

    private fun showStageSummaryEditor(existing: LocalStageSummary? = null) {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 12, 36, 4)
        }
        val titleField = EditText(this).apply {
            hint = "总结标题，例如：本地 AI 项目阶段 1"
            setSingleLine(true)
            setText(existing?.title.orEmpty())
        }
        val contentField = EditText(this).apply {
            hint = "写入目标、已完成事项、重要决定、未解决问题和下一步计划"
            minLines = 6
            maxLines = 12
            gravity = android.view.Gravity.TOP
            setText(existing?.content.orEmpty())
        }
        val tagsField = EditText(this).apply {
            hint = "标签（可选，用逗号分隔）"
            setSingleLine(true)
            setText(existing?.tags?.joinToString(", ").orEmpty())
        }
        form.addView(titleField)
        form.addView(contentField)
        form.addView(tagsField)
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "新建阶段总结" else "更新阶段总结")
            .setView(form)
            .setNegativeButton("取消", null)
            .setPositiveButton("加密保存", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val title = titleField.text.toString()
                val content = contentField.text.toString()
                val tags = tagsField.text.toString().split(',', '，')
                if (title.trim().length < 2 || content.trim().length < 20) {
                    engineStatus.text = "请填写至少 2 个字符的标题和至少 20 个字符的总结内容。"
                    return@setOnClickListener
                }
                dialog.dismiss()
                runMemoryTask(
                    operation = { memoryStore.saveStageSummary(title, content, tags) },
                    onSuccess = { saved ->
                        engineStatus.text = "阶段总结已加密保存：${saved.title}。后续对话会按相关性检索。"
                    },
                    onFailure = {
                        engineStatus.text = "阶段总结保存失败；原有加密记忆已保留。"
                    }
                )
            }
        }
        dialog.show()
    }

    private fun showItalianCurriculum() {
        runMemoryTask(
            operation = {
                val progress = memoryStore.italianCourseProgress()
                val stageProgress = memoryStore.italianLessonStageProgress()
                val mistakes = memoryStore.italianCourseQuizMistakes()
                val vocabulary = memoryStore.vocabulary()
                val attempts = memoryStore.italianExerciseAttempts()
                val overview = ItalianLessonRemediationCoordinator.overview(progress, mistakes, vocabulary, attempts)
                val dashboard = ItalianCourseDashboard.calculate(progress, mistakes.size, stageProgress)
                CurriculumScreenState(progress, stageProgress, dashboard, overview)
            },
            onSuccess = { state -> renderItalianCurriculum(state) }
        )
    }

    /** Plain UI-facing snapshot assembled on the memory worker; no Android views inside. */
    private data class CurriculumScreenState(
        val progress: Map<String, ItalianCourseProgress>,
        val stageProgress: Map<String, Set<ItalianLessonStage>>,
        val dashboard: ItalianCourseDashboardStats,
        val overview: ItalianLessonRemediationCoordinator.CourseRemediationOverview
    )

    private fun renderItalianCurriculum(state: CurriculumScreenState) {
        val progress = state.progress
        val stageProgress = state.stageProgress
        val dashboard = state.dashboard
        val layout = state.overview.layout
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                this.text = value
                textSize = size
                setTextColor(color)
                if (bold) typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            }
        fun surface() = AppDesignSystem.roundedSurface(
            this, AppDesignSystem.Radius.cardDp,
            AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
        )
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = AppDesignSystem.heroSurface(this@MainActivity)
        }
        hero.addView(text("PERCORSO CEFR  ·  ITALIANO", 10f, AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
        hero.addView(text("A1 — B2 课程地图", 22f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true).apply {
            setPadding(0, dp(6), 0, dp(5))
        })
        hero.addView(text(
            "已掌握 ${dashboard.masteredLessons} / ${dashboard.totalLessons} 课",
            13f, AppDesignSystem.Colors.heroTextSecondary.toInt()
        ))
        hero.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            this.progress = dashboard.progressPercent.coerceIn(0, 100)
            progressTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.heroTextPrimary.toInt())
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.progressTrack)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(7)).apply {
            topMargin = dp(11)
        })
        hero.addView(text(
            "${dashboard.progressPercent}% 完成  ·  ${dashboard.completedStages}/${dashboard.totalStages} 个教学环节",
            11f, AppDesignSystem.Colors.heroTextSecondary.toInt()
        ).apply { setPadding(0, dp(7), 0, 0) })
        content.addView(hero, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) })

        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(13), dp(15), dp(13))
            background = surface()
        }
        val summaryRows = listOf(
            "测验记录" to "${dashboard.totalAttempts} 次 · 参与课程 ${dashboard.attemptedLessons} 课",
            "平均最佳成绩" to "${dashboard.averageBestScore}%",
            "待复习课程错题" to "${dashboard.unresolvedMistakes} 道"
        )
        summaryRows.forEachIndexed { index, pair ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, if (index == 0) 0 else dp(9), 0, if (index == summaryRows.lastIndex) 0 else dp(9))
            }
            row.addView(text(pair.first, 12f, AppDesignSystem.Colors.textSecondary.toInt()),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(text(pair.second, 12f, AppDesignSystem.Colors.textPrimary.toInt(), true))
            summary.addView(row)
            if (index != summaryRows.lastIndex) {
                summary.addView(View(this).apply {
                    setBackgroundColor(AppDesignSystem.Colors.border.toInt())
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
            }
        }
        content.addView(summary, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })

        listOf("A1", "A2", "B1", "B2").forEach { level ->
            val levelLessons = ItalianCurriculum.lessons.filter { it.level == level }
            val levelMastered = levelLessons.count { progress[it.id]?.mastered == true }
            val levelHeader = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(2), dp(16), dp(2), dp(8))
            }
            levelHeader.addView(text(level, 18f, AppDesignSystem.Colors.accent.toInt(), true))
            levelHeader.addView(text(
                "  ${levelLessons.firstOrNull()?.let { it.title.substringBefore(" ") } ?: "课程"}",
                11f, AppDesignSystem.Colors.textSecondary.toInt()
            ), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            levelHeader.addView(text("$levelMastered / ${levelLessons.size}", 12f,
                AppDesignSystem.Colors.textSecondary.toInt(), true))
            content.addView(levelHeader)
            content.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = levelLessons.size.coerceAtLeast(1)
                this.progress = levelMastered
                progressTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.accent.toInt())
                progressBackgroundTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.surfaceMuted.toInt())
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(5)).apply {
                bottomMargin = dp(8)
            })
            layout.rows.filter { it.level == level }.forEach { row ->
                val lesson = ItalianCurriculum.lessons.first { it.id == row.lessonId }
                val state = progress[lesson.id]
                val unlocked = row.unlocked
                val stageCount = stageProgress[lesson.id]?.size ?: 0
                val badgeText = when (row.badge) {
                    DashboardLessonBadge.MASTERED -> "已掌握"
                    DashboardLessonBadge.AVAILABLE -> "可开始"
                    DashboardLessonBadge.LOCKED -> "未解锁"
                }
                val status = when (row.badge) {
                    DashboardLessonBadge.MASTERED -> "已掌握 · 最佳 ${state?.bestScore ?: 0}% · ${state?.attempts ?: 0} 次测验"
                    DashboardLessonBadge.LOCKED -> "尚未解锁 · 请先掌握上一课"
                    DashboardLessonBadge.AVAILABLE -> if (state != null)
                        "学习中 · 最佳 ${state.bestScore}% · ${state.attempts} 次测验"
                    else "可开始学习"
                }
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(15), dp(13), dp(15), dp(13))
                    background = surface()
                    isClickable = unlocked
                    isFocusable = unlocked
                    alpha = if (unlocked) 1f else 0.62f
                    setOnClickListener {
                        // A course tap should open the persistent lesson workspace directly.
                        // The workspace already contains objectives, vocabulary, patterns and stages;
                        // avoid an extra overview dialog that makes the tap feel like a dead end.
                        if (unlocked) showItalianLessonStagePicker(lesson)
                    }
                }
                val titleRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                titleRow.addView(text("第 ${lesson.unit} 单元", 11f,
                    AppDesignSystem.Colors.accent.toInt(), true))
                titleRow.addView(text(
                    badgeText,
                    10f, if (row.badge == DashboardLessonBadge.MASTERED) AppDesignSystem.Colors.success.toInt()
                    else AppDesignSystem.Colors.textSecondary.toInt(), true
                ).apply {
                    setPadding(dp(8), dp(4), dp(8), dp(4))
                    background = AppDesignSystem.roundedSurface(
                        this@MainActivity, AppDesignSystem.Radius.pillDp,
                        if (row.badge == DashboardLessonBadge.MASTERED) AppDesignSystem.Colors.accentSoft.toInt()
                        else AppDesignSystem.Colors.surfaceMuted.toInt()
                    )
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                titleRow.addView(text("${stageCount}/6 环节", 10f,
                    AppDesignSystem.Colors.textSecondary.toInt()))
                tile.addView(titleRow)
                tile.addView(text(row.title, 15f, AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
                    setPadding(0, dp(7), 0, dp(3))
                })
                tile.addView(text("${lesson.theme}  ·  $status", 11f,
                    AppDesignSystem.Colors.textSecondary.toInt()))
                content.addView(tile, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(7) })
            }
        }
        if (layout.showMistakesSection) {
            val plans = state.overview.plans
            if (plans.isNotEmpty()) {
                content.addView(text("错题补救计划", 13f,
                    AppDesignSystem.Colors.textSecondary.toInt(), true).apply {
                    setPadding(dp(2), dp(14), dp(2), dp(7))
                })
                plans.forEach { plan ->
                    val lesson = ItalianCurriculum.lessons.firstOrNull { it.id == plan.lessonId }
                    val tile = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(15), dp(13), dp(15), dp(13))
                        background = surface()
                    }
                    tile.addView(text(
                        "${lesson?.level ?: ""}  ·  ${lesson?.title ?: plan.lessonId}",
                        10f, AppDesignSystem.Colors.accent.toInt(), true
                    ))
                    plan.steps.forEach { step ->
                        tile.addView(buildRemediationStepRow(step), LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(7) })
                    }
                    content.addView(tile, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(7) })
                }
            }
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        val dialog = AlertDialog.Builder(this).setTitle("意大利语课程地图")
            .setView(scroll).setNegativeButton("关闭", null).create()
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
            (resources.displayMetrics.heightPixels * 0.84f).toInt()
        )
    }

    private fun showItalianCurriculumLesson(
        lesson: ItalianCurriculumLesson,
        progress: Map<String, ItalianCourseProgress>
    ) {
        val message = buildString {
            append("学习目标：\n")
            lesson.objectives.forEach { append("• $it\n") }
            append("\n语法重点：\n${lesson.grammarFocus}\n")
            append("\n核心词汇：\n${lesson.vocabulary.joinToString("；")}\n")
            append("\n实用句型：\n${lesson.patterns.joinToString("\n")}")
            progress[lesson.id]?.let { append("\n\n测验记录：${it.attempts} 次，最佳 ${it.bestScore}%") }
        }
        AlertDialog.Builder(this)
            .setTitle("${lesson.level} · 第 ${lesson.unit} 单元：${lesson.title}")
            .setMessage(message)
            .setPositiveButton("选择学习环节") { _, _ ->
                showItalianLessonStagePicker(lesson)
            }
            .setNeutralButton("单元小测") { _, _ -> showItalianCurriculumQuestion(lesson, 0, 0) }
            .setNegativeButton("返回课程", null)
            .show()
    }

    /**
     * Render the local practice exercises for a lesson one at a time. Free-form
     * kinds collect a written answer; [ExerciseKind.ORDER_SENTENCE] collects an
     * ordered segment answer. Each attempt is persisted through
     * [LocalMemoryStore.recordItalianExerciseAttempt] without touching course
     * progress, mastery or vocabulary scheduling.
     */
    private fun showItalianLessonExercises(
        lesson: ItalianCurriculumLesson,
        exerciseIndex: Int,
        answeredCorrect: Int = 0
    ) {
        val exercises = ItalianLessonExerciseCatalog.forLesson(lesson.id)
        val exercise = exercises.getOrNull(exerciseIndex) ?: run {
            AlertDialog.Builder(this)
                .setTitle("随堂练习")
                .setMessage("本课练习已完成：答对 $answeredCorrect / ${exercises.size} 题。")
                .setPositiveButton("返回", null)
                .show()
            return
        }
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        fun surface(selected: Boolean = false) = AppDesignSystem.roundedSurface(
            this, AppDesignSystem.Radius.cardDp,
            (if (selected) AppDesignSystem.Colors.surfaceSelected else AppDesignSystem.Colors.surface).toInt(),
            (if (selected) AppDesignSystem.Colors.accent else AppDesignSystem.Colors.border).toInt(),
            if (selected) 2 else 1
        )

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(16), dp(17), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(17))
            background = AppDesignSystem.heroSurface(this@MainActivity, 22)
        }
        hero.addView(label("PRACTICE  ·  ${lesson.level}", 10f,
            AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
        hero.addView(label(lesson.title, 20f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true).apply {
            setPadding(0, dp(6), 0, dp(5))
        })
        hero.addView(label("第 ${exerciseIndex + 1} / ${exercises.size} 题", 12f,
            AppDesignSystem.Colors.heroTextSecondary.toInt()))
        content.addView(hero)

        val questionCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(17), dp(17), dp(17))
            background = surface()
        }
        questionCard.addView(label(kindLabel(exercise.kind), 10f, AppDesignSystem.Colors.accent.toInt(), true))
        questionCard.addView(label(exercise.prompt, 17f, AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
            setPadding(0, dp(8), 0, dp(2))
        })
        if (exercise.hint.isNotBlank()) {
            questionCard.addView(label("提示：${exercise.hint}", 12f,
                AppDesignSystem.Colors.textSecondary.toInt()).apply { setPadding(0, dp(8), 0, dp(0)) })
        }
        content.addView(questionCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(13) })

        val answerField = EditText(this).apply {
            hint = when (exercise.kind) {
                ExerciseKind.ORDER_SENTENCE -> "按顺序连接片段，形成完整句子"
                ExerciseKind.TRANSFORM -> "写出变位或转换后的形式"
                else -> "用意大利语填写答案"
            }
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = surface(false)
        }
        content.addView(answerField, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(13) })

        val segmentOrder = mutableListOf<String>()
        if (exercise.kind == ExerciseKind.ORDER_SENTENCE) {
            content.addView(label("可重组片段（按点击顺序排列）：", 12f,
                AppDesignSystem.Colors.textSecondary.toInt(), true).apply {
                setPadding(dp(2), dp(14), dp(2), dp(7))
            })
            val segmentRow = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
            }
            val segmentViews = mutableListOf<TextView>()
            exercise.segments.forEachIndexed { index, segment ->
                val segmentView = label("${index + 1}. $segment", 14f,
                    AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
                    setPadding(dp(15), dp(13), dp(15), dp(13))
                    background = surface(false)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        if (segment in segmentOrder) return@setOnClickListener
                        segmentOrder.add(segment)
                        segmentRow.removeAllViews()
                        segmentOrder.forEach { ordered ->
                            segmentRow.addView(label(ordered, 14f,
                                AppDesignSystem.Colors.accent.toInt(), true).apply {
                                setPadding(dp(15), dp(13), dp(15), dp(13))
                                background = surface(true)
                            })
                        }
                    }
                }
                segmentViews.add(segmentView)
                segmentRow.addView(segmentView)
            }
            content.addView(segmentRow)
        }

        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        val dialog = AlertDialog.Builder(this)
            .setView(scroll)
            .setPositiveButton("确认答案", null)
            .setNegativeButton("退出练习", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                text = "确认答案"
                isAllCaps = false
                AppDesignSystem.styleToolButton(this@MainActivity, this, primary = true)
                setOnClickListener {
                    val answer = if (exercise.kind == ExerciseKind.ORDER_SENTENCE) {
                        segmentOrder.joinToString(" ")
                    } else {
                        answerField.text.toString()
                    }
                    if (answer.isBlank()) {
                        engineStatus.text = "请先填写答案。"
                        return@setOnClickListener
                    }
                    val isCorrect = ItalianLessonExercisePolicy.isCorrect(exercise, answer)
                    dialog.dismiss()
                    runMemoryTask(
                        operation = {
                            memoryStore.recordItalianExerciseAttempt(
                                ItalianExerciseAttempt(
                                    exerciseId = exercise.id,
                                    lessonId = lesson.id,
                                    correct = isCorrect,
                                    answeredAt = System.currentTimeMillis()
                                )
                            )
                        },
                        onSuccess = {
                            showItalianExerciseFeedback(
                                lesson = lesson,
                                exerciseIndex = exerciseIndex,
                                exercise = exercise,
                                isCorrect = isCorrect,
                                answeredCorrect = answeredCorrect + if (isCorrect) 1 else 0
                            )
                        },
                        onFailure = {
                            engineStatus.text = "练习答题记录保存失败；本次判断已展示，请检查存储空间后重试。"
                            showItalianExerciseFeedback(
                                lesson = lesson,
                                exerciseIndex = exerciseIndex,
                                exercise = exercise,
                                isCorrect = isCorrect,
                                answeredCorrect = answeredCorrect + if (isCorrect) 1 else 0,
                                recordPersisted = false
                            )
                        }
                    )
                }
            }
        }
        dialog.show()
    }

    private fun kindLabel(kind: ExerciseKind): String = when (kind) {
        ExerciseKind.FILL_BLANK -> "填空"
        ExerciseKind.TRANSFORM -> "动词变位 / 语法转换"
        ExerciseKind.READING -> "阅读"
        ExerciseKind.DIALOGUE_GAP -> "对话填空"
        ExerciseKind.ORDER_SENTENCE -> "句子排序"
    }

    private fun showItalianExerciseFeedback(
        lesson: ItalianCurriculumLesson,
        exerciseIndex: Int,
        exercise: ItalianLessonExercise,
        isCorrect: Boolean,
        answeredCorrect: Int,
        recordPersisted: Boolean = true
    ) {
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        val feedback = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(19), dp(20), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        feedback.addView(label(if (isCorrect) "回答正确" else "回答不正确", 18f,
            if (isCorrect) AppDesignSystem.Colors.success.toInt() else AppDesignSystem.Colors.accent.toInt(), true))
        feedback.addView(label("参考答案：${exercise.answer}", 14f,
            AppDesignSystem.Colors.textPrimary.toInt(), true).apply { setPadding(0, dp(10), 0, dp(0)) })
        feedback.addView(label(exercise.explanation, 13f,
            AppDesignSystem.Colors.textSecondary.toInt()).apply { setPadding(0, dp(10), 0, dp(0)) })
        if (!recordPersisted) {
            feedback.addView(label("本次答题记录未成功写入本地存储；旧课程进度与词汇排期未受影响。", 12f,
                AppDesignSystem.Colors.textSecondary.toInt()).apply { setPadding(0, dp(10), 0, dp(0)) })
        }
        val remaining = ItalianLessonExerciseCatalog.forLesson(lesson.id).size - exerciseIndex - 1
        val dialog = AlertDialog.Builder(this)
            .setView(feedback)
            .setPositiveButton(if (remaining > 0) "下一题" else "完成练习", null)
            .setNegativeButton("退出练习", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                dialog.dismiss()
                if (remaining > 0) {
                    showItalianLessonExercises(lesson, exerciseIndex + 1, answeredCorrect)
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("随堂练习")
                        .setMessage("本课练习已完成：答对 $answeredCorrect / ${exerciseIndex + 1} 题。")
                        .setPositiveButton("返回", null)
                        .show()
                }
            }
        }
        dialog.show()
    }

    private fun showItalianLessonStagePicker(lesson: ItalianCurriculumLesson) {
        runMemoryTask(
            operation = {
                Triple(
                    memoryStore.italianLessonStageProgress(lesson.id),
                    memoryStore.italianLessonStageStarted(lesson.id),
                    memoryStore.italianExerciseAttempts(lesson.id)
                )
            },
            onSuccess = { (completed, started, attempts) ->
                renderItalianLessonSession(lesson, completed, started, attempts)
            }
        )
    }

    /**
     * A persistent lesson workspace: stage completion is learner-confirmed and
     * stored locally; starting a stage opens the real tutor conversation.
     */
    private fun renderItalianLessonSession(
        lesson: ItalianCurriculumLesson,
        completed: Set<ItalianLessonStage>,
        started: Set<ItalianLessonStage>,
        attempts: List<ItalianExerciseAttempt> = emptyList()
    ) {
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                this.text = value
                textSize = size
                setTextColor(color)
                if (bold) typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            }
        fun cardSurface() = AppDesignSystem.roundedSurface(
            this, AppDesignSystem.Radius.cardDp,
            AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
        )
        val stages = ItalianLessonStage.values()
        val doneCount = stages.count { it in completed }
        lateinit var sessionDialog: AlertDialog
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(12), dp(15), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(17), dp(18), dp(17))
            background = AppDesignSystem.heroSurface(this@MainActivity)
        }
        hero.addView(text("PERCORSO CEFR  ·  ${lesson.level}", 10f,
            AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
        hero.addView(text("第 ${lesson.unit} 单元", 12f,
            AppDesignSystem.Colors.heroTextSecondary.toInt()).apply { setPadding(0, dp(7), 0, dp(2)) })
        hero.addView(text(lesson.title, 21f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true))
        hero.addView(text(lesson.theme, 12f, AppDesignSystem.Colors.heroTextSecondary.toInt()).apply {
            setPadding(0, dp(5), 0, dp(12))
        })
        hero.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = stages.size
            progress = doneCount
            progressTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.heroTextPrimary.toInt())
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.progressTrack)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)))
        hero.addView(text("$doneCount / ${stages.size} 个教学环节已完成", 11f,
            AppDesignSystem.Colors.heroTextSecondary.toInt(), true).apply { setPadding(0, dp(8), 0, 0) })
        content.addView(hero)

        val objectiveCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(14), dp(15), dp(14))
            background = cardSurface()
        }
        objectiveCard.addView(text("本课学习目标", 15f, AppDesignSystem.Colors.textPrimary.toInt(), true))
        lesson.objectives.forEach { objective ->
            objectiveCard.addView(text("•  $objective", 13f,
                AppDesignSystem.Colors.textSecondary.toInt()).apply { setPadding(0, dp(7), 0, 0) })
        }
        content.addView(objectiveCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })

        val vocabularyCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(13), dp(15), dp(13))
            background = cardSurface()
        }
        vocabularyCard.addView(text("核心词汇", 15f, AppDesignSystem.Colors.textPrimary.toInt(), true))
        lesson.vocabulary.forEach { entry ->
            vocabularyCard.addView(text(entry, 13f,
                AppDesignSystem.Colors.textSecondary.toInt()).apply { setPadding(0, dp(6), 0, 0) })
        }
        content.addView(vocabularyCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })

        val patternCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(13), dp(15), dp(13))
            background = cardSurface()
        }
        patternCard.addView(text("实用句型", 15f, AppDesignSystem.Colors.textPrimary.toInt(), true))
        lesson.patterns.forEach { pattern ->
            patternCard.addView(text(pattern, 13f,
                AppDesignSystem.Colors.textSecondary.toInt()).apply { setPadding(0, dp(6), 0, 0) })
        }
        content.addView(patternCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })

        content.addView(text("学习环节", 17f, AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
            setPadding(dp(2), dp(17), 0, dp(3))
        })
        content.addView(text("按顺序完成六个环节。每个环节都可以重新学习，进度会保存在本机。",
            12f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
            setPadding(dp(2), 0, 0, dp(8))
        })

        stages.forEachIndexed { index, stage ->
            val isDone = stage in completed
            val isAvailable = stages.take(index).all { it in completed }
            val hasStarted = stage in started
            val stateLabel = when {
                isDone -> "✓ 已完成"
                hasStarted -> "学习中 · 可确认完成"
                isAvailable -> "待学习"
                else -> "等待前置环节"
            }
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(13), dp(14), dp(13))
                background = AppDesignSystem.roundedSurface(
                    this@MainActivity, AppDesignSystem.Radius.cardDp,
                    if (isDone) AppDesignSystem.Colors.surfaceSelected.toInt()
                    else AppDesignSystem.Colors.surface.toInt(),
                    AppDesignSystem.Colors.border.toInt()
                )
                alpha = if (isAvailable || isDone) 1f else 0.72f
            }
            val heading = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            heading.addView(text("${index + 1}. ${stage.title}", 15f,
                AppDesignSystem.Colors.textPrimary.toInt(), true),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            heading.addView(text(stateLabel, 10f,
                when {
                    isDone -> AppDesignSystem.Colors.success.toInt()
                    hasStarted -> AppDesignSystem.Colors.accent.toInt()
                    else -> AppDesignSystem.Colors.textSecondary.toInt()
                }, true))
            tile.addView(heading)
            val description = when (stage) {
                ItalianLessonStage.ORIENTATION -> "了解本课目标与真实使用场景。"
                ItalianLessonStage.DIALOGUE -> "通过原创情景对话理解自然表达。"
                ItalianLessonStage.GRAMMAR -> "拆解本课语法规则、结构与常见错误。"
                ItalianLessonStage.VOCABULARY -> "学习本课真正需要的高频词汇和固定表达。"
                ItalianLessonStage.GUIDED_PRACTICE -> "逐题完成互动练习并即时纠错。"
                ItalianLessonStage.PRODUCTION -> "在真实场景中主动组织意大利语表达。"
            }
            tile.addView(text(description, 12f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
                setPadding(0, dp(5), 0, dp(9))
            })
            tile.addView(android.widget.Button(this).apply {
                text = when {
                    isDone -> "重新学习此环节"
                    !isAvailable -> "请先完成前面的环节"
                    hasStarted -> "继续学习此环节"
                    else -> "进入此环节"
                }
                isAllCaps = false
                isEnabled = isDone || isAvailable
                AppDesignSystem.styleToolButton(this@MainActivity, this, primary = isAvailable && !isDone)
                setOnClickListener {
                    runMemoryTask(
                        operation = {
                            val added = memoryStore.ensureLessonVocabulary(lesson)
                            val completedStages = memoryStore.italianLessonStageProgress(lesson.id)
                            check(ItalianLessonStageProgress.canStart(completedStages, stage)) {
                                "请先完成前面的教学环节，再进入当前环节。"
                            }
                            Triple(
                                added,
                                memoryStore.vocabulary() to memoryStore.italianCourseQuizMistakes(),
                                memoryStore.italianGrammarCorrections(limit = ItalianLearningAdaptation.GRAMMAR_HISTORY_LIMIT)
                            )
                        },
                        onSuccess = { (count, learningRecords, grammarCorrections) ->
                            val adaptation = ItalianLearningAdaptation.buildContext(
                                learningRecords.first,
                                learningRecords.second,
                                grammarCorrections
                            )
                            val prompt = ItalianLearningAdaptation.appendContext(
                                ItalianLessonTeachingPlan.prompt(lesson, stage),
                                adaptation
                            )
                            lessonSessionPrefs.edit()
                                .putString("lesson_id", lesson.id)
                                .putString("stage", stage.name)
                                .putString("pending_prompt", prompt)
                                .apply()
                            sessionDialog.dismiss()
                            navigateToChatTab()
                            input.setText(prompt)
                            input.setSelection(input.text.length)
                            engineStatus.text = if (count > 0) {
                                "已加入/激活 $count 个本课词汇复习卡片。点击发送开始“${stage.title}”。"
                            } else {
                                "已准备“${stage.title}”教学内容。点击发送开始，AI 会按步骤互动。"
                            }
                        },
                        onFailure = {
                            engineStatus.text = "本课词汇同步失败，尚未开始教学；请重试。"
                        }
                    )
                }
            })
            if (!isDone && isAvailable) {
                tile.addView(android.widget.Button(this).apply {
                    text = if (hasStarted) "确认完成此环节" else "开始学习后可确认完成"
                    isAllCaps = false
                    isEnabled = hasStarted
                    AppDesignSystem.styleToolButton(this@MainActivity, this, primary = true)
                    setOnClickListener {
                        runMemoryTask(
                            operation = {
                                val updated = memoryStore.completeItalianLessonStage(lesson.id, stage)
                                Triple(
                                    updated,
                                    memoryStore.italianLessonStageStarted(lesson.id),
                                    memoryStore.italianExerciseAttempts(lesson.id)
                                )
                            },
                            onSuccess = { (updated, updatedStarted, updatedAttempts) ->
                                sessionDialog.dismiss()
                                renderItalianLessonSession(lesson, updated, updatedStarted, updatedAttempts)
                            },
                            onFailure = {
                                engineStatus.text = "教学环节完成状态保存失败；请检查存储空间后重试。"
                            }
                        )
                    }
                })
            }
            content.addView(tile, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) })
        }

        content.addView(android.widget.Button(this).apply {
            text = "进入本课单元小测"
            isAllCaps = false
            AppDesignSystem.styleToolButton(this@MainActivity, this, primary = true)
            setOnClickListener {
                sessionDialog.dismiss()
                showItalianCurriculumQuestion(lesson, 0, 0)
            }
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })
        val lessonExercises = ItalianLessonExerciseCatalog.forLesson(lesson.id)
        if (lessonExercises.isNotEmpty()) {
            val masteredExerciseIds = attempts.filter { it.correct }.map { it.exerciseId }.toSet()
            val masteredCount = lessonExercises.count { it.id in masteredExerciseIds }
            content.addView(android.widget.Button(this).apply {
                text = if (masteredCount > 0) {
                    "随堂练习（填空与变位）· 已答对 $masteredCount/${lessonExercises.size}"
                } else {
                    "随堂练习（填空与变位）"
                }
                isAllCaps = false
                AppDesignSystem.styleToolButton(this@MainActivity, this, primary = false)
                setOnClickListener {
                    sessionDialog.dismiss()
                    showItalianLessonExercises(lesson, 0)
                }
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) })
        }
        content.addView(text(
            "测验掌握情况与阶段学习进度分别记录；完成六个环节不会自动替代单元测验。",
            12f, AppDesignSystem.Colors.textSecondary.toInt()
        ).apply { setPadding(dp(2), dp(7), dp(2), dp(4)) })
        content.addView(text("语法重点：${lesson.grammarFocus}", 13f,
            AppDesignSystem.Colors.textSecondary.toInt()).apply {
            setPadding(dp(2), dp(13), dp(2), dp(4))
        })
        content.addView(text(
            "完成阶段后，进度会保存在本机；重新进入课程仍可继续。阶段完成由你手动确认，不会根据 AI 回复自动猜测。",
            12f, AppDesignSystem.Colors.textSecondary.toInt()
        ).apply { setPadding(dp(2), dp(5), dp(2), dp(4)) })

        scroll.addView(content)
        sessionDialog = AlertDialog.Builder(this)
            .setTitle("课程学习")
            .setView(scroll)
            .setNegativeButton("返回课程", null)
            .create()
        sessionDialog.show()
        sessionDialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
            (resources.displayMetrics.heightPixels * 0.84f).toInt()
        )
    }

    private fun showItalianCurriculumQuestion(
        lesson: ItalianCurriculumLesson,
        questionIndex: Int,
        correctAnswers: Int,
        wrongAnswers: List<Pair<Int, Int>> = emptyList(),
        remediationLessonId: String? = null
    ) {
        val question = lesson.questions.getOrNull(questionIndex) ?: return
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        fun surface(selected: Boolean = false) = AppDesignSystem.roundedSurface(
            this, AppDesignSystem.Radius.cardDp,
            (if (selected) AppDesignSystem.Colors.surfaceSelected else AppDesignSystem.Colors.surface).toInt(),
            (if (selected) AppDesignSystem.Colors.accent else AppDesignSystem.Colors.border).toInt(),
            if (selected) 2 else 1
        )

        var selected = -1
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(16), dp(17), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val progress = ((questionIndex + 1) * 100 / lesson.questions.size).coerceIn(0, 100)
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(17))
            background = AppDesignSystem.heroSurface(this@MainActivity, 22)
        }
        hero.addView(label("UNIT QUIZ  ·  ${lesson.level}", 10f,
            AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
        hero.addView(label(lesson.title, 20f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true).apply {
            setPadding(0, dp(6), 0, dp(5))
        })
        hero.addView(label("第 ${questionIndex + 1} / ${lesson.questions.size} 题", 12f,
            AppDesignSystem.Colors.heroTextSecondary.toInt()))
        hero.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            this.progress = progress
            progressTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.heroTextPrimary.toInt())
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.accent.toInt())
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(5)).apply {
            topMargin = dp(12)
        })
        content.addView(hero)

        val questionCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(17), dp(17), dp(17))
            background = surface()
        }
        questionCard.addView(label("QUESTION", 10f, AppDesignSystem.Colors.accent.toInt(), true))
        questionCard.addView(label(question.prompt, 17f, AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
            setPadding(0, dp(8), 0, dp(2))
        })
        content.addView(questionCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(13) })

        content.addView(label("选择最合适的答案", 12f,
            AppDesignSystem.Colors.textSecondary.toInt(), true).apply {
            setPadding(dp(2), dp(17), dp(2), dp(7))
        })
        val optionViews = mutableListOf<TextView>()
        question.options.forEachIndexed { index, option ->
            val optionView = label("${'A' + index}    $option", 14f,
                AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
                setPadding(dp(15), dp(15), dp(15), dp(15))
                background = surface(false)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selected = index
                    optionViews.forEachIndexed { optionIndex, view ->
                        view.background = surface(optionIndex == selected)
                        view.setTextColor((if (optionIndex == selected) AppDesignSystem.Colors.accent
                            else AppDesignSystem.Colors.textPrimary).toInt())
                    }
                }
            }
            optionViews.add(optionView)
            content.addView(optionView, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(7) })
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }
        val dialog = AlertDialog.Builder(this)
            .setView(scroll)
            .setPositiveButton("确认答案", null)
            .setNegativeButton("退出测验", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                text = "确认答案"
                isAllCaps = false
                AppDesignSystem.styleToolButton(this@MainActivity, this, primary = true)
                setOnClickListener {
                    if (selected < 0) {
                        engineStatus.text = "请先选择一个答案。"
                        return@setOnClickListener
                    }
                    val isCorrect = selected == question.correctIndex
                    val nextCorrect = correctAnswers + if (isCorrect) 1 else 0
                    val nextWrongAnswers = if (isCorrect) wrongAnswers else wrongAnswers + (questionIndex to selected)
                    dialog.dismiss()

                    val feedback = LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(20), dp(19), dp(20), dp(18))
                        setBackgroundColor(AppDesignSystem.Colors.canvas)
                    }
                    feedback.addView(label(if (isCorrect) "回答正确" else "这题还需要巩固",
                        20f, if (isCorrect) AppDesignSystem.Colors.success.toInt()
                        else AppDesignSystem.Colors.warning.toInt(), true))
                    feedback.addView(label(question.explanation, 14f,
                        AppDesignSystem.Colors.textSecondary.toInt()).apply {
                        setPadding(0, dp(10), 0, dp(4))
                    })
                    AlertDialog.Builder(this@MainActivity)
                        .setView(feedback)
                        .setPositiveButton(if (questionIndex + 1 < lesson.questions.size) "下一题" else "查看结果") { _, _ ->
                            if (questionIndex + 1 < lesson.questions.size) {
                                showItalianCurriculumQuestion(lesson, questionIndex + 1, nextCorrect, nextWrongAnswers, remediationLessonId)
                            } else {
                                val total = lesson.questions.size
                                runMemoryTask(
                                    operation = {
                                        val recorded = memoryStore.recordItalianCourseQuizResult(
                                            lesson.id, nextCorrect, total, nextWrongAnswers
                                        ) ?: throw IllegalStateException("课程测验结果未能保存，请返回课程后重试。")
                                        var resolution: RecheckResolution? = null
                                        if (remediationLessonId != null) {
                                            val fresh = memoryStore.italianCourseQuizMistakes()
                                            resolution = ItalianRemediationRecheckPolicy.afterRecheck(
                                                remediationLessonId,
                                                recorded.first.mastered,
                                                nextCorrect,
                                                total,
                                                nextWrongAnswers,
                                                fresh
                                            )
                                            if (resolution.resolvedMistakeIds.isNotEmpty()) {
                                                memoryStore.resolveItalianCourseQuizMistakes(resolution.resolvedMistakeIds)
                                            }
                                        }
                                        recorded to resolution
                                    },
                                    onSuccess = { (recorded, resolution) ->
                                        val (result, mistakesSaved) = recorded
                                        val percent = (nextCorrect * 100 + total / 2) / total
                                        val passed = result.mastered
                                        val summary = LinearLayout(this@MainActivity).apply {
                                            orientation = LinearLayout.VERTICAL
                                            setPadding(dp(20), dp(20), dp(20), dp(18))
                                            setBackgroundColor(AppDesignSystem.Colors.canvas)
                                        }
                                        summary.addView(label(if (passed) "LESSON MASTERED" else "KEEP PRACTISING",
                                            10f, AppDesignSystem.Colors.accent.toInt(), true))
                                        summary.addView(label(if (passed) "本课已掌握" else "继续巩固",
                                            23f, AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
                                            setPadding(0, dp(7), 0, dp(4))
                                        })
                                        summary.addView(label("$nextCorrect / $total", 30f,
                                            AppDesignSystem.Colors.accent.toInt(), true))
                                        summary.addView(label("本次正确率 $percent%  ·  历史最佳 ${result.bestScore}%",
                                            12f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
                                            setPadding(0, dp(4), 0, dp(12))
                                        })
                                        summary.addView(ProgressBar(this@MainActivity, null,
                                            android.R.attr.progressBarStyleHorizontal).apply {
                                            max = 100
                                            this.progress = percent.coerceIn(0, 100)
                                            progressTintList = android.content.res.ColorStateList.valueOf(
                                                AppDesignSystem.Colors.accent.toInt())
                                        })
                                        summary.addView(label(
                                            if (passed) "已达到本课掌握标准，下一课已解锁。"
                                            else "至少答对 2/3 题即可掌握本课；重新学习后可以再测一次。",
                                            13f, AppDesignSystem.Colors.textSecondary.toInt()
                                        ).apply { setPadding(0, dp(12), 0, dp(7)) })
                                        summary.addView(label("新增 $mistakesSaved 道错题，已保存到课程错题本。",
                                            12f, AppDesignSystem.Colors.textSecondary.toInt()))
                                        resolution?.let {
                                            summary.addView(label(it.message,
                                                13f, AppDesignSystem.Colors.success.toInt(), true)
                                                .apply { setPadding(0, dp(10), 0, dp(4)) })
                                        }
                                        AlertDialog.Builder(this@MainActivity)
                                            .setView(summary)
                                            .setPositiveButton("查看课程进度") { _, _ -> showItalianCurriculum() }
                                            .setNeutralButton("复习课程错题") { _, _ -> showItalianCourseQuizMistakes() }
                                            .show()
                                    }
                                )
                            }
                        }
                        .show()
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).apply {
                text = "退出测验"
                isAllCaps = false
                AppDesignSystem.styleToolButton(this@MainActivity, this, primary = false)
            }
        }
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
            (resources.displayMetrics.heightPixels * 0.82f).toInt()
        )
    }

    /** Reusable mistake review detail dialog; used by the mistake list and remediation steps. */
    private fun showItalianMistakeDetail(mistake: ItalianCourseQuizMistake) {
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        fun surface() = AppDesignSystem.roundedSurface(
            this, AppDesignSystem.Radius.cardDp,
            AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
        )
        val detail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        detail.addView(label("QUESTION REVIEW", 10f,
            AppDesignSystem.Colors.accent.toInt(), true))
        detail.addView(label(mistake.prompt, 17f,
            AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
            setPadding(0, dp(8), 0, dp(14))
        })
        fun answerCard(caption: String, value: String, tint: Int) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(13), dp(12), dp(13), dp(12))
                background = surface()
            }
            card.addView(label(caption, 10f, tint, true))
            card.addView(label(value, 14f,
                AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
                setPadding(0, dp(5), 0, 0)
            })
            detail.addView(card, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) })
        }
        answerCard("你的答案", mistake.selectedAnswer,
            AppDesignSystem.Colors.warning.toInt())
        answerCard("正确答案", mistake.correctAnswer,
            AppDesignSystem.Colors.success.toInt())
        detail.addView(label("解析", 11f,
            AppDesignSystem.Colors.accent.toInt(), true).apply {
            setPadding(0, dp(7), 0, dp(4))
        })
        detail.addView(label(mistake.explanation, 13f,
            AppDesignSystem.Colors.textSecondary.toInt()))
        AlertDialog.Builder(this)
            .setView(detail)
            .setPositiveButton("我已掌握") { _, _ ->
                runMemoryTask(
                    operation = { memoryStore.resolveItalianCourseQuizMistake(mistake.id) },
                    onSuccess = { resolved ->
                        engineStatus.text = if (resolved)
                            "已将这道课程错题标记为掌握。" else "这道错题状态未改变。"
                        showItalianCourseQuizMistakes()
                    }
                )
            }
            .setNegativeButton("稍后再复习", null)
            .show()
    }

    /** Payload carried from the memory worker to the UI for a remediation step. */
    private data class RemediationStepAction(
        val target: RemediationStepTarget,
        val mistake: ItalianCourseQuizMistake? = null,
        val cards: List<VocabularyCard> = emptyList(),
        val lesson: ItalianCurriculumLesson? = null,
        val exerciseId: String = ""
    )

    /** Resolve a remediation step against fresh store data and open its target screen. */
    private fun openRemediationStep(step: RemediationStep) {
        runMemoryTask(
            operation = {
                val mistakes = memoryStore.italianCourseQuizMistakes()
                val vocabulary = memoryStore.vocabulary()
                val attempts = memoryStore.italianExerciseAttempts()
                val target = ItalianRemediationNavigationPolicy.resolve(step, mistakes, vocabulary)
                when (target) {
                    is RemediationStepTarget.MistakeReview -> RemediationStepAction(
                        target = target,
                        mistake = mistakes.firstOrNull { it.id == target.mistakeId }
                    )
                    is RemediationStepTarget.VocabularyReview -> RemediationStepAction(
                        target = target,
                        cards = vocabulary.filter { it.id in target.cardIds }
                    )
                    is RemediationStepTarget.ExerciseReview -> RemediationStepAction(
                        target = target,
                        lesson = ItalianCurriculum.lessons.firstOrNull { it.id == target.lessonId },
                        exerciseId = target.exerciseId
                    )
                    is RemediationStepTarget.LessonRecheck -> RemediationStepAction(
                        target = target,
                        lesson = ItalianCurriculum.lessons.firstOrNull { it.id == target.lessonId }
                    )
                    is RemediationStepTarget.Unavailable -> RemediationStepAction(target = target)
                }
            },
            onSuccess = { action ->
                when (val target = action.target) {
                    is RemediationStepTarget.MistakeReview -> {
                        val mistake = action.mistake
                        if (mistake != null) showItalianMistakeDetail(mistake)
                        else engineStatus.text = "这道错题已不存在。"
                    }
                    is RemediationStepTarget.VocabularyReview -> showVocabularyQueue(
                        title = "本课词汇复习",
                        subtitle = "${action.cards.size} 张本课词汇卡 · 按记忆计划巩固",
                        cards = action.cards,
                        emptyMessage = "本课词汇卡片尚未入库。",
                        actionLabel = "开始复习",
                        remediationLessonId = step.lessonId
                    )
                    is RemediationStepTarget.ExerciseReview -> {
                        val lesson = action.lesson
                        val exerciseIndex = lesson?.let { targetLesson ->
                            ItalianLessonExerciseCatalog.forLesson(targetLesson.id)
                                .indexOfFirst { exercise -> exercise.id == target.exerciseId }
                        } ?: -1
                        if (lesson != null && exerciseIndex >= 0) {
                            showItalianLessonExercises(lesson, exerciseIndex)
                        } else {
                            engineStatus.text = "这道随堂练习已不存在。"
                        }
                    }
                    is RemediationStepTarget.LessonRecheck -> {
                        val lesson = action.lesson
                        if (lesson != null) showItalianCurriculumQuestion(lesson, 0, 0, remediationLessonId = step.lessonId)
                        else engineStatus.text = "课程已不存在。"
                    }
                    is RemediationStepTarget.Unavailable -> engineStatus.text = target.reason
                }
            }
        )
    }

    /** One clickable remediation step row shared by the course map and mistake notebook. */
    private fun buildRemediationStepRow(step: RemediationStep): View {
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.cardDp,
                AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
            )
            isClickable = true
            isFocusable = true
            setOnClickListener { openRemediationStep(step) }
        }
        val stepLabel = when (step.kind) {
            RemediationStepKind.MISSED_QUIZ_ITEM -> "重做错题 #${step.questionIndex + 1}"
            RemediationStepKind.EXERCISE_ITEM -> "重做随堂练习"
            RemediationStepKind.VOCABULARY_CARD_REVIEW -> "复习词汇卡片"
            RemediationStepKind.LESSON_RECHECK_GATE -> "课程复查"
        }
        row.addView(label(stepLabel, 13f, AppDesignSystem.Colors.textPrimary.toInt(), true)
            .apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
        row.addView(label("›", 16f, AppDesignSystem.Colors.textSecondary.toInt(), true))
        return row
    }

    private fun showItalianCourseQuizMistakes() {
        runMemoryTask(
            operation = {
                val mistakes = memoryStore.italianCourseQuizMistakes()
                val overview = ItalianLessonRemediationCoordinator.overview(
                    memoryStore.italianCourseProgress(),
                    mistakes,
                    memoryStore.vocabulary(),
                    memoryStore.italianExerciseAttempts()
                )
                mistakes to overview
            },
            onSuccess = { (mistakes, overview) ->
                fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
                fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
                    TextView(this).apply {
                        text = value
                        textSize = size
                        setTextColor(color)
                        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
                    }
                fun surface() = AppDesignSystem.roundedSurface(
                    this, AppDesignSystem.Radius.cardDp,
                    AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
                )

                val content = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(17), dp(17), dp(17), dp(20))
                    setBackgroundColor(AppDesignSystem.Colors.canvas)
                }
                val hero = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(18), dp(18), dp(18), dp(18))
                    background = AppDesignSystem.heroSurface(this@MainActivity, 22)
                }
                hero.addView(label("REVIEW NOTEBOOK  ·  ITALIANO", 10f,
                    AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
                hero.addView(label("课程测验错题", 22f,
                    AppDesignSystem.Colors.heroTextPrimary.toInt(), true).apply {
                    setPadding(0, dp(6), 0, dp(4))
                })
                hero.addView(label(
                    if (mistakes.isEmpty()) "目前没有待复习的课程错题。继续保持！"
                    else "还有 ${mistakes.size} 道题需要巩固，逐题复习并确认掌握。",
                    12f, AppDesignSystem.Colors.heroTextSecondary.toInt()
                ))
                content.addView(hero)

                if (mistakes.isEmpty()) {
                    val empty = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = android.view.Gravity.CENTER
                        setPadding(dp(20), dp(30), dp(20), dp(30))
                        background = surface()
                    }
                    empty.addView(label("太好了，目前没有待复习错题", 17f,
                        AppDesignSystem.Colors.textPrimary.toInt(), true))
                    empty.addView(label("单元测验答错的题目会自动保存在这里。",
                        12f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
                        setPadding(0, dp(8), 0, 0)
                    })
                    content.addView(empty, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(14) })
                } else {
                    content.addView(label("待复习题目", 13f,
                        AppDesignSystem.Colors.textSecondary.toInt(), true).apply {
                        setPadding(dp(2), dp(17), dp(2), dp(7))
                    })
                    mistakes.forEachIndexed { index, mistake ->
                        val lesson = ItalianCurriculum.lessons.firstOrNull { it.id == mistake.lessonId }
                        val tile = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(15), dp(14), dp(15), dp(14))
                            background = surface()
                            isClickable = true
                            isFocusable = true
                            setOnClickListener { showItalianMistakeDetail(mistake) }
                        }
                        tile.addView(label(
                            "${lesson?.level ?: ""}  ·  ${lesson?.title ?: mistake.lessonId}",
                            10f, AppDesignSystem.Colors.accent.toInt(), true
                        ))
                        tile.addView(label(mistake.prompt, 14f,
                            AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
                            setPadding(0, dp(7), 0, dp(7))
                        })
                        tile.addView(label("查看答案与解析  →", 11f,
                            AppDesignSystem.Colors.textSecondary.toInt()))
                        content.addView(tile, LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(8) })
                    }
                }

                overview.plans.forEach { plan ->
                    val planLesson = ItalianCurriculum.lessons.firstOrNull { it.id == plan.lessonId }
                    val planTile = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(15), dp(14), dp(15), dp(14))
                        background = surface()
                    }
                    planTile.addView(label(
                        "补救计划 · ${planLesson?.title ?: plan.lessonId}",
                        10f, AppDesignSystem.Colors.accent.toInt(), true
                    ))
                    plan.steps.forEach { step ->
                        planTile.addView(buildRemediationStepRow(step), LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(7) })
                    }
                    content.addView(planTile, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(8) })
                }

                val scroll = ScrollView(this).apply {
                    isFillViewport = true
                    addView(content)
                }
                val dialog = AlertDialog.Builder(this)
                    .setView(scroll)
                    .setPositiveButton("关闭", null)
                    .create()
                dialog.show()
                dialog.window?.setLayout(
                    (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
                    (resources.displayMetrics.heightPixels * 0.82f).toInt()
                )
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                    isAllCaps = false
                    AppDesignSystem.styleToolButton(this@MainActivity, this, primary = false)
                }
            }
        )
    }

    private fun showItalianStudyPlan() {
        runMemoryTask(operation = { memoryStore.italianStudyPlan() }, onSuccess = { renderItalianStudyPlan(it) })
    }

    private fun renderItalianStudyPlan(rawPlan: ItalianStudyPlanState) {
        runMemoryTask(
            operation = { memoryStore.italianCourseProgress() },
            onSuccess = { progress -> renderItalianStudyPlan(rawPlan, progress) }
        )
    }

    private fun renderItalianStudyPlan(
        rawPlan: ItalianStudyPlanState,
        courseProgress: Map<String, ItalianCourseProgress>
    ) {
        // Daily exercises use the selected CEFR level and the next unlocked course lesson.
        val levelPlan = ItalianStudyPlanner.withLearnerLevel(rawPlan, learningLevel)
        val currentLesson = ItalianCurriculum.currentLesson(courseProgress)
        val plan = ItalianStudyPlanner.withCurriculumLesson(levelPlan, currentLesson, learningLevel)
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                this.text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        fun surface() = AppDesignSystem.roundedSurface(
            this, AppDesignSystem.Radius.cardDp,
            AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
        )
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(20))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(19), dp(19), dp(19), dp(19))
            background = AppDesignSystem.heroSurface(this@MainActivity, 23)
            elevation = 0f
        }
        hero.addView(text("PIANO DI STUDIO  ·  ITALIANO", 10f, AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
        hero.addView(text("今日学习计划", 23f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true).apply {
            setPadding(0, dp(6), 0, dp(5))
        })
        hero.addView(text("每天稳步练习，不需要一次完成所有内容。", 12f, AppDesignSystem.Colors.heroTextSecondary.toInt()))
        hero.addView(text(
            currentLesson?.let { "当前课程：${it.level} 第${it.unit}单元 · ${it.title}" } ?: "全部课程已掌握，继续复习和拓展表达。",
            12f, AppDesignSystem.Colors.heroTextSecondary.toInt()
        ).apply { setPadding(0, dp(9), 0, 0) })
        content.addView(hero)

        val progressCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = surface()
        }
        val completedPercent = if (plan.totalMinutes > 0)
            (plan.completedMinutes * 100 / plan.totalMinutes).coerceIn(0, 100) else 0
        progressCard.addView(text("${plan.completedMinutes} / ${plan.totalMinutes} 分钟",
            23f, AppDesignSystem.Colors.accent.toInt(), true))
        progressCard.addView(text("今日目标 ${plan.dailyMinutes} 分钟 · 已完成 ${plan.completedTasks}/${plan.tasks.size} 项",
            12f, AppDesignSystem.Colors.textSecondary.toInt()).apply { setPadding(0, dp(4), 0, dp(10)) })
        progressCard.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = completedPercent
            progressTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.accent.toInt())
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.surfaceMuted.toInt())
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(7)))
        progressCard.addView(text("连续完成 ${plan.streakDays} 天    ·    累计 ${plan.totalCompletedDays} 天",
            12f, AppDesignSystem.Colors.textSecondary.toInt()).apply { setPadding(0, dp(10), 0, 0) })
        content.addView(progressCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })

        content.addView(text("TODAY'S ROUTINE  ·  ${plan.tasks.size} 项任务", 10f,
            AppDesignSystem.Colors.accent.toInt(), true).apply {
            setPadding(dp(2), dp(20), 0, dp(5))
        })
        content.addView(text("今日任务", 18f, AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
            setPadding(dp(2), 0, 0, dp(9))
        })
        plan.tasks.forEachIndexed { taskIndex, task ->
            val done = task.id in plan.completedTaskIds
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(15), dp(14), dp(15), dp(14))
                background = AppDesignSystem.roundedSurface(
                    this@MainActivity, AppDesignSystem.Radius.cardDp,
                    (if (done) AppDesignSystem.Colors.surfaceSelected else AppDesignSystem.Colors.surface).toInt(),
                    (if (done) AppDesignSystem.Colors.accentSoft else AppDesignSystem.Colors.border).toInt()
                )
                isClickable = true
                isFocusable = true
                setOnClickListener { showItalianStudyTaskDetail(plan, task.id) }
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(text(if (done) "✓" else "${taskIndex + 1}", 15f,
                if (done) AppDesignSystem.Colors.success.toInt()
                else AppDesignSystem.Colors.accent.toInt(), true))
            row.addView(text(task.title, 15f, AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
                setPadding(dp(11), 0, dp(5), 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(text(if (done) "已完成" else "${task.minutes} 分钟  ›", 11f,
                if (done) AppDesignSystem.Colors.success.toInt()
                else AppDesignSystem.Colors.textSecondary.toInt(), done))
            item.addView(row)
            item.addView(text(if (done) "今日目标已记录 · 点按查看任务内容" else task.description,
                12f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
                setPadding(dp(30), dp(7), 0, 0)
            })
            content.addView(item, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) })
        }
        val adjust = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(13), dp(15), dp(13))
            background = surface()
            isClickable = true
            isFocusable = true
            setOnClickListener { chooseItalianStudyTarget(plan.dailyMinutes) }
        }
        adjust.addView(text("每日学习目标", 10f, AppDesignSystem.Colors.accent.toInt(), true))
        adjust.addView(text("${plan.dailyMinutes} 分钟", 19f,
            AppDesignSystem.Colors.textPrimary.toInt(), true).apply { setPadding(0, dp(4), 0, 0) })
        adjust.addView(text("点击调整 · 10 / 20 / 30 分钟",
            12f, AppDesignSystem.Colors.textSecondary.toInt()).apply { setPadding(0, dp(3), 0, 0) })
        content.addView(adjust)
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        val dialog = AlertDialog.Builder(this).setView(scroll)
            .setNegativeButton("关闭", null).create()
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
            (resources.displayMetrics.heightPixels * 0.82f).toInt()
        )
    }

    private fun showItalianStudyTaskDetail(plan: ItalianStudyPlanState, taskId: String) {
        val task = plan.tasks.firstOrNull { it.id == taskId } ?: return
        val done = task.id in plan.completedTaskIds
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        fun surface() = AppDesignSystem.roundedSurface(
            this, AppDesignSystem.Radius.cardDp,
            AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
        )

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(17), dp(17), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(19), dp(19), dp(19), dp(19))
            background = AppDesignSystem.heroSurface(this@MainActivity, 22)
        }
        hero.addView(label("DAILY PRACTICE  ·  ITALIANO", 10f,
            AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
        hero.addView(label(task.title, 21f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true).apply {
            setPadding(0, dp(7), 0, dp(6))
        })
        hero.addView(label("${task.minutes} 分钟 · ${if (done) "已完成" else "今日待完成"}",
            12f, AppDesignSystem.Colors.heroTextSecondary.toInt()))
        content.addView(hero)

        val detail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(16), dp(17), dp(16))
            background = surface()
        }
        detail.addView(label("本次练习", 10f, AppDesignSystem.Colors.accent.toInt(), true))
        detail.addView(label(task.description, 14f,
            AppDesignSystem.Colors.textPrimary.toInt()).apply {
            setPadding(0, dp(8), 0, dp(3))
        })
        content.addView(detail, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })

        val status = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = surface()
        }
        status.addView(label(if (done) "✓" else "○", 20f,
            if (done) AppDesignSystem.Colors.success.toInt()
            else AppDesignSystem.Colors.textSecondary.toInt(), true))
        status.addView(label(
            if (done) "已记录为今日完成，进度已保存。"
            else "开始练习后，可在完成时手动记录进度。",
            12f, AppDesignSystem.Colors.textSecondary.toInt()
        ).apply { setPadding(dp(10), 0, 0, 0) })
        content.addView(status, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(9) })

        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        val dialog = AlertDialog.Builder(this).setView(scroll)
            .setNeutralButton(if (done) "已完成" else "开始练习") { _, _ ->
                if (!done) {
                    when {
                        task.id == "vocabulary" && task.title.contains("复习到期词汇") -> {
                            showDueVocabulary()
                        }
                        task.id == "vocabulary" -> {
                            navigateToChatTab()
                            input.setText(task.starterPrompt)
                            input.setSelection(input.text.length)
                            engineStatus.text = "已载入当前课程的词汇练习。点击发送开始学习，学到的表达会自动进入词库。"
                        }
                        task.id == "grammar" && task.title.contains("已确认的语法纠错") -> {
                            runMemoryTask(
                                operation = { memoryStore.italianGrammarCorrections(1) },
                                onSuccess = { corrections ->
                                    val correction = corrections.firstOrNull()
                                    val prompt = if (correction == null) task.starterPrompt else {
                                        "请带我复习这条我已确认保存的意大利语纠错。先让我解释原句的问题，再让我自己重新表达，最后比较正确表达并用中文解释。\n" +
                                            "原句：${correction.original}\n" +
                                            "正确表达：${correction.corrected}\n" +
                                            "说明：${correction.explanation.ifBlank { "暂无说明" }}"
                                    }
                                    navigateToChatTab()
                                    input.setText(prompt)
                                    input.setSelection(input.text.length)
                                    engineStatus.text = "已载入最近一条已确认的语法纠错，发送后开始复习。"
                                }
                            )
                        }
                        else -> {
                            navigateToChatTab()
                            input.setText(task.starterPrompt)
                            input.setSelection(input.text.length)
                            engineStatus.text = "已准备好今日练习内容，发送后即可开始。"
                        }
                    }
                }
            }
            .setPositiveButton(if (done) "关闭" else "标记完成") { _, _ ->
                if (!done) runMemoryTask(
                    operation = { memoryStore.completeItalianStudyTask(task.id) },
                    onSuccess = { updated -> renderItalianStudyPlan(updated) }
                )
            }
            .setNegativeButton("返回计划") { _, _ -> renderItalianStudyPlan(plan) }
            .create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).apply {
            isAllCaps = false
            AppDesignSystem.styleToolButton(this@MainActivity, this, primary = false)
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
            isAllCaps = false
            AppDesignSystem.styleToolButton(this@MainActivity, this, primary = !done)
        }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).apply {
            isAllCaps = false
            AppDesignSystem.styleToolButton(this@MainActivity, this, primary = false)
        }
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
            (resources.displayMetrics.heightPixels * 0.78f).toInt()
        )
    }

    private fun chooseItalianStudyTarget(currentMinutes:Int) {
        val choices=arrayOf("10 分钟 · 轻量","20 分钟 · 标准","30 分钟 · 深入")
        val minutes=intArrayOf(10,20,30)
        AlertDialog.Builder(this).setTitle("每日学习时间")
            .setSingleChoiceItems(choices,minutes.indexOf(currentMinutes).coerceAtLeast(0)) { dialog,which ->
                runMemoryTask(operation={memoryStore.setItalianStudyDailyMinutes(minutes[which])},onSuccess={updated ->
                    dialog.dismiss(); renderItalianStudyPlan(updated)
                })
            }.setNegativeButton("取消",null).show()
    }

    private fun showItalianLearningDashboard() {
        runMemoryTask(
            operation = {
                val cards = memoryStore.vocabulary()
                val corrections = memoryStore.italianGrammarCorrections(10)
                val courseProgress = memoryStore.italianCourseProgress()
                val stageProgress = memoryStore.italianLessonStageProgress()
                val courseMistakes = memoryStore.italianCourseQuizMistakes().size
                Triple(
                    cards,
                    corrections.size,
                    ItalianCourseDashboard.calculate(courseProgress, courseMistakes, stageProgress)
                )
            },
            onSuccess = { (cards, correctionsCount, course) ->
                val now = System.currentTimeMillis()
                val due = cards.count { VocabularyReview.isDueForReview(it, now) }
                val mastered = cards.count(VocabularyReview::isMastered)
                val density = resources.displayMetrics.density
                fun dp(value: Int) = (value * density).toInt()
                val panel = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(18), dp(14), dp(18), dp(16))
                    setBackgroundColor(AppDesignSystem.Colors.canvas)
                }
                val scroll = ScrollView(this).apply {
                    isFillViewport = true
                    addView(panel)
                }
                val hero = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(18), dp(18), dp(18), dp(18))
                    background = AppDesignSystem.heroSurface(this@MainActivity)
                }
                hero.addView(TextView(this).apply {
                    text = "IL TUO PERCORSO  ·  学习概览"
                    textSize = 10f
                    letterSpacing = 0.08f
                    setTextColor(AppDesignSystem.Colors.heroTextSecondary.toInt())
                })
                hero.addView(TextView(this).apply {
                    text = "稳步积累，持续进步"
                    textSize = 21f
                    typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                    setTextColor(AppDesignSystem.Colors.heroTextPrimary.toInt())
                    setPadding(0, dp(7), 0, dp(5))
                })
                hero.addView(TextView(this).apply {
                    text = "课程掌握  ${course.masteredLessons} / ${course.totalLessons} 课"
                    textSize = 13f
                    setTextColor(AppDesignSystem.Colors.heroTextSecondary.toInt())
                })
                hero.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100
                    progress = course.progressPercent.coerceIn(0, 100)
                    progressTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.heroTextPrimary.toInt())
                    progressBackgroundTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.progressTrack)
                    setPadding(0, dp(8), 0, dp(4))
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(9)).apply {
                    topMargin = dp(10)
                })
                hero.addView(TextView(this).apply {
                    text = "${course.progressPercent}% 完成  ·  ${course.completedStages}/${course.totalStages} 个教学环节已完成"
                    textSize = 11f
                    setTextColor(AppDesignSystem.Colors.heroTextSecondary.toInt())
                    setPadding(0, dp(5), 0, 0)
                })
                panel.addView(hero, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(14) })

                val stats = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                fun addStat(value: String, caption: String) {
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(12), dp(13), dp(8), dp(13))
                        background = AppDesignSystem.roundedSurface(
                            this@MainActivity, AppDesignSystem.Radius.cardDp,
                            AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
                        )
                    }
                    card.addView(TextView(this).apply {
                        text = value
                        textSize = 20f
                        typeface = android.graphics.Typeface.create("sans-serif-semibold", android.graphics.Typeface.NORMAL)
                        setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                    })
                    card.addView(TextView(this).apply {
                        text = caption
                        textSize = 11f
                        setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
                        setPadding(0, dp(3), 0, 0)
                    })
                    stats.addView(card, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (stats.childCount > 0) marginStart = dp(8)
                    })
                }
                addStat(cards.size.toString(), "词汇卡片")
                addStat(due.toString(), "待复习")
                addStat(mastered.toString(), "初步熟练")
                panel.addView(stats, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(14) })

                val detail = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    background = AppDesignSystem.roundedSurface(
                        this@MainActivity, AppDesignSystem.Radius.cardDp,
                        AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
                    )
                }
                val detailLines = listOf(
                    "课程测验" to "${course.totalAttempts} 次 · 参与课程 ${course.attemptedLessons} 课",
                    "平均最佳成绩" to "${course.averageBestScore}%",
                    "待复习课程错题" to "${course.unresolvedMistakes} 道",
                    "语法纠错记录" to "${correctionsCount} 条最近记录"
                )
                detailLines.forEachIndexed { index, (label, value) ->
                    val line = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, if (index == 0) 0 else dp(10), 0, if (index == detailLines.lastIndex) 0 else dp(10))
                    }
                    line.addView(TextView(this).apply {
                        text = label
                        textSize = 12f
                        setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    line.addView(TextView(this).apply {
                        text = value
                        textSize = 12f
                        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                        setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                    })
                    detail.addView(line)
                    if (index != detailLines.lastIndex) {
                        detail.addView(View(this).apply {
                            setBackgroundColor(AppDesignSystem.Colors.border.toInt())
                        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
                    }
                }
                panel.addView(detail, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(14) })

                panel.addView(TextView(this).apply {
                    text = "继续学习"
                    textSize = 14f
                    typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                    setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                    setPadding(dp(2), dp(2), 0, dp(8))
                })
                val actions = listOf(
                    "继续 A1–B2 课程学习" to { showItalianCurriculum() },
                    "打开 A1–B2 高频词汇库" to { showVocabularyNotebook() },
                    "复习错词本" to { showVocabularyMistakes() },
                    "复习今日到期词汇" to { showDueVocabulary() },
                    "复习课程测验错题" to { showItalianCourseQuizMistakes() },
                    "查看每日学习计划" to { showItalianStudyPlan() },
                    "查看语法纠错历史" to { showGrammarCorrectionHistory() },
                    "记录一条语法纠错" to { showGrammarCorrectionDialog() }
                )
                actions.forEachIndexed { index, action ->
                    val item = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(15), dp(13), dp(14), dp(13))
                        background = AppDesignSystem.roundedSurface(
                            this@MainActivity, AppDesignSystem.Radius.controlDp,
                            AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
                        )
                        isClickable = true
                        isFocusable = true
                        setOnClickListener { action.second() }
                    }
                    item.addView(TextView(this).apply {
                        text = action.first
                        textSize = 13f
                        setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    item.addView(TextView(this).apply {
                        text = "›"
                        textSize = 21f
                        setTextColor(AppDesignSystem.Colors.accent.toInt())
                    })
                    panel.addView(item, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(7) })
                }
                val dialog = AlertDialog.Builder(this)
                    .setTitle("意大利语学习进度")
                    .setView(scroll)
                    .setNegativeButton("关闭", null)
                    .create()
                dialog.setOnShowListener {
                    dialog.window?.setLayout(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        (resources.displayMetrics.heightPixels * 0.82f).toInt()
                    )
                }
                dialog.show()
            }
        )
    }

    private fun showGrammarCorrectionDialog() {
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        val original = EditText(this).apply {
            hint = "我原来怎么说（意大利语）"
            minLines = 1
            maxLines = 2
            textSize = AppDesignSystem.Typography.bodySp
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = AppDesignSystem.roundedSurface(this@MainActivity,
                AppDesignSystem.Radius.controlDp, AppDesignSystem.Colors.surface.toInt(),
                AppDesignSystem.Colors.border.toInt())
        }
        val corrected = EditText(this).apply {
            hint = "确认后的自然表达（意大利语）"
            minLines = 1
            maxLines = 2
            textSize = AppDesignSystem.Typography.bodySp
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = AppDesignSystem.roundedSurface(this@MainActivity,
                AppDesignSystem.Radius.controlDp, AppDesignSystem.Colors.surface.toInt(),
                AppDesignSystem.Colors.border.toInt())
        }
        val explanation = EditText(this).apply {
            hint = "中文解释（可选）"
            minLines = 1
            maxLines = 3
            textSize = AppDesignSystem.Typography.bodySp
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = AppDesignSystem.roundedSurface(this@MainActivity,
                AppDesignSystem.Radius.controlDp, AppDesignSystem.Colors.surface.toInt(),
                AppDesignSystem.Colors.border.toInt())
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(original, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(9) })
            addView(corrected, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(9) })
            addView(explanation)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("记录一条已确认的语法纠错")
            .setMessage("只保存你确认正确的修改，不会自动把模型可能出错的建议写入学习记录。")
            .setView(layout)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存", null)
            .create()
        dialog.setOnShowListener {
            val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            saveButton.setOnClickListener {
                val before = original.text.toString().trim()
                val after = corrected.text.toString().trim()
                if (before.isBlank() || after.isBlank()) {
                    engineStatus.text = "请填写原句和正确表达。"
                    return@setOnClickListener
                }
                // Disable immediately: the save runs asynchronously, and repeated taps
                // must not create artificial duplicate grammar-error observations.
                saveButton.isEnabled = false
                runMemoryTask(
                    operation = {
                        memoryStore.recordItalianGrammarCorrection(
                            before, after, explanation.text.toString()
                        )
                    },
                    onSuccess = {
                        dialog.dismiss()
                        engineStatus.text = "已保存到加密语法纠错记录。"
                    },
                    onFailure = {
                        if (dialog.isShowing) saveButton.isEnabled = true
                    }
                )
            }
        }
        dialog.show()
    }

    private fun showGrammarCorrectionHistory() {
        runMemoryTask(
            operation = { memoryStore.italianGrammarCorrections(50) },
            onSuccess = { items ->
                if (items.isEmpty()) {
                    AlertDialog.Builder(this)
                        .setTitle("语法纠错历史")
                        .setMessage("还没有已确认的纠错记录。")
                        .setPositiveButton("关闭", null)
                        .show()
                    return@runMemoryTask
                }
                val labels = items.map { "${it.original} → ${it.corrected}" }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("语法纠错历史（最近 ${items.size} 条）")
                    .setItems(labels) { _, which ->
                        val item = items[which]
                        AlertDialog.Builder(this)
                            .setTitle(item.corrected)
                            .setMessage("原句：${item.original}\n\n中文说明：${item.explanation.ifBlank { "未添加说明" }}")
                            .setPositiveButton("关闭", null)
                            .setNeutralButton("删除全部历史") { _, _ ->
                                runMemoryTask(
                                    operation = { memoryStore.clearItalianGrammarCorrections() },
                                    onSuccess = { engineStatus.text = "语法纠错历史已清除。" }
                                )
                            }
                            .show()
                    }
                    .setNegativeButton("关闭", null)
                    .setNeutralButton("清除历史") { _, _ ->
                        runMemoryTask(
                            operation = { memoryStore.clearItalianGrammarCorrections() },
                            onSuccess = { engineStatus.text = "语法纠错历史已清除。" }
                        )
                    }
                    .show()
            }
        )
    }

    private fun showVocabularyNotebook() {
        runMemoryTask(
            operation = {
                memoryStore.ensureVocabularyCatalog(VocabularyCatalog.entries)
                memoryStore.vocabulary()
            },
            onSuccess = { cards ->
                val now = System.currentTimeMillis()
                val dueCount = cards.count { VocabularyReview.isDueForReview(it, now) }
                val mistakes = cards.count { it.mistakeActive }
                val levels = VocabularyLevel.values()
                fun dp(value: Int): Int =
                    (value * resources.displayMetrics.density).toInt()
                fun cardBackground(): android.graphics.drawable.GradientDrawable = AppDesignSystem.roundedSurface(
                    this, AppDesignSystem.Radius.cardDp,
                    AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
                )
                fun makeText(value: String, size: Float, color: Int, bold: Boolean = false) =
                    TextView(this).apply {
                        text = value
                        textSize = size
                        setTextColor(color)
                        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
                    }

                val content = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(16), dp(16), dp(20))
                    setBackgroundColor(AppDesignSystem.Colors.canvas)
                }
                val hero = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(AppDesignSystem.Spacing.lg), dp(AppDesignSystem.Spacing.lg), dp(AppDesignSystem.Spacing.lg), dp(AppDesignSystem.Spacing.lg))
                    background = AppDesignSystem.heroSurface(this@MainActivity, 23)
                    elevation = 0f
                }
                hero.addView(makeText("ITALIANO  ·  VOCABOLARIO", AppDesignSystem.Typography.captionSp, AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
                hero.addView(makeText("意大利语词汇库", AppDesignSystem.Typography.pageTitleSp + 2f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true).apply {
                    setPadding(0, dp(7), 0, dp(5))
                })
                hero.addView(makeText(
                    "从 A1 到 B2，循序渐进积累真正常用的意大利语。",
                    AppDesignSystem.Typography.bodySmallSp, AppDesignSystem.Colors.heroTextSecondary.toInt()
                ))
                content.addView(hero)
                content.addView(makeText(
                    "新词按等级练习；完成学习后，才会进入间隔复习。",
                    AppDesignSystem.Typography.captionSp, AppDesignSystem.Colors.textSecondary.toInt()
                ).apply { setPadding(dp(2), dp(AppDesignSystem.Spacing.sm), dp(2), dp(AppDesignSystem.Spacing.sm)) })

                val catalogCount = cards.count { it.isCatalogEntry }
                val personalCount = cards.count { !it.isCatalogEntry }
                val stats = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = 3f
                }
                listOf(
                    Triple(catalogCount.toString(), "高频词", AppDesignSystem.Colors.accent.toInt()),
                    Triple(dueCount.toString(), "待复习", AppDesignSystem.Colors.warning),
                    Triple(mistakes.toString(), "错词", AppDesignSystem.Colors.danger)
                ).forEach { (value, label, tint) ->
                    val tile = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        background = cardBackground()
                        setPadding(dp(6), dp(12), dp(6), dp(12))
                    }
                    tile.addView(makeText(value, 21f, tint, true))
                    tile.addView(makeText(label, AppDesignSystem.Typography.captionSp, AppDesignSystem.Colors.textSecondary.toInt()).apply {
                        setPadding(0, dp(3), 0, 0)
                    })
                    stats.addView(tile, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(6)
                    })
                }
                content.addView(stats)
                val searchAction = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = cardBackground()
                    setPadding(dp(14), dp(13), dp(14), dp(13))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { showVocabularySearch(cards) }
                }
                searchAction.addView(makeText("⌕", 22f, AppDesignSystem.Colors.accent.toInt(), true))
                searchAction.addView(makeText("搜索意大利语或中文释义", 14f, AppDesignSystem.Colors.textSecondary.toInt(), true).apply {
                    setPadding(dp(10), 0, 0, 0)
                })
                content.addView(searchAction, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) })

                val senseAction = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = cardBackground()
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        val catalogCards = cards.filter { it.isCatalogEntry }
                        val practiceCards = VocabularySenseQuiz.polysemousCards(catalogCards)
                            .filter {
                                it.example.isNotBlank() &&
                                    VocabularySenseQuiz.question(it, catalogCards) != null
                            }
                        showVocabularySenseQuiz(practiceCards, 0, 0, catalogCards)
                    }
                }
                senseAction.addView(makeText("义项理解练习  ·  看例句选词义", 15f, AppDesignSystem.Colors.textPrimary.toInt(), true))
                senseAction.addView(makeText(
                    "只练习真正存在多个义项的词，优先用同一词形的其他意思作干扰项。",
                    12f, AppDesignSystem.Colors.textSecondary.toInt()
                ).apply { setPadding(0, dp(4), 0, 0) })
                content.addView(senseAction, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) })

                content.addView(makeText("学习等级", 17f, AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
                    setPadding(0, dp(20), 0, dp(9))
                })
                levels.forEach { level ->
                    val levelCards = cards.filter { it.level == level.name && it.isCatalogEntry }
                    val count = levelCards.size
                    val practiced = levelCards.count { it.repetitions > 0 || it.lapses > 0 }
                    val levelDue = levelCards.count { VocabularyReview.isDueForReview(it, now) }
                    val levelMistakes = levelCards.count { it.mistakeActive }
                    val levelCard = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        background = cardBackground()
                        setPadding(dp(14), dp(12), dp(14), dp(12))
                        isClickable = true
                        isFocusable = true
                        setOnClickListener { showVocabularyCategories(cards, level.name) }
                    }
                    val heading = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    heading.addView(makeText(level.name, 19f, AppDesignSystem.Colors.accent.toInt(), true))
                    heading.addView(makeText("  ${level.label.substringAfter(" ")}", 13f, AppDesignSystem.Colors.textSecondary.toInt(), true),
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    heading.addView(makeText("$count 词  ›", 13f, AppDesignSystem.Colors.textSecondary.toInt()))
                    levelCard.addView(heading)
                    levelCard.addView(makeText(
                        "已练习 $practiced / $count    待复习 $levelDue    错词 $levelMistakes",
                        12f, AppDesignSystem.Colors.textSecondary.toInt()
                    ).apply { setPadding(0, dp(7), 0, dp(7)) })
                    levelCard.addView(android.widget.ProgressBar(
                        this, null, android.R.attr.progressBarStyleHorizontal
                    ).apply {
                        max = count.coerceAtLeast(1)
                        progress = practiced.coerceIn(0, max)
                        progressTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.accent.toInt())
                        progressBackgroundTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.surfaceMuted.toInt())
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)))
                    content.addView(levelCard, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(9) })
                }

                content.addView(makeText("复习与个人词汇", 17f, AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
                    setPadding(0, dp(12), 0, dp(9))
                })
                fun addAction(title: String, detail: String, onClick: () -> Unit) {
                    val action = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        background = cardBackground()
                        setPadding(dp(14), dp(11), dp(14), dp(11))
                        isClickable = true
                        isFocusable = true
                        setOnClickListener { onClick() }
                    }
                    action.addView(makeText(title, 15f, AppDesignSystem.Colors.textPrimary.toInt(), true))
                    action.addView(makeText(detail, 12f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
                        setPadding(0, dp(3), 0, 0)
                    })
                    content.addView(action, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(8) })
                }
                addAction("今日复习  ·  $dueCount 个到期词", "按照记忆计划复习已经学习过的词汇") {
                    showDueVocabulary()
                }
                addAction("错词本  ·  $mistakes 个待巩固", "答错的词会自动收录，连续答对后解除标记") {
                    showVocabularyMistakes()
                }
                addAction("我的词汇本  ·  $personalCount 个自定义词条", "保存课堂、生活和工作中遇到的新词") {
                    showPersonalVocabulary(cards)
                }

                val scroll = ScrollView(this).apply {
                    isFillViewport = true
                    addView(content)
                }
                val dialog = AlertDialog.Builder(this)
                    .setView(scroll)
                    .setNegativeButton("关闭", null)
                    .create()
                dialog.show()
                dialog.window?.setLayout(
                    (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
                    (resources.displayMetrics.heightPixels * 0.78f).toInt()
                )
            }
        )
    }

    private fun showVocabularySearch(cards: List<VocabularyCard>) {
        fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
        fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                this.text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        fun surface() = AppDesignSystem.roundedSurface(
            this, AppDesignSystem.Radius.cardDp,
            AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
        )
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(14))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(15), dp(17), dp(15))
            background = AppDesignSystem.heroSurface(this@MainActivity, 19)
        }
        hero.addView(text("VOCABULARY  ·  SEARCH", 10f, AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
        hero.addView(text("查找你的意大利语词汇", 20f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true).apply {
            setPadding(0, dp(5), 0, dp(3))
        })
        hero.addView(text("支持意大利语和中文释义搜索", 12f, AppDesignSystem.Colors.heroTextSecondary.toInt()))
        content.addView(hero)
        val query = EditText(this).apply {
            hint = "输入单词或中文释义"
            setSingleLine(true)
            textSize = 15f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            setHintTextColor(AppDesignSystem.Colors.textMuted.toInt())
            setPadding(dp(13), dp(11), dp(13), dp(11))
            background = surface()
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        }
        val clearQuery = TextView(this).apply {
            text = "清除"
            textSize = 13f
            setTextColor(AppDesignSystem.Colors.accent.toInt())
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            contentDescription = "清除词汇搜索内容"
            setOnClickListener {
                query.text.clear()
                query.requestFocus()
            }
        }
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(query, LinearLayout.LayoutParams(0, dp(50), 1f))
            addView(clearQuery, LinearLayout.LayoutParams(dp(54), dp(50)))
        }
        val status = text("输入关键词开始搜索 · 共 ${cards.size} 个词条", 12f,
            AppDesignSystem.Colors.textSecondary.toInt()).apply {
            setPadding(dp(2), dp(12), dp(2), dp(8))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        val resultList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val matches = mutableListOf<VocabularyCard>()
        fun refreshResults(value: String) {
            val needle = VocabularyAnswer.normalize(value)
            matches.clear()
            matches.addAll(
                if (needle.isBlank()) emptyList()
                else cards.filter { card ->
                    VocabularyAnswer.normalize(card.italian).contains(needle) ||
                        VocabularyAnswer.normalize(card.chinese).contains(needle)
                }.sortedWith(compareBy<VocabularyCard> { !it.isCatalogEntry }.thenBy { it.frequencyRank })
                    .take(100)
            )
            resultList.removeAllViews()
            matches.forEach { card ->
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = surface()
                    isClickable = true
                    isFocusable = true
                    contentDescription = "${card.italian}，${card.chinese}，查看词汇详情"
                    setOnClickListener { showVocabularyRecall(card) }
                }
                val top = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                top.addView(text(card.italian, 16f, AppDesignSystem.Colors.accent.toInt(), true),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                top.addView(text(card.level, 10f, AppDesignSystem.Colors.textSecondary.toInt(), true))
                item.addView(top)
                item.addView(text(card.chinese, 13f, AppDesignSystem.Colors.textPrimary.toInt()).apply {
                    setPadding(0, dp(4), 0, 0)
                })
                if (card.partOfSpeech.isNotBlank()) {
                    item.addView(text(card.partOfSpeech, 11f, AppDesignSystem.Colors.textMuted.toInt()).apply {
                        setPadding(0, dp(5), 0, 0)
                    })
                }
                resultList.addView(item, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(7) })
            }
            status.text = when {
                needle.isBlank() -> "输入关键词开始搜索 · 共 ${cards.size} 个词条"
                matches.isEmpty() -> "没有找到匹配词条，试试更短的关键词。"
                else -> "找到 ${matches.size} 个词条 · 点按查看回忆练习"
            }
            if (needle.isNotBlank() && matches.isEmpty()) {
                resultList.addView(text("没有匹配结果", 14f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, dp(28), 0, dp(28))
                })
            }
        }
        query.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                refreshResults(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: android.text.Editable?) = Unit
        })
        content.addView(searchRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(13) })
        content.addView(status)
        content.addView(resultList)
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        val dialog = AlertDialog.Builder(this).setView(scroll)
            .setNegativeButton("关闭", null)
            .create()
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
            (resources.displayMetrics.heightPixels * 0.78f).toInt()
        )
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    private fun showVocabularyCategories(cards: List<VocabularyCard>, level: String) {
        val levelCards = cards.filter { it.level == level && it.isCatalogEntry }
        val categories = VocabularyCategory.values().filter { category ->
            levelCards.any { it.category == category.name }
        }
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                this.text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        fun surface() = AppDesignSystem.roundedSurface(
            this, AppDesignSystem.Radius.cardDp,
            AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
        )
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(17), dp(18), dp(17))
            background = AppDesignSystem.heroSurface(this@MainActivity, 21)
        }
        hero.addView(text("VOCABULARY  ·  $level", 10f, AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
        hero.addView(text("${VocabularyLevel.valueOf(level).label}", 22f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true).apply {
            setPadding(0, dp(5), 0, dp(4))
        })
        hero.addView(text("${levelCards.size} 个高频词 · 选择主题开始学习", 12f, AppDesignSystem.Colors.heroTextSecondary.toInt()))
        content.addView(hero)
        content.addView(text("按主题练习", 17f, AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
            setPadding(dp(2), dp(17), 0, dp(9))
        })
        fun addAction(title: String, detail: String, onClick: () -> Unit) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = surface()
                setPadding(dp(15), dp(13), dp(15), dp(13))
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }
            item.addView(text(title, 15f, AppDesignSystem.Colors.textPrimary.toInt(), true))
            item.addView(text(detail, 12f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
                setPadding(0, dp(4), 0, 0)
            })
            content.addView(item, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) })
        }
        categories.forEach { category ->
            val selected = levelCards.filter { it.category == category.name }
                .sortedBy { it.frequencyRank }
            addAction(category.label, "${selected.size} 个词 · 按词频顺序练习") {
                if (selected.isNotEmpty()) showVocabularyQuiz(selected, 0, 0)
            }
        }
        addAction("全部高频词", "${levelCards.size} 个词 · 按词频顺序练习") {
            if (levelCards.isNotEmpty()) showVocabularyQuiz(levelCards.sortedBy { it.frequencyRank }, 0, 0)
        }
        addAction("整级随机练习", "随机打乱本级词汇，检查整体掌握情况") {
            if (levelCards.isNotEmpty()) showVocabularyQuiz(levelCards.shuffled(), 0, 0)
        }
        addAction("浏览本级词库", "查看单词、中文释义、词性和意大利语例句") {
            showVocabularyBrowse(levelCards.sortedBy { it.frequencyRank }, level)
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        val dialog = AlertDialog.Builder(this).setView(scroll)
            .setNegativeButton("返回词库") { _, _ -> showVocabularyNotebook() }
            .create()
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
            (resources.displayMetrics.heightPixels * 0.78f).toInt()
        )
    }

    private fun showVocabularyBrowse(cards: List<VocabularyCard>, level: String) {
        if (cards.isEmpty()) {
            AlertDialog.Builder(this).setTitle("词汇浏览")
                .setMessage("这个等级暂时没有可浏览的词条。")
                .setPositiveButton("返回") { _, _ -> showVocabularyCategories(cards, level) }
                .show()
            return
        }
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                this.text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(15), dp(15), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = AppDesignSystem.heroSurface(this@MainActivity, 20)
        }
        hero.addView(text("VOCABULARY  ·  BROWSE", 10f, AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
        hero.addView(text("${VocabularyLevel.valueOf(level).label} 词汇表", 21f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true).apply {
            setPadding(0, dp(5), 0, dp(3))
        })
        hero.addView(text("${cards.size} 个词 · 点按任意单词查看详情", 12f, AppDesignSystem.Colors.heroTextSecondary.toInt()))
        content.addView(hero)
        cards.forEachIndexed { index, card ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = AppDesignSystem.roundedSurface(
                    this@MainActivity, AppDesignSystem.Radius.cardDp,
                    AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
                )
                isClickable = true
                isFocusable = true
                setOnClickListener { showVocabularyBrowseDetail(cards, level, index) }
            }
            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(text("${index + 1}.", 12f, AppDesignSystem.Colors.textSecondary.toInt(), true))
            top.addView(text(card.italian, 16f, AppDesignSystem.Colors.accent.toInt(), true).apply {
                setPadding(dp(9), 0, 0, 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(text("›", 20f, AppDesignSystem.Colors.textSecondary.toInt()))
            item.addView(top)
            item.addView(text(card.chinese, 13f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
                setPadding(dp(27), dp(5), 0, 0)
            })
            val meta = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(27), dp(8), 0, 0)
            }
            meta.addView(text(
                card.partOfSpeech.ifBlank { "常用词汇" },
                10f, AppDesignSystem.Colors.textSecondary.toInt()
            ), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val stateLabel = when {
                card.mistakeActive -> "需要巩固"
                card.repetitions > 0 -> "已练习 ${card.repetitions} 次"
                else -> "尚未练习"
            }
            val stateColor = if (card.mistakeActive) AppDesignSystem.Colors.danger.toInt()
                else AppDesignSystem.Colors.accent.toInt()
            meta.addView(text(stateLabel, 10f, stateColor, true))
            item.addView(meta)
            content.addView(item, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(7) })
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        val dialog = AlertDialog.Builder(this).setView(scroll)
            .setPositiveButton("练习本级") { _, _ -> showVocabularyQuiz(cards, 0, 0) }
            .setNegativeButton("返回分类") { _, _ -> showVocabularyCategories(cards, level) }
            .create()
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
            (resources.displayMetrics.heightPixels * 0.80f).toInt()
        )
    }

    private fun showVocabularyBrowseDetail(cards: List<VocabularyCard>, level: String, index: Int) {
        val card = cards.getOrNull(index) ?: return
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                this.text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(16), dp(17), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(19), dp(18), dp(19), dp(18))
            background = AppDesignSystem.heroSurface(this@MainActivity, 21)
        }
        hero.addView(text("ITALIANO  ·  ${card.level}  ·  ${index + 1}/${cards.size}", 10f,
            AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
        hero.addView(text(card.italian, 27f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true).apply {
            setPadding(0, dp(7), 0, dp(4))
        })
        hero.addView(text(card.chinese, 16f, AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
        content.addView(hero)
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.cardDp,
                AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
            )
        }
        info.addView(text("词性 · PART OF SPEECH", 10f, AppDesignSystem.Colors.textMuted.toInt(), true))
        info.addView(text(card.partOfSpeech.ifBlank { "暂未标注" }, 14f,
            AppDesignSystem.Colors.textPrimary.toInt(), true).apply { setPadding(0, dp(5), 0, dp(13)) })
        info.addView(text("例句 · ESEMPIO", 10f, AppDesignSystem.Colors.textMuted.toInt(), true))
        info.addView(text(card.example.ifBlank { "这条词汇暂时没有收录例句。" }, 14f,
            AppDesignSystem.Colors.textPrimary.toInt()).apply { setPadding(0, dp(6), 0, 0) })
        content.addView(info, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(11) })
        content.addView(text(
            "学习建议：先尝试回忆中文意思，再查看答案。需要看答案时会按未掌握处理，并加入短期复习。",
            12f, AppDesignSystem.Colors.textSecondary.toInt()
        ).apply { setPadding(dp(3), dp(12), dp(3), dp(3)) })
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        val dialog = AlertDialog.Builder(this).setView(scroll)
            .setPositiveButton("开始练习") { _, _ -> showVocabularyQuiz(cards, index, 0) }
            .setNeutralButton("下一个") { _, _ ->
                showVocabularyBrowseDetail(cards, level, (index + 1) % cards.size)
            }
            .setNegativeButton("返回词表") { _, _ -> showVocabularyBrowse(cards, level) }
            .create()
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(30)).coerceAtLeast(dp(280)),
            (resources.displayMetrics.heightPixels * 0.76f).toInt()
        )
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    private fun showVocabularyQueue(title: String, subtitle: String, cards: List<VocabularyCard>,
                                    emptyMessage: String, actionLabel: String,
                                    remediationLessonId: String? = null) {
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        val now = System.currentTimeMillis()
        val orderedCards = VocabularyReview.orderQueue(cards, now)
        fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                this.text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(15), dp(15), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(17), dp(18), dp(17))
            background = AppDesignSystem.heroSurface(this@MainActivity, 21)
        }
        hero.addView(text("ITALIANO  ·  LEARNING", 10f, AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
        hero.addView(text(title, 22f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true).apply {
            setPadding(0, dp(5), 0, dp(4))
        })
        hero.addView(text(subtitle, 12f, AppDesignSystem.Colors.heroTextSecondary.toInt()))
        if (orderedCards.isNotEmpty()) {
            val dueNow = orderedCards.count { VocabularyReview.isDueForReview(it, now) }
            val heroStats = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(13), 0, 0)
            }
            heroStats.addView(text("$dueNow", 20f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true))
            heroStats.addView(text("  到期可复习", 11f, AppDesignSystem.Colors.heroTextSecondary.toInt()).apply {
                setPadding(0, dp(4), dp(12), 0)
            })
            heroStats.addView(text("${orderedCards.size - dueNow}", 20f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true))
            heroStats.addView(text("  尚未到期", 11f, AppDesignSystem.Colors.heroTextSecondary.toInt()).apply {
                setPadding(0, dp(4), 0, 0)
            })
            hero.addView(heroStats)
        }
        content.addView(hero)
        if (orderedCards.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(17), dp(18), dp(17), dp(18))
                background = AppDesignSystem.roundedSurface(
                    this@MainActivity, AppDesignSystem.Radius.cardDp,
                    AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
                )
            }
            empty.gravity = Gravity.CENTER
            empty.addView(text("✓", 30f, AppDesignSystem.Colors.accent.toInt(), true).apply {
                gravity = Gravity.CENTER
            })
            empty.addView(text("目前很棒，暂时没有待巩固词汇", 16f, AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(3))
            })
            empty.addView(text(emptyMessage, 12f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(3), 0, 0)
            })
            content.addView(empty, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) })
        } else {
            content.addView(text("待处理词汇", 16f, AppDesignSystem.Colors.textPrimary.toInt(), true).apply {
                setPadding(dp(2), dp(16), 0, dp(8))
            })
            orderedCards.forEachIndexed { index, card ->
                val due = VocabularyReview.isDueForReview(card, now)
                val remaining = (card.dueAt - now).coerceAtLeast(0L)
                val dueLabel = when {
                    due -> "现在可复习"
                    remaining < 60 * 60 * 1000L -> "${(remaining / 60_000L).coerceAtLeast(1)} 分钟后复习"
                    remaining < VocabularyReview.DAY_MS -> "${(remaining / 3_600_000L).coerceAtLeast(1)} 小时后复习"
                    else -> "${(remaining / VocabularyReview.DAY_MS).coerceAtLeast(1)} 天后复习"
                }
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = AppDesignSystem.roundedSurface(
                        this@MainActivity, AppDesignSystem.Radius.cardDp,
                        AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
                    )
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { showVocabularyQuiz(orderedCards, index, 0, remediationLessonId) }
                }
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                row.addView(text(card.italian, 16f, AppDesignSystem.Colors.accent.toInt(), true),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(text(if (due) "现在复习  ›" else "查看  ›", 11f,
                    if (due) AppDesignSystem.Colors.accent.toInt()
                    else AppDesignSystem.Colors.textSecondary.toInt(), true))
                item.addView(row)
                item.addView(text(card.chinese, 13f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
                    setPadding(0, dp(4), 0, 0)
                })
                val meta = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(8), 0, 0)
                }
                val statusColor = if (due) AppDesignSystem.Colors.accent.toInt()
                    else AppDesignSystem.Colors.warning
                val status = text(dueLabel, 11f, statusColor, true)
                meta.addView(status, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (card.mistakeActive || card.lapses > 0) {
                    meta.addView(text("错 ${card.lapses} 次", 11f,
                        AppDesignSystem.Colors.danger.toInt(), true))
                }
                item.addView(meta)
                content.addView(item, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(7) })
            }
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        val builder = AlertDialog.Builder(this).setView(scroll)
            .setNegativeButton("返回词库") { _, _ -> showVocabularyNotebook() }
        if (orderedCards.isNotEmpty()) {
            builder.setPositiveButton(actionLabel) { _, _ -> showVocabularyQuiz(orderedCards, 0, 0, remediationLessonId) }
        }
        val dialog = builder.create()
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
            (resources.displayMetrics.heightPixels * 0.80f).toInt()
        )
    }

    private fun showDueVocabulary() {
        runMemoryTask(
            operation = { memoryStore.dueVocabulary(limit = 100) },
            onSuccess = { cards ->
                showVocabularyQueue(
                    title = "今日复习",
                    subtitle = "${cards.size} 个到期词 · 按记忆计划巩固已学内容",
                    cards = cards,
                    emptyMessage = "目前没有到期词汇。继续保持，下一次复习到期时再来练习。",
                    actionLabel = "全部开始"
                )
            }
        )
    }

    private fun showVocabularyMistakes() {
        runMemoryTask(
            operation = { memoryStore.mistakeVocabulary() },
            onSuccess = { cards ->
                showVocabularyQueue(
                    title = "错词本",
                    subtitle = "${cards.size} 个待巩固词 · 答错的单词会自动收录",
                    cards = cards,
                    emptyMessage = "目前没有待巩固的词。答错的单词会自动收录在这里。",
                    actionLabel = "全部复习"
                )
            }
        )
    }

    private fun showPersonalVocabulary(cards: List<VocabularyCard>) {
        val personal = cards.filter { !it.isCatalogEntry }
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                this.text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(15), dp(15), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(17), dp(18), dp(17))
            background = AppDesignSystem.heroSurface(this@MainActivity, 21)
        }
        hero.addView(text("MY VOCABULARY", 10f, AppDesignSystem.Colors.heroTextSecondary.toInt(), true))
        hero.addView(text("我的词汇本", 22f, AppDesignSystem.Colors.heroTextPrimary.toInt(), true).apply {
            setPadding(0, dp(5), 0, dp(4))
        })
        hero.addView(text("${personal.size} 个自定义词条 · 保存生活和工作中遇到的新词", 12f, AppDesignSystem.Colors.heroTextSecondary.toInt()))
        content.addView(hero)
        if (personal.isEmpty()) {
            content.addView(text("还没有自定义词条。点击下方按钮，添加课堂或日常遇到的新词。",
                14f, AppDesignSystem.Colors.textSecondary.toInt()).apply { setPadding(dp(3), dp(17), dp(3), dp(12)) })
        } else {
            personal.forEachIndexed { index, card ->
                val due = if (card.dueAt <= System.currentTimeMillis()) "待复习" else "之后复习"
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = AppDesignSystem.roundedSurface(
                        this@MainActivity, AppDesignSystem.Radius.cardDp,
                        AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
                    )
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { showVocabularyRecall(personal[index]) }
                }
                item.addView(text(card.italian, 16f, AppDesignSystem.Colors.accent.toInt(), true))
                item.addView(text("${card.chinese}  ·  $due", 12f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
                    setPadding(0, dp(4), 0, 0)
                })
                content.addView(item, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(7) })
            }
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        val dialog = AlertDialog.Builder(this).setView(scroll)
            .setPositiveButton("添加词汇") { _, _ -> showAddVocabularyDialog() }
            .setNegativeButton("返回词库") { _, _ -> showVocabularyNotebook() }
            .create()
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
            (resources.displayMetrics.heightPixels * 0.78f).toInt()
        )
    }

    private fun showVocabularySenseQuiz(
        cards: List<VocabularyCard>,
        startIndex: Int,
        correctCount: Int,
        catalog: List<VocabularyCard>
    ) {
        if (cards.isEmpty()) {
            AlertDialog.Builder(this).setTitle("义项理解练习")
                .setMessage("目前没有带有例句的词条可以练习。")
                .setPositiveButton("返回词汇本") { _, _ -> showVocabularyNotebook() }
                .show()
            return
        }
        val index = startIndex.coerceIn(0, cards.lastIndex)
        val card = cards[index]
        val question = VocabularySenseQuiz.question(card, catalog)
        if (question == null) {
            if (index + 1 < cards.size) {
                showVocabularySenseQuiz(cards, index + 1, correctCount, catalog)
            } else {
                showVocabularySenseQuizResult(cards, correctCount, catalog)
            }
            return
        }
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(15), dp(18), dp(12))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val progress = TextView(this).apply {
            text = "COMPRENSIONE  ·  ${card.level}"
            textSize = 10f
            letterSpacing = 0.08f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setTextColor(AppDesignSystem.Colors.accentStrong.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(4))
        }
        val stepLabel = TextView(this).apply {
            text = "语境理解  ·  第 ${index + 1} 题 / 共 ${cards.size} 题"
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(9))
        }
        val progressBar = android.widget.ProgressBar(
            this, null, android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = cards.size
            this.progress = index + 1
            progressTintList = android.content.res.ColorStateList.valueOf(
                AppDesignSystem.Colors.accent.toInt()
            )
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(
                AppDesignSystem.Colors.border.toInt()
            )
        }
        val prompt = TextView(this).apply {
            text = "这句话中的「${card.italian}」是什么意思？"
            textSize = 20f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            gravity = Gravity.CENTER
            setPadding(dp(13), dp(18), dp(13), dp(15))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.cardDp,
                AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
            )
        }
        val example = TextView(this).apply {
            text = "语境例句 · ESEMPIO\n${question.example}"
            textSize = 17f
            setTextColor(AppDesignSystem.Colors.accentStrong.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(15), dp(14), dp(15))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.accentSoft.toInt()
            )
        }
        val options = android.widget.RadioGroup(this).apply {
            orientation = android.widget.RadioGroup.VERTICAL
            setPadding(dp(5), dp(8), dp(5), dp(5))
        }
        question.options.forEachIndexed { optionIndex, meaning ->
            val choice = android.widget.RadioButton(this).apply {
                id = View.generateViewId()
                text = "${('A'.code + optionIndex).toChar()}   $meaning"
                textSize = 15f
                setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                minHeight = dp(54)
                setPadding(dp(15), dp(12), dp(15), dp(12))
                gravity = Gravity.CENTER_VERTICAL
                buttonTintList = android.content.res.ColorStateList.valueOf(
                    AppDesignSystem.Colors.accentStrong.toInt()
                )
                background = AppDesignSystem.roundedSurface(
                    this@MainActivity, AppDesignSystem.Radius.controlDp,
                    AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
                )
                tag = meaning
            }
            options.addView(choice, android.widget.RadioGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            })
        }
        options.setOnCheckedChangeListener { group, checkedId ->
            for (i in 0 until group.childCount) {
                val choice = group.getChildAt(i) as? android.widget.RadioButton ?: continue
                val selected = choice.id == checkedId
                choice.background = AppDesignSystem.roundedSurface(
                    this@MainActivity,
                    AppDesignSystem.Radius.controlDp,
                    if (selected) AppDesignSystem.Colors.surfaceSelected.toInt()
                    else AppDesignSystem.Colors.surface.toInt(),
                    if (selected) AppDesignSystem.Colors.accent.toInt()
                    else AppDesignSystem.Colors.border.toInt()
                )
            }
        }
        val feedback = TextView(this).apply {
            text = "选择最符合这句话语境的中文意思。"
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.surfaceMuted.toInt()
            )
        }
        panel.addView(progress)
        panel.addView(stepLabel)
        panel.addView(progressBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(5)
        ).apply { bottomMargin = dp(14) })
        panel.addView(prompt)
        panel.addView(example, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })
        panel.addView(options)
        panel.addView(feedback)
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(panel)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("看例句，理解词义")
            .setView(scroll)
            .setNegativeButton("退出", null)
            .setPositiveButton("检查答案", null)
            .create()
        dialog.setOnShowListener {
            val check = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            var submitted = false
            var reviewSaved = false
            var savingReview = false
            var pendingGrade: VocabularyGrade? = null
            var sessionCorrect = correctCount

            fun saveReview() {
                val grade = pendingGrade ?: return
                if (savingReview || reviewSaved) return
                savingReview = true
                check.isEnabled = false
                check.text = "正在保存…"
                runMemoryTask(
                    operation = {
                        memoryStore.reviewVocabulary(card.id, grade)
                            ?: throw IllegalStateException("词汇卡片已不存在，无法保存复习记录。")
                    },
                    onSuccess = {
                        savingReview = false
                        reviewSaved = true
                        check.isEnabled = true
                        check.text = if (index + 1 < cards.size) "下一题" else "完成"
                        feedback.append("\n复习记录已保存。")
                    },
                    onFailure = {
                        savingReview = false
                        check.isEnabled = true
                        check.text = "重试保存"
                        feedback.text = "答案已判定，但复习记录尚未保存。请点击「重试保存」，保存成功后才能继续。"
                    }
                )
            }

            check.setOnClickListener {
                if (submitted) {
                    if (pendingGrade != null && !reviewSaved) {
                        saveReview()
                        return@setOnClickListener
                    }
                    dialog.dismiss()
                    if (index + 1 < cards.size) {
                        showVocabularySenseQuiz(cards, index + 1, sessionCorrect, catalog)
                    } else {
                        showVocabularySenseQuizResult(cards, sessionCorrect, catalog)
                    }
                    return@setOnClickListener
                }
                val selectedId = options.checkedRadioButtonId
                if (selectedId == -1) {
                    feedback.text = "请先选择一个中文释义。"
                    return@setOnClickListener
                }
                val selected = options.findViewById<android.widget.RadioButton>(selectedId)?.tag as? String
                if (selected == null) {
                    feedback.text = "选项状态无效，请重新选择。"
                    return@setOnClickListener
                }
                submitted = true
                options.isEnabled = false
                for (i in 0 until options.childCount) options.getChildAt(i).isEnabled = false
                val isCorrect = selected == question.correctMeaning
                pendingGrade = if (isCorrect) VocabularyGrade.GOOD else VocabularyGrade.AGAIN
                if (isCorrect) sessionCorrect++
                feedback.text = if (isCorrect) {
                    "回答正确！「${card.italian}」在这里表示：${question.correctMeaning}。"
                } else {
                    "这次还需要巩固。你选了：$selected\n正确词义：${question.correctMeaning}"
                }
                saveReview()
            }
        }
        dialog.show()
        dialog.window?.apply {
            setLayout(
                (resources.displayMetrics.widthPixels - dp(32)).coerceAtLeast(dp(280)),
                (resources.displayMetrics.heightPixels * 0.78f).toInt()
            )
            setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
    }

    private fun showVocabularySenseQuizResult(
        cards: List<VocabularyCard>,
        correct: Int,
        catalog: List<VocabularyCard>
    ) {
        val total = cards.size
        val safeCorrect = correct.coerceIn(0, total.coerceAtLeast(0))
        val percent = if (total == 0) 0 else (safeCorrect * 100 / total)
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(20), dp(22), dp(16))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val eyebrow = TextView(this).apply {
            text = "SESSION COMPLETE"
            textSize = 10f
            letterSpacing = 0.1f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setTextColor(AppDesignSystem.Colors.accentStrong.toInt())
            gravity = Gravity.CENTER
        }
        val score = TextView(this).apply {
            text = "$safeCorrect / $total"
            textSize = 34f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(7), 0, dp(2))
        }
        val description = TextView(this).apply {
            text = "本组义项理解正确率  $percent%"
            textSize = 13f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(14))
        }
        val progress = android.widget.ProgressBar(
            this, null, android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            this.progress = percent
            progressTintList = android.content.res.ColorStateList.valueOf(
                AppDesignSystem.Colors.accent.toInt()
            )
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(
                AppDesignSystem.Colors.border.toInt()
            )
        }
        val note = TextView(this).apply {
            text = "答错的具体义项已按独立词卡加入复习计划。可以返回词汇本查看错词，或再练一轮巩固。"
            textSize = 13f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.cardDp,
                AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
            )
        }
        panel.addView(eyebrow)
        panel.addView(score)
        panel.addView(description)
        panel.addView(progress, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(6)
        ).apply { bottomMargin = dp(16) })
        panel.addView(note)
        AlertDialog.Builder(this)
            .setTitle("义项理解练习完成")
            .setView(panel)
            .setPositiveButton("返回词汇本") { _, _ -> showVocabularyNotebook() }
            .setNegativeButton("再练一次") { _, _ ->
                showVocabularySenseQuiz(cards, 0, 0, catalog)
            }
            .show()
    }

    private fun showVocabularyQuiz(cards: List<VocabularyCard>, startIndex: Int, correctCount: Int,
                                   remediationLessonId: String? = null) {
        if (cards.isEmpty()) {
            AlertDialog.Builder(this)
                .setMessage("这个分类暂时没有词条。")
                .setPositiveButton("返回", null)
                .show()
            return
        }
        val index = startIndex.coerceIn(0, cards.lastIndex)
        val card = cards[index]
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(17), dp(20), dp(12))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val progress = TextView(this).apply {
            text = "VOCABULARIO  ·  ${card.level} 高频词"
            textSize = 10f
            letterSpacing = 0.08f
            setTextColor(AppDesignSystem.Colors.accentStrong.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(5))
        }
        val stepLabel = TextView(this).apply {
            text = "第 ${index + 1} 题 / 共 ${cards.size} 题"
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(9))
        }
        val bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = cards.size
            this.progress = index + 1
            progressTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.accent.toInt())
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(AppDesignSystem.Colors.border.toInt())
        }
        val prompt = TextView(this).apply {
            text = card.chinese
            textSize = 28f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(25), dp(16), dp(25))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.cardDp,
                AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
            )
        }
        val exampleContext = TextView(this).apply {
            // Do not place the Italian answer/example in the view tree until recall is complete.
            text = ""
            contentDescription = null
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            textSize = 14f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            visibility = if (VocabularyReview.shouldShowItalianContext(answerSubmittedOrRevealed = false)) {
                View.VISIBLE
            } else {
                View.GONE
            }
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.accentSoft.toInt()
            )
        }
        val answer = EditText(this).apply {
            hint = "输入意大利语"
            textSize = 18f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            gravity = Gravity.CENTER
            setSingleLine(true)
            setPadding(dp(16), dp(15), dp(16), dp(15))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
            )
        }
        val feedback = TextView(this).apply {
            text = "输入答案后点击「检查」。答错的词会自动进入错词本。"
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            setPadding(dp(13), dp(12), dp(13), dp(12))
            gravity = Gravity.CENTER
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.accentSoft.toInt()
            )
        }
        panel.addView(progress)
        panel.addView(stepLabel)
        panel.addView(bar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(5)
        ).apply { bottomMargin = dp(15) })
        panel.addView(prompt)
        if (card.example.isNotBlank()) panel.addView(exampleContext)
        panel.addView(answer)
        panel.addView(feedback)
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(panel)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("看中文，写出意大利语")
            .setView(scroll)
            .setNegativeButton("退出", null)
            .setNeutralButton("显示答案", null)
            .setPositiveButton("检查", null)
            .create()
        dialog.setOnShowListener {
            val check = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            val reveal = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
            var submitted = false
            var revealed = false
            var sessionCorrect = correctCount
            var pendingGrade: VocabularyGrade? = null
            var reviewSaved = false
            var savingReview = false

            fun persistPendingReview() {
                val grade = pendingGrade ?: run {
                    reviewSaved = true
                    check.isEnabled = true
                    check.text = if (index + 1 < cards.size) "下一题" else "完成"
                    return
                }
                if (savingReview || reviewSaved) return
                savingReview = true
                check.isEnabled = false
                check.text = "正在保存…"
                feedback.text = "正在保存本题复习记录，请稍候…"
                runMemoryTask(
                    operation = {
                        memoryStore.reviewVocabulary(card.id, grade)
                            ?: throw IllegalStateException("词汇卡片已不存在，无法保存复习记录。")
                    },
                    onSuccess = {
                        savingReview = false
                        reviewSaved = true
                        check.isEnabled = true
                        check.text = if (index + 1 < cards.size) "下一题" else "完成"
                        feedback.append("\n复习记录已保存，下次复习时间已更新。")
                    },
                    onFailure = {
                        savingReview = false
                        check.isEnabled = true
                        check.text = "重试保存"
                        feedback.text = "本题答案已记录在当前页面，但复习计划尚未保存。请点击「重试保存」，保存成功后才能继续。"
                    }
                )
            }

            reveal.setOnClickListener {
                revealed = true
                if (VocabularyReview.shouldShowItalianContext(answerSubmittedOrRevealed = true)) {
                    exampleContext.text = "语境例句 · ESEMPIO\n${card.example}"
                    exampleContext.contentDescription = "意大利语例句：${card.example}"
                    exampleContext.visibility = View.VISIBLE
                } else {
                    exampleContext.visibility = View.GONE
                }
                feedback.text = "${card.italian}  ·  ${card.partOfSpeech}"
                answer.setText(card.italian)
                answer.setSelection(answer.text.length)
            }
            check.setOnClickListener {
                if (submitted) {
                    if (!reviewSaved) {
                        persistPendingReview()
                        return@setOnClickListener
                    }
                    dialog.dismiss()
                    if (index + 1 < cards.size) showVocabularyQuiz(cards, index + 1, sessionCorrect, remediationLessonId)
                    else showVocabularyQuizResult(cards.size, sessionCorrect, remediationLessonId)
                    return@setOnClickListener
                }
                val typed = normalizeVocabularyAnswer(answer.text.toString())
                if (typed.isBlank()) {
                    feedback.text = "先写出你的答案，或点击「显示答案」。"
                    return@setOnClickListener
                }
                val grade = VocabularyAnswer.grade(answer.text.toString(), card.italian, revealed)
                val isCorrect = grade == VocabularyGrade.GOOD
                submitted = true
                pendingGrade = grade
                if (VocabularyReview.shouldShowItalianContext(answerSubmittedOrRevealed = true)) {
                    exampleContext.text = "语境例句 · ESEMPIO\n${card.example}"
                    exampleContext.contentDescription = "意大利语例句：${card.example}"
                    exampleContext.visibility = View.VISIBLE
                } else {
                    exampleContext.visibility = View.GONE
                }
                feedback.text = when {
                    revealed -> "已查看答案，本题按未掌握处理，已加入错词本，10 分钟后重新练习。\n${card.italian} · ${card.partOfSpeech}"
                    isCorrect -> "回答正确！正在保存复习计划…\n${card.italian} · ${card.partOfSpeech}"
                    else -> "这次还不对，正在保存到错词本…\n正确答案：${card.italian}"
                }
                answer.isEnabled = false
                reveal.isEnabled = false
                if (isCorrect) sessionCorrect++
                persistPendingReview()
            }
        }
        dialog.show()
        dialog.window?.apply {
            setLayout(
                (resources.displayMetrics.widthPixels - dp(32)).coerceAtLeast(dp(280)),
                (resources.displayMetrics.heightPixels * 0.78f).toInt()
            )
            setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
    }

    private fun showVocabularyQuizResult(total: Int, correct: Int, remediationLessonId: String? = null) {
        val builder = AlertDialog.Builder(this)
            .setTitle("本组练习完成")
            .setMessage("本组共 $total 个词。答对 $correct 个。答错的词已保存到错词本，可以随时集中复习。")
        if (remediationLessonId != null) {
            builder.setPositiveButton("继续课程复查") { _, _ -> openRemediationGateAfterVocabulary(remediationLessonId) }
            builder.setNegativeButton("返回词库") { _, _ -> showVocabularyNotebook() }
            builder.setNeutralButton("打开错词本") { _, _ -> showVocabularyMistakes() }
        } else {
            builder.setPositiveButton("返回词库") { _, _ -> showVocabularyNotebook() }
            builder.setNegativeButton("打开错词本") { _, _ -> showVocabularyMistakes() }
        }
        builder.show()
    }

    /**
     * After a remediation vocabulary session, decide whether to continue to the
     * lesson recheck gate using fresh store data. The advance policy only decides;
     * this method opens the gate or reports why it cannot.
     */
    private fun openRemediationGateAfterVocabulary(lessonId: String) {
        runMemoryTask(
            operation = {
                val mistakes = memoryStore.italianCourseQuizMistakes()
                val vocabulary = memoryStore.vocabulary()
                ItalianRemediationAdvancePolicy.afterVocabularyReview(lessonId, mistakes, vocabulary)
            },
            onSuccess = { advance ->
                when (advance) {
                    is RemediationAdvance.ContinueToGate -> {
                        val lesson = ItalianCurriculum.lessons.firstOrNull { it.id == advance.lessonId }
                        if (lesson != null) showItalianCurriculumQuestion(lesson, 0, 0, remediationLessonId = advance.lessonId)
                        else engineStatus.text = "课程已不存在。"
                    }
                    is RemediationAdvance.PlanComplete -> engineStatus.text = "本课错题已全部解决，补救计划完成。"
                    is RemediationAdvance.Unavailable -> engineStatus.text = advance.reason
                }
            }
        )
    }

    private fun normalizeVocabularyAnswer(value: String): String = VocabularyAnswer.normalize(value)

    private fun showAddVocabularyDialog() {
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun styleField(field: EditText) {
            field.textSize = AppDesignSystem.Typography.bodySp
            field.setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            field.setPadding(dp(14), dp(12), dp(14), dp(12))
            field.background = AppDesignSystem.roundedSurface(
                this, AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
            )
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 8, 28, 0)
        }
        val italian = EditText(this).apply {
            hint = "意大利语单词或短语"
            setSingleLine(true)
            styleField(this)
        }
        val chinese = EditText(this).apply {
            hint = "中文释义"
            setSingleLine(true)
            styleField(this)
        }
        val example = EditText(this).apply {
            hint = "意大利语例句（可选）"
            minLines = 2
            maxLines = 3
            styleField(this)
        }
        layout.addView(italian, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(9) })
        layout.addView(chinese, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(9) })
        layout.addView(example)
        AlertDialog.Builder(this)
            .setTitle("添加到意大利语词汇本")
            .setView(layout)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存", null)
            .create()
            .also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val word = italian.text.toString().trim()
                        val meaning = chinese.text.toString().trim()
                        if (word.length < 2 || meaning.isBlank()) {
                            engineStatus.text = "请填写意大利语词条和中文释义。"
                            return@setOnClickListener
                        }
                        runMemoryTask(
                            operation = { memoryStore.addVocabulary(word, meaning, example.text.toString()) },
                            onSuccess = { added ->
                                if (added) {
                                    dialog.dismiss()
                                    engineStatus.text = "已将“$word”保存到加密词汇本。"
                                    showVocabularyNotebook()
                                } else {
                                    engineStatus.text = "这个词条已经存在，或内容不完整。"
                                }
                            }
                        )
                    }
                }
                dialog.show()
            }
    }

    private fun showVocabularyRecall(card: VocabularyCard) {
        AlertDialog.Builder(this)
            .setTitle("先回忆中文意思：${card.italian}")
            .setMessage(
                if (card.example.isBlank()) "先在心里回忆它的意思，再查看答案。"
                else "例句：${card.example}\n\n先在心里回忆它的意思，再查看答案。"
            )
            .setNegativeButton("返回词汇本") { _, _ -> showVocabularyNotebook() }
            .setPositiveButton("显示中文释义") { _, _ -> showVocabularyAnswer(card) }
            .show()
    }

    private fun showVocabularyAnswer(card: VocabularyCard) {
        runMemoryTask(
            operation = {
                memoryStore.reviewVocabulary(card.id, VocabularyGrade.AGAIN)
                    ?: throw IllegalStateException("词条不存在，未能安排复习。")
            },
            onSuccess = { updated ->
                AlertDialog.Builder(this)
                    .setTitle("已记为未掌握")
                    .setMessage(
                        "${card.italian} — ${card.chinese}\n" +
                            (if (card.example.isBlank()) "" else "例句：${card.example}\n") +
                            "\n因为本次需要查看答案，已加入错词复习，并安排约 10 分钟后重新练习。"
                    )
                    .setPositiveButton("返回词汇本") { _, _ -> showVocabularyNotebook() }
                    .setNegativeButton("留在当前页", null)
                    .show()
            }
        )
    }

    /** Keep encrypted-memory failures visible without crashing the chat UI or overwriting data. */
    private fun reportMemoryFailure(error: Exception) {
        val message = "本机记忆暂不可用：${error.message ?: "存储错误"}。原加密数据已保留；请勿清除应用数据。"
        pendingMemoryError = message
        if (::engineStatus.isInitialized) {
            runOnUiThread { engineStatus.text = message }
        }
    }

    private fun <T> runMemoryTask(
        operation: () -> T,
        onSuccess: (T) -> Unit,
        onFailure: ((Exception) -> Unit)? = null
    ) {
        if (backupBusy || AppStorageCoordinator.storageOperationsBlocked) {
            val error = IllegalStateException(
                if (AppStorageCoordinator.backupRecoveryFailed) "上次恢复尚未成功回滚，数据操作已锁定。请重启应用重试恢复。"
                else "加密备份或恢复正在进行，请稍后重试。"
            )
            if (onFailure != null) onFailure(error)
            else if (::engineStatus.isInitialized) engineStatus.text = error.message
            return
        }
        try {
            memoryExecutor.execute(operation) { result ->
                if (activityDestroyed || isFinishing || isDestroyed) return@execute
                result.fold(
                    onSuccess = { value ->
                        pendingMemoryError = null
                        onSuccess(value)
                    },
                    onFailure = { throwable ->
                        val error = throwable as? Exception ?: RuntimeException(throwable)
                        reportMemoryFailure(error)
                        onFailure?.invoke(error)
                    }
                )
            }
        } catch (error: Exception) {
            reportMemoryFailure(error)
            onFailure?.invoke(error)
        }
    }

    private fun refreshAsrRuntimeStatus() {
        if (!::asrRuntimeStatus.isInitialized) return
        val update = {
            if (!activityDestroyed && ::asrRuntimeStatus.isInitialized) {
                val installed = runCatching { asrModelManager.isInstalled() }.getOrDefault(false)
                asrRuntimeStatus.text = when {
                    AppStorageCoordinator.asrModelInstallInProgress -> "运行状态：离线模型正在安装或校验…"
                    !installed -> "运行状态：模型尚未安装"
                    asrRecorder.isRecording() -> "运行状态：正在本机录音"
                    asrRecorder.isCaptureActive() -> "运行状态：正在结束录音并释放麦克风…"
                    asrBusy -> "运行状态：正在准备或执行本机识别任务…"
                    asrEngine != null -> "运行状态：模型已加载到内存；空闲约 60 秒后自动释放"
                    else -> "运行状态：模型已安装，当前未加载；开始识别时按需加载"
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) update() else mainHandler.post { update() }
    }

    private fun asrModeLabel(mode: SpeechRecognitionMode): String = when (mode) {
        SpeechRecognitionMode.AUTO_MIXED -> "自动中意"
        SpeechRecognitionMode.CHINESE -> "中文识别"
        SpeechRecognitionMode.ITALIAN -> "Italiano"
    }

    private fun chooseAsrMode() {
        val modes = arrayOf("自动检测中文 / 意大利语", "只识别中文", "只识别意大利语")
        val selected = when (asrMode) {
            SpeechRecognitionMode.AUTO_MIXED -> 0
            SpeechRecognitionMode.CHINESE -> 1
            SpeechRecognitionMode.ITALIAN -> 2
        }
        AlertDialog.Builder(this).setTitle("离线语音识别语言")
            .setSingleChoiceItems(modes, selected) { dialog, which ->
                asrMode = when (which) {
                    1 -> SpeechRecognitionMode.CHINESE
                    2 -> SpeechRecognitionMode.ITALIAN
                    else -> SpeechRecognitionMode.AUTO_MIXED
                }
                asrPrefs.edit().putString("mode", asrMode.name).apply()
                asrModeButton.text = asrModeLabel(asrMode)
                dialog.dismiss()
            }.setNegativeButton("取消", null).show()
    }


    private fun installOfflineAsrModel(existingLease: AppWorkGate.Lease? = null) {
        if (AppStorageCoordinator.asrModelInstallInProgress) {
            asrStatus.text = "离线模型正在安装，请等待完成后再操作。"
            return
        }
        if (asrBusy || asrRecorder.isCaptureActive()) {
            asrStatus.text = "请先结束当前录音或识别，再安装模型。"
            return
        }
        if (asrModelManager.isInstalled()) {
            asrStatus.text = "Whisper tiny 多语言模型已校验并安装。可在断网状态下识别。"
            asrDownloadButton.text = "离线模型已安装"
            return
        }
        val installLease = existingLease ?: AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        if (installLease == null) {
            if (pendingAsrInstallRequest != null) {
                asrStatus.text = "离线模型安装正在等待设备资源，空闲后会自动开始…"
                return
            }
            asrDownloadButton.isEnabled = false
            asrDownloadButton.text = "等待设备资源…"
            asrStatus.text = "离线模型安装正在等待设备资源，空闲后会自动开始…"
            asrCancelButton.visibility = View.VISIBLE
            asrCancelButton.isEnabled = true
            asrCancelButton.text = "取消等待"
            pendingAsrInstallRequest = AppWorkGate.request(
                task = AppWorkGate.Task.EXCLUSIVE,
                onGranted = { grantedLease ->
                    mainHandler.post {
                        pendingAsrInstallRequest = null
                        if (cancelAsrInstallOnGrant) {
                            cancelAsrInstallOnGrant = false
                            grantedLease.close()
                            if (!activityDestroyed) {
                                asrDownloadButton.isEnabled = true
                                asrDownloadButton.text = if (asrModelManager.hasPendingArchive()) {
                                    "继续下载 / 安装离线模型"
                                } else {
                                    "下载离线识别模型"
                                }
                                asrCancelButton.visibility = View.GONE
                                asrCancelButton.isEnabled = true
                                asrCancelButton.text = "取消下载"
                                asrStatus.text = "已取消等待设备资源的安装请求。"
                                asrProgressBar.visibility = View.GONE
                            }
                        } else if (activityDestroyed || !asrActivityForeground) {
                            // A resource grant may race with onStop() after the
                            // request leaves the pending queue but before this
                            // main-thread handoff runs. Never start a model transfer
                            // from a backgrounded or destroyed Activity.
                            grantedLease.close()
                        } else {
                            installOfflineAsrModel(grantedLease)
                        }
                    }
                },
                onRejected = {
                    mainHandler.post {
                        pendingAsrInstallRequest = null
                        if (!activityDestroyed) {
                            asrDownloadButton.isEnabled = true
                            asrDownloadButton.text = if (asrModelManager.hasPendingArchive()) {
                                "继续下载 / 安装离线模型"
                            } else {
                                "下载离线识别模型"
                            }
                            asrCancelButton.visibility = View.GONE
                            asrCancelButton.isEnabled = true
                            asrCancelButton.text = "取消下载"
                            asrStatus.text = "等待设备资源超时或队列已满，请稍后重试。"
                        }
                    }
                }
            )
            return
        }
        asrDownloadButton.isEnabled = false
        asrDownloadButton.text = "正在下载…"
        asrCancelButton.visibility = View.VISIBLE
        asrCancelButton.isEnabled = true
        asrCancelButton.text = "取消下载"
        asrProgressBar.visibility = View.VISIBLE
        asrProgressBar.isIndeterminate = true
        asrProgressBar.progress = 0
        asrStatus.text = if (asrModelManager.hasPendingArchive()) {
            "检测到上次保留的下载文件，正在从断点继续下载并完成安装…"
        } else {
            "正在下载并校验约 116 MB 的中意多语言模型…"
        }
        AppStorageCoordinator.asrModelInstallStatus = "正在准备离线语音模型安装…"
        asrModelManager.resetCancellation()
        AppStorageCoordinator.asrModelInstallInProgress = true
        refreshAsrRuntimeStatus()
        try {
            asrExecutor.execute {
            try {
                asrModelManager.install { progress ->
                    val statusText = if (progress.totalBytes > 0L) {
                            val percent = (progress.downloadedBytes * 100L / progress.totalBytes).toInt().coerceIn(0, 100)
                            val speedText = TransferRateFormatter.speed(progress.speedBytesPerSecond)
                            val speed = if (speedText.isNotEmpty()) " · $speedText" else ""
                            val etaText = TransferRateFormatter.eta(progress.estimatedRemainingSeconds)
                            val eta = if (etaText.isNotEmpty()) " · $etaText" else ""
                        progress.phase + "：" + percent + "%（" + (progress.downloadedBytes / (1024 * 1024)) + " / " + (progress.totalBytes / (1024 * 1024)) + " MB）" + speed + eta
                    } else progress.phase
                    AppStorageCoordinator.asrModelInstallStatus = statusText
                    mainHandler.post {
                        if (activityDestroyed) return@post
                        asrStatus.text = statusText
                        asrProgressBar.visibility = View.VISIBLE
                        if (progress.totalBytes > 0L) {
                            asrProgressBar.isIndeterminate = false
                            asrProgressBar.progress = (progress.downloadedBytes * 100L / progress.totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            asrProgressBar.isIndeterminate = true
                        }
                    }
                }
                AppStorageCoordinator.asrModelInstallStatus = "离线 Whisper 模型已完成校验。现在可以选择语言并开始本地录音识别。录音不会上传。"
                runOnUiThread {
                    if (activityDestroyed) return@runOnUiThread
                    asrDownloadButton.isEnabled = true
                    asrDownloadButton.text = "离线模型已安装"
                    asrCancelButton.visibility = View.GONE
                    asrCancelButton.isEnabled = true
                    asrCancelButton.text = "取消下载"
                    asrProgressBar.visibility = View.GONE
                    asrStatus.text = "离线 Whisper 模型已完成校验。现在可以选择语言并开始本地录音识别。录音不会上传。"
                }
            } catch (error: Exception) {
                val cancelled = asrModelManager.isCancelled()
                AppStorageCoordinator.asrModelInstallStatus = if (cancelled) {
                    "离线模型下载已取消；已下载的部分文件已保留，可继续下载。"
                } else {
                    AsrDownloadFailureFormatter.userMessage(error)
                }
                runOnUiThread {
                    if (activityDestroyed) return@runOnUiThread
                    asrDownloadButton.isEnabled = true
                    asrDownloadButton.text = if (asrModelManager.hasPendingArchive()) {
                        "继续下载 / 安装离线模型"
                    } else {
                        "重试下载离线模型"
                    }
                    asrCancelButton.visibility = View.GONE
                    asrProgressBar.visibility = View.GONE
                    asrCancelButton.isEnabled = true
                    asrCancelButton.text = "取消下载"
                    asrStatus.text = AppStorageCoordinator.asrModelInstallStatus
                }
            } finally {
                AppStorageCoordinator.asrModelInstallInProgress = false
                refreshAsrRuntimeStatus()
                installLease.close()
            }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            AppStorageCoordinator.asrModelInstallInProgress = false
            AppStorageCoordinator.asrModelInstallStatus = "无法启动模型安装任务：" + (error.message ?: "任务队列已关闭")
            installLease.close()
            asrDownloadButton.isEnabled = true
            asrDownloadButton.text = if (asrModelManager.hasPendingArchive()) {
                "继续下载 / 安装离线模型"
            } else {
                "重试下载离线模型"
            }
            asrCancelButton.visibility = View.GONE
            asrCancelButton.isEnabled = true
            asrCancelButton.text = "取消下载"
            asrProgressBar.visibility = View.GONE
            asrStatus.text = "无法启动模型安装任务：" + (error.message ?: "任务队列已关闭")
        }
    }

    private fun startVoiceConversationTurn() {
        if (voiceConversationTurnActive) {
            toggleOfflineAsrRecording()
            return
        }
        if (localEngine.isGenerating || cloudTutorProviderClient.isGenerating || memorySendInProgress || pendingChatRequest != null || pendingUserSendAfterModelLoad
        ) {
            engineStatus.text = "请先结束当前回复或等待中的消息，再开始新的语音对话。"
            return
        }
        if (!asrModelManager.isInstalled()) {
            asrStatus.text = "请先下载并安装离线 Whisper 模型，再使用语音对话。"
            engineStatus.text = "语音对话需要本机 Whisper；录音和识别不会上传。"
            return
        }
        voiceConversationPreviousStreaming = streamingVoiceEnabled
        voiceConversationTurnActive = true
        voiceConversationAwaitingReply = false
        if (::stopVoiceConversationButton.isInitialized) {
            stopVoiceConversationButton.visibility = View.VISIBLE
            (stopVoiceConversationButton.parent as? View)?.visibility = View.VISIBLE
        }
        streamingVoiceEnabled = true
        speechInputButton.text = "⏹ 停止并发送"
        speechInputButton.isEnabled = true
        asrStatus.text = "正在准备本地语音活动检测；开始监听后，约 0.9 秒静音会自动结束本轮。也可再次点击停止。"
        updateVoiceStatusFromAsr()
        toggleOfflineAsrRecording()
    }

    private fun restoreAsrInputButtonIfIdle() {
        if (activityDestroyed || !::speechInputButton.isInitialized) return
        if (!voiceConversationTurnActive && !asrBusy && !asrRecorder.isCaptureActive() && pendingAsrRequest == null) {
            speechInputButton.isEnabled = true
            speechInputButton.text = "◉ 语音聊天"
        }
    }

    private fun updateVoiceStatusFromAsr() {
        if (voiceConversationTurnActive && ::asrStatus.isInitialized && ::engineStatus.isInitialized) {
            engineStatus.text = asrStatus.text
        }
    }

    private fun finishVoiceConversationTurn() {
        if (!voiceConversationTurnActive) return
        voiceConversationTurnActive = false
        voiceConversationAwaitingReply = false
        streamingVoiceEnabled = voiceConversationPreviousStreaming
        if (::speechInputButton.isInitialized) {
            speechInputButton.isEnabled = true
            speechInputButton.text = "◉ 语音聊天"
        }
        if (::stopVoiceConversationButton.isInitialized) {
            stopVoiceConversationButton.visibility = View.GONE
            (stopVoiceConversationButton.parent as? View)?.visibility = View.GONE
        }
    }

    private fun stopVoiceConversation() {
        if (!voiceConversationTurnActive) return
        // Cancel every possible next-turn entry point before hiding the stop control.
        asrCancelled = true
        asrRecorder.stop()
        pendingAsrRequest?.let { request ->
            if (request.isPending) {
                request.cancel()
                cancelAsrOnGrant = false
            } else {
                cancelAsrOnGrant = true
            }
            pendingAsrRequest = null
        }
        queuedAsrLease?.close()
        queuedAsrLease = null
        val responseInProgress = memorySendInProgress || pendingChatRequest != null ||
            localEngine.isGenerating || cloudTutorProviderClient.isGenerating
        if (responseInProgress) {
            cancelCurrentResponse()
        } else {
            // The tutor may have finished generating text while queued TTS is
            // still playing. Ending the voice session must stop that playback too.
            cancelSpeechPlayback()
        }
        finishVoiceConversationTurn()
        asrStatus.text = "连续语音对话已结束；本地麦克风监听已停止。"
        engineStatus.text = asrStatus.text
    }

    private fun toggleOfflineAsrRecording() {
        when {
            asrRecorder.isRecording() -> {
                speechInputButton.text = "正在整理录音…"
                asrStatus.text = "录音已停止，正在准备本地识别…"
                updateVoiceStatusFromAsr()
                asrRecorder.stop()
            }
            asrBusy -> {
                asrCancelled = true
                speechInputButton.text = "正在取消…"
                asrStatus.text = "已请求取消识别；当前 native 解码片段结束后会停止后续分段。"
                updateVoiceStatusFromAsr()
            }
            asrRecorder.isCaptureActive() -> {
                speechInputButton.text = "正在整理录音…"
                asrStatus.text = "本轮录音已结束，正在安全交付给本机识别…"
                updateVoiceStatusFromAsr()
            }
            pendingAsrRequest != null && pendingAsrRequest?.isPending == true -> {
                pendingAsrRequest?.cancel()
                pendingAsrRequest = null
                cancelAsrOnGrant = false
                asrStatus.text = "已取消等待中的语音对话。"
                updateVoiceStatusFromAsr()
                finishVoiceConversationTurn()
            }
            pendingAsrRequest != null -> {
                cancelAsrOnGrant = true
                pendingAsrRequest = null
                asrStatus.text = "已请求取消，正在结束资源交接…"
                updateVoiceStatusFromAsr()
                finishVoiceConversationTurn()
            }
            else -> startOfflineAsrRecording()
        }
    }

    private fun closeAsrEngineSynchronously(): Boolean = synchronized(asrEngineLock) {
        val engine = asrEngine ?: return@synchronized true
        try {
            engine.close()
            asrEngine = null
            refreshAsrRuntimeStatus()
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun scheduleOfflineAsrIdleEviction() {
        mainHandler.removeCallbacks(asrIdleEvictionRunnable)
        if (asrEngine != null && !activityDestroyed && asrActivityForeground &&
            pendingAsrRequest == null && !asrBusy && !asrRecorder.isCaptureActive() &&
            offlineAsrLease == null
        ) {
            mainHandler.postDelayed(asrIdleEvictionRunnable, ASR_IDLE_EVICTION_MS)
        }
    }

    private fun releaseOfflineAsrLease() {
        // Keep Whisper warm briefly for rapid repeated dictation, but do not retain
        // its native weights indefinitely while the user is chatting or idle.
        val anotherTaskWaiting = AppWorkGate.hasPendingTaskOtherThan(AppWorkGate.Task.OFFLINE_ASR)
        if (anotherTaskWaiting) closeAsrEngineSynchronously()
        offlineAsrLease?.close()
        offlineAsrLease = null
        if (anotherTaskWaiting) mainHandler.removeCallbacks(asrIdleEvictionRunnable)
        else scheduleOfflineAsrIdleEviction()
    }

    private fun startOfflineAsrRecording() {
        pendingAsrRequest?.let { request ->
            if (request.isPending) {
                request.cancel()
                pendingAsrRequest = null
                cancelAsrOnGrant = false
                asrStatus.text = "已取消等待中的离线识别。"
            } else {
                // The gate has granted the lease but its main-thread handoff has
                // not run yet. Let that callback close the lease without recording.
                cancelAsrOnGrant = true
                asrStatus.text = "正在取消等待中的离线识别…"
            }
            refreshCancelButtonState()
            scheduleOfflineAsrIdleEviction()
            return
        }
        if (backupBusy || AppStorageCoordinator.storageOperationsBlocked ||
            voiceImportInProgress || voicePrepareInProgress ||
            AppStorageCoordinator.asrModelInstallInProgress
        ) {
            queuedAsrLease?.close()
            queuedAsrLease = null
            asrStatus.text = "备份、声音处理或识别模型安装正在进行，请完成后再开始语音对话。"
            updateVoiceStatusFromAsr()
            finishVoiceConversationTurn()
            return
        }
        if (!asrModelManager.isInstalled()) {
            queuedAsrLease?.close()
            queuedAsrLease = null
            asrStatus.text = "尚未安装离线识别模型。请先下载约 116 MB 的离线中意语音模型。"
            updateVoiceStatusFromAsr()
            addViewMessage("语音对话需要先安装本机 Whisper 模型；安装后即可断网识别。", false)
            finishVoiceConversationTurn()
            return
        }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            queuedAsrLease?.close()
            queuedAsrLease = null
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), OFFLINE_ASR_PERMISSION_REQUEST)
            return
        }
        if (asrBusy || asrRecorder.isCaptureActive()) {
            queuedAsrLease?.close()
            queuedAsrLease = null
            finishVoiceConversationTurn()
            return
        }
        mainHandler.removeCallbacks(asrIdleEvictionRunnable)
        val lease = queuedAsrLease.also { queuedAsrLease = null }
            ?: AppWorkGate.tryAcquire(AppWorkGate.Task.OFFLINE_ASR)
        if (lease == null) {
            asrStatus.text = "正在等待设备资源，获得资源后会自动开始录音…"
            updateVoiceStatusFromAsr()
            pendingAsrRequest = AppWorkGate.request(
                task = AppWorkGate.Task.OFFLINE_ASR,
                onGranted = { grantedLease ->
                    mainHandler.post {
                        pendingAsrRequest = null
                        if (activityDestroyed || !asrActivityForeground || cancelAsrOnGrant) {
                            cancelAsrOnGrant = false
                            grantedLease.close()
                            scheduleOfflineAsrIdleEviction()
                            if (!activityDestroyed) {
                                asrStatus.text = "应用已切到后台，已取消等待中的离线识别。"
                                updateVoiceStatusFromAsr()
                                finishVoiceConversationTurn()
                            }
                        } else {
                            queuedAsrLease = grantedLease
                            startOfflineAsrRecording()
                        }
                    }
                },
                onRejected = {
                    mainHandler.post {
                        pendingAsrRequest = null
                        cancelAsrOnGrant = false
                        scheduleOfflineAsrIdleEviction()
                        if (!activityDestroyed) {
                            asrStatus.text = "等待设备资源超时或队列已满，请稍后重试。"
                            updateVoiceStatusFromAsr()
                            finishVoiceConversationTurn()
                        }
                    }
                }
            )
            return
        }
        offlineAsrLease = lease
        asrCancelled = false
        asrFocusLost = false
        asrBusy = true // Also prevents duplicate starts while other runtimes are being released.
        refreshAsrRuntimeStatus()
        val selectedMode = asrMode
        asrStatus.text = "正在释放其他模型，为离线识别准备设备资源…"
        updateVoiceStatusFromAsr()
        prepareRuntimeFor(
            target = RuntimeResidencyPolicy.Target.ASR,
            onReady = {
                if (activityDestroyed || asrCancelled || offlineAsrLease !== lease) {
                    asrBusy = false
                    asrCancelled = false
                    releaseOfflineAsrLease()
                    if (!activityDestroyed) {
                        asrStatus.text = "离线识别已取消。"
                        updateVoiceStatusFromAsr()
                        finishVoiceConversationTurn()
                    }
                    return@prepareRuntimeFor
                }
                asrBusy = false
                speechInputButton.text = "⏹ 停止并发送"
                asrStatus.text = "正在本机录音（16 kHz 单声道）。检测到约 0.9 秒静音会自动结束；也可点击停止并发送。"
                updateVoiceStatusFromAsr()
                asrRecorder.start(
            onComplete = { samples ->
                // AudioRecord may finish on its worker just after onStop(). Do not
                // enqueue native inference for a backgrounded or cancelled session.
                if (!AsrInferenceGate.shouldEnqueue(activityDestroyed, asrActivityForeground, asrCancelled)) {
                    samples.fill(0.0f)
                    releaseOfflineAsrLease()
                    runOnUiThread {
                        if (!activityDestroyed) {
                            if (asrFocusLost) {
                                asrStatus.text = "录音音频焦点已被其他应用占用，本轮已取消。"
                                updateVoiceStatusFromAsr()
                                asrFocusLost = false
                            }
                            finishVoiceConversationTurn()
                            restoreAsrInputButtonIfIdle()
                            refreshAsrRuntimeStatus()
                        }
                    }
                    return@start
                }
                asrBusy = true
                refreshAsrRuntimeStatus()
                runOnUiThread {
                    if (!activityDestroyed) {
                        speechInputButton.text = "取消识别"
                        asrStatus.text = "录音完成（" + (samples.size / 16000.0) + " 秒），正在本机识别…"
                        updateVoiceStatusFromAsr()
                    }
                }
                try {
                    asrExecutor.execute {
                        try {
                            if (asrCancelled) throw InterruptedException("Recognition cancelled")
                        val engine = asrEngine ?: run {
                            // Hash the model files only on first load, not before every recording.
                            val files = asrModelManager.installedModel()
                                ?: throw IllegalStateException("离线模型缺失或校验标记无效，请重新安装。")
                            OfflineWhisperEngine(files, numThreads = 4).also {
                                synchronized(asrEngineLock) { asrEngine = it }
                                refreshAsrRuntimeStatus()
                            }
                        }
                        val result = engine.transcribe(samples, selectedMode) { asrCancelled || activityDestroyed }
                        if (asrCancelled || activityDestroyed) {
                            runOnUiThread {
                                if (!activityDestroyed) {
                                    asrStatus.text = "识别已取消。"
                                    updateVoiceStatusFromAsr()
                                }
                            }
                        } else {
                            runOnUiThread {
                                if (activityDestroyed) return@runOnUiThread
                                if (result.text.isNotBlank()) {
                                    input.setText(result.text)
                                    input.setSelection(input.text.length)
                                    if (voiceConversationTurnActive) {
                                        voiceConversationAwaitingReply = true
                                        speechInputButton.text = "正在回复…"
                                        speechInputButton.isEnabled = false
                                        sendMessage()
                                    }
                                    val audioDurationMs = samples.size * 1000L / 16000L
                                    val realTimeFactor = if (audioDurationMs > 0L) {
                                        result.elapsedMs.toDouble() / audioDurationMs
                                    } else 0.0
                                    asrStatus.text = "离线识别完成：" + result.detectedLanguage.ifBlank { "语言未确定" } +
                                        " · " + result.segmentCount + " 段 · " + result.elapsedMs + " ms · RTF " +
                                        String.format(Locale.ROOT, "%.2f", realTimeFactor) +
                                        if (voiceConversationTurnActive) "。识别文字已自动发送，正在生成语音回复。" else "。请检查文字后再发送。"
                                } else {
                                    asrStatus.text = "没有识别到清晰语音，请靠近麦克风并再试一次。"
                                    updateVoiceStatusFromAsr()
                                    finishVoiceConversationTurn()
                                }
                            }
                        }
                    } catch (error: LinkageError) {
                        // Sherpa/ONNX JNI linkage failures are Errors, not Exceptions.
                        // Keep the worker's finally path (PCM wipe + gate release), but
                        // report a terminal UI state instead of leaving "识别中" visible.
                        runOnUiThread {
                            if (!activityDestroyed) {
                                asrStatus.text = "Whisper 原生运行库加载失败（${error.javaClass.simpleName}）。请检查应用安装完整性后重试。"
                                updateVoiceStatusFromAsr()
                            }
                        }
                    } catch (error: Exception) {
                        runOnUiThread {
                            if (!activityDestroyed) {
                                asrStatus.text = if (error is InterruptedException) "识别已取消。" else "离线识别失败：" + (error.message ?: "未知错误")
                                updateVoiceStatusFromAsr()
                            }
                        }
                    } finally {
                        // Recognition is complete (or cancelled); do not retain the
                        // raw microphone PCM in the executor closure or heap longer
                        // than necessary.
                        samples.fill(0.0f)
                        asrBusy = false
                        asrCancelled = false
                        refreshAsrRuntimeStatus()
                        releaseOfflineAsrLease()
                        runOnUiThread {
                    if (!activityDestroyed) {
                        when {
                            voiceConversationTurnActive && voiceConversationAwaitingReply -> {
                                speechInputButton.text = "正在回复…"
                                speechInputButton.isEnabled = false
                            }
                            voiceConversationTurnActive -> finishVoiceConversationTurn()
                            else -> {
                                speechInputButton.text = "◉ 语音聊天"
                                speechInputButton.isEnabled = true
                            }
                        }
                    }
                }
                    }
                    }
                } catch (error: java.util.concurrent.RejectedExecutionException) {
                    samples.fill(0.0f)
                    asrBusy = false
                    releaseOfflineAsrLease()
                    runOnUiThread {
                        if (!activityDestroyed) {
                    asrStatus.text = "识别任务队列已关闭，请返回应用后重试。"
                    updateVoiceStatusFromAsr()
                    finishVoiceConversationTurn()
                }
                    }
                }
            },
                    onError = { message ->
                        releaseOfflineAsrLease()
                        runOnUiThread {
                            if (!activityDestroyed) {
                                asrStatus.text = if (asrFocusLost) {
                                    asrFocusLost = false
                                    "录音音频焦点已被其他应用占用，本轮已取消。"
                                } else {
                                    "录音失败：" + message
                                }
                                updateVoiceStatusFromAsr()
                                finishVoiceConversationTurn()
                                restoreAsrInputButtonIfIdle()
                                refreshAsrRuntimeStatus()
                            }
                        }
                    },
                    onAutoStop = {
                        runOnUiThread {
                            if (!activityDestroyed) asrStatus.text = "检测到约 0.9 秒静音，正在结束本轮并进行本机识别…"
                            updateVoiceStatusFromAsr()
                        }
                    },
                    onCaptureReleased = {
                        // This callback runs only after AudioRecord, effects and focus
                        // are released and captureActive has been cleared.
                        mainHandler.post {
                            if (!activityDestroyed) {
                                restoreAsrInputButtonIfIdle()
                                refreshAsrRuntimeStatus()
                                scheduleOfflineAsrIdleEviction()
                            }
                        }
                    }
                )
                refreshAsrRuntimeStatus()
            },
            onFailure = { reason ->
                asrBusy = false
                asrCancelled = false
                if (offlineAsrLease === lease) {
                    offlineAsrLease = null
                    lease.close()
                }
                if (!activityDestroyed) {
                    asrStatus.text = "开始语音对话前无法释放其他模型：" + reason
                    updateVoiceStatusFromAsr()
                    finishVoiceConversationTurn()
                }
            }
        )
    }
    private fun setDictationButtonState(label: String) {
        if (!::dictationButton.isInitialized) return
        if (label == "🎙") {
            dictationButton.text = ""
            dictationButton.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_mic_minimal, 0, 0, 0)
        } else {
            dictationButton.text = label
            dictationButton.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0)
        }
    }

    private fun toggleSpeechDictation() {
        val recognizer = activeRecognizer
        if (recognizer != null) {
            dictationButton.isEnabled = false
            setDictationButtonState("…")
            engineStatus.text = "正在结束录音并整理识别文字…"
            runCatching { recognizer.stopListening() }
        } else {
            dictationButton.isEnabled = true
            startSpeechInput()
        }
    }

    private fun startSpeechInput() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), SYSTEM_SPEECH_PERMISSION_REQUEST)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            addViewMessage("此设备当前没有可用的语音识别服务。", false)
            return
        }
        val language = if (italianMode) "it-IT" else "zh-CN"
        val autoSwitchRequested = Build.VERSION.SDK_INT >= 34
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                if (autoSwitchRequested) "Parla in italiano o 中文" else if (italianMode) "Parla in italiano" else "请说中文"
            )
            if (autoSwitchRequested) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
                    arrayListOf("it-IT", "zh-CN")
                )
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                    arrayListOf("it-IT", "zh-CN")
                )
            }
        }
        val sessionId = ++systemSpeechSessionId
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
            ) {
                activeRecognizer?.let { old ->
                    runCatching { old.cancel() }
                    runCatching { old.destroy() }
                }
                val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
                activeRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    private fun isCurrentSession(): Boolean =
                        !activityDestroyed && asrActivityForeground && systemSpeechSessionId == sessionId

                    override fun onReadyForSpeech(params: Bundle?) {
                        if (isCurrentSession()) {
                            engineStatus.text = if (autoSwitchRequested) {
                                "正在使用本机语音识别，尝试自动切换中文/意大利语…"
                            } else {
                                "正在使用本机语音识别…"
                            }
                        }
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        if (isCurrentSession()) engineStatus.text = "正在识别语音…"
                    }
                    override fun onError(error: Int) {
                        if (!isCurrentSession()) return
                        if (activeRecognizer === recognizer) activeRecognizer = null
                        runCatching { recognizer.destroy() }
                        dictationButton.isEnabled = true
                        setDictationButtonState("🎙")
                        engineStatus.text = "语音识别结束（错误代码：$error），可以再次点击麦克风重试。"
                    }
                    override fun onResults(results: Bundle?) {
                        if (!isCurrentSession()) return
                        val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!spoken.isNullOrBlank()) {
                            input.setText(spoken)
                            input.setSelection(input.text.length)
                            engineStatus.text = "语音已转为文字，请检查后点击发送。"
                        } else {
                            engineStatus.text = "没有识别到清晰语音，请再试一次。"
                        }
                        if (activeRecognizer === recognizer) activeRecognizer = null
                        dictationButton.isEnabled = true
                        setDictationButtonState("🎙")
                        runCatching { recognizer.destroy() }
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                    override fun onLanguageDetection(results: Bundle) {
                        if (!isCurrentSession() || Build.VERSION.SDK_INT < 34) return
                        val detected = results.getString(SpeechRecognizer.DETECTED_LANGUAGE) ?: return
                        val label = when {
                            detected.startsWith("zh", ignoreCase = true) -> "中文"
                            detected.startsWith("it", ignoreCase = true) -> "意大利语"
                            else -> detected
                        }
                        val switchResult = results.getInt(
                            SpeechRecognizer.LANGUAGE_SWITCH_RESULT,
                            SpeechRecognizer.LANGUAGE_SWITCH_RESULT_NOT_ATTEMPTED
                        )
                        val switchStatus = when (switchResult) {
                            SpeechRecognizer.LANGUAGE_SWITCH_RESULT_SUCCEEDED -> "（已切换）"
                            SpeechRecognizer.LANGUAGE_SWITCH_RESULT_SKIPPED_NO_MODEL -> "（缺少该语言模型，可能无法切换）"
                            SpeechRecognizer.LANGUAGE_SWITCH_RESULT_FAILED -> "（切换失败）"
                            else -> ""
                        }
                        engineStatus.text = "自动中意语音识别：$label$switchStatus"
                    }
                })
                recognizer.startListening(intent)
                dictationButton.isEnabled = true
                setDictationButtonState("■")
                engineStatus.text = "正在监听；识别结束后只填入输入框，不会自动发送。"
            } else {
                dictationButton.isEnabled = false
                setDictationButtonState("…")
                startActivityForResult(intent, SPEECH_REQUEST)
                addViewMessage("设备没有可用的本机识别服务，已请求系统语音识别；是否联网取决于系统服务设置。", false)
            }
        } catch (_: Exception) {
            if (systemSpeechSessionId == sessionId) {
                activeRecognizer?.let { runCatching { it.destroy() } }
                activeRecognizer = null
            }
            dictationButton.isEnabled = true
            setDictationButtonState("🎙")
            addViewMessage("无法启动语音识别。请检查系统语音服务和麦克风权限。", false)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // A permission result can arrive after this Activity has started teardown.
        // Never touch views or restart a workflow on a destroyed instance.
        if (activityDestroyed) {
            voiceConversationTurnActive = false
            voiceConversationAwaitingReply = false
            return
        }
        val granted = grantResults.isNotEmpty() &&
            grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
        when (requestCode) {
            OFFLINE_ASR_PERMISSION_REQUEST -> {
                if (MicrophonePermissionPolicy.shouldResumeOfflineVoice(
                        granted = granted,
                        voiceConversationActive = voiceConversationTurnActive,
                        activityForeground = asrActivityForeground,
                        activityDestroyed = activityDestroyed
                    )
                ) {
                    startOfflineAsrRecording()
                } else {
                    if (!granted) {
                        addViewMessage("需要麦克风权限才能使用离线语音对话。", false)
                        asrStatus.text = "未授予麦克风权限；没有录制任何音频。"
                    } else {
                        asrStatus.text = "语音对话已取消，未启动录音。"
                    }
                    updateVoiceStatusFromAsr()
                    finishVoiceConversationTurn()
                }
            }
            TEST_CENTER_ASR_PERMISSION_REQUEST -> {
                val language = testCenterPendingAsrLanguage
                testCenterPendingAsrLanguage = null
                if (language != null) {
                    if (granted && asrActivityForeground && !activityDestroyed) {
                        runTestCenterAsrLanguageCheck(language)
                    } else {
                        recordTestCenterAsrLanguageNotTested(
                            language,
                            if (granted) "应用已离开前台，未启动测试录音。"
                            else "未授予麦克风权限；没有录制任何音频。"
                        )
                    }
                }
            }
            SYSTEM_SPEECH_PERMISSION_REQUEST -> {
                if (MicrophonePermissionPolicy.shouldResumeSystemSpeechInput(
                        granted = granted,
                        activityForeground = asrActivityForeground,
                        activityDestroyed = activityDestroyed
                    )
                ) {
                    startSpeechInput()
                } else if (!granted && !activityDestroyed) {
                    addViewMessage("需要麦克风权限才能使用语音输入。", false)
                    engineStatus.text = "未授予麦克风权限；没有录制任何音频。"
                }
            }
        }
    }

    private fun voiceLanguageLabel(language: String): String = when (language) {
        "zh" -> "中文"
        "it" -> "意大利语"
        "mix" -> "中意混合"
        else -> "未指定语言"
    }

    private fun chooseVoiceAudioFile(language: String) {
        selectedVoiceLanguage = language
        val label = voiceLanguageLabel(language)
        AlertDialog.Builder(this).setTitle("选择${label}声音参考文件")
            .setMessage("请选择你本人用${label}录制的音频文件，或已获明确授权的声音样本。\\n\\n支持最长 5 分钟、最大 100 MB 的音频。两个语言档案分开保存，文件仅保存在本机。")
            .setNegativeButton("取消", null)
            .setPositiveButton("选择文件") { _, _ ->
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE); type = "audio/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*"))
                }
                try { startActivityForResult(intent, VOICE_AUDIO_PICK_REQUEST) }
                catch (_: Exception) { voiceStatus.text = "无法打开系统文件选择器。" }
            }.show()
    }

    private fun importVoiceAudio(uri: Uri, language: String = selectedVoiceLanguage) {
        if (voiceImportInProgress || voicePrepareInProgress || backupBusy ||
            AppStorageCoordinator.storageOperationsBlocked) {
            voiceStatus.text = "正在进行备份、恢复或声音处理，请稍后再导入声音。"
            return
        }
        if (voicePrefs.getBoolean("profile_invalidated_$language", false)) {
            recoverInterruptedVoiceProfileInvalidation(language)
            if (voicePrefs.getBoolean("profile_invalidated_$language", false)) {
                voiceStatus.text = "旧声音档案仍在安全清理中，请稍后重新导入。"
                return
            }
        }
        val importLease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        if (importLease == null) {
            voiceStatus.text = "另一个高负载任务正在使用设备资源，请稍后导入。"
            return
        }
        voiceImportInProgress = true
        voiceStatus.text = "正在导入${voiceLanguageLabel(language)}音频并检查文件…"
        try {
            verifyExecutor.execute {
            val temporary = File(voiceDirectory, "voice_import_pending_$language.tmp")
            var sourceEncrypted = false
            var profileInvalidationStarted = false
            var importMetadataCommitSucceeded = false
            var importSucceeded = false
            try {
                voiceDirectory.mkdirs()
                val displayName = queryDisplayName(uri) ?: "voice_reference.audio"
                val targetName = "imported_reference_${language}_${java.util.UUID.randomUUID()}.venc"
                contentResolver.openInputStream(uri)?.use { input ->
                    temporary.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        try {
                            var total = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                if (total > MAX_VOICE_AUDIO_BYTES) {
                                    throw IllegalArgumentException("文件超过 100 MB，请选择较小的音频。")
                                }
                                output.write(buffer, 0, count)
                            }
                        } finally {
                            buffer.fill(0)
                        }
                    }
                } ?: throw IllegalArgumentException("无法读取所选音频文件。")
                if (temporary.length() == 0L) throw IllegalArgumentException("所选文件为空。")
                val retriever = MediaMetadataRetriever()
                val durationMs = try {
                    retriever.setDataSource(temporary.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                        ?: throw IllegalArgumentException("无法读取音频时长或格式不受支持。")
                } finally { retriever.release() }
                if (durationMs < 1_000L) throw IllegalArgumentException("音频太短，请选择至少 1 秒的文件。")
                if (durationMs > MAX_VOICE_AUDIO_DURATION_MS) throw IllegalArgumentException("音频超过 5 分钟。请剪辑后再选择。")
                val target = File(voiceDirectory, targetName)
                val previous = importedVoiceFile(language)
                voiceVault.encryptFile(temporary, target, language, "source")
                sourceEncrypted = true
                check(!temporary.exists() || temporary.delete()) {
                    "音频已加密，但临时明文文件无法删除；为保护隐私，本次导入未继续提交。"
                }
                val metadataCommitted = voicePrefs.edit()
                    .putString("imported_file_name_$language", targetName)
                    .putString("imported_display_name_$language", "$displayName（已加密）")
                    .putString("imported_mime_type_$language", contentResolver.getType(uri) ?: "audio/*")
                    .putLong("imported_duration_ms_$language", durationMs)
                    // Persist the next automatic stage in the same transaction as the
                    // source pointer. A process death after import can resume preparation.
                    .putString("speaker_auto_prepare_language", language)
                    // Commit the source pointer and invalidation gate together. A process
                    // death cannot expose a new import alongside an old usable embedding.
                    .putBoolean("profile_invalidated_$language", true)
                    .commit()
                importMetadataCommitSucceeded = metadataCommitted
                profileInvalidationStarted = voicePrefs.getBoolean("profile_invalidated_$language", false)
                check(metadataCommitted) { "新声音文件已加密，但导入记录未能安全提交。" }
                // The profile is already blocked by the same preference transaction that
                // switched the active source pointer.
                invalidateVoiceProfileAssets(language, markerAlreadySet = true)
                previous?.takeIf { it != target }?.delete()
                importSucceeded = true
                runOnUiThread { refreshVoiceSampleStatus() }
            } catch (_: OutOfMemoryError) {
                temporary.delete()
                runOnUiThread {
                    voiceStatus.text = if (sourceEncrypted && importMetadataCommitSucceeded && profileInvalidationStarted) {
                        "新声音文件已加密保存，但旧特征清理未完成；档案已锁定，请重新打开应用恢复清理。"
                    } else if (sourceEncrypted && profileInvalidationStarted) {
                        "新声音文件已加密，但导入记录提交未确认；旧档案文件均已保留，当前会话暂时锁定。请重启应用按已保存记录恢复。"
                    } else if (sourceEncrypted) {
                        "新声音文件已加密，但导入记录未能保存；原有声音档案仍保留，请重新导入。"
                    } else {
                        "设备内存不足，声音导入已停止。请关闭其他应用后重试。"
                    }
                }
            } catch (error: Exception) {
                temporary.delete()
                runOnUiThread {
                    voiceStatus.text = if (sourceEncrypted && importMetadataCommitSucceeded && profileInvalidationStarted) {
                        "新声音文件已加密保存，但后续步骤未完成：${error.message ?: "档案清理失败"}。旧特征已锁定，请重新打开应用恢复清理。"
                    } else if (sourceEncrypted && profileInvalidationStarted) {
                        "新声音文件已加密，但导入记录提交未确认：${error.message ?: "未知错误"}。旧档案文件均已保留，当前会话暂时锁定；请重启应用按已保存记录恢复。"
                    } else if (sourceEncrypted) {
                        "新声音文件已加密，但导入记录未能保存：${error.message ?: "未知错误"}。原有声音档案仍保留，请重新导入。"
                    } else {
                        "导入失败：${error.message ?: "音频文件无法使用"}"
                    }
                }
            } finally {
                // If SharedPreferences.commit() returned false, its in-memory map may
                // already differ from the last durable state. Keep both encrypted source
                // generations until next startup reconciles against persisted preferences.
                if (importMetadataCommitSucceeded) {
                    VoiceTemporaryFileCleanup.cleanupOrphanedImportedSources(
                        voiceDirectory,
                        language,
                        importedVoiceFile(language)?.name
                    )
                }
                importLease.close()
                runOnUiThread {
                    voiceImportInProgress = false
                    if (importSucceeded && !activityDestroyed) {
                        voiceStatus.text = "音频已安全导入，开始自动分析并创建声音档案…"
                        prepareVoiceReference(autoExtract = true, languageOverride = language)
                    }
                }
            }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            importLease.close()
            voiceImportInProgress = false
            voiceStatus.text = "无法启动声音导入任务：" + (error.message ?: "任务队列已关闭")
        }
    }

    private fun prepareVoiceReference(
        autoExtract: Boolean = false,
        languageOverride: String? = null
    ) {
        val language = languageOverride ?: selectedVoiceLanguage
        if (voicePrepareInProgress || voiceImportInProgress || backupBusy ||
            AppStorageCoordinator.storageOperationsBlocked) {
            voiceStatus.text = "正在进行备份、恢复或声音处理，请稍后再处理声音档案。"
            return
        }
        if (voicePrefs.getBoolean("profile_invalidated_$language", false)) {
            recoverInterruptedVoiceProfileInvalidation(language)
            if (voicePrefs.getBoolean("profile_invalidated_$language", false)) {
                voiceStatus.text = "旧声音档案仍在安全清理中，请稍后重试。"
                return
            }
        }
        val source = importedVoiceFile(language)
        if (source == null) {
            voiceStatus.text = "请先导入${voiceLanguageLabel(language)}声音音频。"
            return
        }
        val startPreparation: () -> Unit = startPreparation@{
                val prepareLease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
                if (prepareLease == null) {
                    voiceStatus.text = "另一个高负载任务正在使用设备资源，请稍后再处理声音。"
                    return@startPreparation
                }
                voicePrepareInProgress = true
                voiceStatus.text = "正在本机分析音频并筛选最佳片段…"
                try {
                    verifyExecutor.execute {
                    val decodedSource = File(voiceDirectory, "voice_source_$language.tmp")
                    val preparedPlain = File(voiceDirectory, "voice_prepared_$language.tmp.wav")
                    val previousPrepared = preparedVoiceFile(language)
                    val currentSlot = voicePrefs.getString("prepared_slot_$language", null)
                    val nextSlot = if (currentSlot == "a") "b" else "a"
                    val preparedCandidate = preparedVoiceSlotFile(language, nextSlot)
                    var preparedCommitted = false
                    var preparedPointerCommitSucceeded = false
                    var preparationSucceeded = false
                    try {
                        if (voiceVault.isEncrypted(source)) {
                            voiceVault.decryptFile(source, decodedSource, language, "source")
                        } else {
                            source.copyTo(decodedSource, overwrite = true)
                        }
                        val result = VoiceAudioPreprocessor.prepare(decodedSource, preparedPlain, applicationContext)
                        // Prepare into the inactive slot first. The active reference and its
                        // matching embedding remain usable until the new encrypted file is ready.
                        voiceVault.encryptFile(preparedPlain, preparedCandidate, language, "prepared")
                        val newGeneration = java.util.UUID.randomUUID().toString()
                        val preparedEditor = voicePrefs.edit()
                            .putString("prepared_slot_$language", nextSlot)
                            .putString("prepared_generation_$language", newGeneration)
                            .remove("embedding_generation_$language")
                            .putBoolean("speaker_pcm_validation_pending_$language", false)
                            .remove("speaker_pcm_validation_status_$language")
                            .putLong("prepared_duration_ms_$language", result.outputDurationMs)
                            .putInt("prepared_start_seconds_$language", result.selectedStartSeconds)
                            .putFloat("prepared_voiced_ratio_$language", result.voicedRatio.toFloat())
                        if (autoExtract) {
                            // Atomically hand off from durable preparation to durable
                            // extraction continuation before the next stage is scheduled.
                            preparedEditor.remove("speaker_auto_prepare_language")
                                .putString("speaker_auto_extract_language", language)
                        }
                        preparedPointerCommitSucceeded = preparedEditor.commit()
                        check(preparedPointerCommitSucceeded) {
                            "新参考音频已加密，但版本记录未能安全提交；新旧加密槽均已保留，重启后会按已保存记录恢复。"
                        }
                        preparedCommitted = true
                        // The generation mismatch blocks stale use even if deletion is interrupted.
                        voiceEmbeddingFile(language).delete()
                        if (previousPrepared != preparedCandidate) previousPrepared.delete()
                        if (!voiceVault.isEncrypted(source)) {
                            val migrated = File(voiceDirectory, "imported_reference_$language.venc")
                            voiceVault.encryptFile(source, migrated, language, "source")
                            check(
                                voicePrefs.edit()
                                    .putString("imported_file_name_$language", migrated.name)
                                    .putString(
                                        "imported_display_name_$language",
                                        (voicePrefs.getString("imported_display_name_$language", source.name) ?: source.name) + "（已加密）"
                                    )
                                    .commit()
                            ) { "参考音频已准备，但原始文件加密迁移记录未能保存。" }
                            if (source != migrated) source.delete()
                        }
                        preparationSucceeded = true
                        runOnUiThread {
                            if (!activityDestroyed) {
                                val preparedRateLabel = if (
                                    result.preparedSampleRate == VoiceAudioPreprocessor.TARGET_SAMPLE_RATE
                                ) "16 kHz" else "44.1 kHz"
                                voiceStatus.text =
                                    "${voiceLanguageLabel(language)}音频筛选通过（${result.vadEngine}）：使用原音频约第 ${result.selectedStartSeconds} 秒开始的 ${result.selectedDurationSeconds} 秒。" +
                                        "人声占比 ${"%.0f".format(result.voicedRatio * 100)}%，平均音量 ${"%.1f".format(result.averageRmsDbfs)} dBFS，" +
                                        "削波率 ${"%.2f".format(result.clippingRatio * 100)}%。处理耗时 ${result.elapsedMs} ms（原音频 ${result.decodedDurationMs / 1000.0} 秒）。已生成 ${preparedRateLabel} 单声道参考 WAV，最多 60 秒；旧说话人特征已失效，需要重新提取。"
                                refreshVoiceSampleStatus()
                            }
                        }
                    } catch (_: OutOfMemoryError) {
                        runOnUiThread {
                            voiceStatus.text = if (preparedCommitted) {
                                "新参考音频已保存，旧说话人特征已失效；设备内存不足，请稍后重新提取特征。"
                            } else {
                                "设备内存不足，${voiceLanguageLabel(language)}音频分析已停止；原有有效声音档案已保留。"
                            }
                        }
                    } catch (error: Exception) {
                        runOnUiThread {
                            voiceStatus.text = if (preparedCommitted) {
                                "新参考音频已保存，但后续步骤未完成：${error.message ?: "未知错误"}。请重新提取说话人特征。"
                            } else {
                                "${voiceLanguageLabel(language)}音频质量检查未通过：${error.message ?: "此音频格式暂不支持"}；原有有效声音档案已保留。"
                            }
                        }
                    } finally {
                        // Only remove the previous slot after commit() confirms that the
                        // new pointer is durable. On failure keep both slots for startup
                        // reconciliation against the last persisted pointer.
                        if (preparedPointerCommitSucceeded) cleanupInactivePreparedVoiceSlotsOnce()
                        decodedSource.delete()
                        preparedPlain.delete()
                        prepareLease.close()
                        runOnUiThread {
                            voicePrepareInProgress = false
                            if (preparationSucceeded && autoExtract && !activityDestroyed) {
                                voiceStatus.text = "参考音频已准备，开始提取 192 维说话人特征…"
                                extractVoiceEmbedding(language)
                            }
                        }
                    }
                    }
                } catch (error: java.util.concurrent.RejectedExecutionException) {
                    prepareLease.close()
                    voicePrepareInProgress = false
                    voiceStatus.text = "无法启动声音分析任务：" + (error.message ?: "任务队列已关闭")
                }
            
        }
        if (autoExtract) {
            startPreparation()
        } else {
        AlertDialog.Builder(this)
            .setTitle("自动筛选${voiceLanguageLabel(language)}声音参考片段")
            .setMessage(
                "App 将在本机分析整段音频，自动选择人声较连续、音量合适且没有明显爆音的片段。" +
                    "首次使用会下载约 544 KB 的本地语音检测组件；音频不会上传。" +
                    "送入声音编码器的音频最多 60 秒；原始导入文件最长 5 分钟。"
            )
            .setNegativeButton("取消", null)
                        .setPositiveButton("开始分析") { _, _ -> startPreparation() }
            .show()
        }
    }

    private fun cancelModelPerformanceProbe() {
        modelPerformanceTestCancelled = true
        val generationId = modelPerformanceProbeGenerationId
        if (generationId != null && nativeTtsReady) {
            runCatching { NativeVoiceEngine.nativeCancelSpeechGeneration(generationId) }
        }
    }

    private fun cancelTestCenterAsrLanguageCheck() {
        testCenterAsrLanguageCancellation?.set(true)
        asrCancelled = true
        if (asrRecorder.isCaptureActive()) runCatching { asrRecorder.stop() }
    }

    private fun cancelTestCenterTtsProbe() {
        testCenterTtsCancellation?.set(true)
        val generationId = testCenterTtsGenerationId
        if (generationId != null && nativeTtsReady) {
            runCatching { NativeVoiceEngine.nativeCancelSpeechGeneration(generationId) }
        }
    }

    private fun cancelTestCenterOcrProbe() {
        // ML Kit's current one-shot Tasks API has no cooperative cancellation hook.
        // Mark the result cancelled, but let the task finish so its bitmap/native
        // resources can be released before the executor lease is returned.
        testCenterOcrCancellation?.set(true)
    }

    private fun cancelTestCenterLocalModelProbe() {
        testCenterLocalModelCancellation?.set(true)
        if (::localEngine.isInitialized && localEngine.isGenerating) {
            runCatching { localEngine.cancelGeneration() }
        }
    }

    private fun cancelTestCenterStabilityProbe() {
        testCenterStabilityLifecycleCancelled?.set(true)
        testCenterStabilityCancellation?.set(true)
        if (::localEngine.isInitialized && localEngine.isGenerating) {
            runCatching { localEngine.cancelGeneration() }
        }
    }

    private fun runItalianTtsPcmProbe(): Pair<Long, Long> {
        check(!modelPerformanceTestCancelled && !activityDestroyed) { "语音生成测试已取消。" }
        require(hasUsableVoiceEmbedding("it")) {
            "缺少与当前意大利语参考音频匹配的说话人档案，请重新提取特征。"
        }
        val embedding = loadVoiceEmbedding("it")
        val generationId = NativeVoiceEngine.nextSpeechGenerationId()
        modelPerformanceProbeGenerationId = generationId
        val startedAt = System.nanoTime()
        val audio = try {
            check(!modelPerformanceTestCancelled && !activityDestroyed) { "语音生成测试已取消。" }
            NativeVoiceEngine.nativeGenerateSpeech(
                "Ciao, questo è un test della voce italiana.",
                embedding,
                "it",
                generationId
            ) ?: throw IllegalStateException("ZONOS3 未返回音频数据。")
        } finally {
            embedding.fill(0f)
            if (modelPerformanceProbeGenerationId == generationId) {
                modelPerformanceProbeGenerationId = null
            }
        }
        try {
            check(!modelPerformanceTestCancelled && !activityDestroyed) { "语音生成测试已取消。" }
            val pcmMetrics = NativeTtsPcmDiagnostics.validate(audio, sampleRateHz = 44_100)
            val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
            val playbackEpoch = streamEpoch
            playClonedAudio(
                audio,
                waitUntilPlayed = true,
                expectedEpoch = playbackEpoch,
                shouldCancel = {
                    modelPerformanceTestCancelled || activityDestroyed || playbackEpoch != streamEpoch
                }
            )
            check(!modelPerformanceTestCancelled && !activityDestroyed && playbackEpoch == streamEpoch) {
                "意大利语语音播放测试已取消或中断。"
            }
            return elapsedMs to pcmMetrics.durationMs
        } finally {
            audio.fill(0f)
        }
    }

    /**
     * Performs a real, silent ZONOS3 JNI synthesis check for a saved language profile.
     * This deliberately validates generated PCM without opening AudioTrack or playing audio.
     */
    private fun runPendingVoiceProfilePcmValidations() {
        if (activityDestroyed || !asrActivityForeground || !nativeTtsReady ||
            backupBusy || AppStorageCoordinator.storageOperationsBlocked ||
            voiceProfilePcmProbeLanguage != null
        ) return
        val language = listOf("zh", "it").firstOrNull {
            voicePrefs.getBoolean("speaker_pcm_validation_pending_$it", false)
        } ?: return
        if (!hasUsableVoiceEmbedding(language)) {
            voicePrefs.edit()
                .putBoolean("speaker_pcm_validation_pending_$language", false)
                .putString("speaker_pcm_validation_status_$language", "档案与当前参考音频不匹配，未执行原生语音验证。")
                .apply()
            refreshVoiceSampleStatus()
            runPendingVoiceProfilePcmValidations()
            return
        }
        val lease = AppWorkGate.tryAcquire(AppWorkGate.Task.MANUAL_TTS) ?: return
        if (activityDestroyed || !asrActivityForeground || !nativeTtsReady) {
            lease.close()
            return
        }
        voiceProfilePcmProbeLanguage = language
        nativeTtsBusy = true
        val generationId = NativeVoiceEngine.nextSpeechGenerationId()
        voiceProfilePcmProbeGenerationId = generationId
        val startedAt = System.nanoTime()
        if (::engineStatus.isInitialized) {
            engineStatus.text = "正在本机静默验证${voiceLanguageLabel(language)}声音档案的原生语音生成…"
        }
        try {
            verifyExecutor.execute {
                var passed = false
                var failure: String? = null
                var durationMs = 0L
                var audio: FloatArray? = null
                var embedding: FloatArray? = null
                try {
                    check(!activityDestroyed && asrActivityForeground && nativeTtsReady) {
                        "应用已离开前台或语音模型已卸载，验证已暂停。"
                    }
                    embedding = loadVoiceEmbedding(language)
                    check(embedding!!.size == 192 && embedding!!.all { it.isFinite() }) {
                        "解密后的说话人特征不是有效的 192 维数据。"
                    }
                    val text = if (language == "zh") {
                        "这是中文声音档案的本地语音生成检查。"
                    } else {
                        "Questo è un controllo locale della voce italiana."
                    }
                    audio = NativeVoiceEngine.nativeGenerateSpeech(
                        text, embedding!!, if (language == "zh") "cmn" else "it", generationId
                    ) ?: throw IllegalStateException("ZONOS3 未返回 PCM 音频。")
                    check(!activityDestroyed && asrActivityForeground && nativeTtsReady) {
                        "验证期间应用进入后台或语音模型状态发生变化。"
                    }
                    val metrics = NativeTtsPcmDiagnostics.validate(audio!!)
                    durationMs = metrics.durationMs
                    passed = true
                } catch (error: Throwable) {
                    failure = error.message ?: error.javaClass.simpleName
                } finally {
                    audio?.fill(0f)
                    embedding?.fill(0f)
                    if (voiceProfilePcmProbeGenerationId == generationId) {
                        voiceProfilePcmProbeGenerationId = null
                    }
                    nativeTtsBusy = false
                    lease.close()
                }
                mainHandler.post {
                    voiceProfilePcmProbeLanguage = null
                    if (activityDestroyed) return@post
                    if (passed) {
                        appendSharedTestHistory(
                            "声音档案原生 PCM · ${voiceLanguageLabel(language)}",
                            "通过",
                            "真实 ZONOS3 JNI 生成与 PCM 校验通过；耗时 ${(System.nanoTime() - startedAt) / 1_000_000L} ms，PCM 时长 ${durationMs} ms；未播放音频。"
                        )
                        voicePrefs.edit()
                            .putBoolean("speaker_pcm_validation_pending_$language", false)
                            .putString(
                                "speaker_pcm_validation_status_$language",
                                "原生生成通过：${(System.nanoTime() - startedAt) / 1_000_000L} ms，PCM ${durationMs} ms；未播放音频。"
                            )
                            .apply()
                        refreshVoiceSampleStatus()
                        if (::voiceStatus.isInitialized) {
                            voiceStatus.text = "${voiceLanguageLabel(language)}声音档案已通过真实 ZONOS3 原生 PCM 生成检查；本次没有播放音频。"
                        }
                        if (::engineStatus.isInitialized) {
                            engineStatus.text = "已完成${voiceLanguageLabel(language)}声音档案的静默原生生成检查（${(System.nanoTime() - startedAt) / 1_000_000L} ms）。"
                        }
                    } else if (failure?.contains("后台") == true || activityDestroyed || !asrActivityForeground) {
                        voicePrefs.edit()
                            .putBoolean("speaker_pcm_validation_pending_$language", true)
                            .putString("speaker_pcm_validation_status_$language", "等待应用回到前台后继续验证。")
                            .apply()
                        refreshVoiceSampleStatus()
                    } else {
                        appendSharedTestHistory(
                            "声音档案原生 PCM · ${voiceLanguageLabel(language)}",
                            "未通过",
                            failure ?: "未知错误"
                        )
                        voicePrefs.edit()
                            .putBoolean("speaker_pcm_validation_pending_$language", false)
                            .putString("speaker_pcm_validation_status_$language", "原生 PCM 验证失败：${failure ?: "未知错误"}")
                            .apply()
                        refreshVoiceSampleStatus()
                        if (::voiceStatus.isInitialized) {
                            voiceStatus.text = "${voiceLanguageLabel(language)}档案已保存，但原生语音生成检查未通过：${failure ?: "未知错误"}"
                        }
                    }
                    runPendingVoiceProfilePcmValidations()
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            voiceProfilePcmProbeGenerationId = null
            voiceProfilePcmProbeLanguage = null
            nativeTtsBusy = false
            lease.close()
            if (::engineStatus.isInitialized) {
                engineStatus.text = "无法启动静默语音验证：${error.message ?: "任务队列已关闭"}"
            }
        }
    }

    /**
     * Embeddings are immutable, generation-addressed files. The preference pointer is
     * switched only after the new encrypted file has been read back and validated, so
     * a failed write or metadata commit cannot destroy the previously active profile.
     */
    private fun voiceEmbeddingFile(language: String): File {
        val fileId = voicePrefs.getString("embedding_file_id_$language", null)
            ?.takeIf { it.matches(Regex("[a-f0-9-]{36}")) }
        val name = if (fileId == null) {
            "voice_embedding_$language.venc" // legacy 1.1 profile
        } else {
            "voice_embedding_${language}_$fileId.venc"
        }
        return File(voiceDirectory, name)
    }

    private fun newVoiceEmbeddingFile(language: String, fileId: String): File =
        File(voiceDirectory, "voice_embedding_${language}_$fileId.venc")

    private fun allVoiceEmbeddingFiles(language: String): List<File> =
        voiceDirectory.listFiles()?.filter { file ->
            file.isFile && (file.name == "voice_embedding_$language.venc" ||
                file.name.startsWith("voice_embedding_${language}_") && file.name.endsWith(".venc"))
        }.orEmpty()

    /**
     * Runs the real MECT-B2 encoder through JNI. Each language profile has its own
     * prepared WAV and its own private 192-float embedding file.
     */
    private fun extractVoiceEmbedding(language: String) {
        val wav = preparedVoiceFile(language)
        if (!wav.isFile || wav.length() <= 44L) {
            voiceStatus.text = "请先导入并准备${voiceLanguageLabel(language)}参考音频。"
            return
        }
        if (!speakerEncoderFile.isFile) {
            // Resume this one-step workflow after the pinned encoder download is verified.
            voicePrefs.edit().putString("speaker_auto_extract_language", language).commit()
            voiceStatus.text = "正在准备说话人特征模型；下载并校验完成后会自动继续提取${voiceLanguageLabel(language)}档案。"
            installSpeakerEncoder()
            if (activeSpeakerEncoderDownloadId < 0L && !speakerVerificationInProgress &&
                !speakerEncoderFile.isFile
            ) {
                voicePrefs.edit().remove("speaker_auto_extract_language").remove("speaker_auto_prepare_language").apply()
            }
            return
        }
        if (voicePrepareInProgress || voiceImportInProgress) {
            voiceStatus.text = "音频正在处理中，请稍后再提取特征。"
            return
        }
        val embeddingLease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        if (embeddingLease == null) {
            voiceStatus.text = "另一个高负载任务正在使用设备资源，请稍后提取特征。"
            return
        }
        val preparedGeneration = try {
            ensurePreparedGenerationForExtraction(language)
        } catch (_: OutOfMemoryError) {
            embeddingLease.close()
            voiceStatus.text = "设备内存不足，无法检查参考音频版本；请关闭其他应用后重试。"
            return
        } catch (error: Exception) {
            embeddingLease.close()
            voiceStatus.text = error.message ?: "参考音频版本记录无效，请重新准备音频。"
            return
        }

        voicePrepareInProgress = true
        val startedAt = SystemClock.elapsedRealtime()
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()
        val progressPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(16))
        }
        val progressStage = TextView(this).apply {
            text = "正在检查设备模型状态…"
            textSize = 14f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
        }
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            max = 100
        }
        val progressElapsed = TextView(this).apply {
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
        }
        progressPanel.addView(progressStage)
        progressPanel.addView(progressBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(8)
        ).apply { topMargin = dp(16); bottomMargin = dp(12) })
        progressPanel.addView(progressElapsed)

        val progressDialog = AlertDialog.Builder(this)
            .setTitle("提取${voiceLanguageLabel(language)}说话人特征")
            .setView(progressPanel)
            .setPositiveButton("隐藏进度", null)
            .create()
        progressDialog.setCancelable(false)
        progressDialog.setCanceledOnTouchOutside(false)
        var stageStartedAt = startedAt
        val elapsedTicker = object : Runnable {
            override fun run() {
                if (!progressDialog.isShowing || activityDestroyed) return
                val now = SystemClock.elapsedRealtime()
                val elapsedSeconds = ((now - startedAt) / 1000L).toInt()
                val stageSeconds = ((now - stageStartedAt) / 1000L).toInt()
                val total = "${elapsedSeconds / 60}:${"%02d".format(elapsedSeconds % 60)}"
                val stage = "${stageSeconds / 60}:${"%02d".format(stageSeconds % 60)}"
                val warning = if (stageSeconds >= 120) " · 本阶段已持续较久，尚未收到完成回调" else ""
                progressElapsed.text = "总耗时 $total · 当前阶段 $stage$warning"
                mainHandler.postDelayed(this, 1_000L)
            }
        }
        progressDialog.setOnDismissListener { mainHandler.removeCallbacks(elapsedTicker) }
        progressDialog.show()
        progressDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            progressDialog.dismiss()
        }
        mainHandler.post(elapsedTicker)

        fun updateProgress(message: String, step: Int? = null, indeterminate: Boolean = false) {
            mainHandler.post {
                if (activityDestroyed) return@post
                stageStartedAt = SystemClock.elapsedRealtime()
                voiceStatus.text = message
                if (progressDialog.isShowing) {
                    progressStage.text = if (step == null) message else "步骤 $step/8 · $message"
                    // Progress represents completed workflow stages, not estimated elapsed work.
                    // Long native inference remains indeterminate because JNI has no progress callback.
                    if (step == null || indeterminate) {
                        progressBar.isIndeterminate = true
                    } else {
                        progressBar.isIndeterminate = false
                        progressBar.progress = (((step - 1).coerceIn(0, 8)) * 100 / 8)
                    }
                }
            }
        }
        fun showProgressFailure(message: String) {
            mainHandler.post {
                voicePrepareInProgress = false
                if (activityDestroyed) return@post
                voiceStatus.text = message
                if (progressDialog.isShowing) {
                    progressStage.text = "已暂停或失败 · $message"
                    progressBar.isIndeterminate = false
                    progressDialog.getButton(AlertDialog.BUTTON_POSITIVE).text = "关闭"
                }
            }
        }
        fun finishProgress(dismiss: Boolean = false) {
            mainHandler.post {
                mainHandler.removeCallbacks(elapsedTicker)
                if (dismiss && progressDialog.isShowing) progressDialog.dismiss()
            }
        }

        updateProgress("正在检查设备模型状态…", 1, indeterminate = true)
        prepareRuntimeFor(
            target = RuntimeResidencyPolicy.Target.SPEAKER_ENCODER,
            onProgress = { stage -> updateProgress(stage, 1, indeterminate = true) },
            onReady = {
                if (!RuntimeResidencyPolicy.mayContinueSpeakerPreparation(activityDestroyed, asrActivityForeground)) {
                    voicePrepareInProgress = false
                    embeddingLease.close()
                    if (!activityDestroyed) {
                        showProgressFailure("应用已切到后台，已暂停说话人特征准备；返回前台后可以重新提取。")
                    }
                    finishProgress()
                } else {
                    updateProgress("其他模型已释放，正在启动本地说话人编码器…", 2)
                    try {
                        speakerProfileCancelRequested.set(false)
                        val extractionTimeoutRunnable = Runnable {
                            if (voicePrepareInProgress && !activityDestroyed) {
                                speakerProfileCancelRequested.set(true)
                                showProgressFailure(
                                    "特征提取超过 ${SPEAKER_PROFILE_TIMEOUT_MS / 1000} 秒仍未完成；" +
                                        "原生推理无法中途打断，任务结束后会释放编码器资源，聊天模型 worker 不受此任务阻塞。"
                                )
                            }
                        }
                        mainHandler.postDelayed(extractionTimeoutRunnable, SPEAKER_PROFILE_TIMEOUT_MS)
                        speakerProfileExecutor.execute {
                            val wavPlain = File(voiceDirectory, "voice_encoder_input_${language}.tmp.wav")
                            var extractedEmbedding: FloatArray? = null
                            var plainEmbeddingBytes: ByteArray? = null
                            fun requireSpeakerForeground() {
                                if (speakerProfileCancelRequested.get()) {
                                    throw java.util.concurrent.CancellationException("用户或超时已请求取消说话人特征提取。")
                                }
                                if (!RuntimeResidencyPolicy.mayContinueSpeakerPreparation(activityDestroyed, asrActivityForeground)) {
                                    throw java.util.concurrent.CancellationException("应用已切到后台，暂停启动原生特征提取。")
                                }
                            }
                            try {
                                requireSpeakerForeground()
                                updateProgress("正在解密并准备参考音频…", 3)
                                voiceVault.decryptFile(wav, wavPlain, language, "prepared")
                                requireSpeakerForeground()
                                updateProgress("正在校验 MECT-B2 模型文件…", 4)
                                val validModel = speakerEncoderFile.length() == SPEAKER_ENCODER_BYTES &&
                                    (speakerEncoderIntegrityCache.isVerified() || run {
                                        val actualSha = sha256(speakerEncoderFile)
                                        val matches = actualSha.equals(SPEAKER_ENCODER_SHA256, ignoreCase = true)
                                        if (matches) speakerEncoderIntegrityCache.markVerified(actualSha)
                                        matches
                                    })
                                requireSpeakerForeground()
                                if (!validModel) {
                                    speakerEncoderIntegrityCache.invalidate()
                                    speakerEncoderFile.delete()
                                    throw IllegalStateException("说话人模型校验失败，文件已删除，请重新下载。")
                                }
                                if (!NativeVoiceEngine.ensureLibraryLoaded()) {
                                    throw IllegalStateException("原生语音库加载失败：${NativeVoiceEngine.errorMessage()}")
                                }
                                updateProgress("正在加载 MECT-B2 说话人编码器…", 5, indeterminate = true)
                                var encoderLoadAttempted = false
                                val embedding = try {
                                    requireSpeakerForeground()
                                    encoderLoadAttempted = true
                                    if (!NativeVoiceEngine.nativeLoadSpeakerEncoder(speakerEncoderFile.absolutePath)) {
                                        throw IllegalStateException("MECT-B2 模型无法加载，请检查模型文件和设备日志。")
                                    }
                                    if (!RuntimeResidencyPolicy.mayContinueSpeakerPreparation(activityDestroyed, asrActivityForeground)) {
                                        throw java.util.concurrent.CancellationException("应用已切到后台，暂停启动原生特征提取。")
                                    }
                                    updateProgress(
                                        "正在提取说话人特征…\n原生编码器正在分析音频；此阶段暂不提供内部百分比，请勿重复点击。",
                                        6,
                                        indeterminate = true
                                    )
                                    val extracted = NativeVoiceEngine.nativeExtractSpeakerEmbedding(wavPlain.absolutePath)
                                        ?: throw IllegalStateException("原生编码器无法处理该 WAV 音频。")
                                    // JNI extraction is synchronous and cannot be interrupted. If
                                    // the app moved to background during native inference, do not
                                    // commit a new profile after the user has left the screen.
                                    requireSpeakerForeground()
                                    extracted
                                } finally {
                                    // Also runs when nativeLoad throws OOM/linkage errors or returns false.
                                    if (encoderLoadAttempted) {
                                        runCatching { NativeVoiceEngine.nativeUnloadSpeakerEncoder() }
                                    }
                                }
                                extractedEmbedding = embedding
                                updateProgress("特征已生成，正在检查 192 维数据…", 7)
                                if (embedding.size != 192 || embedding.any { !it.isFinite() }) {
                                    throw IllegalStateException("说话人特征格式异常（要求 192 个有限浮点数）。")
                                }
                                val previousOutput = voiceEmbeddingFile(language)
                                val newFileId = java.util.UUID.randomUUID().toString()
                                val output = newVoiceEmbeddingFile(language, newFileId)
                                val plainEmbedding = File(output.parentFile, "voice_embedding_${language}.tmp")
                                try {
                                    updateProgress("正在加密并保存本机声音档案…", 8)
                                    val bytes = ByteBuffer.allocate(192 * 4).order(ByteOrder.LITTLE_ENDIAN)
                                    embedding.forEach { bytes.putFloat(it) }
                                    plainEmbeddingBytes = bytes.array()
                                    plainEmbedding.writeBytes(plainEmbeddingBytes!!)
                                    voiceVault.encryptFile(plainEmbedding, output, language, "embedding")
                                    // Verify the encrypted candidate before changing the active pointer.
                                    // If authentication, length or finite-value checks fail, the old
                                    // profile metadata and file remain untouched.
                                    val encryptedCandidate = output.readBytes()
                                    val verifiedPlaintext = try {
                                        voiceVault.decryptBytes(encryptedCandidate, language, "embedding")
                                    } finally {
                                        encryptedCandidate.fill(0)
                                    }
                                    try {
                                        check(verifiedPlaintext.size == 192 * 4) {
                                            "新声音档案解密回读长度异常；旧档案保持不变。"
                                        }
                                        val verifiedValues = FloatArray(192)
                                        try {
                                            ByteBuffer.wrap(verifiedPlaintext).order(ByteOrder.LITTLE_ENDIAN)
                                                .asFloatBuffer().get(verifiedValues)
                                            check(verifiedValues.all { it.isFinite() }) {
                                                "新声音档案包含无效数值；旧档案保持不变。"
                                            }
                                        } finally {
                                            verifiedValues.fill(0f)
                                        }
                                    } finally {
                                        verifiedPlaintext.fill(0)
                                    }
                                    // Keep the previous pointer metadata until the new pointer has
                                    // passed both profile-generation and authenticated read-back checks.
                                    val previousGeneration = voicePrefs.getString("embedding_generation_$language", null)
                                    val previousFileId = voicePrefs.getString("embedding_file_id_$language", null)
                                    try {
                                        val metadataCommitted = voicePrefs.edit()
                                            .putString("embedding_generation_$language", preparedGeneration)
                                            .putString("embedding_file_id_$language", newFileId)
                                            .commit()
                                        val pointerMatches = voicePrefs.getString("embedding_generation_$language", null) == preparedGeneration &&
                                            voicePrefs.getString("embedding_file_id_$language", null) == newFileId
                                        check(metadataCommitted && pointerMatches) {
                                            "新声音档案已验证，但活动版本记录未能可靠提交；旧档案仍保留。"
                                        }
                                        check(hasUsableVoiceEmbedding(language)) {
                                            "新加密声音档案与参考音频版本不匹配，不能用于 TTS。"
                                        }
                                        val decryptedCheck = loadVoiceEmbedding(language)
                                        try {
                                            check(decryptedCheck.size == 192 && decryptedCheck.all { it.isFinite() }) {
                                                "新声音档案解密校验失败，不能用于 TTS。"
                                            }
                                        } finally {
                                            decryptedCheck.fill(0f)
                                        }
                                    } catch (error: Throwable) {
                                        // SharedPreferences may update its in-memory map even when
                                        // commit() reports a disk-write failure. Always restore and
                                        // read back both old pointer fields before exposing failure.
                                        val rollbackEditor = voicePrefs.edit()
                                        if (previousGeneration == null) {
                                            rollbackEditor.remove("embedding_generation_$language")
                                        } else {
                                            rollbackEditor.putString("embedding_generation_$language", previousGeneration)
                                        }
                                        if (previousFileId == null) {
                                            rollbackEditor.remove("embedding_file_id_$language")
                                        } else {
                                            rollbackEditor.putString("embedding_file_id_$language", previousFileId)
                                        }
                                        val rollbackCommitted = rollbackEditor.commit()
                                        val rollbackMatches =
                                            voicePrefs.getString("embedding_generation_$language", null) == previousGeneration &&
                                            voicePrefs.getString("embedding_file_id_$language", null) == previousFileId
                                        if (!rollbackCommitted || !rollbackMatches) {
                                            // Fail closed if durable restoration cannot be confirmed.
                                            voicePrefs.edit()
                                                .putBoolean("profile_invalidated_$language", true)
                                                .commit()
                                            error.addSuppressed(
                                                IllegalStateException("旧声音档案指针回滚未能确认；该语言档案已标记为不可用。")
                                            )
                                        }
                                        throw error
                                    }
                                    if (previousOutput != output && !previousOutput.delete()) {
                                        android.util.Log.w("VoiceProfile", "Unable to remove superseded encrypted embedding")
                                    }
                                } finally {
                                    plainEmbedding.delete()
                                }
                                check(
                                    voicePrefs.edit()
                                        .putBoolean("speaker_pcm_validation_pending_$language", true)
                                        .putString("speaker_pcm_validation_status_$language", "等待 ZONOS3 模型加载后进行原生 PCM 检查。")
                                        .remove("speaker_auto_extract_language").remove("speaker_auto_prepare_language")
                                        .commit()
                                ) {
                                    "声音档案已加密保存，但自动续接状态未能安全提交；请重新打开应用检查后再继续。"
                                }
                                mainHandler.post {
                                    voicePrepareInProgress = false
                                    if (activityDestroyed) return@post
                                    voiceStatus.text = "${voiceLanguageLabel(language)}声音档案已加密保存；192 维特征已解密回读并通过版本匹配检查。正在等待 ZONOS3 原生 PCM 验证。"
                                    refreshVoiceSampleStatus()
                                    if (progressDialog.isShowing) {
                                        progressBar.isIndeterminate = false
                                        progressBar.progress = 100
                                        progressStage.text = "步骤 8/8 · 特征提取完成，声音档案已安全保存。"
                                        progressDialog.getButton(AlertDialog.BUTTON_POSITIVE).text = "完成"
                                    }
                                }
                            } catch (_: OutOfMemoryError) {
                                showProgressFailure("设备内存不足，${voiceLanguageLabel(language)}说话人特征提取已停止。请关闭其他应用后重试。")
                            } catch (error: Exception) {
                                if (error is java.util.concurrent.CancellationException &&
                                    error.message?.contains("后台") == true
                                ) {
                                    showProgressFailure("应用已切到后台，已暂停说话人特征提取；返回前台后可以重新提取。")
                                } else {
                                    showProgressFailure("提取失败（其他推理模型已释放）：${error.message ?: "原生声音引擎错误"}")
                                }
                            } catch (error: LinkageError) {
                                showProgressFailure("原生引擎加载失败（其他推理模型已释放）：${error.message ?: "JNI 不可用"}")
                            } finally {
                                mainHandler.removeCallbacks(extractionTimeoutRunnable)
                                extractedEmbedding?.fill(0.0f)
                                plainEmbeddingBytes?.fill(0)
                                wavPlain.delete()
                                embeddingLease.close()
                                finishProgress()
                                if (voicePrefs.getBoolean("speaker_pcm_validation_pending_$language", false)) {
                                    mainHandler.post { runPendingVoiceProfilePcmValidations() }
                                }
                            }
                        }
                    } catch (error: java.util.concurrent.RejectedExecutionException) {
                        embeddingLease.close()
                        voicePrepareInProgress = false
                        voiceStatus.text = "无法启动特征提取任务：${error.message ?: "任务队列已关闭"}"
                        finishProgress()
                    }
                }
            },
            onFailure = { reason ->
                embeddingLease.close()
                voicePrepareInProgress = false
                if (!activityDestroyed) showProgressFailure("提取说话人特征前无法继续准备：" + reason)
                finishProgress()
            }
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index)
            }
        }
        return null
    }
    private fun voiceSampleStatusText(language: String): String {
        if (AppStorageCoordinator.restoreRecoveryInProgress || AppStorageCoordinator.backupRestoreInProgress) {
            return "正在备份或恢复本机数据，声音档案暂不可用。"
        }
        if (AppStorageCoordinator.backupRecoveryFailed) {
            return "本机数据恢复未完成，声音档案操作已锁定；请先解决恢复问题。"
        }
        val imported = importedVoiceFile(language)
        if (voicePrefs.getString("imported_file_name_$language", null) != null && imported == null) {
            return "导入音频记录无效或文件缺失；应用未读取其他路径，请重新导入该语言的参考音频。"
        }
        if (imported != null) {
            val displayName = voicePrefs.getString("imported_display_name_$language", imported.name) ?: imported.name
            val duration = voicePrefs.getLong("imported_duration_ms_$language", 0L)
            val preparedDuration = voicePrefs.getLong("prepared_duration_ms_$language", 0L)
            val preparedFile = preparedVoiceFile(language)
            val preparedLabel = when {
                voicePrefs.getBoolean("profile_invalidated_$language", false) ->
                    "；旧声音档案正在安全清理"
                preparedFile.isFile && preparedDuration > 0L ->
                    "；已准备 16 kHz 参考片段 ${formatDuration(preparedDuration)}"
                else -> "；尚未预处理"
            }
            val keyAvailable = voiceVault.hasExistingKey()
            val embeddingFile = voiceEmbeddingFile(language)
            val hasEncryptedAssets = voiceVault.isEncrypted(imported) ||
                (preparedFile.isFile && voiceVault.isEncrypted(preparedFile)) ||
                (embeddingFile.isFile && voiceVault.isEncrypted(embeddingFile))
            val embeddingLabel = when {
                !keyAvailable && (preparedFile.isFile || embeddingFile.isFile) && hasEncryptedAssets ->
                    "；本机加密密钥不可用，旧档案未被覆盖，也不会自动创建替代密钥"
                hasUsableVoiceEmbedding(language) -> "；192 维说话人特征已就绪"
                embeddingFile.isFile -> "；旧特征与当前参考音频不匹配，需要重新提取"
                else -> "；尚未提取说话人特征"
            }
            val keyLabel = if (!keyAvailable && hasEncryptedAssets) {
                "；声音档案加密密钥不可用，无法解密已保存音频"
            } else ""
            val pcmValidation = voicePrefs.getString("speaker_pcm_validation_status_$language", null)
                ?.takeIf { it.isNotBlank() }?.let { "；TTS 检查：$it" }.orEmpty()
            val sizeMb = imported.length().toDouble() / (1024.0 * 1024.0)
            return "已导入${voiceLanguageLabel(language)}：$displayName（${formatDuration(duration)}，${"%.1f".format(sizeMb)} MB），仅保存在本机$preparedLabel$embeddingLabel$keyLabel$pcmValidation。"
        }
        if (language == "it" && isValidVoiceSample()) {
            return "检测到旧版本的单一声音样本（16 kHz WAV）。它不会自动分配到中文或意大利语档案；请按语言重新导入对应音频。"
        }
        return "${voiceLanguageLabel(language)}声音档案：尚未导入音频。"
    }

    private fun refreshVoiceSampleStatus() {
        voiceStatus.text = voiceSampleStatusText(selectedVoiceLanguage)
        if (::chineseVoiceProfileStatus.isInitialized) {
            chineseVoiceProfileStatus.text = voiceSampleStatusText("zh")
        }
        if (::italianVoiceProfileStatus.isInitialized) {
            italianVoiceProfileStatus.text = voiceSampleStatusText("it")
        }
    }

    private fun formatDuration(durationMs: Long): String {
        val seconds = (durationMs / 1000L).toInt()
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }

    private fun isValidVoiceSample(): Boolean {
        if (!voiceSampleFile.exists() || voiceSampleFile.length() <= 44L) return false
        return try {
            FileInputStream(voiceSampleFile).use { stream ->
                val header = ByteArray(12)
                if (stream.read(header) != header.size) return false
                String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                    String(header, 8, 4, Charsets.US_ASCII) == "WAVE"
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun deleteVoiceSample(language: String) {
        if (backupBusy || AppStorageCoordinator.storageOperationsBlocked || voiceImportInProgress || voicePrepareInProgress) {
            voiceStatus.text = "请等待备份、恢复或声音文件处理完成，再删除声音档案。"
            return
        }
        if (voicePrefs.getBoolean("profile_invalidated_$language", false)) {
            recoverInterruptedVoiceProfileInvalidation(language)
            if (voicePrefs.getBoolean("profile_invalidated_$language", false)) {
                voiceStatus.text = "旧声音档案仍在安全清理中，请稍后重试删除。"
                return
            }
        }
        val imported = importedVoiceFile(language)
        val legacySample = if (language == "it" && voiceSampleFile.isFile) voiceSampleFile else null
        val hasPreparedAsset = listOf(
            File(voiceDirectory, "voice_reference_${language}_prepared.venc"),
            preparedVoiceSlotFile(language, "a"),
            preparedVoiceSlotFile(language, "b"),
            voiceEmbeddingFile(language)
        ).any { it.isFile }
        if (imported == null && legacySample == null && !hasPreparedAsset) {
            voiceStatus.text = "当前没有保存的${voiceLanguageLabel(language)}声音档案。"
            return
        }
        AlertDialog.Builder(this)
            .setTitle("删除${voiceLanguageLabel(language)}声音档案？")
            .setMessage("将删除该语言的导入音频、处理后的参考片段和说话人特征。此操作不会影响另一种语言的档案、聊天记录或语言模型。")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                val deleteLease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
                if (deleteLease == null) {
                    voiceStatus.text = "另一个高负载任务正在使用设备资源，暂时不能删除声音档案。"
                    return@setPositiveButton
                }
                voiceImportInProgress = true
                voiceStatus.text = "正在安全删除${voiceLanguageLabel(language)}声音档案…"
                try {
                    verifyExecutor.execute {
                        try {
                            invalidateVoiceProfileAssets(language, deleteProfile = true)
                            imported?.takeIf { it.exists() }?.let {
                                check(it.delete()) { "无法删除导入的声音文件。" }
                            }
                            legacySample?.takeIf { it.exists() }?.let {
                                check(it.delete()) { "无法删除旧声音样本。" }
                            }
                            check(
                                voicePrefs.edit()
                                    .remove("imported_file_name_$language")
                                    .remove("imported_display_name_$language")
                                    .remove("imported_mime_type_$language")
                                    .remove("imported_duration_ms_$language")
                                    .remove("profile_invalidated_$language")
                                    .remove("profile_delete_pending_$language")
                                    .commit()
                            ) { "声音档案删除记录未能保存。" }
                            mainHandler.post {
                                if (!activityDestroyed) {
                                    refreshVoiceSampleStatus()
                                    voiceStatus.text = "${voiceLanguageLabel(language)}声音档案已删除。"
                                }
                            }
                        } catch (error: Exception) {
                            mainHandler.post {
                                if (!activityDestroyed) {
                                    refreshVoiceSampleStatus()
                                    voiceStatus.text = "删除未完整完成：${error.message ?: "文件清理失败"}。没有报告删除成功；请重启应用检查状态并重试，已持久记录的清理任务会自动恢复。"
                                }
                            }
                        } finally {
                            deleteLease.close()
                            mainHandler.post { voiceImportInProgress = false }
                        }
                    }
                } catch (error: java.util.concurrent.RejectedExecutionException) {
                    deleteLease.close()
                    voiceImportInProgress = false
                    voiceStatus.text = "无法启动声音档案删除任务：" + (error.message ?: "任务队列已关闭")
                }
            }
            .show()
    }

    private fun queueManualTts(retry: () -> Unit) {
        if (pendingTtsRequest != null) return
        engineStatus.text = "正在等待设备资源，获得资源后会自动开始朗读…"
        pendingTtsRequest = AppWorkGate.request(
            task = AppWorkGate.Task.MANUAL_TTS,
            onGranted = { grantedLease ->
                mainHandler.post {
                    pendingTtsRequest = null
                    if (activityDestroyed || cancelTtsOnGrant) {
                        cancelTtsOnGrant = false
                        grantedLease.close()
                        if (!activityDestroyed) {
                            refreshCancelButtonState()
                            engineStatus.text = "已取消等待中的朗读。"
                        }
                    } else {
                        queuedTtsLease = grantedLease
                        retry()
                        refreshCancelButtonState()
                    }
                }
            },
            onRejected = {
                mainHandler.post {
                    pendingTtsRequest = null
                    cancelTtsOnGrant = false
                    if (!activityDestroyed) {
                        refreshCancelButtonState()
                        engineStatus.text = "等待设备资源超时或队列已满，请稍后重试朗读。"
                    }
                }
            }
        )
        refreshCancelButtonState()
    }

    /**
     * Clone-only output policy. This legacy method remains as a fail-closed adapter
     * for existing call sites; it must never invoke Android system TTS.
     */
    private fun reportCloneSpeechUnavailable(segments: List<Pair<String, String>>, status: String) {
        queuedTtsLease?.close()
        queuedTtsLease = null
        val languages = segments.map { it.second }.distinct().joinToString("、")
        engineStatus.text = "语音暂不可用（" + languages.ifBlank { "当前语言" } + "）：" + status + "已停止本次朗读。"
    }

    private fun speakText(text: String) {
        if (pendingTtsRequest != null) {
            engineStatus.text = "朗读任务已在等待设备资源。"
            return
        }
        if (backupBusy || AppStorageCoordinator.storageOperationsBlocked) {
            queuedTtsLease?.close()
            queuedTtsLease = null
            engineStatus.text = if (AppStorageCoordinator.backupRecoveryFailed)
                "上次恢复尚未成功回滚，暂时锁定语音功能。"
            else "正在进行加密备份或恢复，暂时无法生成语音。"
            return
        }
        val segments = VoiceLanguageSegmenter.split(text).flatMap { languageRun ->
            SpeechSegmenter.splitAll(languageRun.text).map { chunk ->
                VoiceTextSegment(languageRun.language, chunk)
            }
        }
        val requiresBatch = segments.size > 1 || segments.map { it.language }.distinct().size > 1
        val playbackEpoch = streamEpoch
        val playbackGenerationId = nativeSpeechGenerationId

        if (requiresBatch) {
            val usableLanguages = segments.map { it.language }.distinct()
                .filter { hasUsableVoiceEmbedding(it) }.toSet()
            val profilesReady = VoiceProfileGenerationPolicy.canUseClonedOutput(
                nativeRuntimeReady = nativeTtsReady,
                requiredLanguages = segments.map { it.language },
                usableLanguages = usableLanguages
            )
            if (profilesReady) {
                val ttsLease = queuedTtsLease.also { queuedTtsLease = null }
                    ?: AppWorkGate.tryAcquire(AppWorkGate.Task.MANUAL_TTS)
                if (ttsLease == null) {
                    queueManualTts { speakText(text) }
                    return
                }
                engineStatus.text = "正在生成语音…"
                nativeTtsBusy = true
                try {
                    verifyExecutor.execute {
                        try {
                            var cloneFailureCount = 0
                            for (segment in segments) {
                                if (playbackEpoch != streamEpoch || activityDestroyed) break
                                val profile = segment.language
                                try {
                                    val embedding = loadVoiceEmbedding(profile)
                                    val languageCode = if (profile == "zh") "cmn" else "it"
                                    val audio = try {
                                        NativeVoiceEngine.nativeGenerateSpeech(
                                            segment.text, embedding, languageCode, playbackGenerationId
                                        ) ?: throw IllegalStateException("ZONOS3 没有返回有效音频。")
                                    } finally {
                                        embedding.fill(0f)
                                    }
                                    try {
                                        NativeTtsPcmDiagnostics.validate(audio)
                                        if (playbackEpoch == streamEpoch) {
                                            playClonedAudio(audio, expectedEpoch = playbackEpoch)
                                        }
                                    } finally {
                                        // Wipe generated PCM even when AudioTrack playback throws.
                                        audio.fill(0f)
                                    }
                                } catch (error: Throwable) {
                                    if (error is OutOfMemoryError) throw error
                                    if (playbackEpoch != streamEpoch || activityDestroyed) break
                                    cloneFailureCount++
                                    reportCloneSpeechUnavailable(
                                        if (profile == "zh") "中文" else "意大利语",
                                        playbackEpoch,
                                        error.message ?: "语音生成或播放失败"
                                    )
                                    break
                                }
                            }
                            runOnUiThread {
                                if (!activityDestroyed && playbackEpoch == streamEpoch) {
                                    engineStatus.text = if (cloneFailureCount > 0) {
                                        "部分句段语音生成失败，已停止本次朗读。"
                                    } else {
                                        "朗读完成。"
                                    }
                                }
                            }
                        } catch (error: Throwable) {
                            runOnUiThread {
                                if (!activityDestroyed && playbackEpoch == streamEpoch) {
                                    engineStatus.text = "语音生成失败：" +
                                        (error.message ?: "原生合成错误")
                                }
                            }
                        } finally {
                            nativeTtsBusy = false
                            ttsLease.close()
                            runOnUiThread {
                                refreshCancelButtonState()
                            }
                        }
                    }
                } catch (error: Exception) {
                    nativeTtsBusy = false
                    ttsLease.close()
                    engineStatus.text = "无法启动朗读任务：" + (error.message ?: "未知错误")
                }
            } else {
                // Clone-only policy: mixed-language playback requires every matching
                // cloned profile to be ready; never substitute a system voice.
                reportCloneSpeechUnavailable(
                    segments.map { it.text to if (it.language == "zh") "zh-CN" else "it-IT" },
                    if (!nativeTtsReady) {
                        "语音模型尚未就绪，已停止朗读；请先在声音设置中完成准备。"
                    } else {
                        "缺少对应语言的声音档案，已停止朗读；请在声音设置中补充并重新处理。"
                    }
                )
            }
            return
        }

        val segment = segments.firstOrNull() ?: run {
            queuedTtsLease?.close()
            queuedTtsLease = null
            return
        }
        val profile = segment.language
        val embeddingFile = voiceEmbeddingFile(profile)
        val profileUsable = hasUsableVoiceEmbedding(profile)
        if (nativeTtsReady && profileUsable) {
            val ttsLease = queuedTtsLease.also { queuedTtsLease = null }
                ?: AppWorkGate.tryAcquire(AppWorkGate.Task.MANUAL_TTS)
            if (ttsLease == null) {
                queueManualTts { speakText(text) }
                return
            }
            engineStatus.text = "正在生成语音…"
            nativeTtsBusy = true
            try {
                verifyExecutor.execute {
                    try {
                        val embedding = loadVoiceEmbedding(profile)
                        val languageCode = if (profile == "zh") "cmn" else "it"
                        val audio = try {
                            NativeVoiceEngine.nativeGenerateSpeech(text, embedding, languageCode, playbackGenerationId)
                                ?: throw IllegalStateException("ZONOS3 没有返回有效音频。")
                        } finally {
                            embedding.fill(0f)
                        }
                        try {
                            NativeTtsPcmDiagnostics.validate(audio)
                            if (playbackEpoch == streamEpoch) {
                                playClonedAudio(audio, expectedEpoch = playbackEpoch)
                            }
                        } finally {
                            // Wipe generated PCM even when AudioTrack playback throws.
                            audio.fill(0f)
                        }
                        runOnUiThread {
                            if (!activityDestroyed && playbackEpoch == streamEpoch) engineStatus.text =
                                "朗读完成。"
                        }
                    } catch (error: Throwable) {
                        // Release the native synthesis lease before reporting or
                        // falling back. Do not allocate a second audio pipeline on OOM.
                        nativeTtsBusy = false
                        ttsLease.close()
                        runOnUiThread {
                            if (!activityDestroyed && playbackEpoch == streamEpoch) {
                                if (error is OutOfMemoryError) {
                                    engineStatus.text = "设备内存不足，已停止朗读。请关闭其他应用后重试。"
                                } else {
                                    reportCloneSpeechUnavailable(
                                        listOf(text to if (profile == "zh") "zh-CN" else "it-IT"),
                                        "语音生成失败：" + (error.message ?: "原生合成错误") + "。已停止朗读；"
                                    )
                                }
                            }
                        }
                    } finally {
                        nativeTtsBusy = false
                        ttsLease.close()
                    }
                }
            } catch (error: Exception) {
                nativeTtsBusy = false
                ttsLease.close()
                engineStatus.text = "无法启动朗读任务：" + (error.message ?: "未知错误")
            }
            return
        }

        val profileReason = when {
            !nativeTtsReady -> "语音模型尚未就绪，请先在声音设置中完成准备"
            embeddingFile.isFile -> "旧特征与当前参考音频不匹配，需要重新提取"
            else -> "尚未准备声音档案"
        }
        queuedTtsLease?.close()
        queuedTtsLease = null
        engineStatus.text = profileReason + "；语音暂不可用，已停止本次朗读。"
    }

    /** Reuse one streaming AudioTrack and a small PCM scratch buffer for speech playback. */
    private fun playClonedAudio(
        audio: FloatArray,
        waitUntilPlayed: Boolean = true,
        expectedEpoch: Long = streamEpoch,
        shouldCancel: () -> Boolean = { false }
    ) {
        val playbackEpoch = expectedEpoch
        try {
            if (playbackEpoch != streamEpoch || shouldCancel()) return
            val minBuffer = AudioTrack.getMinBufferSize(
                44100, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) throw IllegalStateException("设备不支持 44.1 kHz 单声道 PCM 播放。")
            // Avoid a second full-length PCM array: a fixed 16 KiB scratch buffer
            // keeps peak playback memory nearly constant for long generated speech.
            val pcmBuffer = ShortArray(minOf(audio.size, 8192))
            try {
                synchronized(audioTrackLock) {
                    var track = clonedAudioTrack
                    if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
                        track?.release()
                        track = AudioTrack.Builder()
                            .setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                    .build()
                            )
                            .setAudioFormat(
                                AudioFormat.Builder()
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setSampleRate(44100)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                    .build()
                            )
                            .setBufferSizeInBytes(maxOf(minBuffer * 2, 64 * 1024))
                            .setTransferMode(AudioTrack.MODE_STREAM)
                            .build()
                        clonedAudioTrack = track
                    }
                    val startHead = track.playbackHeadPosition.toLong()
                    if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
                    var sourceOffset = 0
                    while (sourceOffset < audio.size) {
                        if (playbackEpoch != streamEpoch || shouldCancel()) {
                            runCatching { track.pause() }
                            runCatching { track.flush() }
                            return
                        }
                        val chunkSize = minOf(pcmBuffer.size, audio.size - sourceOffset)
                        for (index in 0 until chunkSize) {
                            pcmBuffer[index] = (audio[sourceOffset + index]
                                .coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                        }
                        var writtenOffset = 0
                        while (writtenOffset < chunkSize) {
                            if (playbackEpoch != streamEpoch || shouldCancel()) {
                                runCatching { track.pause() }
                                runCatching { track.flush() }
                                return
                            }
                            val written = track.write(
                                pcmBuffer, writtenOffset, chunkSize - writtenOffset,
                                AudioTrack.WRITE_BLOCKING
                            )
                            if (written < 0) {
                                if (playbackEpoch != streamEpoch) return
                                // A failed blocking write can leave AudioTrack unusable
                                // (notably ERROR_DEAD_OBJECT). Do not keep the stale
                                // instance for the next utterance; recreate it on demand.
                                if (clonedAudioTrack === track) clonedAudioTrack = null
                                runCatching { track.pause() }
                                runCatching { track.flush() }
                                runCatching { track.release() }
                                throw IllegalStateException("AudioTrack 写入失败：$written")
                            }
                            if (written == 0) {
                                if (playbackEpoch != streamEpoch) return
                                continue
                            }
                            writtenOffset += written
                        }
                        sourceOffset += chunkSize
                    }
                    if (waitUntilPlayed) {
                        val targetHead = startHead + audio.size
                        val deadline = SystemClock.elapsedRealtime() + audio.size * 1000L / 44_100L + 5_000L
                        while (
                            !shouldCancel() &&
                            AudioPlaybackWaitPolicy.shouldWait(
                                playbackEpoch,
                                streamEpoch,
                                track.playState == AudioTrack.PLAYSTATE_PLAYING,
                                track.playbackHeadPosition.toLong(),
                                targetHead
                            ) && SystemClock.elapsedRealtime() < deadline
                        ) {
                            Thread.sleep(8L)
                        }
                        if (shouldCancel() || playbackEpoch != streamEpoch) {
                            runCatching { track.pause() }
                            runCatching { track.flush() }
                            return
                        }
                        val playbackTimedOut = AudioPlaybackWaitPolicy.shouldStopAfterDeadline(
                            deadlineReached = SystemClock.elapsedRealtime() >= deadline,
                            playbackEpoch = playbackEpoch,
                            currentEpoch = streamEpoch,
                            isPlaying = track.playState == AudioTrack.PLAYSTATE_PLAYING,
                            playbackHeadPosition = track.playbackHeadPosition.toLong(),
                            targetHeadPosition = targetHead
                        )
                        if (playbackTimedOut) {
                            // Do not open the next microphone turn while this track
                            // may still contain PCM from the previous response.
                            runCatching { track.pause() }
                            runCatching { track.flush() }
                            throw IllegalStateException("语音播放超时，已停止剩余音频。")
                        }
                        if (
                            AudioPlaybackWaitPolicy.stoppedBeforeTarget(
                                playbackEpoch = playbackEpoch,
                                currentEpoch = streamEpoch,
                                playbackHeadPosition = track.playbackHeadPosition.toLong(),
                                targetHeadPosition = targetHead
                            )
                        ) {
                            // An OEM AudioTrack may stop unexpectedly before consuming
                            // all queued PCM. Do not report playback as successful.
                            runCatching { track.pause() }
                            runCatching { track.flush() }
                            throw IllegalStateException("语音播放提前中断，剩余音频未播放完成。")
                        }
                    }
                }
            } finally {
                pcmBuffer.fill(0)
            }
        } finally {
            // JNI waveforms are temporary sensitive buffers; clear on success,
            // cancellation, or playback failure.
            audio.fill(0f)
        }
    }


    /**
     * Local model assets required by a test-center module, checked against installed
     * files and integrity caches. Returns the human-readable names of missing assets
     * so the module dialog can show an explicit empty state and a model-management
     * entry instead of a blank page or a test that fails silently.
     */
    private fun missingLocalModelsForModule(module: TestCenterModule): List<String> {
        val missing = mutableListOf<String>()
        when (module) {
            TestCenterModule.LOCAL_MODEL -> {
                if (!(modelFile.isFile && modelIntegrityCache.isVerified())) {
                    missing.add("本地聊天模型")
                }
            }
            TestCenterModule.ASR -> {
                if (!runCatching { asrModelManager.isInstalled() }.getOrDefault(false)) {
                    missing.add("离线 Whisper 识别模型")
                }
            }
            TestCenterModule.TTS -> {
                val backboneFile = TtsModelStore.file(this, TtsModelStore.backbone)
                val decoderFile = TtsModelStore.file(this, TtsModelStore.decoder)
                if (!TtsModelStore.isValid(backboneFile, TtsModelStore.backbone)) {
                    missing.add("ZONOS3 合成主模型（backbone）")
                }
                if (!TtsModelStore.isValid(decoderFile, TtsModelStore.decoder)) {
                    missing.add("Keep2 合成解码器（decoder）")
                }
            }
            TestCenterModule.SPEAKER -> {
                if (!(speakerEncoderFile.isFile && speakerEncoderIntegrityCache.isVerified())) {
                    missing.add("MECT-B2 说话人编码器")
                }
            }
            else -> Unit
        }
        return missing
    }

    private fun showModelManagement() {
        val chat = modelFile
        val asrDirectory = File(filesDir, "asr/whisper-tiny")
        val speaker = speakerEncoderFile
        val backbone = TtsModelStore.file(this, TtsModelStore.backbone)
        val decoder = TtsModelStore.file(this, TtsModelStore.decoder)
        val entries = listOf(
            "本地聊天模型" to chat,
            "离线中意语音识别模型" to asrDirectory,
            "说话人特征模型（MECT-B2）" to speaker,
            "声音合成主模型（ZONOS3）" to backbone,
            "声音合成解码器（Keep2）" to decoder
        )
        val available = runCatching {
            StatFs(filesDir.absolutePath).availableBytes / (1024L * 1024L)
        }.getOrDefault(-1L)
        val ttsBackboneIntegrity = ModelIntegrityCache(backbone, TtsModelStore.backbone.sha256)
        val ttsDecoderIntegrity = ModelIntegrityCache(decoder, TtsModelStore.decoder.sha256)
        val sourcePins = listOf(
            MODEL_SOURCE_REVISION.take(8) to EXPECTED_SHA256,
            "asr-models" to "dynamic",
            SPEAKER_ENCODER_SOURCE_REVISION.take(8) to SPEAKER_ENCODER_SHA256,
            TtsModelStore.SOURCE_REVISION.take(8) to TtsModelStore.backbone.sha256,
            TtsModelStore.SOURCE_REVISION.take(8) to TtsModelStore.decoder.sha256
        )
        val labels = entries.mapIndexed { index, (name, file) ->
            val asrArchive = if (index == 1) {
                File(asrDirectory.parentFile, OfflineAsrModelManager.ARCHIVE_NAME + ".part")
            } else null
            val asrRetainedDownloadData = index == 1 && asrModelManager.hasPendingArchive()
            val exists = file.exists() || asrRetainedDownloadData
            val bytes = if (file.isDirectory) {
                file.walkTopDown().filter { it.isFile }.sumOf { it.length() } +
                    (asrArchive?.takeIf { it.isFile }?.length() ?: 0L)
            } else if (file.isFile) file.length() else {
                asrArchive?.takeIf { it.isFile }?.length() ?: 0L
            }
            val transferActive = isManagedModelTransferActive(index)
            val verificationActive = when (index) {
                0 -> modelVerificationInProgress
                1 -> AppStorageCoordinator.asrModelInstallInProgress &&
                    listOf("校验", "Verifying", "Checking", "Publishing").any {
                        AppStorageCoordinator.asrModelInstallStatus.contains(it, ignoreCase = true)
                    }
                2 -> speakerVerificationInProgress
                3 -> activeBackboneDownloadId >= 0L &&
                    pendingTtsAssetVerificationIds.contains(activeBackboneDownloadId)
                4 -> activeDecoderDownloadId >= 0L &&
                    pendingTtsAssetVerificationIds.contains(activeDecoderDownloadId)
                else -> false
            }
            val verified = when (index) {
                0 -> modelIntegrityCache.isVerified()
                1 -> runCatching { asrModelManager.isInstalled() }.getOrDefault(false)
                2 -> speakerEncoderIntegrityCache.isVerified()
                3 -> ttsBackboneIntegrity.isVerified()
                4 -> ttsDecoderIntegrity.isVerified()
                else -> false
            }
            val state = ModelInventoryPolicy.state(
                fileExists = exists,
                bytes = bytes,
                transferActive = transferActive,
                verificationActive = verificationActive,
                verified = verified,
                resumableDownload = asrRetainedDownloadData
            ).label
            val (revision, expectedSha) = sourcePins[index]
            val shaLabel = if (index == 1) "清单SHA" else "SHA"
            val shaValue = if (index == 1) "自动获取" else expectedSha.take(8)
            "$name · $state · ${bytes / (1024L * 1024L)} MB · $revision · $shaLabel $shaValue"
        }.toTypedArray()
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(10))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(17), dp(17), dp(17))
            background = AppDesignSystem.heroSurface(this@MainActivity, 21)
        }
        header.addView(TextView(this).apply {
            text = "MODEL LIBRARY  ·  离线模型"
            textSize = 10f
            letterSpacing = 0.08f
            setTextColor(AppDesignSystem.Colors.heroTextSecondary.toInt())
        })
        header.addView(TextView(this).apply {
            text = "模型管理"
            textSize = 22f
            setTextColor(AppDesignSystem.Colors.heroTextPrimary.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-semibold", android.graphics.Typeface.NORMAL)
            setPadding(0, dp(6), 0, dp(4))
        })
        header.addView(TextView(this).apply {
            text = "可用空间  ${available} MB  ·  点击模型查看下载或删除操作"
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.heroTextSecondary.toInt())
        })
        panel.addView(header)
        var modelManagementDialog: AlertDialog? = null
        entries.forEachIndexed { index, (name, file) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(15), dp(13), dp(15), dp(13))
                background = AppDesignSystem.roundedSurface(
                    this@MainActivity, AppDesignSystem.Radius.cardDp,
                    AppDesignSystem.Colors.surface.toInt(), AppDesignSystem.Colors.border.toInt()
                )
                elevation = 0f
                isClickable = true
                isFocusable = true
            }
            val titleRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            titleRow.addView(TextView(this).apply {
                text = name
                textSize = 14f
                setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val status = labels[index].substringAfter(" · ").substringBefore(" · ")
            val statusColor = when {
                status == "已校验" -> AppDesignSystem.Colors.accent.toInt()
                status == "下载 / 安装中" || status == "校验中" || status.contains("可继续") ->
                    AppDesignSystem.Colors.warning
                status == "未安装" -> AppDesignSystem.Colors.textSecondary.toInt()
                else -> AppDesignSystem.Colors.danger.toInt()
            }
            val statusBackground = when {
                status == "已校验" -> AppDesignSystem.Colors.accentSoft.toInt()
                status == "下载 / 安装中" || status == "校验中" || status.contains("可继续") ->
                    AppDesignSystem.Colors.warningSoft
                status == "未安装" -> AppDesignSystem.Colors.surfaceMuted.toInt()
                else -> AppDesignSystem.Colors.dangerSoft
            }
            titleRow.addView(TextView(this).apply {
                text = status
                textSize = 10f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(statusColor)
                setPadding(dp(9), dp(5), dp(9), dp(5))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(statusBackground)
                    cornerRadius = dp(20).toFloat()
                }
            })
            card.addView(titleRow)
            card.addView(TextView(this).apply {
                text = labels[index].substringAfter(" · ").substringAfter(" · ")
                textSize = 11f
                setTextColor(AppDesignSystem.Colors.textSecondary)
                setPadding(0, dp(6), 0, dp(3))
            })
            card.addView(TextView(this).apply {
                text = if (isManagedModelTransferActive(index)) "点按管理下载任务  ›"
                    else if (file.exists()) "已安装文件 · 点按可管理  ›"
                    else "尚未安装 · 点按查看  ›"
                textSize = 11f
                setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
                setPadding(0, dp(5), 0, 0)
            })
            card.setOnClickListener {
                if (isManagedModelTransferActive(index)) {
                    AlertDialog.Builder(this)
                        .setTitle("取消${name}下载？")
                        .setMessage("取消后，已完成校验的其他模型不会受影响。离线 Whisper 会保留可验证的部分下载数据，之后可以继续。")
                        .setNegativeButton("继续下载", null)
                        .setPositiveButton("取消下载") { _, _ -> cancelManagedModelTransfer(index, name) }
                        .show()
                } else if (!file.exists()) {
                    val installDescription = when (index) {
                        0 -> "下载本地聊天模型（约 614 MB），下载后会进行完整性校验。"
                        1 -> "下载离线 Whisper 识别模型（约 116 MB），安装后可断网识别。"
                        2 -> "下载说话人特征模型（约 45 MB），用于提取已授权声音样本的特征。"
                        3 -> "下载 ZONOS3 合成主模型 backbone（约 632 MB）；已存在的其他语音模型不会被重复下载。"
                        4 -> "下载 Keep2 合成解码器 decoder（约 431 MB）；已存在的其他语音模型不会被重复下载。"
                        else -> "检查并下载缺少的本地语音合成模型文件（完整模型约 1.12 GB）。"
                    }
                    AlertDialog.Builder(this)
                        .setTitle("安装$name？")
                        .setMessage("$installDescription 建议使用 Wi-Fi，并确认设备有足够存储空间。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("继续") { _, _ ->
                            modelManagementDialog?.dismiss()
                            when (index) {
                                0 -> installModel()
                                1 -> installOfflineAsrModel()
                                2 -> installSpeakerEncoder()
                                3, 4 -> installTtsModels()
                            }
                        }
                        .show()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("删除$name？")
                        .setMessage("删除后不会影响加密记忆和声音档案；需要时可以重新下载模型。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("删除") { _, _ -> deleteManagedModel(index, file, name) }
                        .show()
                }
            }
            panel.addView(card, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(9) })
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(panel)
        }
        val dialog = AlertDialog.Builder(this)
            .setView(scroll)
            .setNegativeButton("关闭", null)
            .create()
        modelManagementDialog = dialog
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
            (resources.displayMetrics.heightPixels * 0.82f).toInt()
        )
    }

    private fun isManagedModelTransferActive(index: Int): Boolean = when (index) {
        0 -> activeDownloadId >= 0L
        1 -> AppStorageCoordinator.asrModelInstallInProgress || pendingAsrInstallRequest != null
        2 -> activeSpeakerEncoderDownloadId >= 0L
        3 -> activeBackboneDownloadId >= 0L
        4 -> activeDecoderDownloadId >= 0L
        else -> false
    }

    private fun tryRemoveManagedDownload(downloadId: Long): Boolean {
        if (downloadId < 0L) return true
        return runCatching {
            val removedRows = downloadManager.remove(downloadId)
            if (removedRows > 0L) {
                true
            } else {
                // A zero removal count is ambiguous: the row may already have
                // disappeared, or the transfer may have completed/changed state.
                // Only clear our persisted ID when DownloadManager confirms that
                // the row is gone. Keep terminal rows for the normal completion
                // reconciliation/verification path instead of silently discarding them.
                val cursor = downloadManager.query(
                    DownloadManager.Query().setFilterById(downloadId)
                ) ?: return@runCatching false
                cursor.use { !it.moveToFirst() }
            }
        }.getOrDefault(false)
    }

    private fun cancelManagedModelTransfer(index: Int, name: String) {
        when (index) {
            0 -> {
                val id = activeDownloadId
                if (!tryRemoveManagedDownload(id)) {
                    engineStatus.text = "$name 取消失败；下载任务记录已保留，请稍后重试。"
                    return
                }
                activeDownloadId = -1L
                downloadPrefs.edit().remove("chat_download_id").apply()
                lastChatDownloadBytes = -1L
                lastChatDownloadSampleAtMs = 0L
                mainHandler.removeCallbacks(progressCheck)
                downloadButton.isEnabled = true
                downloadButton.text = "重新下载本地模型"
            }
            1 -> {
                val pendingInstall = pendingAsrInstallRequest
                pendingInstall?.cancel()
                if (pendingInstall?.isGranted == true) {
                    // The gate granted the lease, but its main-thread callback
                    // has not started the transfer yet. Stop that handoff too.
                    cancelAsrInstallOnGrant = true
                }
                pendingAsrInstallRequest = null
                if (AppStorageCoordinator.asrModelInstallInProgress) {
                    asrModelManager.cancel()
                    asrDownloadButton.isEnabled = false
                    asrDownloadButton.text = "正在取消…"
                    asrStatus.text = "已请求取消离线模型下载；正在安全停止当前网络或安装步骤…"
                } else {
                    asrDownloadButton.isEnabled = true
                    asrDownloadButton.text = if (asrModelManager.hasPendingArchive()) {
                        "继续下载 / 安装离线模型"
                    } else {
                        "下载离线识别模型"
                    }
                    asrCancelButton.visibility = View.GONE
                    asrCancelButton.isEnabled = true
                    asrCancelButton.text = "取消下载"
                    asrStatus.text = "已取消等待设备资源的安装请求。"
                }
            }
            2 -> {
                val id = activeSpeakerEncoderDownloadId
                if (!tryRemoveManagedDownload(id)) {
                    engineStatus.text = "$name 取消失败；下载任务记录已保留，请稍后重试。"
                    return
                }
                activeSpeakerEncoderDownloadId = -1L
                downloadPrefs.edit().remove("speaker_download_id").apply()
                voicePrefs.edit().remove("speaker_auto_extract_language").remove("speaker_auto_prepare_language").apply()
                speakerEncoderButton.isEnabled = true
                speakerEncoderButton.text = "重新下载说话人特征模型（约 45 MB）"
            }
            3 -> {
                val id = activeBackboneDownloadId
                if (!tryRemoveManagedDownload(id)) {
                    engineStatus.text = "$name 取消失败；下载任务记录已保留，请稍后重试。"
                    return
                }
                activeBackboneDownloadId = -1L
                voicePrefs.edit().remove("tts_download_backbone").apply()
                ttsModelButton.isEnabled = true
                ttsModelButton.text = if (activeDecoderDownloadId >= 0L) "语音模型下载中…" else "重新检查语音模型"
            }
            4 -> {
                val id = activeDecoderDownloadId
                if (!tryRemoveManagedDownload(id)) {
                    engineStatus.text = "$name 取消失败；下载任务记录已保留，请稍后重试。"
                    return
                }
                activeDecoderDownloadId = -1L
                voicePrefs.edit().remove("tts_download_decoder").apply()
                ttsModelButton.isEnabled = true
                ttsModelButton.text = if (activeBackboneDownloadId >= 0L) "语音模型下载中…" else "重新检查语音模型"
            }
        }
        engineStatus.text = "$name 已请求取消下载。"
    }

    private fun deleteManagedModel(index: Int, file: File, name: String) {
        if (asrBusy || AppStorageCoordinator.asrModelInstallInProgress || nativeTtsBusy ||
            nativeTtsLoadInProgress || speakerVerificationInProgress || modelVerificationInProgress ||
            localEngine.isGenerating || voiceImportInProgress || voicePrepareInProgress ||
            backupBusy || memorySendInProgress) {
            engineStatus.text = "当前有模型推理、音频或数据操作，暂时不能删除模型。"
            return
        }
        val deleteLease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        if (deleteLease == null) {
            engineStatus.text = "另一个高负载任务正在使用设备资源，暂时不能删除模型。"
            return
        }
        fun deleteOnWorker(release: () -> Boolean = { true }) {
            try {
                verifyExecutor.execute {
                    val deleted = try {
                        // Never remove model files while a native runtime may still
                        // hold them. A failed release must leave the files untouched.
                        if (index == 1) asrModelManager.invalidateInstalledCache()
                        val filesToDelete = if (index == 1) {
                            val parent = file.absoluteFile.parentFile
                            listOfNotNull(
                                file,
                                parent?.let { File(it, "${file.name}.staging") },
                                parent?.let { File(it, "${file.name}.previous") },
                                parent?.let { File(it, "${OfflineAsrModelManager.ARCHIVE_NAME}.part") }
                            )
                        } else {
                            listOf(file)
                        }
                        release() && filesToDelete.all { target ->
                            if (target.isDirectory) target.deleteRecursively()
                            else !target.exists() || target.delete()
                        }
                    } catch (_: Throwable) { false } finally {
                        deleteLease.close()
                    }
                    runOnUiThread {
                        if (!activityDestroyed) {
                            engineStatus.text = if (deleted) "$name 已删除。可从对应下载入口重新安装。"
                            else "$name 清理未完成；请检查模型状态后重试。"
                            if (deleted) {
                                when (index) {
                                    0 -> {
                                        downloadButton.isEnabled = true
                                        downloadButton.text = "下载本地模型"
                                        modelIntegrityCache.invalidate()
                                    }
                                    1 -> {
                                        asrModelManager.invalidateInstalledCache()
                                        asrDownloadButton.isEnabled = true
                                        asrDownloadButton.text = "下载离线识别模型"
                                        asrStatus.text = "离线 Whisper 模型及未完成的下载文件已删除。"
                                    }
                                    2 -> {
                                        speakerEncoderButton.isEnabled = true
                                        speakerEncoderButton.text = "下载说话人特征模型（约 45 MB）"
                                        voiceStatus.text = "说话人特征模型已删除。"
                                    }
                                    3, 4 -> {
                                        ttsModelButton.isEnabled = true
                                        ttsModelButton.text = "下载语音合成模型（约 1.12 GB）"
                                        engineStatus.text = "ZONOS3 语音模型文件已删除。"
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (error: java.util.concurrent.RejectedExecutionException) {
                deleteLease.close()
                engineStatus.text = "无法启动模型删除任务：" + (error.message ?: "任务队列已关闭")
            }
        }
        when (index) {
            0 -> {
                if (activeDownloadId >= 0L) {
                    if (!tryRemoveManagedDownload(activeDownloadId)) {
                        deleteLease.close()
                        engineStatus.text = "无法取消聊天模型下载；原文件未删除，下载任务记录已保留。"
                        return
                    }
                    activeDownloadId = -1L
                    downloadPrefs.edit().remove("chat_download_id").apply()
                    lastChatDownloadBytes = -1L
                    lastChatDownloadSampleAtMs = 0L
                    mainHandler.removeCallbacks(progressCheck)
                }
                modelIntegrityCache.invalidate()
                try {
                    localEngine.unload { unloaded ->
                        if (!unloaded) {
                            deleteLease.close()
                            runOnUiThread { engineStatus.text = "聊天模型仍在运行，无法删除。" }
                        } else {
                            deleteOnWorker()
                        }
                    }
                } catch (error: java.util.concurrent.RejectedExecutionException) {
                    deleteLease.close()
                    engineStatus.text = "无法卸载聊天模型：" + (error.message ?: "任务队列已关闭")
                }
            }
            1 -> {
                pendingAsrInstallRequest?.cancel()
                pendingAsrInstallRequest = null
                try {
                    // Native Whisper teardown can take time; keep it off the UI thread
                    // and serialize it behind any queued ASR cleanup on its own executor.
                    asrExecutor.execute {
                        val closed = closeAsrEngineSynchronously()
                        if (closed) {
                            asrModelManager.invalidateInstalledCache()
                            val asrParent = file.absoluteFile.parentFile ?: filesDir
                            File(asrParent, OfflineAsrModelManager.ARCHIVE_NAME + ".part").delete()
                            File(asrParent, file.name + ".staging").deleteRecursively()
                            File(asrParent, file.name + ".previous").deleteRecursively()
                            deleteOnWorker()
                        } else {
                            deleteLease.close()
                            runOnUiThread {
                                if (!activityDestroyed) {
                                    engineStatus.text = "离线识别引擎释放失败，模型文件未删除。"
                                }
                            }
                        }
                    }
                } catch (error: java.util.concurrent.RejectedExecutionException) {
                    deleteLease.close()
                    engineStatus.text = "无法启动离线识别模型释放：" + (error.message ?: "任务队列已关闭")
                }
            }
            2 -> {
                if (activeSpeakerEncoderDownloadId >= 0L) {
                    if (!tryRemoveManagedDownload(activeSpeakerEncoderDownloadId)) {
                        deleteLease.close()
                        engineStatus.text = "无法取消说话人模型下载；原文件未删除，下载任务记录已保留。"
                        return
                    }
                    activeSpeakerEncoderDownloadId = -1L
                }
                downloadPrefs.edit().remove("speaker_download_id").apply()
                voicePrefs.edit().remove("speaker_auto_extract_language").remove("speaker_auto_prepare_language").apply()
                deleteOnWorker()
            }
            3, 4 -> {
                pendingTtsModelLoadRequest?.cancel()
                pendingTtsModelLoadRequest = null
                var transferRemovalFailed = false
                if (activeBackboneDownloadId >= 0L) {
                    if (tryRemoveManagedDownload(activeBackboneDownloadId)) {
                        activeBackboneDownloadId = -1L
                        voicePrefs.edit().remove("tts_download_backbone").apply()
                    } else {
                        transferRemovalFailed = true
                    }
                }
                if (activeDecoderDownloadId >= 0L) {
                    if (tryRemoveManagedDownload(activeDecoderDownloadId)) {
                        activeDecoderDownloadId = -1L
                        voicePrefs.edit().remove("tts_download_decoder").apply()
                    } else {
                        transferRemovalFailed = true
                    }
                }
                if (transferRemovalFailed) {
                    voicePrefs.edit()
                        .putBoolean("tts_auto_load_pending", false)
                        .apply()
                    deleteLease.close()
                    engineStatus.text = "无法取消全部语音模型下载；未删除模型文件，剩余下载任务记录已保留。"
                    return
                }
                voicePrefs.edit().remove("tts_download_backbone").remove("tts_download_decoder")
                    .putBoolean("tts_auto_load_pending", false).apply()
                verifiedTtsAssetIds.remove(if (index == 3) "backbone" else "decoder")
                deleteOnWorker {
                    val released = !nativeTtsReady || runCatching {
                        if (!NativeVoiceEngine.ensureLibraryLoaded()) {
                            throw IllegalStateException(NativeVoiceEngine.errorMessage())
                        }
                        NativeVoiceEngine.nativeUnloadTtsRuntime()
                        true
                    }.getOrDefault(false)
                    if (released) nativeTtsReady = false
                    released
                }
            }
        }
    }

    private fun captureModelDeviceSnapshot(): ModelDeviceSnapshot {
        val memoryInfo = android.app.ActivityManager.MemoryInfo()
        (getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(memoryInfo)
        val thermal = if (Build.VERSION.SDK_INT >= 29) {
            runCatching {
                getSystemService(android.os.PowerManager::class.java)?.currentThermalStatus ?: -1
            }.getOrDefault(-1)
        } else -1
        return ModelDeviceSnapshot(
            processPssMb = (android.os.Debug.getPss() / 1024).toInt(),
            availableMemoryMb = (memoryInfo.availMem / (1024L * 1024L)).toInt(),
            lowMemory = memoryInfo.lowMemory,
            thermalStatus = thermal,
            chatResident = ::localEngine.isInitialized && localEngine.isReady,
            asrResident = asrEngine != null,
            ttsResident = nativeTtsReady
        )
    }

    @Volatile private var lastModelPerformanceReport: String? = null
    @Volatile private var lastModelPerformanceAt: Long = 0L
    private val modelPerformancePrefs by lazy {
        getSharedPreferences("model_performance", Context.MODE_PRIVATE)
    }

    private fun restoreLastModelPerformanceReport() {
        if (lastModelPerformanceReport == null) {
            lastModelPerformanceReport = modelPerformancePrefs.getString("last_report", null)
            lastModelPerformanceAt = modelPerformancePrefs.getLong("completed_at", 0L)
        }
    }

    private val sharedTestHistoryLock = Any()

    /**
     * Shared, on-device history for real module/system checks. Keep only the latest
     * 20 entries and never include prompts, audio, embeddings or learning content.
     */
    private fun appendSharedTestHistory(category: String, result: String, detail: String) {
        synchronized(sharedTestHistoryLock) {
            val existing = modelPerformancePrefs.getString("shared_test_history_v1", "[]") ?: "[]"
            val history = runCatching { org.json.JSONArray(existing) }.getOrElse { org.json.JSONArray() }
            val entry = org.json.JSONObject()
                .put("at", System.currentTimeMillis())
                .put("category", category.take(48))
                .put("result", result.take(48))
                .put("detail", detail.take(1200))
            val updated = org.json.JSONArray()
            val start = (history.length() - 19).coerceAtLeast(0)
            for (index in start until history.length()) {
                val previous = history.optJSONObject(index) ?: continue
                updated.put(previous)
            }
            updated.put(entry)
            if (!modelPerformancePrefs.edit().putString("shared_test_history_v1", updated.toString()).commit()) {
                android.util.Log.w("ModelTestHistory", "Unable to persist shared test history entry")
            }
        }
    }

    private fun showSharedTestHistory() {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val history = runCatching {
            org.json.JSONArray(modelPerformancePrefs.getString("shared_test_history_v1", "[]") ?: "[]")
        }.getOrElse { org.json.JSONArray() }
        val content = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
        }
        if (history.length() == 0) {
            content.addView(android.widget.TextView(this).apply {
                text = "还没有测试记录。完成系统测试或独立模块检查后，结果会保存在这里。"
                textSize = 14f
                setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            })
        } else {
            for (index in history.length() - 1 downTo 0) {
                val entry = history.optJSONObject(index) ?: continue
                val at = entry.optLong("at", 0L)
                val timestamp = if (at > 0L) {
                    java.text.DateFormat.getDateTimeInstance().format(java.util.Date(at))
                } else "时间未知"
                content.addView(android.widget.TextView(this).apply {
                    text = "${entry.optString("category", "测试")} · ${entry.optString("result", "未知")}\n$timestamp\n${entry.optString("detail", "")}"
                    textSize = 13f
                    setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                    setPadding(0, dp(9), 0, dp(9))
                })
                if (index > 0) content.addView(View(this).apply {
                    setBackgroundColor(AppDesignSystem.Colors.border.toInt())
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
            }
        }
        AlertDialog.Builder(this)
            .setTitle("共享测试历史（最近 20 条）")
            .setView(ScrollView(this).apply { addView(content) })
            .setPositiveButton("关闭", null)
            .show()
    }

    /**
     * Persist a truthful snapshot of the cases represented by the legacy one-tap
     * coexistence probe. Unexecuted suites remain Not tested; synthetic ASR audio
     * is explicitly not treated as Italian recognition-quality evidence.
     */
    private fun persistOneTapTestEvidence(
        startedAtEpochMs: Long,
        ttsGenerationPassed: Boolean?,
        ttsGenerationNote: String?,
        ttsGenerationStartedAtEpochMs: Long?,
        ttsGenerationDurationMs: Long?,
        cancelled: Boolean
    ) {
        val completedAt = System.currentTimeMillis()
        val appVersion = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull()
        val results = TestCenterPlan.fullSystemCases.map { definition ->
            val outcome = when (definition.id) {
                "TTS-NATIVE-PCM" -> when {
                    ttsGenerationPassed == true -> TestCenterOutcome.PASSED
                    cancelled -> TestCenterOutcome.CANCELLED
                    ttsGenerationNote?.startsWith("真实 PCM 生成未通过") == true ->
                        TestCenterOutcome.FAILED
                    ttsGenerationNote?.startsWith("未执行") == true ||
                        ttsGenerationNote == "未执行真实语音生成。" ->
                        TestCenterOutcome.SKIPPED
                    else -> TestCenterOutcome.NOT_TESTED
                }
                "TTS-PLAYBACK-STATE", "TTS-AUDIBLE-QUALITY" ->
                    TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK
                else -> TestCenterOutcome.NOT_TESTED
            }
            val reason = when (definition.id) {
                "TTS-NATIVE-PCM" -> ttsGenerationNote
                "TTS-PLAYBACK-STATE" ->
                    "自动化探针不能替代 ROG Phone 7 上的真实播放状态检查。"
                "TTS-AUDIBLE-QUALITY" ->
                    "语音自然度、音量和可懂度必须由实机听测确认。"
                "ASR-IT-INFERENCE" ->
                    "本轮使用合成信号检查推理调用，不代表真实意大利语识别或准确率。"
                else -> "本轮尚未执行该独立测试用例。"
            }
            val evidence = if (
                definition.id == "TTS-NATIVE-PCM" &&
                ttsGenerationPassed == true
            ) TestCenterEvidence.AUTOMATED else TestCenterEvidence.NONE
            val wasExecuted = outcome == TestCenterOutcome.PASSED ||
                outcome == TestCenterOutcome.FAILED ||
                outcome == TestCenterOutcome.SKIPPED ||
                outcome == TestCenterOutcome.CANCELLED
            TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = TestCenterPlan.resolveOutcome(definition, outcome, evidence),
                startedAtEpochMs = if (definition.id == "TTS-NATIVE-PCM" && wasExecuted) {
                    ttsGenerationStartedAtEpochMs ?: startedAtEpochMs
                } else null,
                durationMs = if (definition.id == "TTS-NATIVE-PCM" && wasExecuted) {
                    ttsGenerationDurationMs
                } else null,
                reason = reason,
                error = if (outcome == TestCenterOutcome.FAILED) ttsGenerationNote else null,
                evidence = evidence,
                appVersion = appVersion,
                deviceModel = android.os.Build.MODEL,
                androidVersion = android.os.Build.VERSION.RELEASE,
                modelArtifact = if (definition.module == TestCenterModule.TTS) "ZONOS3" else null,
                backend = if (definition.module == TestCenterModule.TTS) "native-zonos3" else null
            )
        }
        val existing = modelPerformancePrefs.getString(
            TestCenterResultLedger.PREFERENCES_KEY, "[]"
        )
        val updated = TestCenterResultLedger.append(existing, results)
        if (!modelPerformancePrefs.edit()
                .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                .commit()
        ) {
            android.util.Log.w("TestCenter", "Unable to persist per-case test evidence")
        }
    }

    private fun persistModelPerformanceReport(
        report: String,
        asrPassed: Boolean? = null,
        ttsPassed: Boolean? = null,
        snapshot: ModelDeviceSnapshot? = null,
        asrLoadMs: Long? = null,
        asrInferenceMs: Long? = null,
        ttsLoadMs: Long? = null,
        testStartedAtEpochMs: Long? = null,
        ttsGenerationPassed: Boolean? = null,
        ttsGenerationNote: String? = null,
        ttsGenerationStartedAtEpochMs: Long? = null,
        ttsGenerationDurationMs: Long? = null,
        testCancelled: Boolean = false
    ) {
        val completedAt = System.currentTimeMillis()
        if (testStartedAtEpochMs != null) {
            persistOneTapTestEvidence(
                testStartedAtEpochMs, ttsGenerationPassed, ttsGenerationNote,
                ttsGenerationStartedAtEpochMs, ttsGenerationDurationMs, testCancelled
            )
        }
        lastModelPerformanceAt = completedAt
        lastModelPerformanceReport = report
        appendSharedTestHistory(
            "系统性能与模型共存",
            when {
                report.contains("取消") -> "用户取消"
                report.contains("性能测试中断") || report.contains("未通过") -> "发现问题/未完全通过"
                else -> "已完成"
            },
            report
        )
        val editor = modelPerformancePrefs.edit()
            .putString("last_report", report)
            .putLong("completed_at", completedAt)
        if (asrPassed == null) editor.remove("asr_passed")
        else editor.putBoolean("asr_passed", asrPassed)
        if (ttsPassed == null) editor.remove("tts_passed")
        else editor.putBoolean("tts_passed", ttsPassed)
        if (snapshot == null) {
            editor.remove("available_memory_mb")
                .remove("process_pss_mb")
                .remove("thermal_status")
                .remove("low_memory")
        } else {
            editor.putInt("available_memory_mb", snapshot.availableMemoryMb)
                .putInt("process_pss_mb", snapshot.processPssMb)
                .putInt("thermal_status", snapshot.thermalStatus)
                .putBoolean("low_memory", snapshot.lowMemory)
        }
        if (asrLoadMs == null) editor.remove("asr_load_ms")
        else editor.putLong("asr_load_ms", asrLoadMs)
        if (asrInferenceMs == null) editor.remove("asr_inference_ms")
        else editor.putLong("asr_inference_ms", asrInferenceMs)
        if (ttsLoadMs == null) editor.remove("tts_load_ms")
        else editor.putLong("tts_load_ms", ttsLoadMs)
        if (!editor.commit()) {
            lastModelPerformanceReport = report + "\n\n本次结果暂未能保存到本机；请保持页面打开并重试。"
        }
    }

    /**
     * Runs the three frozen lightweight activation checks only after a new successful
     * local-model load callback. This is not called on ordinary app startup.
     */
    private fun runModelActivationSmokeChecks(successfulLoadStatus: String) {
        if (!modelActivationProbeInProgress.compareAndSet(false, true)) return
        val identityDefinition = TestCenterPlan.activationCases.first { it.id == "MODEL-ACTIVATION-IDENTITY" }
        val loadDefinition = TestCenterPlan.activationCases.first { it.id == "MODEL-ACTIVATION-LOAD" }
        val inferenceDefinition = TestCenterPlan.activationCases.first { it.id == "MODEL-ACTIVATION-INFERENCE" }

        fun persist(
            definition: TestCaseDefinition,
            outcome: TestCenterOutcome,
            reason: String,
            startedAt: Long? = null,
            durationMs: Long? = null,
            error: String? = null
        ): Boolean {
            val evidence = if (outcome == TestCenterOutcome.PASSED || outcome == TestCenterOutcome.FAILED)
                TestCenterEvidence.AUTOMATED else TestCenterEvidence.NONE
            val result = TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = TestCenterPlan.resolveOutcome(definition, outcome, evidence),
                startedAtEpochMs = startedAt,
                durationMs = durationMs,
                reason = reason,
                error = error,
                evidence = evidence,
                appVersion = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull(),
                deviceModel = android.os.Build.MODEL,
                androidVersion = android.os.Build.VERSION.RELEASE,
                modelArtifact = MODEL_FILE_NAME,
                backend = if (::localEngine.isInitialized) localEngine.backendName else null
            )
            val updated = TestCenterResultLedger.append(
                modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                listOf(result)
            )
            return runCatching {
                modelPerformancePrefs.edit()
                    .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                    .commit()
            }.getOrDefault(false)
        }

        val identityCheckStartedAt = System.currentTimeMillis()
        val identityPassed = runCatching {
            modelFile.isFile && modelFile.length() == MODEL_FILE_BYTES && modelIntegrityCache.isVerified()
        }.getOrDefault(false)
        val identityReason = if (identityPassed) {
            "模型文件存在、大小符合冻结规格，且本机 SHA-256 完整性标记有效。"
        } else {
            "模型文件身份或完整性标记不可用；激活推理不继续。"
        }
        if (!persist(
                identityDefinition,
                if (identityPassed) TestCenterOutcome.PASSED else TestCenterOutcome.FAILED,
                identityReason,
                identityCheckStartedAt,
                null,
                if (identityPassed) null else "modelFilePresent=" + modelFile.isFile +
                    ", sizeMatches=" + (modelFile.length() == MODEL_FILE_BYTES) +
                    ", integrityVerified=" + modelIntegrityCache.isVerified()
            )
        ) android.util.Log.w("TestCenter", "Unable to persist model activation identity result")

        val loadReason = "收到本地模型成功加载回调：" + successfulLoadStatus +
            "；此记录只证明本次运行时初始化，不代表性能基准通过。"
        if (!persist(
                loadDefinition,
                if (identityPassed) TestCenterOutcome.PASSED else TestCenterOutcome.FAILED,
                loadReason,
                error = if (identityPassed) null else "模型身份检查未通过。"
            )
        ) android.util.Log.w("TestCenter", "Unable to persist model activation load result")

        fun finishNotTested(reason: String) {
            val saved = persist(inferenceDefinition, TestCenterOutcome.NOT_TESTED, reason)
            modelActivationProbeInProgress.set(false)
            appendSharedTestHistory(
                "本地模型激活轻量检查",
                if (identityPassed) "推理未测试" else "模型身份失败",
                identityReason + " " + loadReason + " " + reason +
                    if (saved) " 激活推理未执行，结果已记录。" else " 激活推理结果保存失败。"
            )
        }

        if (!identityPassed) {
            finishNotTested("身份检查未通过，跳过最小推理。")
            return
        }
        if (activityDestroyed || !asrActivityForeground || !localEngine.isReady ||
            localEngine.isGenerating || nativeTtsBusy || nativeTtsLoadInProgress ||
            asrBusy || asrRecorder.isCaptureActive() || voiceImportInProgress ||
            voicePrepareInProgress || backupBusy || pendingUserSendAfterModelLoad ||
            AppStorageCoordinator.storageOperationsBlocked
        ) {
            finishNotTested("模型加载完成后设备任务或应用前台状态发生变化；未打断现有工作。")
            return
        }
        val lease = AppWorkGate.tryAcquire(AppWorkGate.Task.CHAT)
        if (lease == null) {
            finishNotTested("设备任务闸门正被其他工作占用；激活推理未启动。")
            return
        }

        val startedAt = System.currentTimeMillis()
        val startedElapsed = android.os.SystemClock.elapsedRealtime()
        val output = StringBuilder()
        val completed = java.util.concurrent.atomic.AtomicBoolean(false)
        fun finishInference(outcome: TestCenterOutcome, reason: String, error: String? = null) {
            if (!completed.compareAndSet(false, true)) return
            val duration = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
            val saved = persist(inferenceDefinition, outcome, reason, startedAt, duration, error)
            lease.close()
            modelActivationProbeInProgress.set(false)
            appendSharedTestHistory(
                "本地模型激活轻量检查",
                when (outcome) {
                    TestCenterOutcome.PASSED -> "通过"
                    TestCenterOutcome.FAILED -> "失败"
                    TestCenterOutcome.CANCELLED -> "已取消"
                    else -> "未测试"
                },
                identityReason + " " + loadReason + " " + reason +
                    if (saved) " 只保存用例结果和性能元数据，未保存提示词或模型回答。" else " 激活推理结果保存失败。"
            )
            mainHandler.post {
                if (!activityDestroyed && asrActivityForeground && ::engineStatus.isInitialized) {
                    engineStatus.text = "本地模型激活检查：" +
                        if (outcome == TestCenterOutcome.PASSED) "通过" else if (outcome == TestCenterOutcome.FAILED) "发现问题" else "未完成"
                }
            }
        }

        try {
            localEngine.sendStreaming(
                text = AiProviderTestPolicy.offlineCase.prompt,
                memoryContext = "",
                onChunk = { chunk ->
                    if (!completed.get()) synchronized(output) { output.append(chunk) }
                },
                onDone = {
                    val response = synchronized(output) { output.toString() }
                    val evaluation = AiProviderTestPolicy.evaluate("AI-T05", response)
                    finishInference(
                        if (evaluation.passed) TestCenterOutcome.PASSED else TestCenterOutcome.FAILED,
                        "自动激活最小推理：" + evaluation.reason,
                        if (evaluation.passed) null else "输出未覆盖固定离线回答要求。"
                    )
                },
                onError = { failure ->
                    finishInference(
                        TestCenterOutcome.FAILED,
                        "自动激活推理失败：" + (failure.message ?: failure.javaClass.simpleName),
                        failure.message
                    )
                },
                onCancelled = {
                    finishInference(TestCenterOutcome.CANCELLED, "应用生命周期或模型运行时取消了激活推理。")
                },
                requestStartedAtElapsedMs = startedElapsed
            )
        } catch (failure: Throwable) {
            finishInference(
                TestCenterOutcome.FAILED,
                "无法启动自动激活推理：" + (failure.message ?: failure.javaClass.simpleName),
                failure.message
            )
        }
    }

    private fun showAiRoutingTestMenu() {
        AlertDialog.Builder(this).setTitle("AI 推理测试")
            .setMessage("AI-T01～T04：选择一个已单独授权的云端服务商，依次发送 4 条固定合成提示词。\nAI-T05：只在本机 Qwen 上执行离线回答，不发送网络请求。\n配置诊断不会发送提示词。")
            .setNegativeButton("本地 Qwen · T05"){_,_->runTestCenterLocalModelInferenceCheck()}
            .setNeutralButton("配置诊断"){_,_->showAiRoutingReadiness()}
            .setPositiveButton("云端 · T01～T04"){_,_->showAiCloudProviderSelection()}
            .show()
    }
    private fun showAiCloudProviderSelection() {
        val gemini=runCatching{cloudProviderCredentialStore.remoteState(CloudTutorProvider.GEMINI)}.getOrNull()
        val groq=runCatching{cloudProviderCredentialStore.remoteState(CloudTutorProvider.GROQ)}.getOrNull()
        val choices=mutableListOf<CloudTutorProvider>()
        if(gemini?.isEligible()==true)choices+=CloudTutorProvider.GEMINI
        if(groq?.isEligible()==true)choices+=CloudTutorProvider.GROQ
        val message=buildString{
            append("每次只测试一个服务商，Gemini 与 Groq 的结果完全分开。")
            append("\nGemini：").append(if(gemini?.isEligible()==true)"已授权且可测试" else "未满足启用、授权、密钥、免费方案或额度条件")
            append("\nGroq：").append(if(groq?.isEligible()==true)"已授权且可测试" else "未满足启用、授权、密钥、免费方案或额度条件")
            append("\n\n不可用的服务商不会被自动启用，也不会被静默切换。")
        }
        if(choices.isEmpty()){
            AlertDialog.Builder(this).setTitle("没有可测试的云端服务商")
                .setMessage(message+"\n请先在云端模型设置中完成对应服务商的独立配置。")
                .setPositiveButton("关闭",null).show();return
        }
        val labels=choices.map{if(it==CloudTutorProvider.GEMINI)"Gemini（4 次固定请求）" else "Groq（4 次固定请求）"}.toTypedArray()
        AlertDialog.Builder(this).setTitle("选择本轮测试服务商").setMessage(message)
            .setItems(labels){_,which->showAiCloudTestConfirmation(choices[which])}
            .setNegativeButton("取消",null).show()
    }
    private fun showAiCloudTestConfirmation(provider:CloudTutorProvider) {
        val state=runCatching{cloudProviderCredentialStore.remoteState(provider)}.getOrNull()
        if(state?.isEligible()!=true){
            AlertDialog.Builder(this).setTitle("服务商状态已变化")
                .setMessage("该服务商当前不再满足启用、数据授权、密钥、免费方案确认和额度条件。没有发送请求。")
                .setPositiveButton("关闭",null).show();return
        }
        val providerName=if(provider==CloudTutorProvider.GEMINI)"Gemini" else "Groq"
        AlertDialog.Builder(this).setTitle("确认发送固定测试请求")
            .setMessage("即将向 "+providerName+" 单独发送 4 次请求（AI-T01～T04），可能消耗该服务商的免费额度或令牌配额。\n\n"+
                "只发送应用内固定的合成意大利语教学提示词；不会发送你的聊天记录、学习记忆、词库、图片、录音或声音档案。\n\n不会自动改用另一个服务商。")
            .setNegativeButton("取消",null)
            .setPositiveButton("确认发送 4 次请求"){_,_->runAiCloudProviderTestSuite(provider)}
            .show()
    }
    private fun runAiCloudProviderTestSuite(provider: CloudTutorProvider) {
        if (activeTestCenterOrchestrator?.isRunning() == true) {
            AlertDialog.Builder(this)
                .setTitle("统一测试正在运行")
                .setMessage("请等待当前测试流程结束，或先取消当前测试；本轮云端请求没有启动。")
                .setPositiveButton("关闭", null)
                .show()
            return
        }
        val providerName = if (provider == CloudTutorProvider.GEMINI) "Gemini" else "Groq"
        val runStartedAtEpochMs = System.currentTimeMillis()
        val cases = AiProviderTestPolicy.cloudCases
        val definitions = cases.map { testCase ->
            TestCenterPlan.fullSystemCases.first { it.id == testCase.id }
        }
        var preflightReason: String? = null
        val initialState = runCatching { cloudProviderCredentialStore.remoteState(provider) }.getOrNull()
        val initialKey = runCatching { cloudProviderCredentialStore.loadApiKey(provider) }.getOrNull()
        when {
            initialState?.isEligible() != true || initialKey.isNullOrBlank() ->
                preflightReason = "启动前复核发现 $providerName 未满足授权或凭据条件；没有发送任何请求。"
            activityDestroyed || !asrActivityForeground ||
                cloudTutorProviderClient.isGenerating ||
                (::localEngine.isInitialized && localEngine.isGenerating) ||
                nativeTtsBusy || nativeTtsLoadInProgress || asrBusy || asrRecorder.isCaptureActive() ||
                voiceImportInProgress || voicePrepareInProgress || backupBusy ||
                AppStorageCoordinator.storageOperationsBlocked ->
                preflightReason = "应用当前正在执行其他任务或不适合发起云端测试；没有打断现有任务。"
        }
        val lease = if (preflightReason == null) {
            AppWorkGate.tryAcquire(AppWorkGate.Task.CHAT)
        } else null
        if (preflightReason == null && lease == null) {
            preflightReason = "设备任务闸门正被其他工作占用；没有启动云端测试。"
        }
        if (lease != null) testCenterCloudLease = lease

        val leaseReleased = java.util.concurrent.atomic.AtomicBoolean(false)
        fun releaseLease() {
            if (!leaseReleased.compareAndSet(false, true)) return
            if (testCenterCloudLease === lease) testCenterCloudLease = null
            lease?.close()
        }
        val blockedReason = java.util.concurrent.atomic.AtomicReference(preflightReason)
        val currentHandle = java.util.concurrent.atomic.AtomicReference<CloudTutorProviderClient.RequestHandle?>(null)

        fun result(
            definition: TestCaseDefinition,
            outcome: TestCenterOutcome,
            reason: String,
            startedAt: Long? = null,
            durationMs: Long? = null,
            error: String? = null
        ): TestCaseResult {
            val evidence = if (
                outcome == TestCenterOutcome.PASSED || outcome == TestCenterOutcome.FAILED
            ) TestCenterEvidence.AUTOMATED else TestCenterEvidence.NONE
            return TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = outcome,
                startedAtEpochMs = startedAt,
                durationMs = durationMs,
                reason = reason,
                error = error,
                evidence = evidence,
                appVersion = runCatching {
                    packageManager.getPackageInfo(packageName, 0).versionName
                }.getOrNull(),
                deviceModel = android.os.Build.MODEL,
                androidVersion = android.os.Build.VERSION.RELEASE,
                modelArtifact = if (provider == CloudTutorProvider.GEMINI) {
                    CloudTutorProviderClient.GEMINI_MODEL
                } else {
                    CloudTutorProviderClient.GROQ_MODEL
                },
                backend = provider.name.lowercase(Locale.ROOT)
            )
        }

        val runners = cases.associate { testCase ->
            val definition = definitions.first { it.id == testCase.id }
            definition.id to object : TestCenterOrchestrator.Runner {
                override fun run(
                    definition: TestCaseDefinition,
                    completion: (TestCaseResult) -> Unit
                ) {
                    blockedReason.get()?.let { reason ->
                        completion(result(definition, TestCenterOutcome.NOT_TESTED, reason))
                        return
                    }
                    val state = runCatching {
                        cloudProviderCredentialStore.remoteState(provider)
                    }.getOrNull()
                    val apiKey = runCatching {
                        cloudProviderCredentialStore.loadApiKey(provider)
                    }.getOrNull()
                    if (state?.isEligible() != true || apiKey.isNullOrBlank()) {
                        val reason = "服务商授权或凭据状态在测试过程中发生变化；没有发送本项请求。"
                        blockedReason.compareAndSet(null, reason)
                        completion(result(definition, TestCenterOutcome.NOT_TESTED, reason))
                        return
                    }
                    if (activityDestroyed || !asrActivityForeground ||
                        (::localEngine.isInitialized && localEngine.isGenerating) ||
                        nativeTtsBusy || nativeTtsLoadInProgress || asrBusy ||
                        asrRecorder.isCaptureActive() || voiceImportInProgress ||
                        voicePrepareInProgress || backupBusy ||
                        AppStorageCoordinator.storageOperationsBlocked
                    ) {
                        val reason = "应用状态已变化或其他任务开始运行；为避免并发，本项及后续云端请求未发送。"
                        blockedReason.compareAndSet(null, reason)
                        completion(result(definition, TestCenterOutcome.NOT_TESTED, reason))
                        return
                    }

                    val startedAt = System.currentTimeMillis()
                    val firstChunkAt = java.util.concurrent.atomic.AtomicLong(0L)
                    val output = StringBuilder()
                    val once = java.util.concurrent.atomic.AtomicBoolean(false)
                    var requestHandle: CloudTutorProviderClient.RequestHandle? = null
                    requestHandle = cloudTutorProviderClient.stream(
                        provider = provider,
                        apiKey = apiKey,
                        prompt = TutorPromptPolicy.build(
                            userMessage = testCase.prompt,
                            depth = TutorDepth.DEEP,
                            learnerLevel = "A1",
                            focus = "固定 AI 测试",
                            memoryContext = ""
                        ),
                        cancelPrevious = false,
                        callbacks = CloudTutorProviderClient.Callbacks(
                            onChunk = { chunk ->
                                firstChunkAt.compareAndSet(0L, System.currentTimeMillis())
                                synchronized(output) { output.append(chunk) }
                            },
                            onComplete = {
                                mainHandler.post {
                                    if (!once.compareAndSet(false, true)) return@post
                                    currentHandle.compareAndSet(requestHandle, null)
                                    if (testCenterCloudCancellation === requestHandle) {
                                        testCenterCloudCancellation = null
                                    }
                                    val response = synchronized(output) { output.toString() }
                                    val evaluation = AiProviderTestPolicy.evaluate(testCase.id, response)
                                    val completedAt = System.currentTimeMillis()
                                    val firstChunkMs = firstChunkAt.get().takeIf { it > 0L }
                                        ?.let { (it - startedAt).coerceAtLeast(0L) }
                                    val reason = evaluation.reason +
                                        (firstChunkMs?.let { " 首块响应 $it ms。" } ?: " 未收到首块时间戳。")
                                    completion(
                                        result(
                                            definition,
                                            if (evaluation.passed) TestCenterOutcome.PASSED else TestCenterOutcome.FAILED,
                                            reason,
                                            startedAt,
                                            (completedAt - startedAt).coerceAtLeast(0L),
                                            if (evaluation.passed) null else "关键内容覆盖检查未通过。"
                                        )
                                    )
                                }
                            },
                            onError = { failure ->
                                mainHandler.post {
                                    if (!once.compareAndSet(false, true)) return@post
                                    currentHandle.compareAndSet(requestHandle, null)
                                    if (testCenterCloudCancellation === requestHandle) {
                                        testCenterCloudCancellation = null
                                    }
                                    if (failure.quotaLimited) {
                                        runCatching { cloudProviderCredentialStore.markQuotaExhausted(provider) }
                                    }
                                    val reason = "$providerName 请求失败；未自动重试或切换服务商。"
                                    val errorDetail = failure.httpStatus?.let {
                                        "HTTP $it；${failure.message}"
                                    } ?: failure.message
                                    blockedReason.compareAndSet(
                                        null,
                                        "前一项 $providerName 请求失败；为避免重复消耗配额，后续固定用例未发送。"
                                    )
                                    completion(
                                        result(
                                            definition,
                                            TestCenterOutcome.FAILED,
                                            reason,
                                            startedAt,
                                            (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                                            errorDetail
                                        )
                                    )
                                }
                            },
                            onCancelled = {
                                mainHandler.post {
                                    if (!once.compareAndSet(false, true)) return@post
                                    currentHandle.compareAndSet(requestHandle, null)
                                    if (testCenterCloudCancellation === requestHandle) {
                                        testCenterCloudCancellation = null
                                    }
                                    blockedReason.compareAndSet(
                                        null,
                                        "当前云端请求已取消；本轮后续用例未发送。"
                                    )
                                    completion(
                                        result(
                                            definition,
                                            TestCenterOutcome.CANCELLED,
                                            "用户或应用生命周期取消了当前云端请求。",
                                            startedAt,
                                            (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
                                        )
                                    )
                                }
                            }
                        )
                    )
                    currentHandle.set(requestHandle)
                    testCenterCloudCancellation = requestHandle
                }

                override fun cancel() {
                    currentHandle.getAndSet(null)?.cancel()
                }
            }
        }

        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        val progress = TextView(this).apply {
            text = "正在准备 $providerName 的四项固定测试…"
            textSize = 14f
            setPadding(0, 0, 0, dp(8))
        }
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = definitions.size
            this.progress = 0
        }
        val details = TextView(this).apply {
            text = preflightReason ?: "仅发送固定合成意大利语教学提示词；不发送聊天记录、学习记忆、图片、录音或声音档案。"
            textSize = 12f
            setPadding(0, dp(10), 0, 0)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(8))
            addView(progress)
            addView(progressBar)
            addView(details)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("$providerName · AI-T01～T04")
            .setView(content)
            .setNegativeButton("取消测试", null)
            .setPositiveButton("关闭", null)
            .create()

        val orchestrator = TestCenterOrchestrator(
            java.util.concurrent.Executor { command -> mainHandler.post(command) },
            object : TestCenterOrchestrator.Listener {
                override fun onProgress(
                    index: Int,
                    total: Int,
                    definition: TestCaseDefinition
                ) {
                    if (activityDestroyed || !dialog.isShowing) return
                    progress.text = "正在执行第 $index/$total 项：${definition.id} · ${definition.title}"
                    progressBar.progress = index - 1
                }

                override fun onCaseResult(
                    index: Int,
                    total: Int,
                    result: TestCaseResult
                ) {
                    val updated = TestCenterResultLedger.append(
                        modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                        listOf(result)
                    )
                    val saved = runCatching {
                        modelPerformancePrefs.edit()
                            .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                            .commit()
                    }.getOrDefault(false)
                    if (saved) {
                        appendSharedTestHistory(
                            "$providerName 固定 AI 测试 · ${result.caseId}",
                            when (result.outcome) {
                                TestCenterOutcome.PASSED -> "通过"
                                TestCenterOutcome.FAILED -> "失败"
                                TestCenterOutcome.NOT_TESTED -> "未测试"
                                TestCenterOutcome.SKIPPED -> "已跳过"
                                TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK -> "待真机"
                                TestCenterOutcome.CANCELLED -> "已取消"
                            },
                            result.reason ?: "无详细信息"
                        )
                    } else {
                        android.util.Log.w("TestCenter", "Unable to persist ${result.caseId}")
                    }
                    if (!activityDestroyed && dialog.isShowing) {
                        details.text = "已完成 $index/$total 项 · ${result.caseId} · ${result.outcome}" +
                            if (saved) "" else "\n警告：本项证据未能写入本机历史。"
                        progressBar.progress = index
                    }
                }

                override fun onComplete(results: List<TestCaseResult>) {
                    persistTestCenterRunSummary("$providerName 固定 AI 测试", results, runStartedAtEpochMs)
                    activeTestCenterOrchestrator = null
                    releaseLease()
                    testCenterCloudCancellation = null
                    val summary = TestCenterPlan.summarize(results)
                    val summaryText = "通过 ${summary.passed} 项，失败 ${summary.failed} 项，未测试 ${summary.notTested} 项，取消 ${summary.cancelled} 项。"
                    appendSharedTestHistory(
                        "$providerName 固定 AI 测试",
                        summaryText,
                        "四项固定提示词已由统一测试调度器串行处理；只记录判定和性能元数据，不保存提示词或模型回复。"
                    )
                    if (activityDestroyed || isFinishing || isDestroyed || !dialog.isShowing) return
                    progress.text = "$providerName 云端测试完成。"
                    details.text = summaryText + "\n只有实际获得响应并通过内容检查的用例才会显示通过。"
                    progressBar.progress = progressBar.max
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).apply {
                        text = "关闭"
                        isEnabled = true
                        setOnClickListener { dialog.dismiss() }
                    }
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                }
            }
        )
        activeTestCenterOrchestrator = orchestrator
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                if (orchestrator.isRunning()) {
                    orchestrator.cancel()
                    progress.text = "正在取消测试并关闭当前服务请求…"
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
                } else {
                    dialog.dismiss()
                }
            }
        }
        dialog.setOnDismissListener {
            if (orchestrator.isRunning()) orchestrator.cancel()
        }
        dialog.show()
        val started = orchestrator.start(
            definitions,
            runners,
            authorizedCloudCaseIds = cases.map { it.id }.toSet()
        )
        if (!started) {
            activeTestCenterOrchestrator = null
            releaseLease()
            progress.text = "无法启动 $providerName 云端测试。"
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = true
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
        }
    }

    /**
     * Read-only AI route preflight. It inspects persisted provider consent/configuration
     * and local model residency without sending prompts, consuming provider quota,
     * changing settings, or treating configuration readiness as an inference pass.
     */
    private fun showAiRoutingReadiness() {
        val gemini = runCatching {
            cloudProviderCredentialStore.remoteState(CloudTutorProvider.GEMINI)
        }
        val groq = runCatching {
            cloudProviderCredentialStore.remoteState(CloudTutorProvider.GROQ)
        }
        val localReady = ::localEngine.isInitialized && localEngine.isReady

        fun providerLine(name: String, state: Result<RemoteProviderState>): String {
            val value = state.getOrNull() ?: return "$name：配置读取失败，请检查本机凭据存储。"
            val eligible = value.isEligible()
            return buildString {
                append(name).append("：")
                append(if (eligible) "已授权且可用" else "暂不可用")
                append("\n  启用：").append(if (value.enabled) "是" else "否")
                append("；数据授权：").append(if (value.consentGranted) "是" else "否")
                append("；免费方案确认：").append(if (value.freeTierOnlyConfirmed) "是" else "否")
                append("；密钥配置：").append(if (value.configured) "已配置" else "未配置")
                if (value.quotaExhausted) append("；本地限额暂停：是")
            }
        }

        val route = if (gemini.isSuccess && groq.isSuccess) {
            CloudAiRouterPolicy.select(
                gemini = gemini.getOrThrow(),
                groq = groq.getOrThrow(),
                localQwenReady = localReady
            )
        } else null
        val message = buildString {
            append(providerLine("Gemini", gemini))
            append("\n\n").append(providerLine("Groq", groq))
            append("\n\n本地 Qwen：").append(if (localReady) "已加载" else "未加载")
            append("\n\n当前路由：")
            append(route?.provider?.name ?: "暂无可用模型")
            route?.reason?.takeIf { it.isNotBlank() }?.let {
                append("\n").append(it)
            }
            append("\n\n这是只读配置检查，不会发送任何测试提示词，也不代表 AI-T01～T05 推理测试已通过。")
        }
        AlertDialog.Builder(this)
            .setTitle("AI 路由配置检查")
            .setMessage(message)
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun runTestCenterSuite(
        cases: List<TestCaseDefinition> = TestCenterPlan.fullSystemCases,
        title: String = "统一全系统测试"
    ) {
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        if (activeTestCenterOrchestrator?.isRunning() == true) {
            AlertDialog.Builder(this)
                .setTitle("统一测试正在运行")
                .setMessage("请等待当前测试流程结束，或使用运行窗口中的取消按钮。")
                .setPositiveButton("关闭", null)
                .show()
            return
        }
        val definitions = cases
        val runStartedAtEpochMs = System.currentTimeMillis()
        val progress = TextView(this).apply {
            text = "正在准备测试流程…"
            textSize = 14f
            setPadding(0, 0, 0, dp(8))
        }
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = definitions.size
            this.progress = 0
        }
        val details = TextView(this).apply {
            text = "本次用例：${definitions.size} 项。云端 AI 用例需要单独授权；麦克风和听感项目需要现场操作。"
            textSize = 12f
            setPadding(0, dp(10), 0, 0)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(8))
            addView(progress)
            addView(progressBar)
            addView(details)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setView(content)
            .setNegativeButton("取消", null)
            .setPositiveButton("关闭", null)
            .create()
        fun callbackRunner(
            action: ((TestCaseResult) -> Unit) -> Unit,
            cancelAction: () -> Unit = {}
        ) = object : TestCenterOrchestrator.Runner {
            override fun run(
                definition: TestCaseDefinition,
                completion: (TestCaseResult) -> Unit
            ) = action(completion)
            override fun cancel() = cancelAction()
        }

        val storageRunner = callbackRunner(action = { done -> runStoragePersistenceCheck(done) })
        val asrModelRunner = callbackRunner(
            action = { done -> runTestCenterAsrModelLoadCheck(done) },
            cancelAction = { testCenterAsrModelLoadCancellation?.set(true) }
        )
        val ocrRunner = callbackRunner(
            action = { done -> runTestCenterOcrCheck(done) },
            cancelAction = { cancelTestCenterOcrProbe() }
        )
        val speakerReadbackRunner = callbackRunner(action = { done ->
            runTestCenterSpeakerProfileReadbackCheck(done)
        })
        val ttsResultCache = java.util.concurrent.atomic.AtomicReference<TestCaseResult?>(null)
        val ttsRunner = object : TestCenterOrchestrator.Runner {
            override fun run(definition: TestCaseDefinition, completion: (TestCaseResult) -> Unit) {
                val cached = ttsResultCache.get()
                if (cached != null) {
                    completion(cached)
                } else {
                    runTestCenterTtsPcmCheck(onComplete = { result ->
                        ttsResultCache.compareAndSet(null, result)
                        completion(ttsResultCache.get() ?: result)
                    })
                }
            }
            override fun cancel() = cancelTestCenterTtsProbe()
        }
        val localInferenceCache = java.util.concurrent.atomic.AtomicReference<TestCaseResult?>(null)
        val localInferenceRunner = object : TestCenterOrchestrator.Runner {
            override fun run(definition: TestCaseDefinition, completion: (TestCaseResult) -> Unit) {
                val cached = localInferenceCache.get()
                if (cached != null) {
                    completion(cached)
                } else {
                    runTestCenterLocalModelInferenceCheck { result ->
                        localInferenceCache.compareAndSet(null, result)
                        completion(localInferenceCache.get() ?: result)
                    }
                }
            }
            override fun cancel() = cancelTestCenterLocalModelProbe()
        }
        val stabilityRunner = callbackRunner(
            action = { done -> runTestCenterStabilityCancellationCheck(done) },
            cancelAction = {
                testCenterStabilityLifecycleCancelled?.set(true)
                testCenterStabilityCancellation?.set(true)
                if (::localEngine.isInitialized) runCatching { localEngine.cancelGeneration() }
            }
        )
        val localModelLoadRunner = callbackRunner(action = { done ->
            runTestCenterLocalModelLoadReadinessCheck(done)
        })
        val speakerTtsRunner = callbackRunner(action = { done ->
            runTestCenterSpeakerTtsUsabilityCheck(done)
        })
        val runners = mapOf(
            "STORAGE-PERSISTENCE" to storageRunner,
            "ASR-MODEL-LOAD" to asrModelRunner,
            "TTS-NATIVE-PCM" to ttsRunner,
            "SPEAKER-TTS-USABILITY" to speakerTtsRunner,
            "SPEAKER-IMPORT-READBACK" to speakerReadbackRunner,
            "OCR-LOCAL-IMAGE" to ocrRunner,
            "AI-T05" to localInferenceRunner,
            "LOCAL-MODEL-LOAD" to localModelLoadRunner,
            "LOCAL-MODEL-INFERENCE" to localInferenceRunner,
            "STABILITY-CANCELLATION" to stabilityRunner
        )
        val orchestrator = TestCenterOrchestrator(
            java.util.concurrent.Executor { command -> mainHandler.post(command) },
            object : TestCenterOrchestrator.Listener {
                override fun onProgress(
                    index: Int,
                    total: Int,
                    definition: TestCaseDefinition
                ) {
                    if (activityDestroyed || !dialog.isShowing) return
                    progress.text = "正在执行 $index/$total：${definition.title}"
                    progressBar.progress = index - 1
                }

                override fun onCaseResult(
                    index: Int,
                    total: Int,
                    result: TestCaseResult
                ) {
                    val updated = TestCenterResultLedger.append(
                        modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                        listOf(result)
                    )
                    val saved = runCatching {
                        modelPerformancePrefs.edit()
                            .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                            .commit()
                    }.getOrDefault(false)
                    if (saved) {
                        appendSharedTestHistory(
                            "${title} · ${result.caseId}",
                            when (result.outcome) {
                                TestCenterOutcome.PASSED -> "通过"
                                TestCenterOutcome.FAILED -> "失败"
                                TestCenterOutcome.NOT_TESTED -> "未测试"
                                TestCenterOutcome.SKIPPED -> "已跳过"
                                TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK -> "待真机检查"
                                TestCenterOutcome.CANCELLED -> "已取消"
                            },
                            result.reason ?: "无详细信息"
                        )
                    }
                    if (!activityDestroyed && dialog.isShowing) {
                        details.text = "已完成 $index/$total 项 · 本项：${result.caseId} · ${result.outcome}" +
                            if (saved) "" else "\n警告：本项证据未能写入本机历史。"
                        progressBar.progress = index
                    }
                }

                override fun onComplete(results: List<TestCaseResult>) {
                    persistTestCenterRunSummary(title, results, runStartedAtEpochMs)
                    activeTestCenterOrchestrator = null
                    if (activityDestroyed || isFinishing || isDestroyed || !dialog.isShowing) return
                    val summary = TestCenterPlan.summarize(results)
                    progress.text = when (summary.outcome) {
                        TestCenterOutcome.PASSED -> "${title}完成：全部通过。"
                        TestCenterOutcome.FAILED -> "${title}完成：存在失败项目。"
                        TestCenterOutcome.CANCELLED -> "${title}已取消。"
                        TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK -> "${title}完成：仍有项目需要真机检查。"
                        TestCenterOutcome.SKIPPED -> "${title}完成：所有项目均已跳过。"
                        else -> "${title}完成：仍有项目未测试或已跳过。"
                    }
                    details.text = "通过 ${summary.passed} · 失败 ${summary.failed} · 未测试 ${summary.notTested} · 跳过 ${summary.skipped} · 待真机 ${summary.needsPhysicalDevice} · 取消 ${summary.cancelled} / 共 ${summary.total} 项。" +
                        "\n只有全部项目通过且证据齐全，才会形成完整通过结论。"
                    progressBar.progress = progressBar.max
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).apply {
                        text = "关闭"
                        isEnabled = true
                        setOnClickListener { dialog.dismiss() }
                    }
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                }
            }
        )
        activeTestCenterOrchestrator = orchestrator
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                if (orchestrator.isRunning()) {
                    orchestrator.cancel()
                    progress.text = "正在取消测试并整理剩余项目…"
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
                } else {
                    dialog.dismiss()
                }
            }
        }
        dialog.setOnDismissListener {
            if (orchestrator.isRunning()) orchestrator.cancel()
        }
        dialog.show()
        val started = orchestrator.start(
            definitions,
            runners
        )
        if (!started) {
            activeTestCenterOrchestrator = null
            progress.text = "无法启动测试流程。"
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
        }
    }

    private fun showTestCenterModuleDetails(module: TestCenterModule) {
        fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
        val allResults = TestCenterResultLedger.decode(
            modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]")
        )
        val latestByCase = TestCenterPlan.latestCompatibleResults(
            TestCenterPlan.individualModuleCases(module),
            allResults
        )
        val moduleResults = TestCenterPlan.individualModuleCases(module).map { definition ->
            latestByCase[definition.id] ?: TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = TestCenterOutcome.NOT_TESTED
            )
        }
        val summary = TestCenterPlan.summarize(moduleResults)
        fun outcomeLabel(outcome: TestCenterOutcome) = when (outcome) {
            TestCenterOutcome.PASSED -> "通过"
            TestCenterOutcome.FAILED -> "失败"
            TestCenterOutcome.NOT_TESTED -> "未测试"
            TestCenterOutcome.SKIPPED -> "已跳过"
            TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK -> "需要真机检查"
            TestCenterOutcome.CANCELLED -> "已取消"
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 12, 20, 16)
        }
        content.addView(TextView(this).apply {
            text = "本模块：通过 ${summary.passed} · 失败 ${summary.failed} · 未测试 ${summary.notTested} · 跳过 ${summary.skipped} · 待真机 ${summary.needsPhysicalDevice}"
            textSize = 13f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            setPadding(0, 0, 0, 12)
        })
        val missingModels = missingLocalModelsForModule(module)
        if (missingModels.isNotEmpty()) {
            val noticePanel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                setBackgroundColor(AppDesignSystem.Colors.surfaceMuted.toInt())
            }
            noticePanel.addView(TextView(this).apply {
                text = "缺少模型：${missingModels.joinToString("、")}。对应检查在模型下载并校验通过前无法运行。"
                textSize = 12f
                setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                setPadding(0, 0, 0, dp(8))
            })
            noticePanel.addView(android.widget.Button(this).apply {
                text = "打开模型管理下载 / 校验"
                isAllCaps = false
                AppDesignSystem.styleToolButton(this@MainActivity, this)
                setOnClickListener { showModelManagement() }
            })
            content.addView(noticePanel, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(8)
            })
        }
        TestCenterPlan.individualModuleCases(module).forEach { definition ->
            val result = latestByCase[definition.id]
            val status = result?.let { outcomeLabel(it.outcome) } ?: "未测试"
            val evidence = result?.evidence?.name ?: "NONE"
            val reason = result?.reason?.takeIf { it.isNotBlank() }
            content.addView(TextView(this).apply {
                text = "${definition.title}\n${definition.id} · $status · 证据：$evidence" +
                    (reason?.let { "\n$it" } ?: "")
                textSize = 13f
                setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                setPadding(0, 10, 0, 10)
            })
            content.addView(View(this).apply {
                setBackgroundColor(AppDesignSystem.Colors.border.toInt())
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))
        }
        if (module == TestCenterModule.AI_ROUTING) {
            content.addView(TextView(this).apply {
                text = "云端 AI（T01–T04）不会随全系统或普通模块测试自动联网。需要单独选择 Gemini 或 Groq，并再次确认请求与额度。"
                textSize = 12f
                setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
                setPadding(0, 14, 0, 6)
            })
            content.addView(android.widget.Button(this).apply {
                text = "选择服务商并运行云端 T01–T04"
                isAllCaps = false
                contentDescription = "单独授权并运行 Gemini 或 Groq 的四项固定云端 AI 测试"
                setOnClickListener { showAiCloudProviderSelection() }
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48)
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(8)
            })
        }
        if (module == TestCenterModule.TTS) {
            content.addView(TextView(this).apply {
                text = "这项检查会使用已保存的声音档案生成一小段本地语音，并通过 AudioTrack 实际播放。只有点击确认后才会发声；它检查播放链路，不替代主观音质听测。"
                textSize = 12f
                setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
                setPadding(0, 14, 0, 6)
            })
            content.addView(android.widget.Button(this).apply {
                text = "播放原生测试语音并检查状态"
                isAllCaps = false
                contentDescription = "确认后生成并播放一小段本地克隆语音，检查 AudioTrack 播放状态"
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("确认播放测试语音")
                        .setMessage("即将使用本机 ZONOS3 和已保存的中文或意大利语声音档案生成一小段合成语音，并通过手机扬声器播放。不会录音、联网或保存生成音频。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("确认播放") { _, _ ->
                            runTestCenterTtsPcmCheck(playAudio = true)
                        }
                        .show()
                }
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48)
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(8)
            })

        }
        if (module == TestCenterModule.ASR) {
            content.addView(TextView(this).apply {
                text = "真实麦克风检查会在本机录音并由 Whisper 识别。请在安静环境中朗读指定短句；录音和识别文本不会保存或上传。"
                textSize = 12f
                setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
                setPadding(0, 14, 0, 6)
            })
            content.addView(android.widget.Button(this).apply {
                text = "运行意大利语真实录音识别"
                isAllCaps = false
                contentDescription = "使用本机麦克风和 Whisper 检查意大利语识别"
                setOnClickListener { runTestCenterAsrLanguageCheck("it") }
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48)
            ).apply { topMargin = dp(4) })
            content.addView(android.widget.Button(this).apply {
                text = "运行中文真实录音识别"
                isAllCaps = false
                contentDescription = "使用本机麦克风和 Whisper 检查中文识别"
                setOnClickListener { runTestCenterAsrLanguageCheck("zh") }
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48)
            ).apply { topMargin = dp(4) })
        }
        content.addView(TextView(this).apply {
            text = "只有已接入真实执行器并附带证据的用例才能显示通过。尚未接入的独立测试保持“未测试”，不会用页面打开或其他模块的结果代替。"
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
            setPadding(0, 12, 0, 0)
        })
        val dialogBuilder = AlertDialog.Builder(this)
            .setTitle(module.label)
            .setView(ScrollView(this).apply { addView(content) })
            .setPositiveButton("关闭", null)
        dialogBuilder.setNeutralButton("运行本模块测试", null)
        val dialog = dialogBuilder.create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                dialog.dismiss()
                runTestCenterSuite(
                    TestCenterPlan.individualModuleCases(module),
                    "模块测试 · ${module.label}"
                )
            }
        }
        dialog.show()
    }

    private fun runStoragePersistenceCheck(
        onComplete: ((TestCaseResult) -> Unit)? = null
    ) {
        val startedAt = System.currentTimeMillis()
        val definition = TestCenterPlan.fullSystemCases.first {
            it.id == "STORAGE-PERSISTENCE"
        }
        try {
            verifyExecutor.execute {
                val preferences = getSharedPreferences("test_center_probe_v1", MODE_PRIVATE)
                val key = "probe_" + java.util.UUID.randomUUID().toString()
                val token = java.util.UUID.randomUUID().toString()
                val writeOk = runCatching {
                    preferences.edit().putString(key, token).commit()
                }.getOrDefault(false)
                val readBack = runCatching { preferences.getString(key, null) }.getOrNull()
                val cleanupOk = runCatching {
                    preferences.edit().remove(key).commit()
                }.getOrDefault(false)
                val passed = writeOk && readBack == token && cleanupOk && !preferences.contains(key)
                val completedAt = System.currentTimeMillis()
                val result = TestCaseResult(
                    caseId = definition.id,
                    revision = definition.revision,
                    module = definition.module,
                    outcome = TestCenterPlan.resolveOutcome(
                        definition,
                        if (passed) TestCenterOutcome.PASSED else TestCenterOutcome.FAILED,
                        TestCenterEvidence.AUTOMATED
                    ),
                    startedAtEpochMs = startedAt,
                    durationMs = (completedAt - startedAt).coerceAtLeast(0L),
                    reason = if (passed) {
                        "临时随机值已成功写入、回读并清理；未读取或修改用户学习数据。"
                    } else {
                        "临时偏好写入、回读或清理至少一个步骤失败。"
                    },
                    error = if (passed) null else "writeOk=$writeOk, readBackMatches=${readBack == token}, cleanupOk=$cleanupOk",
                    evidence = TestCenterEvidence.AUTOMATED,
                    appVersion = runCatching {
                        packageManager.getPackageInfo(packageName, 0).versionName
                    }.getOrNull(),
                    deviceModel = android.os.Build.MODEL,
                    androidVersion = android.os.Build.VERSION.RELEASE
                )
                if (onComplete != null) {
                    mainHandler.post {
                        if (!activityDestroyed && !isFinishing && !isDestroyed) onComplete(result)
                    }
                    return@execute
                }
                val existing = modelPerformancePrefs.getString(
                    TestCenterResultLedger.PREFERENCES_KEY, "[]"
                )
                val updated = TestCenterResultLedger.append(existing, listOf(result))
                val evidenceSaved = runCatching {
                    modelPerformancePrefs.edit()
                        .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                        .commit()
                }.getOrDefault(false)
                if (evidenceSaved) {
                    appendSharedTestHistory(
                        "存储持久化独立检查",
                        if (passed) "通过" else "失败",
                        result.reason ?: "无详细信息"
                    )
                }
                mainHandler.post {
                    if (activityDestroyed || isFinishing || isDestroyed) return@post
                    AlertDialog.Builder(this)
                        .setTitle("本地数据持久化检查")
                        .setMessage(
                            (if (passed) "检查通过。" else "检查失败。") + "\n" +
                                (result.reason ?: "") + "\n" +
                                if (evidenceSaved) "用例证据已保存到本机。" else "证据保存失败，本次结果未写入测试历史。"
                        )
                        .setPositiveButton("查看存储模块") { _, _ ->
                            showTestCenterModuleDetails(TestCenterModule.STORAGE)
                        }
                        .setNegativeButton("关闭", null)
                        .show()
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            val result = TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = TestCenterOutcome.FAILED,
                reason = "测试任务队列当前不可用，无法启动存储检查。",
                error = error.message ?: error.javaClass.simpleName,
                evidence = TestCenterEvidence.NONE,
                startedAtEpochMs = startedAt,
                deviceModel = android.os.Build.MODEL,
                androidVersion = android.os.Build.VERSION.RELEASE
            )
            if (onComplete != null) {
                onComplete(result)
            } else {
                AlertDialog.Builder(this)
                    .setTitle("无法启动存储检查")
                    .setMessage(result.reason)
                    .setPositiveButton("关闭", null)
                    .show()
            }
        }
    }


    /**
     * Read-only verification of the currently saved Chinese/Italian voice profiles.
     * It decrypts each existing prepared reference and embedding into short-lived
     * app-private memory/cache, validates generation pairing and language isolation,
     * then removes the temporary plaintext. It never replaces or invalidates a profile.
     */
    private fun runSpeakerProfileReadbackCheck() {
        if (backupBusy || AppStorageCoordinator.storageOperationsBlocked ||
            voiceImportInProgress || voicePrepareInProgress || activityDestroyed
        ) {
            AlertDialog.Builder(this)
                .setTitle("暂时无法检查声音档案")
                .setMessage("备份恢复或声音导入/分析任务正在进行。请等待任务结束后再试。")
                .setPositiveButton("关闭", null)
                .show()
            return
        }
        val lease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        if (lease == null) {
            AlertDialog.Builder(this)
                .setTitle("设备正在忙碌")
                .setMessage("当前有模型或语音任务占用设备资源。检查不会排队或打断现有任务，请稍后重试。")
                .setPositiveButton("关闭", null)
                .show()
            return
        }
        val startedAt = System.currentTimeMillis()
        try {
            verifyExecutor.execute {
                val verified = mutableListOf<String>()
                val missing = mutableListOf<String>()
                val unverified = mutableListOf<String>()
                val failures = mutableListOf<String>()
                var outcome = TestCenterOutcome.NOT_TESTED
                var reason = ""
                try {
                    if (!VoiceProfileGenerationPolicy.mayUseProfile(
                            AppStorageCoordinator.restoreRecoveryInProgress,
                            AppStorageCoordinator.backupRecoveryFailed,
                            AppStorageCoordinator.backupRestoreInProgress
                        )
                    ) {
                        unverified += "备份恢复状态尚未稳定，未读取声音档案。"
                    } else {
                        val languages = listOf("zh", "it")
                        val existingProfiles = languages.filter { language ->
                            preparedVoiceFile(language).exists() || voiceEmbeddingFile(language).exists()
                        }
                        if (existingProfiles.isEmpty()) {
                            missing += languages.map(::voiceLanguageLabel)
                        } else if (!voiceVault.hasExistingKey()) {
                            failures += "Android Keystore 中的声音档案密钥不可用；未创建替代密钥。"
                        } else languages.forEach { language ->
                            val prepared = preparedVoiceFile(language)
                            val embeddingFile = voiceEmbeddingFile(language)
                            if (!prepared.exists() && !embeddingFile.exists()) {
                                missing += voiceLanguageLabel(language)
                                return@forEach
                            }
                            if (!prepared.isFile || !embeddingFile.isFile) {
                                failures += "${voiceLanguageLabel(language)}档案的参考音频或说话人特征文件缺失。"
                                return@forEach
                            }
                            val preparedGeneration =
                                voicePrefs.getString("prepared_generation_$language", null)
                            val embeddingGeneration =
                                voicePrefs.getString("embedding_generation_$language", null)
                            val hasLegacyPair = preparedGeneration.isNullOrBlank() &&
                                embeddingGeneration.isNullOrBlank() &&
                                voicePrefs.getString("prepared_slot_$language", null) == null
                            if (hasLegacyPair &&
                                VoiceProfileGenerationPolicy.canMigrateLegacy(
                                    prepared.lastModified(), embeddingFile.lastModified()
                                )
                            ) {
                                unverified += "${voiceLanguageLabel(language)}档案属于旧版元数据格式；本次只读检查不执行迁移。"
                                return@forEach
                            }
                            if (!VoiceProfileGenerationPolicy.isUsable(
                                    preparedExists = prepared.isFile,
                                    embeddingExists = embeddingFile.isFile,
                                    invalidationPending = voicePrefs.getBoolean(
                                        "profile_invalidated_$language", false
                                    ),
                                    preparedGeneration = preparedGeneration,
                                    embeddingGeneration = embeddingGeneration,
                                    deletionPending = voicePrefs.getBoolean(
                                        "profile_delete_pending_$language", false
                                    )
                                )
                            ) {
                                failures += "${voiceLanguageLabel(language)}档案文件缺失、代次不匹配或处于失效保护状态。"
                                return@forEach
                            }
                            check(voiceVault.isEncrypted(prepared) &&
                                voiceVault.isEncrypted(embeddingFile)
                            ) {
                                "${voiceLanguageLabel(language)}档案未通过加密文件格式检查。"
                            }
                            val plaintextReference = File(
                                cacheDir,
                                "test-center-${language}-${java.util.UUID.randomUUID()}.tmp"
                            )
                            try {
                                voiceVault.decryptFile(
                                    prepared, plaintextReference, language, "prepared"
                                )
                                check(plaintextReference.isFile && plaintextReference.length() > 0L) {
                                    "${voiceLanguageLabel(language)}参考音频解密后为空。"
                                }
                                val envelope = embeddingFile.readBytes()
                                try {
                                    val plaintext = voiceVault.decryptBytes(
                                        envelope, language, "embedding"
                                    )
                                    try {
                                        check(plaintext.size == 192 * 4) {
                                            "${voiceLanguageLabel(language)}说话人特征不是 192 维。"
                                        }
                                        val values = FloatArray(192)
                                        try {
                                            ByteBuffer.wrap(plaintext)
                                                .order(ByteOrder.LITTLE_ENDIAN)
                                                .asFloatBuffer()
                                                .get(values)
                                            check(values.all { it.isFinite() }) {
                                                "${voiceLanguageLabel(language)}说话人特征包含无效数值。"
                                            }
                                        } finally {
                                            values.fill(0f)
                                        }
                                    } finally {
                                        plaintext.fill(0)
                                    }
                                    val otherLanguage = if (language == "zh") "it" else "zh"
                                    val crossProfilePlaintext = runCatching {
                                        voiceVault.decryptBytes(
                                            envelope, otherLanguage, "embedding"
                                        )
                                    }.getOrNull()
                                    if (crossProfilePlaintext != null) {
                                        crossProfilePlaintext.fill(0)
                                        throw IllegalStateException(
                                            "${voiceLanguageLabel(language)}档案未能阻止跨语言解密。"
                                        )
                                    }
                                } finally {
                                    envelope.fill(0)
                                }
                                verified += voiceLanguageLabel(language)
                            } finally {
                                if (plaintextReference.exists() && !plaintextReference.delete()) {
                                    failures += "${voiceLanguageLabel(language)}临时解密文件未能清理。"
                                }
                            }
                        }
                    }
                    outcome = when {
                        failures.isNotEmpty() -> TestCenterOutcome.FAILED
                        unverified.isNotEmpty() -> TestCenterOutcome.NOT_TESTED
                        verified.isNotEmpty() -> TestCenterOutcome.PASSED
                        else -> TestCenterOutcome.NOT_TESTED
                    }
                    reason = buildList {
                        if (verified.isNotEmpty()) add("已完成只读解密回读：${verified.joinToString("、")}。")
                        if (missing.isNotEmpty()) add("未建立档案：${missing.joinToString("、")}。")
                        addAll(unverified)
                        addAll(failures)
                        if (isEmpty()) add("当前没有可验证的声音档案。")
                        add("检查未覆盖主观语音相似度或扬声器听感。")
                    }.joinToString("\n")
                } catch (error: Throwable) {
                    outcome = TestCenterOutcome.FAILED
                    reason = error.message ?: error.javaClass.simpleName
                } finally {
                    lease.close()
                }
                val completedAt = System.currentTimeMillis()
                val definition = TestCenterPlan.fullSystemCases.first {
                    it.id == "SPEAKER-IMPORT-READBACK"
                }
                val result = TestCaseResult(
                    caseId = definition.id,
                    revision = definition.revision,
                    module = definition.module,
                    outcome = outcome,
                    startedAtEpochMs = startedAt,
                    durationMs = (completedAt - startedAt).coerceAtLeast(0L),
                    reason = reason,
                    evidence = if (outcome == TestCenterOutcome.PASSED ||
                        outcome == TestCenterOutcome.FAILED
                    ) TestCenterEvidence.AUTOMATED else TestCenterEvidence.NONE,
                    appVersion = runCatching {
                        packageManager.getPackageInfo(packageName, 0).versionName
                    }.getOrNull(),
                    deviceModel = android.os.Build.MODEL,
                    androidVersion = android.os.Build.VERSION.RELEASE
                )
                val existing = modelPerformancePrefs.getString(
                    TestCenterResultLedger.PREFERENCES_KEY, "[]"
                )
                val updated = TestCenterResultLedger.append(existing, listOf(result))
                val evidenceSaved = runCatching {
                    modelPerformancePrefs.edit()
                        .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                        .commit()
                }.getOrDefault(false)
                if (evidenceSaved) {
                    appendSharedTestHistory(
                        "声音档案加密回读检查",
                        when (outcome) {
                            TestCenterOutcome.PASSED -> "通过"
                            TestCenterOutcome.FAILED -> "失败"
                            else -> "未测试"
                        },
                        reason
                    )
                }
                mainHandler.post {
                    if (activityDestroyed || isFinishing || isDestroyed) return@post
                    AlertDialog.Builder(this)
                        .setTitle("声音档案回读检查")
                        .setMessage(
                            when (outcome) {
                                TestCenterOutcome.PASSED -> "检查通过。"
                                TestCenterOutcome.FAILED -> "检查失败。"
                                else -> "本次未形成完整验证。"
                            } + "\n" + reason + "\n" +
                                if (evidenceSaved) "用例证据已保存到统一测试历史。"
                                else "证据保存失败，本次结果未写入测试历史。"
                        )
                        .setPositiveButton("查看声音档案模块") { _, _ ->
                            showTestCenterModuleDetails(TestCenterModule.SPEAKER)
                        }
                        .setNegativeButton("关闭", null)
                        .show()
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            lease.close()
            AlertDialog.Builder(this)
                .setTitle("无法启动声音档案检查")
                .setMessage("测试任务队列当前不可用，请稍后重试。")
                .setPositiveButton("关闭", null)
                .show()
        }
    }

    /** Read-only profile eligibility check; unlike legacy migration helpers, this never edits profile files or preferences. */
    private fun hasTestCenterSpeakerProfileCandidate(language: String): Boolean {
        return importedVoiceFile(language) != null ||
            voicePrefs.contains("imported_file_name_$language") ||
            preparedVoiceFile(language).isFile ||
            voiceEmbeddingFile(language).isFile ||
            voicePrefs.contains("prepared_generation_$language") ||
            voicePrefs.contains("embedding_generation_$language") ||
            voicePrefs.getBoolean("profile_invalidated_$language", false) ||
            voicePrefs.getBoolean("profile_delete_pending_$language", false)
    }

    private fun isTestCenterVoiceProfileUsable(language: String): Boolean {
        if (!VoiceProfileGenerationPolicy.mayUseProfile(
                AppStorageCoordinator.restoreRecoveryInProgress,
                AppStorageCoordinator.backupRecoveryFailed,
                AppStorageCoordinator.backupRestoreInProgress
            )
        ) return false
        val prepared = preparedVoiceFile(language)
        val embedding = voiceEmbeddingFile(language)
        return VoiceProfileGenerationPolicy.isUsable(
            preparedExists = prepared.isFile,
            embeddingExists = embedding.isFile,
            invalidationPending = voicePrefs.getBoolean("profile_invalidated_$language", false),
            preparedGeneration = voicePrefs.getString("prepared_generation_$language", null),
            embeddingGeneration = voicePrefs.getString("embedding_generation_$language", null),
            deletionPending = voicePrefs.getBoolean("profile_delete_pending_$language", false)
        ) && voiceVault.isEncrypted(prepared) && voiceVault.isEncrypted(embedding)
    }

    /** Decrypts a profile embedding without invoking legacy migration or touching saved data. */
    private fun loadTestCenterVoiceEmbedding(language: String): FloatArray {
        require(isTestCenterVoiceProfileUsable(language)) {
            "${voiceLanguageLabel(language)}声音档案不存在或尚未通过只读完整性检查。"
        }
        val file = voiceEmbeddingFile(language)
        require(file.length() in 1L..2_048L) { "加密的说话人特征文件大小异常。" }
        val envelope = file.readBytes()
        val plaintext = try {
            voiceVault.decryptBytes(envelope, language, "embedding")
        } finally {
            envelope.fill(0)
        }
        val values = FloatArray(192)
        try {
            require(plaintext.size == 192 * 4) { "说话人特征长度异常。" }
            ByteBuffer.wrap(plaintext).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(values)
            require(values.all { it.isFinite() }) { "说话人特征包含无效数值。" }
            return values
        } catch (error: Throwable) {
            values.fill(0f)
            throw error
        } finally {
            plaintext.fill(0)
        }
    }

    /**
     * Plays a matched-seed CFG 1.0 / 1.5 pair from the same saved speaker profile.
     * This is a subjective listening aid, not an automatic voice-similarity score.
     */
    private fun runSpeakerCfgAbComparison(language: String) {
        require(language == "zh" || language == "it")
        val languageLabel = voiceLanguageLabel(language)
        if (activityDestroyed || !asrActivityForeground || !nativeTtsReady) {
            AlertDialog.Builder(this).setMessage("应用或 ZONOS3 运行时尚未就绪，无法执行对照试听。")
                .setPositiveButton("关闭", null).show()
            return
        }
        if (!hasUsableVoiceEmbedding(language)) {
            AlertDialog.Builder(this).setMessage("尚未建立可用的" + languageLabel + "声音档案，请先完成音频导入和特征提取。")
                .setPositiveButton("关闭", null).show()
            return
        }
        if (backupBusy || AppStorageCoordinator.storageOperationsBlocked ||
            nativeTtsBusy || nativeTtsLoadInProgress || modelLoadInProgress ||
            asrBusy || asrRecorder.isCaptureActive() ||
            voiceImportInProgress || voicePrepareInProgress ||
            AppStorageCoordinator.asrModelInstallInProgress
        ) {
            AlertDialog.Builder(this).setMessage("当前有模型、录音、声音档案或备份任务正在运行；本次没有打断现有任务。")
                .setPositiveButton("关闭", null).show()
            return
        }
        if (!ModelPerformanceAdvisor.canProbeTts(captureModelDeviceSnapshot())) {
            AlertDialog.Builder(this).setMessage("当前内存余量或设备热状态不适合额外推理，请释放资源或等待设备冷却后重试。")
                .setPositiveButton("关闭", null).show()
            return
        }
        val lease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        if (lease == null) {
            AlertDialog.Builder(this).setMessage("设备资源正被其他任务使用，暂时无法执行对照试听。")
                .setPositiveButton("关闭", null).show()
            return
        }

        val fixedSeed = 20_261_215
        val probeText = if (language == "zh") {
            "你好。今天我们测试声音的清晰度、自然停顿和语气变化。"
        } else {
            "Ciao. Oggi confrontiamo la chiarezza della voce, le pause naturali e l'intonazione."
        }
        val languageCode = if (language == "zh") "cmn" else "it"
        val playbackEpoch = streamEpoch
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        val progressDialog = AlertDialog.Builder(this)
            .setTitle(languageLabel + "声音对照试听")
            .setMessage("正在准备同一声音档案和固定文本…")
            .setNegativeButton("取消", null)
            .create()
        testCenterTtsCancellation = cancelled
        testCenterTtsGenerationId = null
        progressDialog.setOnShowListener {
            progressDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                if (cancelled.compareAndSet(false, true)) {
                    cancelTestCenterTtsProbe()
                    progressDialog.setMessage("已请求取消，正在停止当前生成或播放并恢复默认参数…")
                    progressDialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
                }
            }
        }
        progressDialog.show()
        nativeTtsBusy = true

        try {
            verifyExecutor.execute {
                var embedding: FloatArray? = null
                var audioToPlay: FloatArray? = null
                var baselineGenerationMs = 0L
                var guidedGenerationMs = 0L
                var baselineDurationMs = 0L
                var guidedDurationMs = 0L
                var failure: String? = null
                var completed = false
                var restoreFailure: String? = null

                fun updateProgress(message: String) {
                    mainHandler.post {
                        if (!activityDestroyed && progressDialog.isShowing) {
                            progressDialog.setMessage(message)
                        }
                    }
                }

                fun generate(cfgScale: Float): Pair<FloatArray, Pair<Long, Long>> {
                    check(!cancelled.get() && !activityDestroyed && asrActivityForeground &&
                        playbackEpoch == streamEpoch) { "对照试听已取消或应用离开前台。" }
                    val generationId = NativeVoiceEngine.nextSpeechGenerationId()
                    testCenterTtsGenerationId = generationId
                    check(NativeVoiceEngine.nativeSetTtsGenerationConfig(cfgScale, fixedSeed)) {
                        "无法设置本次对照试听参数。"
                    }
                    check(!cancelled.get() && !activityDestroyed && asrActivityForeground &&
                        playbackEpoch == streamEpoch) { "对照试听已取消或应用离开前台。" }
                    val started = System.nanoTime()
                    val audio = NativeVoiceEngine.nativeGenerateSpeech(
                        probeText, embedding!!, languageCode, generationId
                    ) ?: throw IllegalStateException(
                        "CFG " + String.format(Locale.ROOT, "%.1f", cfgScale) + " 未返回有效 PCM。"
                    )
                    val elapsed = (System.nanoTime() - started) / 1_000_000L
                    try {
                        check(!cancelled.get() && !activityDestroyed && asrActivityForeground &&
                            playbackEpoch == streamEpoch) { "对照试听已取消或应用离开前台。" }
                        val metrics = NativeTtsPcmDiagnostics.validate(audio, sampleRateHz = 44_100)
                        return audio to (elapsed to metrics.durationMs)
                    } catch (error: Throwable) {
                        audio.fill(0f)
                        throw error
                    } finally {
                        if (testCenterTtsGenerationId == generationId) {
                            testCenterTtsGenerationId = null
                        }
                    }
                }

                try {
                    embedding = loadTestCenterVoiceEmbedding(language)
                    check(embedding!!.size == 192 && embedding!!.all { it.isFinite() }) {
                        "解密后的" + languageLabel + "说话人特征无效。"
                    }
                    updateProgress("第一段：CFG 1.0（基准），正在生成…")
                    val baseline = generate(1.0f)
                    audioToPlay = baseline.first
                    baselineGenerationMs = baseline.second.first
                    baselineDurationMs = baseline.second.second
                    updateProgress("现在播放第一段：CFG 1.0。请留意音色、发音和语气…")
                    playClonedAudio(
                        audioToPlay!!,
                        waitUntilPlayed = true,
                        expectedEpoch = playbackEpoch,
                        shouldCancel = { cancelled.get() || activityDestroyed || playbackEpoch != streamEpoch }
                    )
                    check(!cancelled.get() && !activityDestroyed && asrActivityForeground &&
                        playbackEpoch == streamEpoch) { "第一段播放已取消或中断。" }
                    audioToPlay?.fill(0f)
                    audioToPlay = null

                    updateProgress("第二段：CFG 1.5（增强引导），正在生成…")
                    val guided = generate(1.5f)
                    audioToPlay = guided.first
                    guidedGenerationMs = guided.second.first
                    guidedDurationMs = guided.second.second
                    updateProgress("现在播放第二段：CFG 1.5。文本和随机种子相同…")
                    playClonedAudio(
                        audioToPlay!!,
                        waitUntilPlayed = true,
                        expectedEpoch = playbackEpoch,
                        shouldCancel = { cancelled.get() || activityDestroyed || playbackEpoch != streamEpoch }
                    )
                    check(!cancelled.get() && !activityDestroyed && asrActivityForeground &&
                        playbackEpoch == streamEpoch) { "第二段播放已取消或中断。" }
                    audioToPlay?.fill(0f)
                    audioToPlay = null
                    completed = true
                } catch (error: Throwable) {
                    failure = error.message ?: error.javaClass.simpleName
                } finally {
                    audioToPlay?.fill(0f)
                    embedding?.fill(0f)
                    testCenterTtsGenerationId = null
                    restoreFailure = runCatching {
                        check(NativeVoiceEngine.nativeSetTtsGenerationConfig(1.5f, 0)) {
                            "无法恢复默认 TTS 参数。"
                        }
                    }.exceptionOrNull()?.message
                    if (testCenterTtsCancellation === cancelled) testCenterTtsCancellation = null
                    nativeTtsBusy = false
                    lease.close()
                }

                mainHandler.post {
                    if (activityDestroyed) return@post
                    if (progressDialog.isShowing) progressDialog.dismiss()
                    val message = when {
                        restoreFailure != null ->
                            "对照试听结束，但恢复默认参数失败：" + restoreFailure +
                                "。请重新加载语音模型后再使用朗读功能。"
                        completed ->
                            "已按顺序播放两段相同文本：第一段 CFG 1.0，第二段 CFG 1.5。\n" +
                                "固定随机种子：" + fixedSeed + "\n" +
                                "CFG 1.0：生成 " + baselineGenerationMs + " ms，音频 " + baselineDurationMs + " ms。\n" +
                                "CFG 1.5：生成 " + guidedGenerationMs + " ms，音频 " + guidedDurationMs + " ms。\n" +
                                "请主观比较音色贴合度、发音、语调、停顿和清晰度；本测试不自动判定哪段更像本人。"
                        cancelled.get() -> "对照试听已取消；默认参数已恢复。"
                        else -> "对照试听未完成：" + (failure ?: "未知错误") + "。默认参数已恢复。"
                    }
                    if (completed) {
                        appendSharedTestHistory(
                            languageLabel + "声音 CFG A/B 试听",
                            "已完成",
                            "固定随机种子 " + fixedSeed +
                                "；CFG 1.0 生成 " + baselineGenerationMs + " ms / PCM " + baselineDurationMs +
                                " ms；CFG 1.5 生成 " + guidedGenerationMs + " ms / PCM " + guidedDurationMs +
                                " ms。已按 1.0、1.5 顺序播放；主观听感待用户评估。"
                        )
                    }
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle(languageLabel + "声音对照试听")
                        .setMessage(message)
                        .setPositiveButton("关闭", null)
                        .show()
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            testCenterTtsCancellation = null
            testCenterTtsGenerationId = null
            nativeTtsBusy = false
            lease.close()
            progressDialog.dismiss()
            AlertDialog.Builder(this).setMessage("无法启动声音对照试听：" + (error.message ?: "任务队列已关闭"))
                .setPositiveButton("关闭", null).show()
        }
    }

    /**
     * Executes a real ZONOS3 JNI synthesis against one saved language embedding.
     * Default mode validates PCM silently. Explicit playback mode also verifies
     * AudioTrack completion; it does not claim subjective audible-quality acceptance.
     */
    private fun runTestCenterTtsPcmCheck(
        onComplete: ((TestCaseResult) -> Unit)? = null,
        playAudio: Boolean = false
    ) {
        val caseId = if (playAudio) "TTS-PLAYBACK-STATE" else "TTS-NATIVE-PCM"
        val definition = TestCenterPlan.fullSystemCases.first { it.id == caseId }
        val checkTitle = if (playAudio) "原生 TTS 播放状态检查" else "原生 TTS PCM 检查"
        fun recordNotTested(reason: String) {
            val result = TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = TestCenterOutcome.NOT_TESTED,
                reason = reason,
                evidence = TestCenterEvidence.NONE,
                appVersion = runCatching {
                    packageManager.getPackageInfo(packageName, 0).versionName
                }.getOrNull(),
                deviceModel = android.os.Build.MODEL,
                androidVersion = android.os.Build.VERSION.RELEASE
            )
            if (onComplete != null) { onComplete(result); return }
            val updated = TestCenterResultLedger.append(
                modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                listOf(result)
            )
            val saved = runCatching {
                modelPerformancePrefs.edit()
                    .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                    .commit()
            }.getOrDefault(false)
            if (saved) appendSharedTestHistory(checkTitle, "未测试", reason)
            AlertDialog.Builder(this)
                .setTitle(checkTitle)
                .setMessage(reason + if (saved) "\n结果已保存为“未测试”。" else "\n结果保存失败。")
                .setPositiveButton("关闭", null)
                .show()
        }
        if (activityDestroyed || !asrActivityForeground) {
            recordNotTested("应用不在前台，未启动原生语音测试。")
            return
        }
        if (!nativeTtsReady) {
            recordNotTested("ZONOS3 原生语音运行时尚未加载。请先在语音中心加载模型，再运行本项检查。")
            return
        }
        val configuredProfileLanguages = listOf("it", "zh").filter { language ->
            importedVoiceFile(language) != null ||
                preparedVoiceFile(language).isFile ||
                voiceEmbeddingFile(language).isFile
        }
        val usableProfileLanguages = configuredProfileLanguages.filter {
            isTestCenterVoiceProfileUsable(it)
        }
        val playbackProfileLanguages = VoiceProfileGenerationPolicy.playbackLanguages(
            configuredLanguages = configuredProfileLanguages,
            usableLanguages = usableProfileLanguages.toSet()
        )
        // Both silent PCM validation and audible playback must cover every
        // configured language. Never let a valid Italian profile mask a broken
        // Chinese profile (or vice versa) in the native synthesis gate.
        val profileLanguagesToTest = playbackProfileLanguages.orEmpty()
        if (profileLanguagesToTest.isEmpty()) {
            val reason = if (configuredProfileLanguages.isEmpty()) {
                "当前没有已导入的中文或意大利语声音档案。请先完成声音档案提取。"
            } else {
                "已配置的声音档案尚未全部通过完整性检查；为避免只播放其中一种语言而误报双语通过，请先修复或重新创建对应档案。"
            }
            recordNotTested(reason)
            return
        }
        if (backupBusy || AppStorageCoordinator.storageOperationsBlocked ||
            nativeTtsBusy || nativeTtsLoadInProgress || modelLoadInProgress ||
            asrBusy || asrRecorder.isCaptureActive() ||
            voiceImportInProgress || voicePrepareInProgress ||
            AppStorageCoordinator.asrModelInstallInProgress
        ) {
            recordNotTested("当前有模型、录音、声音档案或备份任务正在运行；本次未打断现有任务。")
            return
        }
        val snapshot = captureModelDeviceSnapshot()
        if (!ModelPerformanceAdvisor.canProbeTts(snapshot)) {
            recordNotTested("当前内存余量或设备热状态不适合执行额外 TTS 推理，请释放资源或等待设备冷却后重试。")
            return
        }
        val lease = AppWorkGate.tryAcquire(AppWorkGate.Task.MANUAL_TTS)
        if (lease == null) {
            recordNotTested("设备资源正被其他任务使用，未启动 TTS 检查。")
            return
        }
        val startedAt = System.currentTimeMillis()
        val generationId = NativeVoiceEngine.nextSpeechGenerationId()
        val playbackEpoch = streamEpoch
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        val dialog = AlertDialog.Builder(this)
            .setTitle(checkTitle)
            .setMessage(
                if (playAudio) "正在准备声音档案并生成短语音，随后将通过 AudioTrack 播放并检查播放头状态。"
                else "正在准备声音档案并调用 ZONOS3 原生生成。不会播放音频。"
            )
            .setNegativeButton("取消", null)
            .create()
        testCenterTtsCancellation = cancelled
        testCenterTtsGenerationId = generationId
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                if (cancelled.compareAndSet(false, true)) {
                    cancelTestCenterTtsProbe()
                    dialog.setMessage("已请求取消，正在等待原生生成安全结束并清理缓冲区…")
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
                }
            }
        }
        if (onComplete == null) dialog.show()
        nativeTtsBusy = true
        try {
            verifyExecutor.execute {
                var outcome = TestCenterOutcome.NOT_TESTED
                var reason = ""
                try {
                    val completedLanguageSummaries = mutableListOf<String>()
                    for (profileLanguage in profileLanguagesToTest) {
                        check(!cancelled.get() && !activityDestroyed && asrActivityForeground) {
                            "TTS 检查已取消或应用离开前台。"
                        }
                        var languageEmbedding: FloatArray? = null
                        var languageAudio: FloatArray? = null
                        try {
                            languageEmbedding = loadTestCenterVoiceEmbedding(profileLanguage)
                            check(languageEmbedding!!.size == 192 && languageEmbedding!!.all { it.isFinite() }) {
                                "解密后的${voiceLanguageLabel(profileLanguage)}说话人特征无效。"
                            }
                            val generationStarted = System.nanoTime()
                            val probeText = if (profileLanguage == "zh") {
                                "这是中文声音档案的本地语音生成检查。"
                            } else {
                                "Ciao, questo è un controllo del sintetizzatore italiano."
                            }
                            val languageCode = if (profileLanguage == "zh") "cmn" else "it"
                            languageAudio = NativeVoiceEngine.nativeGenerateSpeech(
                                probeText, languageEmbedding!!, languageCode, generationId
                            ) ?: throw IllegalStateException(
                                "${voiceLanguageLabel(profileLanguage)} ZONOS3 未返回 PCM 音频。"
                            )
                            check(!cancelled.get() && !activityDestroyed && asrActivityForeground) {
                                "TTS 检查已取消或应用离开前台。"
                            }
                            val metrics = NativeTtsPcmDiagnostics.validate(
                                languageAudio!!, sampleRateHz = 44_100
                            )
                            check(!cancelled.get() && !activityDestroyed && asrActivityForeground) {
                                "TTS 检查已取消或应用离开前台。"
                            }
                            val generationMs = (System.nanoTime() - generationStarted) / 1_000_000L
                            if (playAudio) {
                                val playbackStarted = System.nanoTime()
                                playClonedAudio(
                                    languageAudio!!,
                                    waitUntilPlayed = true,
                                    expectedEpoch = playbackEpoch,
                                    shouldCancel = {
                                        cancelled.get() || activityDestroyed || playbackEpoch != streamEpoch
                                    }
                                )
                                check(!cancelled.get() && !activityDestroyed && playbackEpoch == streamEpoch) {
                                    "${voiceLanguageLabel(profileLanguage)} TTS 播放已取消或被其他播放任务中断。"
                                }
                                val playbackMs = (System.nanoTime() - playbackStarted) / 1_000_000L
                                completedLanguageSummaries.add(
                                    "${voiceLanguageLabel(profileLanguage)}：生成 ${generationMs} ms，播放完成等待 ${playbackMs} ms，音频时长 ${metrics.durationMs} ms，AudioTrack 播放头到达目标帧"
                                )
                            } else {
                                completedLanguageSummaries.add(
                                    "${voiceLanguageLabel(profileLanguage)}：真实 ZONOS3 JNI 生成与 PCM 校验通过，耗时 ${generationMs} ms，音频时长 ${metrics.durationMs} ms"
                                )
                            }
                        } finally {
                            languageAudio?.fill(0f)
                            languageEmbedding?.fill(0f)
                        }
                    }
                    reason = if (playAudio) {
                        "所有已配置的语言档案均已分别完成真实 ZONOS3 生成和 AudioTrack 播放状态检查：" +
                            completedLanguageSummaries.joinToString("；") +
                            "。自动播放状态通过不代表主观音质已验收，仍需分别听测。"
                    } else {
                        completedLanguageSummaries.joinToString("；") + "。未播放音频。"
                    }
                    outcome = TestCenterOutcome.PASSED
                } catch (error: Throwable) {
                    outcome = if (cancelled.get() || playbackEpoch != streamEpoch ||
                        error is InterruptedException ||
                        error.message?.contains("cancel", ignoreCase = true) == true
                    ) TestCenterOutcome.CANCELLED else TestCenterOutcome.FAILED
                    reason = error.message ?: error.javaClass.simpleName
                } finally {
                    if (testCenterTtsCancellation === cancelled) testCenterTtsCancellation = null
                    if (testCenterTtsGenerationId == generationId) testCenterTtsGenerationId = null
                    nativeTtsBusy = false
                    lease.close()
                }
                val completedAt = System.currentTimeMillis()
                val evidence = when {
                    outcome != TestCenterOutcome.PASSED && outcome != TestCenterOutcome.FAILED ->
                        TestCenterEvidence.NONE
                    !playAudio -> TestCenterEvidence.AUTOMATED
                    else -> {
                        val fingerprint = android.os.Build.FINGERPRINT.lowercase(Locale.ROOT)
                        val model = android.os.Build.MODEL.lowercase(Locale.ROOT)
                        val hardware = android.os.Build.HARDWARE.lowercase(Locale.ROOT)
                        val product = android.os.Build.PRODUCT.lowercase(Locale.ROOT)
                        val emulator = fingerprint.startsWith("generic") ||
                            fingerprint.contains("emulator") ||
                            model.contains("google_sdk") || model.contains("emulator") ||
                            hardware == "goldfish" || hardware == "ranchu" ||
                            product.contains("sdk_gphone") || product.contains("emulator")
                        if (emulator) TestCenterEvidence.EMULATOR else TestCenterEvidence.PHYSICAL_DEVICE
                    }
                }
                val recordedOutcome = TestCenterPlan.resolveOutcome(definition, outcome, evidence)
                val result = TestCaseResult(
                    caseId = definition.id,
                    revision = definition.revision,
                    module = definition.module,
                    outcome = recordedOutcome,
                    startedAtEpochMs = startedAt,
                    durationMs = (completedAt - startedAt).coerceAtLeast(0L),
                    reason = reason,
                    evidence = evidence,
                    appVersion = runCatching {
                        packageManager.getPackageInfo(packageName, 0).versionName
                    }.getOrNull(),
                    deviceModel = android.os.Build.MODEL,
                    androidVersion = android.os.Build.VERSION.RELEASE,
                    modelArtifact = "ZONOS3",
                    backend = "native-zonos3"
                )
                if (onComplete != null) { mainHandler.post { onComplete(result) }; return@execute }
                val updated = TestCenterResultLedger.append(
                    modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                    listOf(result)
                )
                val saved = runCatching {
                    modelPerformancePrefs.edit()
                        .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                        .commit()
                }.getOrDefault(false)
                if (saved) {
                    appendSharedTestHistory(
                        checkTitle,
                        when (recordedOutcome) {
                            TestCenterOutcome.PASSED -> "通过"
                            TestCenterOutcome.FAILED -> "失败"
                            TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK -> "待真机检查"
                            TestCenterOutcome.CANCELLED -> "已取消"
                            else -> "未测试"
                        },
                        reason
                    )
                }
                mainHandler.post {
                    if (activityDestroyed || isFinishing || isDestroyed) return@post
                    dialog.setMessage(
                        when (recordedOutcome) {
                            TestCenterOutcome.PASSED -> "检查通过。"
                            TestCenterOutcome.FAILED -> "检查失败。"
                            TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK -> "播放链路已执行，但仍需在真实设备上确认。"
                            TestCenterOutcome.CANCELLED -> "检查已取消。"
                            else -> "本次未完成。"
                        } + "\n" + reason +
                            if (saved) "\n用例证据已保存到统一测试历史。"
                            else "\n证据保存失败，本次结果未写入测试历史。"
                    )
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).apply {
                        text = "关闭"
                        isEnabled = true
                        setOnClickListener { dialog.dismiss() }
                    }
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            if (testCenterTtsCancellation === cancelled) testCenterTtsCancellation = null
            if (testCenterTtsGenerationId == generationId) testCenterTtsGenerationId = null
            cancelled.set(true)
            nativeTtsBusy = false
            lease.close()
            val reason = "无法启动 TTS 检查：" + (error.message ?: "任务队列已关闭")
            if (onComplete != null) {
                onComplete(TestCaseResult(caseId = definition.id, revision = definition.revision, module = definition.module,
                    outcome = TestCenterOutcome.NOT_TESTED, reason = reason, evidence = TestCenterEvidence.NONE,
                    deviceModel = android.os.Build.MODEL, androidVersion = android.os.Build.VERSION.RELEASE,
                    modelArtifact = "ZONOS3", backend = "native-zonos3"))
                return
            }
            val updated = TestCenterResultLedger.append(
                modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                listOf(TestCaseResult(
                    caseId = definition.id,
                    revision = definition.revision,
                    module = definition.module,
                    outcome = TestCenterOutcome.NOT_TESTED,
                    reason = reason,
                    evidence = TestCenterEvidence.NONE,
                    deviceModel = android.os.Build.MODEL,
                    androidVersion = android.os.Build.VERSION.RELEASE,
                    modelArtifact = "ZONOS3",
                    backend = "native-zonos3"
                ))
            )
            val saved = runCatching {
                modelPerformancePrefs.edit()
                    .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                    .commit()
            }.getOrDefault(false)
            dialog.setMessage(reason + if (saved) "\n结果已保存为“未测试”。" else "\n结果保存失败。")
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).apply {
                text = "关闭"
                setOnClickListener { dialog.dismiss() }
            }
        }
    }

    /**
     * Exercises the bundled local Latin OCR engine with a deterministic Italian
     * text image. This validates the real bitmap -> ML Kit -> text result path,
     * not real-world photo accuracy. OCR Tasks cannot be interrupted mid-call;
     * cancellation discards the result after the task releases its resources.
     */
    /**
     * Verifies the installed offline Whisper model can initialize and release its
     * real Sherpa-ONNX runtime. This is deliberately separate from Italian/Chinese
     * phrase-accuracy cases, which remain Not tested until real speech fixtures or
     * a physical recording are supplied.
     */
    private fun runTestCenterAsrModelLoadCheck(onComplete: ((TestCaseResult) -> Unit)? = null) {
        val definition = TestCenterPlan.fullSystemCases.first {
            it.id == "ASR-MODEL-LOAD"
        }
        fun saveResult(
            outcome: TestCenterOutcome,
            reason: String,
            error: String? = null,
            startedAt: Long? = null,
            durationMs: Long? = null,
            backend: String? = null,
            evidence: TestCenterEvidence = TestCenterEvidence.NONE
        ) {
            val result = TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = outcome,
                startedAtEpochMs = startedAt,
                durationMs = durationMs,
                reason = reason,
                error = error,
                evidence = evidence,
                appVersion = runCatching {
                    packageManager.getPackageInfo(packageName, 0).versionName
                }.getOrNull(),
                deviceModel = android.os.Build.MODEL,
                androidVersion = android.os.Build.VERSION.RELEASE,
                modelArtifact = "Whisper tiny multilingual",
                backend = backend
            )
            if (onComplete != null) { onComplete(result); return }
            val updated = TestCenterResultLedger.append(
                modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                listOf(result)
            )
            val saved = runCatching {
                modelPerformancePrefs.edit()
                    .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                    .commit()
            }.getOrDefault(false)
            if (saved) {
                appendSharedTestHistory(
                    "离线 ASR 模型加载检查",
                    when (outcome) {
                        TestCenterOutcome.PASSED -> "通过"
                        TestCenterOutcome.FAILED -> "失败"
                        TestCenterOutcome.CANCELLED -> "已取消"
                        TestCenterOutcome.SKIPPED -> "已跳过"
                        TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK -> "待真机"
                        TestCenterOutcome.NOT_TESTED -> "未测试"
                    },
                    reason
                )
            }
            mainHandler.post {
                if (activityDestroyed || isFinishing || isDestroyed) return@post
                AlertDialog.Builder(this)
                    .setTitle("离线 ASR 模型加载检查")
                    .setMessage(
                        reason + "\n" +
                            (error?.let { "错误：$it\n" } ?: "") +
                            if (saved) "用例证据已保存到统一测试历史。" else "证据保存失败，本次结果未写入统一测试历史。"
                    )
                    .setPositiveButton("查看 ASR 模块") { _, _ ->
                        showTestCenterModuleDetails(TestCenterModule.ASR)
                    }
                    .setNegativeButton("关闭", null)
                    .show()
            }
        }

        if (activityDestroyed || !asrActivityForeground) {
            saveResult(TestCenterOutcome.NOT_TESTED, "应用不在前台，未启动离线 ASR 模型检查。")
            return
        }
        if (backupBusy || AppStorageCoordinator.storageOperationsBlocked ||
            AppStorageCoordinator.asrModelInstallInProgress ||
            voiceImportInProgress || voicePrepareInProgress ||
            nativeTtsBusy || nativeTtsLoadInProgress || modelLoadInProgress ||
            asrBusy || asrRecorder.isCaptureActive()
        ) {
            saveResult(
                TestCenterOutcome.NOT_TESTED,
                "录音、模型安装/加载、声音档案或备份任务正在运行；本次未打断现有任务。"
            )
            return
        }
        val lease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        if (lease == null) {
            saveResult(TestCenterOutcome.NOT_TESTED, "设备资源正被其他任务使用，未启动 ASR 检查。")
            return
        }

        mainHandler.removeCallbacks(asrIdleEvictionRunnable)
        asrBusy = true
        val startedAt = System.currentTimeMillis()
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        testCenterAsrModelLoadCancellation = cancelled
        val dialog = AlertDialog.Builder(this)
            .setTitle("离线 ASR 模型加载检查")
            .setMessage("正在检查模型完整性并初始化真实 Whisper 识别运行时。此项不评估中文/意大利语识别准确率。")
            .setNegativeButton("取消", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                cancelled.set(true)
                dialog.setMessage("已请求取消；如果原生模型初始化正在进行，需要等待初始化结束后安全释放。")
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
            }
        }
        dialog.setOnCancelListener { cancelled.set(true) }
        if (onComplete == null) dialog.show()

        try {
            asrExecutor.execute {
                var temporaryEngine: OfflineWhisperEngine? = null
                var outcome = TestCenterOutcome.NOT_TESTED
                var reason = ""
                var failure: String? = null
                var backend: String? = "sherpa-onnx-whisper-cpu"
                try {
                    check(!cancelled.get() && !activityDestroyed && asrActivityForeground) {
                        "ASR 检查在初始化前已取消或应用已离开前台。"
                    }
                    val files = asrModelManager.installedModel()
                    if (files == null) {
                        outcome = TestCenterOutcome.NOT_TESTED
                        reason = "未找到通过完整性标记验证的离线 Whisper 模型；未尝试加载。"
                        backend = null
                    } else {
                        val resident = synchronized(asrEngineLock) { asrEngine }
                        if (resident != null) {
                            outcome = TestCenterOutcome.PASSED
                            reason = "已复用当前驻留的 Whisper 运行时；模型文件完整性标记有效。未触碰现有识别会话。"
                            backend = "sherpa-onnx-whisper-cpu (resident)"
                        } else {
                            temporaryEngine = OfflineWhisperEngine(files, numThreads = 4)
                            check(!cancelled.get()) { "ASR 模型初始化完成后收到取消请求。" }
                            outcome = TestCenterOutcome.PASSED
                            reason = "离线 Whisper 模型已成功初始化；临时运行时随后安全释放。此结果只证明加载/释放，不证明中文或意大利语短语识别准确率。"
                        }
                    }
                } catch (problem: Throwable) {
                    outcome = if (cancelled.get() || problem is InterruptedException) {
                        TestCenterOutcome.CANCELLED
                    } else {
                        TestCenterOutcome.FAILED
                    }
                    reason = if (outcome == TestCenterOutcome.CANCELLED) {
                        "ASR 检查已取消；正在完成运行时清理。"
                    } else {
                        "离线 Whisper 运行时初始化失败。"
                    }
                    failure = problem.message ?: problem.javaClass.simpleName
                } finally {
                    try {
                        temporaryEngine?.close()
                    } catch (cleanupError: Throwable) {
                        outcome = TestCenterOutcome.FAILED
                        reason = "ASR 运行时清理失败，无法确认原生资源已释放。"
                        failure = cleanupError.message ?: cleanupError.javaClass.simpleName
                    }
                    asrBusy = false
                    if (testCenterAsrModelLoadCancellation === cancelled) testCenterAsrModelLoadCancellation = null
                    lease.close()
                    refreshAsrRuntimeStatus()
                    mainHandler.post { scheduleOfflineAsrIdleEviction() }
                }
                val completedAt = System.currentTimeMillis()
                saveResult(
                    outcome = outcome,
                    reason = reason,
                    error = failure,
                    startedAt = startedAt,
                    durationMs = (completedAt - startedAt).coerceAtLeast(0L),
                    backend = backend,
                    evidence = if (outcome == TestCenterOutcome.NOT_TESTED) {
                        TestCenterEvidence.NONE
                    } else {
                        TestCenterEvidence.AUTOMATED
                    }
                )
                mainHandler.post {
                    if (!activityDestroyed && !isFinishing && !isDestroyed) dialog.dismiss()
                }
            }
        } catch (rejected: java.util.concurrent.RejectedExecutionException) {
            asrBusy = false
            if (testCenterAsrModelLoadCancellation === cancelled) testCenterAsrModelLoadCancellation = null
            lease.close()
            refreshAsrRuntimeStatus()
            saveResult(
                TestCenterOutcome.NOT_TESTED,
                "ASR 工作队列已关闭，无法启动模型加载检查。",
                rejected.message
            )
        }
    }


    private fun recordTestCenterAsrLanguageNotTested(language: String, reason: String) {
        val normalized = language.lowercase(Locale.ROOT)
        val caseId = if (normalized == "it") "ASR-IT-INFERENCE" else "ASR-ZH-INFERENCE"
        val definition = TestCenterPlan.fullSystemCases.first { it.id == caseId }
        val result = TestCaseResult(
            caseId = definition.id,
            revision = definition.revision,
            module = definition.module,
            outcome = TestCenterOutcome.NOT_TESTED,
            reason = reason,
            evidence = TestCenterEvidence.NONE,
            appVersion = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull(),
            deviceModel = android.os.Build.MODEL,
            androidVersion = android.os.Build.VERSION.RELEASE,
            modelArtifact = "Whisper tiny multilingual",
            backend = "sherpa-onnx-whisper-cpu"
        )
        val updated = TestCenterResultLedger.append(
            modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
            listOf(result)
        )
        val saved = runCatching {
            modelPerformancePrefs.edit().putString(TestCenterResultLedger.PREFERENCES_KEY, updated).commit()
        }.getOrDefault(false)
        if (saved) appendSharedTestHistory(
            if (normalized == "it") "意大利语真实识别检查" else "中文真实识别检查",
            "未测试",
            reason
        )
        AlertDialog.Builder(this)
            .setTitle(if (normalized == "it") "意大利语真实识别检查" else "中文真实识别检查")
            .setMessage(reason + if (saved) "\n结果已保存为“未测试”。" else "\n结果保存失败。")
            .setPositiveButton("关闭", null)
            .show()
    }

    /**
     * User-started bilingual microphone probe. PCM and transcript stay in memory;
     * only keyword-match status and non-sensitive diagnostics enter the test ledger.
     */
    private fun runTestCenterAsrLanguageCheck(language: String) {
        val normalized = language.lowercase(Locale.ROOT)
        if (normalized != "it" && normalized != "zh") return
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            testCenterPendingAsrLanguage = normalized
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), TEST_CENTER_ASR_PERMISSION_REQUEST)
            return
        }
        if (activityDestroyed || !asrActivityForeground) {
            recordTestCenterAsrLanguageNotTested(normalized, "应用不在前台，未启动测试录音。")
            return
        }
        if (!asrModelManager.isInstalled()) {
            recordTestCenterAsrLanguageNotTested(normalized, "未找到已安装且通过完整性标记验证的 Whisper 模型。请先安装离线识别模型。")
            return
        }
        if (backupBusy || AppStorageCoordinator.storageOperationsBlocked ||
            AppStorageCoordinator.asrModelInstallInProgress ||
            voiceImportInProgress || voicePrepareInProgress ||
            nativeTtsBusy || nativeTtsLoadInProgress || modelLoadInProgress ||
            asrBusy || asrRecorder.isCaptureActive() || offlineAsrLease != null
        ) {
            recordTestCenterAsrLanguageNotTested(normalized, "当前有录音、模型、声音档案或备份任务正在运行；本次未打断现有任务。")
            return
        }
        val lease = AppWorkGate.tryAcquire(AppWorkGate.Task.OFFLINE_ASR)
        if (lease == null) {
            recordTestCenterAsrLanguageNotTested(normalized, "设备资源正被其他任务使用，未启动 ASR 语言检查。")
            return
        }
        val caseId = if (normalized == "it") "ASR-IT-INFERENCE" else "ASR-ZH-INFERENCE"
        val definition = TestCenterPlan.fullSystemCases.first { it.id == caseId }
        val mode = if (normalized == "it") SpeechRecognitionMode.ITALIAN else SpeechRecognitionMode.CHINESE
        val languageTitle = if (normalized == "it") "意大利语" else "中文"
        val startedAt = System.currentTimeMillis()
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        val finalized = java.util.concurrent.atomic.AtomicBoolean(false)
        testCenterAsrLanguageCancellation = cancelled
        offlineAsrLease = lease
        asrCancelled = false
        asrFocusLost = false
        asrBusy = true
        mainHandler.removeCallbacks(asrIdleEvictionRunnable)
        val dialog = AlertDialog.Builder(this)
            .setTitle("${languageTitle}真实语音识别检查")
            .setMessage("正在准备本机 Whisper。准备完成后，点击“开始录音”，清晰朗读下面的短句，再点击“停止并识别”。\n\n" +
                AsrLanguageProbePolicy.prompt(normalized) +
                "\n\n录音最长 90 秒；音频仅在内存中处理，不保存录音或识别文本。")
            .setPositiveButton("开始录音", null)
            .setNeutralButton("停止并识别", null)
            .setNegativeButton("取消", null)
            .create()
        var runtimeReady = false
        var recordingAttempted = false
        val recordingEvidenceSaved = java.util.concurrent.atomic.AtomicBoolean(false)
        fun microphoneDeviceEvidence(): TestCenterEvidence {
            val fingerprint = android.os.Build.FINGERPRINT.lowercase(Locale.ROOT)
            val model = android.os.Build.MODEL.lowercase(Locale.ROOT)
            val hardware = android.os.Build.HARDWARE.lowercase(Locale.ROOT)
            val product = android.os.Build.PRODUCT.lowercase(Locale.ROOT)
            val isEmulator = fingerprint.startsWith("generic") ||
                fingerprint.contains("emulator") ||
                model.contains("google_sdk") || model.contains("emulator") ||
                hardware == "goldfish" || hardware == "ranchu" ||
                product.contains("sdk_gphone") || product.contains("emulator")
            return if (isEmulator) TestCenterEvidence.EMULATOR else TestCenterEvidence.PHYSICAL_DEVICE
        }
        var startButton: Button? = null
        var stopButton: Button? = null
        var cancelButton: Button? = null

        fun persistRecordingEvidence(
            outcome: TestCenterOutcome,
            reason: String,
            error: String? = null,
            sampleCount: Int? = null
        ) {
            if (!recordingAttempted || !recordingEvidenceSaved.compareAndSet(false, true)) return
            val recordingDefinition = TestCenterPlan.fullSystemCases.first {
                it.id == "ASR-DEVICE-RECORDING"
            }
            val evidence = if (outcome == TestCenterOutcome.PASSED ||
                outcome == TestCenterOutcome.FAILED
            ) microphoneDeviceEvidence() else TestCenterEvidence.NONE
            val result = TestCaseResult(
                caseId = recordingDefinition.id,
                revision = recordingDefinition.revision,
                module = recordingDefinition.module,
                outcome = TestCenterPlan.resolveOutcome(recordingDefinition, outcome, evidence),
                startedAtEpochMs = startedAt,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                reason = reason,
                error = error,
                evidence = evidence,
                appVersion = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull(),
                deviceModel = android.os.Build.MODEL,
                androidVersion = android.os.Build.VERSION.RELEASE,
                modelArtifact = "Android AudioRecord · 16 kHz mono",
                backend = "android-media-audiorecord"
            )
            val updated = TestCenterResultLedger.append(
                modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                listOf(result)
            )
            val saved = runCatching {
                modelPerformancePrefs.edit().putString(TestCenterResultLedger.PREFERENCES_KEY, updated).commit()
            }.getOrDefault(false)
            if (saved) appendSharedTestHistory(
                "真实麦克风录音检查",
                when (outcome) {
                    TestCenterOutcome.PASSED -> "通过"
                    TestCenterOutcome.FAILED -> "失败"
                    TestCenterOutcome.CANCELLED -> "已取消"
                    else -> "未测试"
                },
                reason + (sampleCount?.let { " 捕获样本数：$it。" } ?: "")
            )
        }

        fun finish(outcome: TestCenterOutcome, reason: String, error: String? = null, transcript: String? = null) {
            if (!finalized.compareAndSet(false, true)) return
            asrBusy = false
            if (asrActivityForeground && !activityDestroyed) asrCancelled = false
            if (testCenterAsrLanguageCancellation === cancelled) testCenterAsrLanguageCancellation = null
            if (offlineAsrLease === lease) releaseOfflineAsrLease() else lease.close()
            val evidence = if (outcome == TestCenterOutcome.PASSED || outcome == TestCenterOutcome.FAILED) {
                microphoneDeviceEvidence()
            } else TestCenterEvidence.NONE
            val result = TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = outcome,
                startedAtEpochMs = startedAt,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                reason = reason,
                error = error,
                evidence = evidence,
                appVersion = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull(),
                deviceModel = android.os.Build.MODEL,
                androidVersion = android.os.Build.VERSION.RELEASE,
                modelArtifact = "Whisper tiny multilingual",
                backend = "sherpa-onnx-whisper-cpu"
            )
            val updated = TestCenterResultLedger.append(
                modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                listOf(result)
            )
            val saved = runCatching {
                modelPerformancePrefs.edit().putString(TestCenterResultLedger.PREFERENCES_KEY, updated).commit()
            }.getOrDefault(false)
            if (saved) appendSharedTestHistory(
                "${languageTitle}真实识别检查",
                when (outcome) {
                    TestCenterOutcome.PASSED -> "通过"
                    TestCenterOutcome.FAILED -> "失败"
                    TestCenterOutcome.CANCELLED -> "已取消"
                    TestCenterOutcome.SKIPPED -> "已跳过"
                    TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK -> "待真机"
                    TestCenterOutcome.NOT_TESTED -> "未测试"
                },
                reason
            )
            mainHandler.post {
                if (activityDestroyed || isFinishing || isDestroyed) return@post
                dialog.setMessage(
                    when (outcome) {
                        TestCenterOutcome.PASSED -> "检查通过。"
                        TestCenterOutcome.FAILED -> "检查失败。"
                        TestCenterOutcome.CANCELLED -> "检查已取消。"
                        TestCenterOutcome.NOT_TESTED -> "本次未测试。"
                        TestCenterOutcome.SKIPPED -> "检查已跳过。"
                        TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK -> "需要真机检查。"
                    } + "\n" + reason +
                    (transcript?.takeIf { it.isNotBlank() }?.let { "\n\n临时识别结果：$it" } ?: "") +
                    if (saved) "\n\n非敏感用例证据已保存。" else "\n\n结果保存失败，未写入测试历史。"
                )
                startButton?.apply { text = "关闭"; isEnabled = true; setOnClickListener { dialog.dismiss() } }
                stopButton?.isEnabled = false
                cancelButton?.apply { text = "关闭"; isEnabled = true; setOnClickListener { dialog.dismiss() } }
            }
        }

        dialog.setOnShowListener {
            startButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            stopButton = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
            cancelButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
            startButton?.isEnabled = false
            stopButton?.isEnabled = false
            startButton?.setOnClickListener {
                if (!runtimeReady || cancelled.get() || !asrActivityForeground || asrRecorder.isCaptureActive()) return@setOnClickListener
                asrBusy = true
                startButton?.isEnabled = false
                stopButton?.isEnabled = true
                dialog.setMessage("正在使用麦克风录音。请朗读：\n\n" + AsrLanguageProbePolicy.prompt(normalized) +
                    "\n\n读完后点击“停止并识别”。")
                try {
                    recordingAttempted = true
                    asrRecorder.start(
                        onComplete = { samples ->
                            persistRecordingEvidence(
                                TestCenterOutcome.PASSED,
                                "真实设备麦克风成功交付了可供本地识别的 PCM 音频；未保存音频内容。",
                                sampleCount = samples.size
                            )
                            if (cancelled.get() || !AsrInferenceGate.shouldEnqueue(activityDestroyed, asrActivityForeground, asrCancelled)) {
                                samples.fill(0.0f)
                                finish(TestCenterOutcome.CANCELLED, "录音已取消或应用离开前台；音频已丢弃。")
                                return@start
                            }
                            try {
                                asrExecutor.execute {
                                    try {
                                        check(!cancelled.get() && !activityDestroyed && asrActivityForeground) { "ASR 识别已取消。" }
                                        val engine = synchronized(asrEngineLock) { asrEngine }
                                            ?: throw IllegalStateException("Whisper 运行时已释放，请重新运行检查。")
                                        val transcript = engine.transcribe(samples, mode) {
                                            cancelled.get() || asrCancelled || activityDestroyed
                                        }
                                        val evaluation = AsrLanguageProbePolicy.evaluate(normalized, transcript.text)
                                        finish(
                                            if (evaluation.passed) TestCenterOutcome.PASSED else TestCenterOutcome.FAILED,
                                            if (evaluation.passed) {
                                                "真实麦克风录音已由本机 Whisper 识别，且包含该语言测试短句要求的关键词。识别文本未写入测试历史。"
                                            } else {
                                                "Whisper 已返回文本，但未识别出全部预设关键词：" +
                                                    evaluation.missingTerms.joinToString("、") +
                                                    "。请按提示清晰朗读后重试。识别文本未写入测试历史。"
                                            },
                                            transcript = transcript.text
                                        )
                                    } catch (problem: Throwable) {
                                        finish(
                                            if (cancelled.get() || asrCancelled || problem is InterruptedException) TestCenterOutcome.CANCELLED
                                            else TestCenterOutcome.FAILED,
                                            if (cancelled.get() || asrCancelled) "真实语音识别已取消；临时音频已清理。" else "真实语音识别执行失败。",
                                            problem.message ?: problem.javaClass.simpleName
                                        )
                                    } finally {
                                        samples.fill(0.0f)
                                    }
                                }
                            } catch (rejected: java.util.concurrent.RejectedExecutionException) {
                                samples.fill(0.0f)
                                finish(TestCenterOutcome.FAILED, "ASR 工作队列已关闭，无法执行识别。", rejected.message)
                            }
                        },
                        onError = { message ->
                            val recordingOutcome = if (cancelled.get() || asrCancelled) {
                                TestCenterOutcome.CANCELLED
                            } else TestCenterOutcome.FAILED
                            persistRecordingEvidence(
                                recordingOutcome,
                                if (recordingOutcome == TestCenterOutcome.CANCELLED) {
                                    "麦克风录音检查已取消。"
                                } else {
                                    "真实设备麦克风录音未能完成。"
                                },
                                message
                            )
                            finish(recordingOutcome, message)
                        },
                        onAutoStop = {
                            mainHandler.post {
                                if (!finalized.get() && !activityDestroyed) dialog.setMessage("检测到语音结束，正在整理音频并进行本机识别…")
                            }
                        },
                        onCaptureReleased = {
                            mainHandler.post {
                                if (!asrBusy) scheduleOfflineAsrIdleEviction()
                            }
                        }
                    )
                } catch (problem: Throwable) {
                    persistRecordingEvidence(
                        TestCenterOutcome.FAILED,
                        "真实设备麦克风录音启动失败。",
                        problem.message
                    )
                    finish(TestCenterOutcome.FAILED, "无法启动 ASR 麦克风录音。", problem.message)
                }
            }
            stopButton?.setOnClickListener {
                if (asrRecorder.isRecording()) {
                    stopButton?.isEnabled = false
                    dialog.setMessage("录音已停止，正在整理音频并进行本机识别…")
                    asrRecorder.stop()
                }
            }
            cancelButton?.setOnClickListener {
                cancelled.set(true)
                asrCancelled = true
                cancelButton?.isEnabled = false
                if (asrRecorder.isCaptureActive()) {
                    dialog.setMessage("已请求取消；正在停止录音并清理临时音频…")
                    runCatching { asrRecorder.stop() }
                } else if (!asrBusy) {
                    finish(TestCenterOutcome.CANCELLED, "用户取消了 ASR 检查；没有保存录音。")
                } else {
                    dialog.setMessage("已请求取消；正在等待当前模型准备步骤安全结束…")
                }
            }
        }
        dialog.setCancelable(false)
        dialog.show()

        try {
            prepareRuntimeFor(
                target = RuntimeResidencyPolicy.Target.ASR,
                onReady = {
                    if (cancelled.get() || activityDestroyed || !asrActivityForeground) {
                        finish(TestCenterOutcome.CANCELLED, "应用生命周期取消了 ASR 检查。")
                        return@prepareRuntimeFor
                    }
                    try {
                        asrExecutor.execute {
                            try {
                                val files = asrModelManager.installedModel()
                                    ?: throw IllegalStateException("Whisper 模型缺失或完整性标记无效。")
                                synchronized(asrEngineLock) {
                                    if (asrEngine == null) asrEngine = OfflineWhisperEngine(files, numThreads = 4)
                                }
                                check(!cancelled.get() && !activityDestroyed && asrActivityForeground) { "应用生命周期取消了 ASR 检查。" }
                                mainHandler.post {
                                    if (cancelled.get() || activityDestroyed || !asrActivityForeground) {
                                        finish(TestCenterOutcome.CANCELLED, "应用生命周期取消了 ASR 检查。")
                                    } else {
                                        runtimeReady = true
                                        asrBusy = false
                                        startButton?.isEnabled = true
                                        dialog.setMessage("本机 Whisper 已准备就绪。点击“开始录音”，朗读下面的短句，再点击“停止并识别”。\n\n" +
                                            AsrLanguageProbePolicy.prompt(normalized) +
                                            "\n\n音频仅在内存中处理，不保存录音或识别文本。")
                                    }
                                }
                            } catch (problem: Throwable) {
                                finish(
                                    if (cancelled.get() || problem is InterruptedException) TestCenterOutcome.CANCELLED else TestCenterOutcome.FAILED,
                                    if (cancelled.get()) "ASR 检查已取消。" else "Whisper 运行时准备失败。",
                                    problem.message ?: problem.javaClass.simpleName
                                )
                            }
                        }
                    } catch (rejected: java.util.concurrent.RejectedExecutionException) {
                        finish(TestCenterOutcome.FAILED, "ASR 工作队列已关闭。", rejected.message)
                    }
                },
                onFailure = { message ->
                    finish(if (cancelled.get()) TestCenterOutcome.CANCELLED else TestCenterOutcome.NOT_TESTED, message)
                },
                onProgress = { message ->
                    if (!activityDestroyed) mainHandler.post {
                        if (!finalized.get()) dialog.setMessage(message)
                    }
                }
            )
        } catch (problem: Throwable) {
            finish(TestCenterOutcome.FAILED, "无法准备 ASR 运行时。", problem.message)
        }
    }

    private fun runTestCenterLocalModelLoadReadinessCheck(
        onComplete: (TestCaseResult) -> Unit
    ) {
        val definition = TestCenterPlan.fullSystemCases.first { it.id == "LOCAL-MODEL-LOAD" }
        val modelPresent = modelFile.isFile
        val integrityVerified = modelPresent && modelIntegrityCache.isVerified()
        val runtimeReady = ::localEngine.isInitialized && localEngine.isReady
        val outcome = when {
            !modelPresent -> TestCenterOutcome.NOT_TESTED
            !integrityVerified -> TestCenterOutcome.NOT_TESTED
            !runtimeReady -> TestCenterOutcome.NOT_TESTED
            else -> TestCenterOutcome.PASSED
        }
        val reason = when {
            !modelPresent -> "本地 Qwen 模型文件不存在；统一测试不会自动下载模型。"
            !integrityVerified -> "模型文件尚无有效 SHA-256 完整性标记；需要先完成模型校验。"
            !runtimeReady -> "模型文件身份已验证，但 Qwen 运行时当前未驻留；统一测试不会自动加载大型模型。"
            else -> "本地 Qwen 模型文件存在、完整性标记有效且 LiteRT-LM 运行时已就绪。"
        }
        onComplete(TestCaseResult(
            caseId = definition.id,
            revision = definition.revision,
            module = definition.module,
            outcome = outcome,
            reason = reason,
            evidence = if (outcome == TestCenterOutcome.PASSED) TestCenterEvidence.AUTOMATED else TestCenterEvidence.NONE,
            appVersion = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull(),
            deviceModel = android.os.Build.MODEL,
            androidVersion = android.os.Build.VERSION.RELEASE,
            modelArtifact = MODEL_FILE_NAME,
            backend = if (::localEngine.isInitialized) localEngine.backendName else null
        ))
    }

    /**
     * Verifies that every existing language profile is still bound to its prepared
     * reference and eligible for the loaded native TTS runtime. PCM synthesis is
     * measured separately by TTS-NATIVE-PCM; this case never reuses that result.
     */
    private fun runTestCenterSpeakerTtsUsabilityCheck(
        onComplete: (TestCaseResult) -> Unit
    ) {
        val definition = TestCenterPlan.fullSystemCases.first {
            it.id == "SPEAKER-TTS-USABILITY"
        }
        val startedAt = System.currentTimeMillis()
        fun notTested(reason: String) = TestCaseResult(
            caseId = definition.id,
            revision = definition.revision,
            module = definition.module,
            outcome = TestCenterOutcome.NOT_TESTED,
            startedAtEpochMs = startedAt,
            durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
            reason = reason,
            evidence = TestCenterEvidence.NONE,
            deviceModel = android.os.Build.MODEL,
            androidVersion = android.os.Build.VERSION.RELEASE,
            modelArtifact = "ZONOS3",
            backend = "speaker-profile-generation-gate"
        )
        if (activityDestroyed || backupBusy || AppStorageCoordinator.storageOperationsBlocked ||
            voiceImportInProgress || voicePrepareInProgress
        ) {
            onComplete(notTested("声音档案导入/准备或备份恢复正在运行；本项未读取可能正在变化的档案。"))
            return
        }
        val lease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        if (lease == null) {
            onComplete(notTested("设备资源正被其他任务使用；本项未启动，以避免与档案更新并发读取。"))
            return
        }
        try {
            verifyExecutor.execute {
                val result = try {
                    // Include partial imports, interrupted generations and invalidation
                    // markers. A damaged/incomplete profile must not disappear from the
                    // candidate set merely because it fails the usability predicate.
                    val candidates = listOf("it", "zh").filter {
                        hasTestCenterSpeakerProfileCandidate(it)
                    }
                    val usable = candidates.filter { language ->
                        runCatching { isTestCenterVoiceProfileUsable(language) }.getOrDefault(false)
                    }
                    val runtimeReady = nativeTtsReady && !nativeTtsLoadInProgress
                    val outcome = TestCenterPlan.resolveSpeakerTtsUsabilityOutcome(
                        profileCount = candidates.size,
                        usableProfileCount = usable.size,
                        nativeRuntimeReady = runtimeReady
                    )
                    val invalid = candidates - usable.toSet()
                    val reason = when (outcome) {
                        TestCenterOutcome.PASSED ->
                            "现存档案均与当前参考音频代次匹配且保持加密，可供已加载的 ZONOS3 TTS 使用：${usable.joinToString()}。本项检查档案绑定与运行时就绪状态；真实 PCM 生成由 TTS-NATIVE-PCM 独立检查。"
                        TestCenterOutcome.FAILED ->
                            "发现不可用于 TTS 的声音档案：${invalid.joinToString()}。档案文件、加密状态、失效标记或参考音频代次不匹配。"
                        else -> when {
                            candidates.isEmpty() -> "没有可检查的中文或意大利语声音档案；本项未测试。"
                            !runtimeReady -> "声音档案绑定检查完成，但 ZONOS3 原生 TTS 尚未就绪；本项未测试。"
                            else -> "声音档案尚未满足 TTS 使用条件；本项未测试。"
                        }
                    }
                    TestCaseResult(
                        caseId = definition.id,
                        revision = definition.revision,
                        module = definition.module,
                        outcome = outcome,
                        startedAtEpochMs = startedAt,
                        durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                        reason = reason,
                        error = invalid.takeIf { it.isNotEmpty() }?.joinToString(),
                        evidence = if (outcome == TestCenterOutcome.PASSED ||
                            outcome == TestCenterOutcome.FAILED
                        ) TestCenterEvidence.AUTOMATED else TestCenterEvidence.NONE,
                        appVersion = runCatching {
                            packageManager.getPackageInfo(packageName, 0).versionName
                        }.getOrNull(),
                        deviceModel = android.os.Build.MODEL,
                        androidVersion = android.os.Build.VERSION.RELEASE,
                        modelArtifact = "ZONOS3",
                        backend = "speaker-profile-generation-gate"
                    )
                } catch (error: Throwable) {
                    TestCaseResult(
                        caseId = definition.id,
                        revision = definition.revision,
                        module = definition.module,
                        outcome = TestCenterOutcome.FAILED,
                        startedAtEpochMs = startedAt,
                        durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                        reason = "声音档案 TTS 可用性检查发生未处理错误；没有将未完成检查误报为通过。",
                        error = error.message ?: error.javaClass.simpleName,
                        evidence = TestCenterEvidence.AUTOMATED,
                        deviceModel = android.os.Build.MODEL,
                        androidVersion = android.os.Build.VERSION.RELEASE,
                        modelArtifact = "ZONOS3",
                        backend = "speaker-profile-generation-gate"
                    )
                } finally {
                    lease.close()
                }
                mainHandler.post { if (!activityDestroyed) onComplete(result) }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            lease.close()
            onComplete(notTested("无法启动声音档案 TTS 可用性检查：" + (error.message ?: "验证任务队列已关闭")))
        }
    }

    private fun runTestCenterSpeakerProfileReadbackCheck(
        onComplete: (TestCaseResult) -> Unit
    ) {
        val definition = TestCenterPlan.fullSystemCases.first {
            it.id == "SPEAKER-IMPORT-READBACK"
        }
        val startedAt = System.currentTimeMillis()
        val lease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        if (lease == null) {
            onComplete(TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = TestCenterOutcome.NOT_TESTED,
                reason = "设备资源正被其他任务使用，未启动声音档案回读检查。",
                evidence = TestCenterEvidence.NONE
            ))
            return
        }
        try {
            verifyExecutor.execute {
                val result = try {
                    val verifiedLanguages = mutableListOf<String>()
                    val failures = mutableListOf<String>()
                    // Count every existing or interrupted profile, not only profiles
                    // that already pass the usability gate. Otherwise a corrupt
                    // Chinese profile could be silently omitted when Italian is valid.
                    val candidates = listOf("it", "zh").filter {
                        hasTestCenterSpeakerProfileCandidate(it)
                    }
                    candidates.forEach { language ->
                        var embedding: FloatArray? = null
                        try {
                            check(isTestCenterVoiceProfileUsable(language)) {
                                "声音档案缺失、加密状态异常、代次不匹配或仍处于失效锁定状态。"
                            }
                            embedding = loadTestCenterVoiceEmbedding(language)
                            check(embedding!!.size == 192 && embedding!!.all { it.isFinite() }) {
                                "解密后的说话人特征维度或数值无效"
                            }
                            verifiedLanguages += language
                        } catch (error: Throwable) {
                            failures += "${voiceLanguageLabel(language)}：${error.message ?: error.javaClass.simpleName}"
                        } finally {
                            embedding?.fill(0f)
                        }
                    }
                    val outcome = TestCenterPlan.resolveProfileReadbackOutcome(
                        candidateCount = candidates.size,
                        verifiedCount = verifiedLanguages.size
                    )
                    TestCaseResult(
                        caseId = definition.id,
                        revision = definition.revision,
                        module = definition.module,
                        outcome = outcome,
                        startedAtEpochMs = startedAt,
                        durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                        reason = when (outcome) {
                            TestCenterOutcome.PASSED ->
                                "所有现存声音档案均已真实解密，特征维度与数值检查通过：${verifiedLanguages.joinToString()}。未保存或输出特征内容。"
                            TestCenterOutcome.NOT_TESTED ->
                                "没有可供回读的中文或意大利语声音档案；本项未测试。"
                            else ->
                                "声音档案回读未全部通过。已验证：${verifiedLanguages.joinToString()}；失败：${failures.joinToString("；")}"
                        },
                        error = failures.takeIf { it.isNotEmpty() }?.joinToString("；"),
                        evidence = if (outcome == TestCenterOutcome.PASSED ||
                            outcome == TestCenterOutcome.FAILED
                        ) TestCenterEvidence.AUTOMATED else TestCenterEvidence.NONE,
                        appVersion = runCatching {
                            packageManager.getPackageInfo(packageName, 0).versionName
                        }.getOrNull(),
                        deviceModel = android.os.Build.MODEL,
                        androidVersion = android.os.Build.VERSION.RELEASE,
                        backend = "encrypted-speaker-profile-readback"
                    )
                } catch (error: Throwable) {
                    TestCaseResult(
                        caseId = definition.id,
                        revision = definition.revision,
                        module = definition.module,
                        outcome = TestCenterOutcome.FAILED,
                        startedAtEpochMs = startedAt,
                        durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                        reason = "声音档案回读检查发生未处理错误；资源锁将在结束时释放。",
                        error = error.message ?: error.javaClass.simpleName,
                        evidence = TestCenterEvidence.AUTOMATED,
                        deviceModel = android.os.Build.MODEL,
                        androidVersion = android.os.Build.VERSION.RELEASE,
                        backend = "encrypted-speaker-profile-readback"
                    )
                } finally {
                    lease.close()
                }
                mainHandler.post { if (!activityDestroyed) onComplete(result) }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            lease.close()
            onComplete(TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = TestCenterOutcome.NOT_TESTED,
                reason = "无法启动声音档案回读检查：" + (error.message ?: "验证任务队列已关闭"),
                evidence = TestCenterEvidence.NONE
            ))
        }
    }

    private fun runTestCenterOcrCheck(onComplete: ((TestCaseResult) -> Unit)? = null) {
        val definition = TestCenterPlan.fullSystemCases.first {
            it.id == "OCR-LOCAL-IMAGE"
        }
        fun recordNotTested(reason: String) {
            val result = TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = TestCenterOutcome.NOT_TESTED,
                reason = reason,
                evidence = TestCenterEvidence.NONE,
                appVersion = runCatching {
                    packageManager.getPackageInfo(packageName, 0).versionName
                }.getOrNull(),
                deviceModel = android.os.Build.MODEL,
                androidVersion = android.os.Build.VERSION.RELEASE
            )
            if (onComplete != null) { onComplete(result); return }
            val updated = TestCenterResultLedger.append(
                modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                listOf(result)
            )
            val saved = runCatching {
                modelPerformancePrefs.edit()
                    .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                    .commit()
            }.getOrDefault(false)
            if (saved) appendSharedTestHistory("本地 OCR 图像检查", "未测试", reason)
            AlertDialog.Builder(this)
                .setTitle("本地 OCR 图像检查")
                .setMessage(reason + if (saved) "\n结果已保存为“未测试”。" else "\n结果保存失败。")
                .setPositiveButton("关闭", null)
                .show()
        }
        if (activityDestroyed || !asrActivityForeground) {
            recordNotTested("应用不在前台，未启动 OCR 检查。")
            return
        }
        if (backupBusy || AppStorageCoordinator.storageOperationsBlocked ||
            voiceImportInProgress || voicePrepareInProgress ||
            nativeTtsBusy || nativeTtsLoadInProgress || modelLoadInProgress ||
            asrBusy || asrRecorder.isCaptureActive()
        ) {
            recordNotTested("当前有模型、录音、声音档案或备份任务正在运行；本次未打断现有任务。")
            return
        }
        val lease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        if (lease == null) {
            recordNotTested("设备资源正被其他任务使用，未启动 OCR 检查。")
            return
        }
        val startedAt = System.currentTimeMillis()
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        testCenterOcrCancellation = cancelled
        val dialog = AlertDialog.Builder(this)
            .setTitle("本地 OCR 图像检查")
            .setMessage("正在生成本地意大利语文字图片并调用设备内 OCR。取消会丢弃结果；当前识别任务需要先结束才能释放资源。")
            .setNegativeButton("取消", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                if (cancelled.compareAndSet(false, true)) {
                    cancelTestCenterOcrProbe()
                    dialog.setMessage("已请求取消；OCR 正在完成当前不可中断的识别任务，完成后会丢弃结果。")
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
                }
            }
        }
        if (onComplete == null) dialog.show()
        try {
            verifyExecutor.execute {
                var bitmap: android.graphics.Bitmap? = null
                var imageBytes: ByteArray? = null
                var outcome = TestCenterOutcome.NOT_TESTED
                var reason = ""
                try {
                    check(!cancelled.get() && !activityDestroyed && asrActivityForeground) {
                        "OCR 检查已取消或应用离开前台。"
                    }
                    bitmap = android.graphics.Bitmap.createBitmap(
                        1200, 360, android.graphics.Bitmap.Config.ARGB_8888
                    )
                    val canvas = android.graphics.Canvas(bitmap!!)
                    canvas.drawColor(android.graphics.Color.WHITE)
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.BLACK
                        textSize = 112f
                        typeface = android.graphics.Typeface.create(
                            android.graphics.Typeface.SANS_SERIF,
                            android.graphics.Typeface.BOLD
                        )
                    }
                    canvas.drawText("CIAO MONDO", 64f, 220f, paint)
                    val output = object : java.io.ByteArrayOutputStream() {
                        fun wipe() {
                            buf.fill(0)
                            reset()
                        }
                    }
                    try {
                        check(bitmap!!.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, output)) {
                            "无法生成 OCR 测试图片。"
                        }
                        imageBytes = output.toByteArray()
                    } finally {
                        output.wipe()
                    }
                    check(!cancelled.get() && !activityDestroyed && asrActivityForeground) {
                        "OCR 检查已取消或应用离开前台。"
                    }
                    val recognized = TutorOfflineOcr.recognize(imageBytes!!)
                    check(!cancelled.get() && !activityDestroyed && asrActivityForeground) {
                        "OCR 检查已取消或应用离开前台。"
                    }
                    check(recognized.isNotBlank()) {
                        "本地 OCR 未能从清晰的 CIAO MONDO 测试图片中识别出文字。"
                    }
                    outcome = TestCenterOutcome.PASSED
                    reason = "程序生成的意大利语文字图片已通过本地 OCR 并返回非空文本。识别文本未保存；该检查只验证 OCR 管线，不代表真实照片准确率。"
                } catch (error: Throwable) {
                    outcome = if (cancelled.get() ||
                        error is InterruptedException ||
                        error.message?.contains("cancel", ignoreCase = true) == true
                    ) TestCenterOutcome.CANCELLED else TestCenterOutcome.FAILED
                    reason = error.message ?: error.javaClass.simpleName
                } finally {
                    imageBytes?.fill(0)
                    bitmap?.let { if (!it.isRecycled) it.recycle() }
                    if (testCenterOcrCancellation === cancelled) testCenterOcrCancellation = null
                    lease.close()
                }
                val completedAt = System.currentTimeMillis()
                val result = TestCaseResult(
                    caseId = definition.id,
                    revision = definition.revision,
                    module = definition.module,
                    outcome = outcome,
                    startedAtEpochMs = startedAt,
                    durationMs = (completedAt - startedAt).coerceAtLeast(0L),
                    reason = reason,
                    evidence = when (outcome) {
                        TestCenterOutcome.PASSED, TestCenterOutcome.FAILED ->
                            TestCenterEvidence.AUTOMATED
                        else -> TestCenterEvidence.NONE
                    },
                    appVersion = runCatching {
                        packageManager.getPackageInfo(packageName, 0).versionName
                    }.getOrNull(),
                    deviceModel = android.os.Build.MODEL,
                    androidVersion = android.os.Build.VERSION.RELEASE,
                    backend = "mlkit-local-latin-ocr"
                )
                if (onComplete != null) { mainHandler.post { onComplete(result) }; return@execute }
                val updated = TestCenterResultLedger.append(
                    modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                    listOf(result)
                )
                val saved = runCatching {
                    modelPerformancePrefs.edit()
                        .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                        .commit()
                }.getOrDefault(false)
                if (saved) {
                    appendSharedTestHistory(
                        "本地 OCR 图像检查",
                        when (outcome) {
                            TestCenterOutcome.PASSED -> "通过"
                            TestCenterOutcome.FAILED -> "失败"
                            else -> "已取消"
                        },
                        reason
                    )
                }
                mainHandler.post {
                    if (activityDestroyed || isFinishing || isDestroyed) return@post
                    dialog.setMessage(
                        when (outcome) {
                            TestCenterOutcome.PASSED -> "检查通过。"
                            TestCenterOutcome.FAILED -> "检查失败。"
                            else -> "检查已取消。"
                        } + "\n" + reason +
                            if (saved) "\n用例证据已保存到统一测试历史。"
                            else "\n证据保存失败，本次结果未写入测试历史。"
                    )
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).apply {
                        text = "关闭"
                        isEnabled = true
                        setOnClickListener { dialog.dismiss() }
                    }
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            if (testCenterOcrCancellation === cancelled) testCenterOcrCancellation = null
            cancelled.set(true)
            lease.close()
            val reason = "无法启动 OCR 检查：" + (error.message ?: "任务队列已关闭")
            if (onComplete != null) {
                onComplete(TestCaseResult(caseId = definition.id, revision = definition.revision, module = definition.module,
                    outcome = TestCenterOutcome.NOT_TESTED, reason = reason, evidence = TestCenterEvidence.NONE,
                    deviceModel = android.os.Build.MODEL, androidVersion = android.os.Build.VERSION.RELEASE,
                    backend = "mlkit-local-latin-ocr"))
                return
            }
            dialog.setMessage(reason)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).apply {
                text = "关闭"
                setOnClickListener { dialog.dismiss() }
            }
        }
    }

    /**
     * Runs a fixed, local-only Italian teaching prompt through the actual Qwen engine.
     * The model must already be loaded and verified; this smoke test never downloads
     * weights or sends the prompt to a cloud provider.
     */
    private fun runTestCenterLocalModelInferenceCheck(onComplete: ((TestCaseResult) -> Unit)? = null) {
        val definition = TestCenterPlan.fullSystemCases.first {
            it.id == "LOCAL-MODEL-INFERENCE"
        }
        fun recordNotTested(reason: String) {
            val result = TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = TestCenterOutcome.NOT_TESTED,
                reason = reason,
                evidence = TestCenterEvidence.NONE,
                appVersion = runCatching {
                    packageManager.getPackageInfo(packageName, 0).versionName
                }.getOrNull(),
                deviceModel = android.os.Build.MODEL,
                androidVersion = android.os.Build.VERSION.RELEASE,
                modelArtifact = MODEL_FILE_NAME,
                backend = if (::localEngine.isInitialized) localEngine.backendName else null
            )
            if (onComplete != null) { onComplete(result); return }
            val aiOfflineDefinition = TestCenterPlan.fullSystemCases.first { it.id == "AI-T05" }
            val aiOfflineResult = result.copy(
                caseId = aiOfflineDefinition.id, revision = aiOfflineDefinition.revision,
                module = aiOfflineDefinition.module,
                backend = if (::localEngine.isInitialized) localEngine.backendName else null
            )
            val updated = TestCenterResultLedger.append(
                modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                listOf(result, aiOfflineResult)
            )
            val saved = runCatching {
                modelPerformancePrefs.edit()
                    .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                    .commit()
            }.getOrDefault(false)
            if (saved) appendSharedTestHistory("本地 Qwen 推理检查", "未测试", reason)
            AlertDialog.Builder(this)
                .setTitle("本地 Qwen 推理检查")
                .setMessage(reason + if (saved) "\n结果已保存为“未测试”。" else "\n结果保存失败。")
                .setPositiveButton("关闭", null)
                .show()
        }
        if (!::localEngine.isInitialized || !localEngine.isReady) {
            recordNotTested("本地 Qwen 尚未加载。请先在 AI 与模型页面加载本地模型，再运行推理检查。")
            return
        }
        if (!modelFile.isFile || !modelIntegrityCache.isVerified()) {
            recordNotTested("本地模型文件或 SHA-256 身份验证标记不可用。请先重新校验模型文件。")
            return
        }
        if (activityDestroyed || !asrActivityForeground ||
            localEngine.isGenerating || nativeTtsBusy || nativeTtsLoadInProgress ||
            asrBusy || asrRecorder.isCaptureActive() ||
            voiceImportInProgress || voicePrepareInProgress || backupBusy ||
            AppStorageCoordinator.storageOperationsBlocked
        ) {
            recordNotTested("应用状态或其他设备任务不适合启动本地推理；未打断现有任务。")
            return
        }
        val lease = AppWorkGate.tryAcquire(AppWorkGate.Task.CHAT)
        if (lease == null) {
            recordNotTested("设备资源正被其他任务使用，未启动本地推理。")
            return
        }
        val startedAt = System.currentTimeMillis()
        val startedElapsed = android.os.SystemClock.elapsedRealtime()
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        val completed = java.util.concurrent.atomic.AtomicBoolean(false)
        val generationDone = java.util.concurrent.atomic.AtomicBoolean(false)
        val output = StringBuilder()
        val metricsRef = java.util.concurrent.atomic.AtomicReference<ModelPerformanceMetrics?>(null)
        val dialog = AlertDialog.Builder(this)
            .setTitle("本地 Qwen 推理检查")
            .setMessage("正在通过本机 Qwen3-0.6B 执行固定意大利语教学提示词。不会调用 Gemini、Groq 或其他云端服务。")
            .setNegativeButton("取消", null)
            .create()
        testCenterLocalModelCancellation = cancelled

        fun finish(outcome: TestCenterOutcome, reason: String, metrics: ModelPerformanceMetrics? = null) {
            if (!completed.compareAndSet(false, true)) return
            if (testCenterLocalModelCancellation === cancelled) testCenterLocalModelCancellation = null
            val offlineEvaluation = synchronized(output) {
                AiProviderTestPolicy.evaluate("AI-T05", output.toString())
            }
            val completedAt = System.currentTimeMillis()
            val result = TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = outcome,
                startedAtEpochMs = startedAt,
                durationMs = (completedAt - startedAt).coerceAtLeast(0L),
                reason = reason,
                evidence = when (outcome) {
                    TestCenterOutcome.PASSED, TestCenterOutcome.FAILED ->
                        TestCenterEvidence.AUTOMATED
                    else -> TestCenterEvidence.NONE
                },
                appVersion = runCatching {
                    packageManager.getPackageInfo(packageName, 0).versionName
                }.getOrNull(),
                deviceModel = android.os.Build.MODEL,
                androidVersion = android.os.Build.VERSION.RELEASE,
                modelArtifact = MODEL_FILE_NAME,
                backend = metrics?.backendName ?: localEngine.backendName
            )
            if (onComplete != null) {
                lease.close()
                mainHandler.post { onComplete(result) }
                return
            }
            val aiOfflineDefinition = TestCenterPlan.fullSystemCases.first { it.id == "AI-T05" }
            val aiOfflineResult = result.copy(
                caseId = aiOfflineDefinition.id, revision = aiOfflineDefinition.revision,
                module = aiOfflineDefinition.module,
                reason = reason,
                backend = metrics?.backendName ?: localEngine.backendName
            )
            val updated = TestCenterResultLedger.append(
                modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                listOf(result, aiOfflineResult)
            )
            val saved = runCatching {
                modelPerformancePrefs.edit()
                    .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                    .commit()
            }.getOrDefault(false)
            if (saved) {
                appendSharedTestHistory(
                    "本地 Qwen 推理检查",
                    when (outcome) {
                        TestCenterOutcome.PASSED -> "通过"
                        TestCenterOutcome.FAILED -> "失败"
                        else -> "已取消"
                    },
                    reason
                )
            }
            lease.close()
            mainHandler.post {
                if (activityDestroyed || isFinishing || isDestroyed) return@post
                dialog.setMessage(
                    when (outcome) {
                        TestCenterOutcome.PASSED -> "检查通过。"
                        TestCenterOutcome.FAILED -> "检查失败。"
                        else -> "检查已取消。"
                    } + "\n" + reason +
                        if (saved) "\n用例证据已保存到统一测试历史。"
                        else "\n证据保存失败，本次结果未写入测试历史。"
                )
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).apply {
                    text = "关闭"
                    isEnabled = true
                    setOnClickListener { dialog.dismiss() }
                }
            }
        }

        fun finishIfGenerationDone(metricsFallback: Boolean = false) {
            if (!generationDone.get() || completed.get()) return
            val metrics = metricsRef.get()
            if (metrics == null && !metricsFallback) return
            val responseLength = synchronized(output) { output.length }
            val offlineEvaluation = synchronized(output) {
                AiProviderTestPolicy.evaluate("AI-T05", output.toString())
            }
            val outcome = when {
                cancelled.get() || activityDestroyed || !asrActivityForeground ->
                    TestCenterOutcome.CANCELLED
                offlineEvaluation.passed -> TestCenterOutcome.PASSED
                else -> TestCenterOutcome.FAILED
            }
            val reason = buildString {
                when (outcome) {
                    TestCenterOutcome.PASSED -> append("AI-T05 本地固定回答通过关键内容覆盖检查；").append(offlineEvaluation.reason)
                    TestCenterOutcome.FAILED -> append("AI-T05 本地固定回答未通过关键内容检查；").append(offlineEvaluation.reason)
                    else -> append("用户或应用生命周期请求取消；本次输出已丢弃。")
                }
                if (metrics != null) {
                    append(" 后端 ").append(metrics.backendName)
                    append("；首块 ").append(metrics.timeToFirstChunkMs?.let { "$it ms" } ?: "未提供")
                    append("；总耗时 ").append(metrics.totalMs).append(" ms")
                    append("；吞吐 ").append("%.1f".format(Locale.ROOT, metrics.charactersPerSecond)).append(" 字符/秒")
                    metrics.processPssKb?.let { append("；PSS ").append(it / 1024L).append(" MB") }
                } else {
                    append(" 性能指标回调未提供；本次不报告性能数值。")
                }
                append(" 未保存提示词或模型回答内容。")
            }
            finish(outcome, reason, metrics)
        }

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                if (cancelled.compareAndSet(false, true)) {
                    cancelTestCenterLocalModelProbe()
                    dialog.setMessage("已请求停止本地推理，正在等待 LiteRT-LM 安全恢复对话会话…")
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
                }
            }
        }
        if (onComplete == null) dialog.show()
        try {
            localEngine.sendStreaming(
                text = "请用中文解释意大利语短语“Buongiorno, vorrei un caffè”的意思，并给出一个简短的餐厅点单例句。",
                memoryContext = "",
                onChunk = { chunk ->
                    if (cancelled.get()) {
                        runCatching { localEngine.cancelGeneration() }
                    } else {
                        synchronized(output) { output.append(chunk) }
                    }
                },
                onDone = {
                    generationDone.set(true)
                    finishIfGenerationDone()
                    mainHandler.postDelayed({ finishIfGenerationDone(metricsFallback = true) }, 250L)
                },
                onError = { error ->
                    finish(
                        if (cancelled.get()) TestCenterOutcome.CANCELLED else TestCenterOutcome.FAILED,
                        if (cancelled.get()) "本地推理已取消并完成会话恢复。"
                        else "本地 Qwen 推理失败：" + (error.message ?: error.javaClass.simpleName)
                    )
                },
                onCancelled = {
                    finish(TestCenterOutcome.CANCELLED, "本地推理已取消；LiteRT-LM 会话恢复回调已完成。")
                },
                onMetrics = { metrics ->
                    metricsRef.set(metrics)
                    finishIfGenerationDone()
                },
                requestStartedAtElapsedMs = startedElapsed
            )
        } catch (error: Throwable) {
            finish(
                if (cancelled.get()) TestCenterOutcome.CANCELLED else TestCenterOutcome.FAILED,
                "无法启动本地 Qwen 推理：" + (error.message ?: error.javaClass.simpleName)
            )
        }
    }

    /**
     * Exercises the real LiteRT-LM cancellation and conversation-recovery path.
     * It cancels automatically after the first generated chunk, then verifies the
     * model remains ready and no generation/lease remains active.
     */
    private fun runTestCenterStabilityCancellationCheck(onComplete: ((TestCaseResult) -> Unit)? = null) {
        val definition = TestCenterPlan.fullSystemCases.first {
            it.id == "STABILITY-CANCELLATION"
        }
        fun recordNotTested(reason: String) {
            val result = TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = TestCenterOutcome.NOT_TESTED,
                reason = reason,
                evidence = TestCenterEvidence.NONE,
                appVersion = runCatching {
                    packageManager.getPackageInfo(packageName, 0).versionName
                }.getOrNull(),
                deviceModel = android.os.Build.MODEL,
                androidVersion = android.os.Build.VERSION.RELEASE,
                modelArtifact = MODEL_FILE_NAME,
                backend = if (::localEngine.isInitialized) localEngine.backendName else null
            )
            if (onComplete != null) { onComplete(result); return }
            val updated = TestCenterResultLedger.append(
                modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                listOf(result)
            )
            val saved = runCatching {
                modelPerformancePrefs.edit()
                    .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                    .commit()
            }.getOrDefault(false)
            if (saved) appendSharedTestHistory("本地模型取消与恢复检查", "未测试", reason)
            AlertDialog.Builder(this)
                .setTitle("取消与恢复检查")
                .setMessage(reason + if (saved) "\n结果已保存为“未测试”。" else "\n结果保存失败。")
                .setPositiveButton("关闭", null)
                .show()
        }
        if (!::localEngine.isInitialized || !localEngine.isReady ||
            !modelFile.isFile || !modelIntegrityCache.isVerified()
        ) {
            recordNotTested("本地 Qwen 未加载或模型完整性标记不可用。请先加载并校验本地模型。")
            return
        }
        if (activityDestroyed || !asrActivityForeground || localEngine.isGenerating ||
            nativeTtsBusy || nativeTtsLoadInProgress || asrBusy ||
            asrRecorder.isCaptureActive() || voiceImportInProgress ||
            voicePrepareInProgress || backupBusy || AppStorageCoordinator.storageOperationsBlocked
        ) {
            recordNotTested("当前应用状态或其他任务不适合运行取消与恢复检查。")
            return
        }
        val lease = AppWorkGate.tryAcquire(AppWorkGate.Task.CHAT)
        if (lease == null) {
            recordNotTested("设备资源正被其他任务使用，未启动取消与恢复检查。")
            return
        }
        val startedAt = System.currentTimeMillis()
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        val lifecycleCancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        val autoCancelIssued = java.util.concurrent.atomic.AtomicBoolean(false)
        val autoCancelSucceeded = java.util.concurrent.atomic.AtomicBoolean(false)
        val completed = java.util.concurrent.atomic.AtomicBoolean(false)
        testCenterStabilityCancellation = cancelled
        testCenterStabilityLifecycleCancelled = lifecycleCancelled
        val dialog = AlertDialog.Builder(this)
            .setTitle("取消与恢复检查")
            .setMessage("正在执行本地推理；系统会在首个文本片段到达后自动取消，并检查 LiteRT-LM 是否恢复可用。")
            .setNegativeButton("关闭", null)
            .create()
        fun finish(outcome: TestCenterOutcome, reason: String) {
            if (!completed.compareAndSet(false, true)) return
            if (testCenterStabilityCancellation === cancelled) testCenterStabilityCancellation = null
            if (testCenterStabilityLifecycleCancelled === lifecycleCancelled) {
                testCenterStabilityLifecycleCancelled = null
            }
            val result = TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = outcome,
                startedAtEpochMs = startedAt,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                reason = reason,
                evidence = if (outcome == TestCenterOutcome.PASSED ||
                    outcome == TestCenterOutcome.FAILED
                ) TestCenterEvidence.AUTOMATED else TestCenterEvidence.NONE,
                appVersion = runCatching {
                    packageManager.getPackageInfo(packageName, 0).versionName
                }.getOrNull(),
                deviceModel = android.os.Build.MODEL,
                androidVersion = android.os.Build.VERSION.RELEASE,
                modelArtifact = MODEL_FILE_NAME,
                backend = localEngine.backendName
            )
            if (onComplete != null) {
                lease.close()
                mainHandler.post { onComplete(result) }
                return
            }
            val updated = TestCenterResultLedger.append(
                modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]"),
                listOf(result)
            )
            val saved = runCatching {
                modelPerformancePrefs.edit()
                    .putString(TestCenterResultLedger.PREFERENCES_KEY, updated)
                    .commit()
            }.getOrDefault(false)
            if (saved) {
                appendSharedTestHistory(
                    "本地模型取消与恢复检查",
                    when (outcome) {
                        TestCenterOutcome.PASSED -> "通过"
                        TestCenterOutcome.FAILED -> "失败"
                        else -> "已取消"
                    },
                    reason
                )
            }
            lease.close()
            mainHandler.post {
                if (activityDestroyed || isFinishing || isDestroyed) return@post
                dialog.setMessage(
                    when (outcome) {
                        TestCenterOutcome.PASSED -> "检查通过。"
                        TestCenterOutcome.FAILED -> "检查失败。"
                        else -> "检查已取消。"
                    } + "\n" + reason +
                        if (saved) "\n用例证据已保存到统一测试历史。"
                        else "\n证据保存失败，本次结果未写入测试历史。"
                )
            }
        }
        if (onComplete == null) dialog.show()
        try {
            localEngine.sendStreaming(
                text = "请用中文详细解释意大利语短语“Mi può consigliare qualcosa di tipico?”，给出两个餐厅场景例句，并说明礼貌表达的区别。",
                memoryContext = "",
                onChunk = {
                    if (lifecycleCancelled.get()) {
                        cancelled.set(true)
                        runCatching { localEngine.cancelGeneration() }
                    } else if (autoCancelIssued.compareAndSet(false, true)) {
                        cancelled.set(true)
                        autoCancelSucceeded.set(
                            runCatching { localEngine.cancelGeneration() }.getOrDefault(false)
                        )
                    }
                },
                onDone = {
                    if (lifecycleCancelled.get()) {
                        finish(TestCenterOutcome.CANCELLED, "应用离开前台时取消了检查。")
                    } else {
                        finish(
                            TestCenterOutcome.FAILED,
                            if (autoCancelIssued.get()) {
                                "已请求取消，但模型仍正常结束；未收到会话取消恢复回调。"
                            } else {
                                "模型在首个文本片段到达前已结束，未能验证取消路径。"
                            }
                        )
                    }
                },
                onError = { error ->
                    finish(
                        if (lifecycleCancelled.get()) TestCenterOutcome.CANCELLED
                        else TestCenterOutcome.FAILED,
                        if (lifecycleCancelled.get()) "应用生命周期取消了检查。"
                        else "取消与恢复检查发生错误：" + (error.message ?: error.javaClass.simpleName)
                    )
                },
                onCancelled = {
                    val recovered = localEngine.isReady && !localEngine.isGenerating
                    val passed = autoCancelIssued.get() && autoCancelSucceeded.get() &&
                        !lifecycleCancelled.get() && recovered
                    finish(
                        if (passed) TestCenterOutcome.PASSED
                        else if (lifecycleCancelled.get()) TestCenterOutcome.CANCELLED
                        else TestCenterOutcome.FAILED,
                        when {
                            passed -> "首个文本片段后已取消原生推理；LiteRT-LM 会话恢复完成，模型仍就绪且生成状态已清空。"
                            lifecycleCancelled.get() -> "应用生命周期触发取消；本次不计为自动取消测试通过。"
                            !recovered -> "取消回调已到达，但模型会话未恢复到可用状态。"
                            else -> "未能确认自动取消请求与会话恢复均成功。"
                        }
                    )
                }
            )
        } catch (error: Throwable) {
            finish(
                if (lifecycleCancelled.get()) TestCenterOutcome.CANCELLED else TestCenterOutcome.FAILED,
                "无法启动取消与恢复检查：" + (error.message ?: error.javaClass.simpleName)
            )
        }
    }

    /** Persist one bounded summary for the latest completed manual Test Center run. */
    private fun persistTestCenterRunSummary(
        label: String,
        results: List<TestCaseResult>,
        startedAtEpochMs: Long
    ) {
        val summary = TestCenterPlan.summarize(results)
        val completedAt = System.currentTimeMillis()
        val encoded = org.json.JSONObject()
            .put("schema", 1)
            .put("label", label)
            .put("started_at_ms", startedAtEpochMs)
            .put("completed_at_ms", completedAt)
            .put("outcome", summary.outcome.name)
            .put("passed", summary.passed)
            .put("failed", summary.failed)
            .put("not_tested", summary.notTested)
            .put("skipped", summary.skipped)
            .put("needs_device", summary.needsPhysicalDevice)
            .put("cancelled", summary.cancelled)
            .put("total", summary.total)
            .toString()
        if (!modelPerformancePrefs.edit()
                .putString("test_center_last_run_v1", encoded)
                .commit()
        ) {
            android.util.Log.w("TestCenter", "Unable to persist latest run summary")
        }
    }

    private fun showTestCenterEvidenceHistory() {
        val results = TestCenterResultLedger.decode(
            modelPerformancePrefs.getString(TestCenterResultLedger.PREFERENCES_KEY, "[]")
        )
        val recentResults = results.takeLast(30)
        val summary = TestCenterPlan.summarize(recentResults)
        val latestRun = runCatching {
            org.json.JSONObject(modelPerformancePrefs.getString("test_center_last_run_v1", "{}") ?: "{}")
        }.getOrNull()
        val legacyHistory = runCatching {
            org.json.JSONArray(modelPerformancePrefs.getString("shared_test_history_v1", "[]") ?: "[]")
        }.getOrElse { org.json.JSONArray() }

        // Present legacy operational diagnostics and case-level evidence in one
        // chronological view. Their storage schemas remain separate for backward
        // compatibility, but users no longer have to choose between two histories.
        val timeline = mutableListOf<Pair<Long, String>>()
        recentResults.forEach { result ->
            val timestamp = result.startedAtEpochMs ?: 0L
            val details = buildString {
                append(result.caseId).append(" · R").append(result.revision)
                    .append(" · ").append(result.module.label)
                    .append(" · ").append(result.outcome.name)
                    .append(" · ").append(result.evidence.name)
                result.durationMs?.let { append(" · ").append(it).append(" ms") }
                append('\n')
                result.reason?.takeIf { it.isNotBlank() }?.let { append("原因：").append(it).append('\n') }
                result.error?.takeIf { it.isNotBlank() }?.let { append("错误：").append(it).append('\n') }
                if (result.modelArtifact != null || result.backend != null) {
                    append("模型/后端：").append(result.modelArtifact ?: "未记录")
                        .append(" / ").append(result.backend ?: "未记录").append('\n')
                }
            }
            timeline += timestamp to details
        }
        for (index in 0 until legacyHistory.length()) {
            val entry = legacyHistory.optJSONObject(index) ?: continue
            val timestamp = entry.optLong("at", 0L)
            val details = buildString {
                append(entry.optString("category", "运行诊断"))
                    .append(" · ").append(entry.optString("result", "未知"))
                    .append('\n')
                entry.optString("detail").takeIf { it.isNotBlank() }?.let { append(it) }
            }
            timeline += timestamp to details
        }
        val recentTimeline = timeline.sortedByDescending { it.first }.take(30)

        val body = buildString {
            if (latestRun != null && latestRun.optLong("completed_at_ms", 0L) > 0L) {
                val completedAt = latestRun.optLong("completed_at_ms")
                append("最近一次测试：").append(latestRun.optString("label", "统一测试"))
                    .append(" · ").append(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(completedAt)))
                    .append('\n')
                append("通过 ").append(latestRun.optInt("passed"))
                    .append(" · 失败 ").append(latestRun.optInt("failed"))
                    .append(" · 未测试 ").append(latestRun.optInt("not_tested"))
                    .append(" · 跳过 ").append(latestRun.optInt("skipped"))
                    .append(" · 待真机 ").append(latestRun.optInt("needs_device"))
                    .append(" · 已取消 ").append(latestRun.optInt("cancelled"))
                    .append(" / 共 ").append(latestRun.optInt("total")).append(" 项\n\n")
            } else {
                append("尚无完整的单次测试汇总。\n\n")
            }
            append("最近用例记录概况：")
                .append("通过 ").append(summary.passed)
                .append(" · 失败 ").append(summary.failed)
                .append(" · 未测试 ").append(summary.notTested)
                .append(" · 跳过 ").append(summary.skipped)
                .append(" · 待真机 ").append(summary.needsPhysicalDevice)
                .append(" · 已取消 ").append(summary.cancelled)
                .append("\n（此处统计最近最多 30 条用例记录；下方统一显示用例证据与运行诊断。）\n\n")
            if (recentTimeline.isEmpty()) {
                append("尚无测试或运行诊断记录。")
            } else {
                recentTimeline.forEach { (at, details) ->
                    if (at > 0L) {
                        append(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(at)))
                            .append('\n')
                    }
                    append(details).append("\n\n")
                }
            }
        }
        val textView = TextView(this).apply {
            text = body
            textSize = 13f
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            setPadding(20, 14, 20, 14)
        }
        AlertDialog.Builder(this)
            .setTitle("统一测试与运行诊断历史")
            .setView(ScrollView(this).apply { addView(textView) })
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun showDevicePerformanceDiagnostics() {
        restoreLastModelPerformanceReport()
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        fun card(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = AppDesignSystem.roundedSurface(
                this@MainActivity, AppDesignSystem.Radius.cardDp,
                AppDesignSystem.Colors.surfaceSoft.toInt(), AppDesignSystem.Colors.border.toInt()
            )
            elevation = 0f
        }
        fun label(value: String, size: Float = 13f, color: Int = AppDesignSystem.Colors.textSecondary.toInt()) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
            }
        fun valueText(size: Float = 22f) = TextView(this).apply {
            textSize = size
            setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        }
        fun addGap(parent: LinearLayout, height: Int = 10) {
            parent.addView(View(this), LinearLayout.LayoutParams(1, dp(height)))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(16), dp(17), dp(24))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(19), dp(19), dp(19), dp(18))
            background = AppDesignSystem.heroSurface(this@MainActivity, 23)
            elevation = 0f
        }
        hero.addView(label("DEVICE HEALTH  ·  设备健康", 11f, AppDesignSystem.Colors.heroTextSecondary.toInt()).apply {
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            letterSpacing = 0.08f
        })
        hero.addView(TextView(this).apply {
            text = "统一性能与测试中心"
            textSize = 23f
            setTextColor(AppDesignSystem.Colors.heroTextPrimary.toInt())
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setPadding(0, dp(7), 0, dp(5))
        })
        hero.addView(label("实时查看内存、热状态和模型驻留；所有手动测试统一从本页的全系统或模块入口启动。", 12f, AppDesignSystem.Colors.heroTextSecondary.toInt()))
        root.addView(hero)
        addGap(root, 16)

        root.addView(label("实时状态", 14f, AppDesignSystem.Colors.accentStrong.toInt()).apply {
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        })
        addGap(root, 8)
        val memoryCard = card()
        memoryCard.addView(label("内存压力", 13f))
        val memoryValue = valueText(25f)
        memoryCard.addView(memoryValue)
        val memoryDetail = label("")
        memoryCard.addView(memoryDetail)
        val advanced = label("高级信息：查看应用自身内存占用", 12f, AppDesignSystem.Colors.accentStrong.toInt()).apply {
            setPadding(0, dp(9), 0, 0)
        }
        val advancedDetail = label("", 12f)
        advanced.setOnClickListener {
            advancedDetail.visibility =
                if (advancedDetail.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        memoryCard.addView(advanced)
        memoryCard.addView(advancedDetail)
        root.addView(memoryCard)

        val metricsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val thermalCard = card()
        thermalCard.addView(label("手机热状态"))
        val thermalValue = valueText(20f)
        thermalCard.addView(thermalValue)
        val thermalNote = label("来自 Android 系统热状态接口")
        thermalCard.addView(thermalNote)
        metricsRow.addView(thermalCard, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val chatCard = card()
        chatCard.addView(label("聊天模型"))
        val chatValue = valueText(18f)
        chatCard.addView(chatValue)
        chatCard.addView(label("本地对话模型驻留情况"))
        metricsRow.addView(chatCard, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            leftMargin = dp(9)
        })
        root.addView(metricsRow)

        addGap(root, 10)
        val recommendationCard = card()
        recommendationCard.addView(label("当前运行建议", 13f, AppDesignSystem.Colors.accentStrong.toInt()).apply {
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        })
        val recommendationValue = label(
            "正在读取设备状态…",
            14f,
            AppDesignSystem.Colors.textPrimary.toInt()
        ).apply {
            setPadding(0, dp(6), 0, 0)
        }
        recommendationCard.addView(recommendationValue)
        recommendationCard.addView(label(
            "根据实时内存、热状态和已有历史诊断给出建议；不会自动加载或卸载模型。",
            11f
        ).apply { setPadding(0, dp(6), 0, 0) })
        root.addView(recommendationCard)

        addGap(root, 16)
        root.addView(label("模型驻留", 14f, AppDesignSystem.Colors.accentStrong.toInt()).apply {
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        })
        addGap(root, 8)
        val modelCard = card()
        fun modelRow(name: String): Pair<TextView, TextView> {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(7), 0, dp(7))
            }
            val title = label(name, 14f, AppDesignSystem.Colors.textPrimary.toInt())
            val state = label("读取中", 13f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
                gravity = Gravity.END
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            }
            row.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(state)
            modelCard.addView(row)
            return title to state
        }
        val asrRow = modelRow("离线语音识别 · Whisper")
        val ttsRow = modelRow("语音合成 · ZONOS3")
        root.addView(modelCard)

        addGap(root, 16)
        root.addView(label("独立模块测试", 14f, AppDesignSystem.Colors.accentStrong.toInt()).apply {
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        })
        addGap(root, 8)
        val moduleCard = card()
        val fullSystemButton = Button(this).apply {
            text = "运行统一测试流程"
            AppDesignSystem.styleToolButton(this@MainActivity, this, primary = true)
            setOnClickListener { runTestCenterSuite() }
        }
        moduleCard.addView(fullSystemButton)
        moduleCard.addView(label(
            "串行检查全部冻结用例；当前只自动执行已接入的项目，其余项目会标记为未测试或待真机检查。",
            12f
        ))
        TestCenterModule.values().toList().chunked(2).forEach { modules ->
            val moduleRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            modules.forEachIndexed { index, module ->
                val moduleButton = Button(this).apply {
                    text = module.label
                    AppDesignSystem.styleToolButton(this@MainActivity, this)
                    setOnClickListener { showTestCenterModuleDetails(module) }
                }
                moduleRow.addView(
                    moduleButton,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (index > 0) leftMargin = dp(8)
                    }
                )
            }
            if (modules.size == 1) {
                moduleRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            }
            moduleCard.addView(moduleRow)
        }
        moduleCard.addView(label(
            "按模块查看固定测试用例和最近证据。未接入执行器的用例会如实显示未测试。",
            12f
        ))
        root.addView(moduleCard)

        addGap(root, 16)
        root.addView(label("测试结果与运行建议", 14f, AppDesignSystem.Colors.accentStrong.toInt()).apply {
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        })
        addGap(root, 8)
        val reportCard = card()
        val report = label("尚无历史模型共存诊断。设备状态可在此查看，手动测试统一使用上方模块入口。", 14f, AppDesignSystem.Colors.textPrimary.toInt())
        val reportMeta = label("", 11f, AppDesignSystem.Colors.textSecondary.toInt()).apply {
            setPadding(0, dp(9), 0, 0)
        }
        reportCard.addView(report)
        reportCard.addView(reportMeta)
        root.addView(reportCard)
        val historyCard = card()
        historyCard.addView(label("统一测试与运行诊断历史", 14f, AppDesignSystem.Colors.textPrimary.toInt()))
        historyCard.addView(label("单一入口查看最近测试结果、失败原因、模型/后端信息和运行诊断；最多显示最近 30 条。", 12f))
        val evidenceButton = Button(this).apply {
            text = "查看统一历史与问题定位"
            AppDesignSystem.styleToolButton(this@MainActivity, this)
            setOnClickListener { showTestCenterEvidenceHistory() }
        }
        historyCard.addView(evidenceButton)
        addGap(root, 10)
        root.addView(historyCard)

        val refreshButton = Button(this).apply {
            text = "刷新设备状态"
            AppDesignSystem.styleToolButton(this@MainActivity, this)
        }
        addGap(root, 8)
        root.addView(refreshButton)

        fun renderSnapshot(updateReport: Boolean = true) {
            val snapshot = captureModelDeviceSnapshot()
            val memoryLabel = ModelPerformanceAdvisor.memoryLabel(snapshot)
            memoryValue.text = memoryLabel
            memoryValue.setTextColor(when (memoryLabel) {
                "紧张" -> AppDesignSystem.Colors.warning
                "一般" -> AppDesignSystem.Colors.caution
                else -> AppDesignSystem.Colors.success
            })
            memoryDetail.text = "系统可用内存：%.1f GB".format(Locale.ROOT, snapshot.availableMemoryMb / 1024.0)
            advancedDetail.text = "应用自身内存占用：约 %.0f MB（PSS）".format(Locale.ROOT, snapshot.processPssMb.toDouble())
            thermalValue.text = ModelPerformanceAdvisor.thermalLabel(snapshot.thermalStatus)
            thermalValue.setTextColor(when {
                snapshot.thermalStatus < 0 -> AppDesignSystem.Colors.textSecondary.toInt()
                snapshot.thermalStatus >= ModelPerformanceAdvisor.THERMAL_SEVERE -> AppDesignSystem.Colors.statusDanger
                snapshot.thermalStatus == ModelPerformanceAdvisor.THERMAL_MODERATE -> AppDesignSystem.Colors.warning
                else -> AppDesignSystem.Colors.success
            })
            chatValue.text = if (snapshot.chatResident) "已驻留" else "未加载"
            chatValue.setTextColor(if (snapshot.chatResident) AppDesignSystem.Colors.success else AppDesignSystem.Colors.textSecondary.toInt())
            asrRow.second.text = if (snapshot.asrResident) "● 已驻留" else "○ 未加载"
            asrRow.second.setTextColor(if (snapshot.asrResident) AppDesignSystem.Colors.success else AppDesignSystem.Colors.textSecondary.toInt())
            ttsRow.second.text = if (snapshot.ttsResident) "● 已驻留" else "○ 未加载"
            ttsRow.second.setTextColor(if (snapshot.ttsResident) AppDesignSystem.Colors.success else AppDesignSystem.Colors.textSecondary.toInt())
            recommendationValue.text = ModelPerformanceAdvisor.recommendation(
                snapshot,
                modelPerformancePrefs.getBoolean("asr_passed", false),
                modelPerformancePrefs.getBoolean("tts_passed", false)
            )
            if (updateReport) {
                report.text = lastModelPerformanceReport
                    ?: "暂无历史模型共存诊断记录。新的模型加载与推理检查统一从上方模块测试入口启动。"
                reportMeta.text = if (lastModelPerformanceAt > 0L) {
                    "历史诊断时间：" + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(lastModelPerformanceAt)) +
                        " · " + if (modelPerformancePrefs.contains("last_report")) "已保存在本机" else "仅当前运行期间保留"
                } else {
                    "此处只显示历史诊断，不再单独启动第二套测试流程。"
                }
            }
        }
        renderSnapshot()
        refreshButton.setOnClickListener { renderSnapshot() }

        val dialog = AlertDialog.Builder(this)
            .setTitle("设备性能与模型管理")
            .setView(ScrollView(this).apply {
                isFillViewport = true
                addView(root)
            })
            .setNegativeButton("关闭", null)
            .create()
         // Keep the "real-time" device snapshot current while this panel is visible,
        // without leaving a periodic callback alive after the dialog is dismissed.
        val snapshotRefresh = object : Runnable {
            override fun run() {
                if (!dialog.isShowing || activityDestroyed) return
                // Do not overwrite in-flight test progress in the report card.
                renderSnapshot(updateReport = false)
                mainHandler.postDelayed(this, 3_000L)
            }
        }
        dialog.setOnDismissListener {
            mainHandler.removeCallbacks(snapshotRefresh)
        }
        dialog.show()
        mainHandler.postDelayed(snapshotRefresh, 3_000L)
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(24)).coerceAtLeast(dp(284)),
            (resources.displayMetrics.heightPixels * 0.86f).toInt()
        )
    }

    private fun runOneTapModelPerformanceTest(onUpdate: (String, Boolean) -> Unit) {
        if (modelPerformanceTestInProgress) return
        if (!::localEngine.isInitialized || !localEngine.isReady) {
            onUpdate("请先下载并加载本地聊天模型，再进行共存测试。", true)
            return
        }
        if (!asrModelManager.isInstalled()) {
            onUpdate("请先下载并安装离线 Whisper 语音识别模型，再进行共存测试。", true)
            return
        }
        if (localEngine.isGenerating || asrBusy || asrRecorder.isCaptureActive() ||
            nativeTtsBusy || nativeTtsLoadInProgress || modelLoadInProgress ||
            backupBusy || voiceImportInProgress || voicePrepareInProgress ||
            AppStorageCoordinator.asrModelInstallInProgress
        ) {
            onUpdate("当前有模型或数据任务正在运行。请等任务结束后再测试。", true)
            return
        }
        val lease = AppWorkGate.tryAcquire(AppWorkGate.Task.MODEL_LOAD)
        if (lease == null) {
            onUpdate("设备正在处理其他任务，请稍后再测试。", true)
            return
        }
        val beforeTestSnapshot = captureModelDeviceSnapshot()
        if (!ModelPerformanceAdvisor.canProbeAsr(beforeTestSnapshot)) {
            lease.close()
            onUpdate(
                "当前系统内存余量不足或手机热状态不适合额外执行 Whisper 推理。请先关闭其他大型应用、等待手机降温后再试。",
                true
            )
            return
        }
        modelPerformanceTestCancelled = false
        val testStartedAtEpochMs = System.currentTimeMillis()
        modelPerformanceTestInProgress = true
        nativeTtsBusy = true
        mainHandler.removeCallbacks(asrIdleEvictionRunnable)
        onUpdate("测试 1/2：检查聊天模型与离线语音识别共存…", false)
        try {
            verifyExecutor.execute {
                var asrPassed = false
                var asrInferencePassed = false
                var ttsPassed = false
                var ttsLoadAttempted = false
                var asrError: String? = null
                var asrLoadMs: Long? = null
                var asrInferenceMs: Long? = null
                var ttsLoadMs: Long? = null
                var ttsGenerationMs: Long? = null
                var ttsGenerationStartedAtEpochMs: Long? = null
                var ttsPcmDurationMs: Long? = null
                var ttsGenerationPassed = false
                var ttsGenerationNote = "未执行真实语音生成。"
                var ttsNote = "未测试语音合成。"
                try {
                    try {
                    mainHandler.post {
                        if (!activityDestroyed) onUpdate("测试 1/2：正在加载并确认 Whisper 识别引擎…", false)
                    }
                    if (asrEngine == null) {
                        val files = asrModelManager.installedModel()
                            ?: throw IllegalStateException("离线识别模型校验失败，请重新安装。")
                        val asrLoadStartedAt = System.nanoTime()
                        val candidate = OfflineWhisperEngine(files, numThreads = 4)
                        asrLoadMs = (System.nanoTime() - asrLoadStartedAt) / 1_000_000L
                        synchronized(asrEngineLock) {
                            if (asrEngine == null) asrEngine = candidate else candidate.close()
                        }
                        refreshAsrRuntimeStatus()
                    }
                    asrPassed = asrEngine != null && localEngine.isReady
                } catch (error: Throwable) {
                    asrError = error.message ?: error.javaClass.simpleName
                }
                var afterAsr = captureModelDeviceSnapshot()
                if (asrPassed) {
                    var probeSamples: FloatArray? = null
                    try {
                        mainHandler.post {
                            if (!activityDestroyed) onUpdate("测试 1/2：正在执行一次本地合成信号识别，检查真实 Whisper 推理…", false)
                        }
                        val recognizer = synchronized(asrEngineLock) { asrEngine }
                            ?: throw IllegalStateException("Whisper 引擎未能保持驻留。")
                        val samples = ModelPerformanceProbeAudio.syntheticAsrProbeSamples()
                        probeSamples = samples
                        check(OfflineSpeechChunker.splitRanges(samples).isNotEmpty()) {
                            "合成测试信号未通过语音片段检测。"
                        }
                        val result = recognizer.transcribe(
                            samples,
                            SpeechRecognitionMode.ITALIAN,
                            isCancelled = { modelPerformanceTestCancelled || activityDestroyed }
                        )
                        asrInferenceMs = result.elapsedMs
                        // The recognized text is deliberately discarded: this is
                        // an inference/runtime probe, not an accuracy or language test.
                        asrInferencePassed = true
                    } catch (error: Throwable) {
                        asrError = error.message ?: error.javaClass.simpleName
                        if (error is OutOfMemoryError) {
                            asrPassed = false
                            closeAsrEngineSynchronously()
                        }
                    } finally {
                        probeSamples?.fill(0.0f)
                    }
                }
                afterAsr = captureModelDeviceSnapshot()
                mainHandler.post {
                    if (!activityDestroyed) onUpdate(
                        if (asrPassed && asrInferencePassed) {
                            "测试 1/2 完成：聊天与 Whisper 同时驻留，且真实推理调用成功。"
                        } else {
                            "测试 1/2 未通过：模型驻留或 Whisper 推理未能完成。"
                        },
                        false
                    )
                }
                if (modelPerformanceTestCancelled) {
                    ttsNote = "测试已取消，未继续三模型测试。"
                } else if (asrPassed && asrInferencePassed) {
                    val backbone = TtsModelStore.file(this, TtsModelStore.backbone)
                    val decoder = TtsModelStore.file(this, TtsModelStore.decoder)
                    ttsNote = when {
                        !backbone.isFile || !decoder.isFile ->
                            "语音合成模型文件尚未完整安装，已跳过三模型测试。"
                        !ModelPerformanceAdvisor.canProbeTts(afterAsr) ->
                            "为避免内存不足或手机过热，已跳过高负载语音合成测试。"
                        else -> "正在检查三模型共存…"
                    }
                    if (ttsNote != "正在检查三模型共存…") {
                        mainHandler.post {
                            if (!activityDestroyed) onUpdate("测试 2/2：三模型测试已跳过。$ttsNote", false)
                        }
                    }
                    if (ttsNote == "正在检查三模型共存…") {
                        try {
                            if (!TtsModelStore.isValid(backbone, TtsModelStore.backbone) ||
                                !TtsModelStore.isValid(decoder, TtsModelStore.decoder)
                            ) throw IllegalStateException("语音合成模型文件未通过完整性校验。")
                            if (nativeTtsReady) {
                                val alreadyResident = captureModelDeviceSnapshot()
                                ttsPassed = ModelPerformanceAdvisor.canKeepThreeRuntimesResident(alreadyResident)
                                ttsNote = if (ttsPassed) {
                                    "语音合成原本已驻留，三种模型均驻留且内存/温度余量通过。"
                                } else {
                                    "语音合成已驻留，但三模型未全部驻留或当前内存/温度余量不足。"
                                }
                            } else {
                                mainHandler.post {
                                    if (!activityDestroyed) onUpdate("测试 2/2：聊天、语音识别已驻留，正在安全检查语音合成…", false)
                                }
                                if (!NativeVoiceEngine.ensureLibraryLoaded()) {
                                    throw IllegalStateException(NativeVoiceEngine.errorMessage())
                                }
                                ttsLoadAttempted = true
                                val ttsLoadStartedAt = System.nanoTime()
                                val loaded = NativeVoiceEngine.nativeLoadTtsRuntime(
                                    backbone.absolutePath, decoder.absolutePath
                                )
                                if (modelPerformanceTestCancelled || activityDestroyed) {
                                    throw InterruptedException("用户已取消测试。")
                                }
                                if (!loaded) {
                                    throw IllegalStateException(
                                        runCatching { NativeVoiceEngine.nativeGetTtsLoadError() }
                                            .getOrNull()?.takeIf { it.isNotBlank() }
                                            ?: "语音合成运行时加载失败。"
                                    )
                                }
                                ttsLoadMs = (System.nanoTime() - ttsLoadStartedAt) / 1_000_000L
                                nativeTtsReady = true
                                val duringThree = captureModelDeviceSnapshot()
                                ttsPassed = ModelPerformanceAdvisor.canKeepThreeRuntimesResident(duringThree)
                                ttsNote = if (ttsPassed) {
                                    "三模型加载成功，测试期间内存和温度仍在可接受范围。"
                                } else {
                                    "三模型虽然加载成功，但内存余量或温度不理想，不建议同时常驻。"
                                }
                            }
                            if (ttsPassed) {
                                if (!hasUsableVoiceEmbedding("it")) {
                                    ttsGenerationNote = "未执行：尚未建立意大利语说话人档案；模型加载通过不等于语音生成通过。"
                                } else {
                                    mainHandler.post {
                                        if (!activityDestroyed) onUpdate("测试 2/2：正在生成并播放真实意大利语 PCM…", false)
                                    }
                                    try {
                                        ttsGenerationStartedAtEpochMs = System.currentTimeMillis()
                                        val metrics = runItalianTtsPcmProbe()
                                        ttsGenerationMs = metrics.first
                                        ttsPcmDurationMs = metrics.second
                                        ttsGenerationPassed = true
                                        ttsGenerationNote = "真实 PCM 已生成，AudioTrack 播放头已到达目标帧；实际扬声器声学效果仍需实机听感检查。"
                                    } catch (error: Throwable) {
                                        ttsGenerationNote = "真实 PCM 生成未通过：" +
                                            (error.message ?: error.javaClass.simpleName)
                                    }
                                }
                            }
                        } catch (error: Throwable) {
                            ttsNote = "三模型测试未通过：" + (error.message ?: error.javaClass.simpleName)
                        } finally {
                            if (ttsLoadAttempted) {
                                val released = runCatching {
                                    NativeVoiceEngine.nativeUnloadTtsRuntime()
                                }.isSuccess
                                nativeTtsReady = !released
                                if (!released) {
                                    ttsPassed = false
                                    ttsNote += " 原生运行时未能确认释放，应用将保留已驻留状态并停止后续压力测试。"
                                }
                                ttsLoadAttempted = false
                            }
                        }
                    }
                }
                if (modelPerformanceTestCancelled) {
                    ttsPassed = false
                    ttsNote = "测试已取消，未继续或未完成三模型检查。"
                    ttsGenerationNote = "用户取消，未执行真实语音生成。"
                } else if (!asrPassed || !asrInferencePassed) {
                    ttsNote = "Whisper 推理阶段未通过，已跳过三模型测试。"
                }
                if (!ttsPassed && ttsGenerationNote == "未执行真实语音生成。") {
                    ttsGenerationNote = "未执行：三模型加载/共存测试未通过或已跳过。"
                }
                afterAsr = captureModelDeviceSnapshot()
                val recommendation = ModelPerformanceAdvisor.recommendation(
                    afterAsr, asrPassed && asrInferencePassed, ttsPassed
                )
                val report = buildString {
                    append("测试结果\n")
                    append("聊天 + Whisper 驻留：").append(if (asrPassed) "成功" else "未通过").append('\n')
                    append("Whisper 合成信号推理：").append(
                        if (asrInferencePassed) "调用成功"
                        else if (modelPerformanceTestCancelled) "用户取消"
                        else "未通过或未执行"
                    ).append('\n')
                    if (asrError != null) append("识别模型原因：").append(asrError).append('\n')
                    append("三模型测试：").append(ttsNote).append('\n')
                    append("Whisper 本轮初始化耗时：").append(asrLoadMs?.let { "$it ms" } ?: if (asrPassed) "测试前已驻留" else "未完成").append('\n')
                    append("Whisper 合成信号推理耗时：").append(asrInferenceMs?.let { "$it ms" } ?: "未完成").append('\n')
                    append("ZONOS3 本轮加载耗时：").append(ttsLoadMs?.let { "$it ms" } ?: if (ttsPassed) "测试前已驻留" else "未加载或已跳过").append('\n')
                    append("意大利语 TTS 生成/播放：").append(
                        if (ttsGenerationPassed) "成功（真实 PCM + AudioTrack 播放头完成）" else ttsGenerationNote
                    ).append('\n')
                    append("PCM 生成耗时：").append(ttsGenerationMs?.let { "$it ms" } ?: "未完成").append('\n')
                    append("生成音频时长：").append(ttsPcmDurationMs?.let { "$it ms" } ?: "未完成").append("\n\n")
                    append("应用 PSS：").append(beforeTestSnapshot.processPssMb).append(" → ").append(afterAsr.processPssMb)
                        .append(" MB（变化 ").append(afterAsr.processPssMb - beforeTestSnapshot.processPssMb).append(" MB）\n")
                    append("系统可用内存：%.1f GB → %.1f GB".format(Locale.ROOT,
                        beforeTestSnapshot.availableMemoryMb / 1024.0, afterAsr.availableMemoryMb / 1024.0))
                    append("\n当前温度状态：").append(ModelPerformanceAdvisor.thermalLabel(afterAsr.thermalStatus))
                    append("\n\n建议：").append(recommendation)
                    append("\n\nWhisper 阶段包含一次合成信号推理（不评价识别准确率）；存在意大利语声音档案时会执行真实 TTS PCM 生成，并等待 AudioTrack 播放头到达目标帧。该检查不代表真实扬声器音质、音量和听感已验收，也不代表 30 分钟稳定性或持续性能已通过。")
                }
                persistModelPerformanceReport(
                    report = report,
                    asrPassed = asrPassed && asrInferencePassed,
                    ttsPassed = ttsPassed,
                    snapshot = afterAsr,
                    asrLoadMs = asrLoadMs,
                    asrInferenceMs = asrInferenceMs,
                    ttsLoadMs = ttsLoadMs,
                    testStartedAtEpochMs = testStartedAtEpochMs,
                    ttsGenerationPassed = ttsGenerationPassed,
                    ttsGenerationNote = ttsGenerationNote,
                    ttsGenerationStartedAtEpochMs = ttsGenerationStartedAtEpochMs,
                    ttsGenerationDurationMs = ttsGenerationMs,
                    testCancelled = modelPerformanceTestCancelled
                )
                    } catch (error: Throwable) {
                        persistModelPerformanceReport(
                            "性能测试中断：" + (error.message ?: error.javaClass.simpleName) +
                                "\n建议先使用聊天模型 + 语音识别的平衡模式。",
                            testStartedAtEpochMs = testStartedAtEpochMs,
                            testCancelled = modelPerformanceTestCancelled
                        )
                    } finally {
                    lease.close()
                    nativeTtsBusy = false
                    modelPerformanceTestInProgress = false
                    modelPerformanceTestCancelled = false
                    mainHandler.post {
                        if (!activityDestroyed) {
                            onUpdate(lastModelPerformanceReport ?: "性能测试已结束，请查看测试建议。", true)
                        }
                    }
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            lease.close()
            nativeTtsBusy = false
            modelPerformanceTestInProgress = false
            onUpdate("无法启动性能测试任务，请稍后重试。", true)
        }
    }

    private fun showPortableBackupMenu() {
        if (AppStorageCoordinator.storageOperationsBlocked) {
            engineStatus.text = "正在进行本机备份/恢复，或上次恢复未成功回滚；数据操作暂时锁定。"
            return
        }
        if (backupBusy || AppStorageCoordinator.storageOperationsBlocked || nativeTtsBusy || localEngine.isGenerating || memorySendInProgress || voiceImportInProgress || voicePrepareInProgress) {
            engineStatus.text = "请等待当前对话、记忆或声音处理完成后再进行备份。"
            return
        }
        AlertDialog.Builder(this)
            .setTitle("本机加密备份")
            .setItems(arrayOf("创建加密备份", "从备份恢复")) { _, which ->
                showBackupPasswordDialog(restoring = which == 1)
            }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun showBackupPasswordDialog(restoring: Boolean) {
        val password = EditText(this).apply {
            hint = "备份密码（至少 12 个字符）"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val confirm = if (restoring) null else EditText(this).apply {
            hint = "再次输入备份密码"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 8, 28, 0)
            addView(password)
            if (confirm != null) addView(confirm)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (restoring) "输入备份密码" else "设置备份密码")
            .setMessage(
                if (restoring) "恢复会合并词汇本、课程掌握进度、六阶段教学开始与完成记录、课程测验错题和学习计划；不会覆盖本机对话记忆、个人事实或本地声音档案。旧版包含对话或声音文件的备份不再支持导入。密码不会上传或保存在应用中。"
                else "备份包含词汇本、课程掌握进度、六阶段教学开始与完成记录、课程测验错题和学习计划；不包含对话记录、个人事实、自动摘要、ASR 转写、声音样本、处理后音频或说话人特征。密码不会上传或保存在应用中；忘记密码将无法恢复备份。"
            )
            .setView(layout)
            .setNegativeButton("取消", null)
            .setPositiveButton("继续", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val first = password.text.toString()
                val second = confirm?.text?.toString()
                if (first.length < 12 || (!restoring && first != second)) {
                    engineStatus.text = if (restoring) "备份密码至少需要 12 个字符。" else "密码至少 12 个字符，并且两次输入必须一致。"
                    return@setOnClickListener
                }
                pendingBackupPassword?.fill(0.toChar())
                pendingBackupPassword = first.toCharArray()
                pendingBackupRestore = restoring
                backupBusy = true
                password.text.clear()
                confirm?.text?.clear()
                dialog.dismiss()
                val intent = if (restoring) {
                    Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/octet-stream"
                    }
                } else {
                    Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/octet-stream"
                        putExtra(Intent.EXTRA_TITLE, "PersonalAI-Backup.paib")
                    }
                }
                try {
                    startActivityForResult(intent, if (restoring) BACKUP_RESTORE_REQUEST else BACKUP_CREATE_REQUEST)
                } catch (error: Exception) {
                    pendingBackupPassword?.fill(0.toChar())
                    pendingBackupPassword = null
                    backupBusy = false
                    engineStatus.text = "无法打开系统文件选择器：" + (error.message ?: "未知错误")
                }
            }
        }
        dialog.show()
    }

    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == TUTOR_CAMERA_CAPTURE_REQUEST) {
            val capturedFile = pendingTutorCameraFile
            pendingTutorCameraFile = null
            if (resultCode == RESULT_OK && capturedFile != null && capturedFile.isFile && capturedFile.length() > 0L) {
                val capturedUri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", capturedFile)
                prepareTutorImage(capturedUri, capturedFile)
            } else {
                capturedFile?.delete()
                tutorImageButton.isEnabled = true
                if (pendingTutorImage == null) tutorImageButton.text = "📷 识别图片"
                engineStatus.text = "已取消拍摄，未保存照片。"
            }
            return
        }
        if (requestCode == TUTOR_IMAGE_PICK_REQUEST) {
            if (resultCode == RESULT_OK && data?.data != null) {
                prepareTutorImage(data.data!!)
            } else {
                tutorImageButton.isEnabled = true
                if (pendingTutorImage == null) tutorImageButton.text = "📷 识别图片"
            }
            return
        }
        if (requestCode == VOICE_AUDIO_PICK_REQUEST && resultCode == RESULT_OK) {
            data?.data?.let { importVoiceAudio(it, selectedVoiceLanguage) }
            return
        }
        if (requestCode == BACKUP_CREATE_REQUEST || requestCode == BACKUP_RESTORE_REQUEST) {
            val password = pendingBackupPassword
            val restoring = pendingBackupRestore
            pendingBackupPassword = null
            if (resultCode != RESULT_OK || data?.data == null) {
                password?.fill(0.toChar())
                backupBusy = false
                return
            }
            if (password == null) {
                backupBusy = false
                return
            }
            val uri = data.data!!
            val backupLease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
            if (backupLease == null) {
                password.fill(0.toChar())
                backupBusy = false
                engineStatus.text = "另一个高负载任务正在使用设备资源，请稍后执行备份。"
                return
            }
            engineStatus.text = if (restoring) "正在验证并恢复加密备份，请勿关闭应用…" else "正在创建并写入加密备份…"
            try {
                memoryExecutor.execute({
                    val transfer = File(cacheDir, "portable-backup-transfer.paib")
                    try {
                        val backup = PortableAppBackup(cacheDir, voiceDirectory, memoryStore, voicePrefs, voiceVault)
                        if (restoring) {
                            contentResolver.openInputStream(uri)?.use { input ->
                                FileOutputStream(transfer).use { output ->
                                    val buffer = ByteArray(64 * 1024)
                                    var total = 0L
                                    while (true) {
                                        val count = input.read(buffer)
                                        if (count < 0) break
                                        total += count
                                        require(total <= 12L * 1024L * 1024L) { "备份文件超过 12 MB。" }
                                        output.write(buffer, 0, count)
                                    }
                                    output.fd.sync()
                                }
                            } ?: throw IllegalStateException("无法读取备份文件。")
                            backup.restoreEncryptedBackup(transfer, password)
                        } else {
                            backup.createEncryptedBackup(transfer, password)
                            contentResolver.openOutputStream(uri, "w")?.use { output ->
                                FileInputStream(transfer).use { it.copyTo(output, 64 * 1024) }
                            } ?: throw IllegalStateException("无法写入备份文件。")
                        }
                        Unit
                    } finally {
                        password.fill(0.toChar())
                        transfer.delete()
                    }
                }) { result ->
                    backupLease.close()
                    backupBusy = false
                    if (restoring && result.isSuccess) AppStorageCoordinator.notifyRestoreCompleted()
                    if (activityDestroyed || isFinishing || isDestroyed) return@execute
                    result.fold(
                        onSuccess = { _ ->
                            if (restoring) {
                                engineStatus.text = "学习进度恢复成功。本机对话记忆和声音档案保持不变。"
                            } else {
                                engineStatus.text = "加密备份已创建。请妥善保管备份文件和密码。"
                            }
                        },
                        onFailure = { error ->
                            if (error is RestoreRecoveryRequiredException) {
                                AppStorageCoordinator.backupRecoveryFailed = true
                            }
                            engineStatus.text = "备份操作失败：" + (error.message ?: "未知错误")
                        }
                    )
                }
            } catch (error: Exception) {
                backupLease.close()
                password.fill(0.toChar())
                backupBusy = false
                engineStatus.text = "无法启动备份任务：" + (error.message ?: "未知错误")
            }
            return
        }
        if (requestCode == SPEECH_REQUEST) {
            dictationButton.isEnabled = true
            setDictationButtonState("🎙")
            if (resultCode == RESULT_OK) {
                val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    input.setText(spoken)
                    input.setSelection(input.text.length)
                    engineStatus.text = "语音已转为文字，请检查后点击发送。"
                }
            }
        }
    }

    override fun onStop() {
        if (chatDraftWritePending && ::input.isInitialized && ::memoryStore.isInitialized) {
            mainHandler.removeCallbacks(chatDraftPersistRunnable)
            chatDraftWritePending = false
            val draft = input.text.toString()
            // Keep lifecycle callbacks non-blocking; the process-wide serial worker
            // orders this flush before the next Activity's initial history read.
            runCatching { memoryExecutor.execute({ memoryStore.setPendingChatDraft(draft) }) { } }
        }
        mainHandler.removeCallbacks(automaticSummaryRunnable)
        mainHandler.removeCallbacks(progressCheck)
        mainHandler.removeCallbacks(downloadStatusRunnable)
        if (automaticSummaryInProgress && localEngine.isGenerating) {
            localEngine.cancelGeneration()
        }
        // Chat streams and memory preparation share one lifecycle. Cancel all active
        // providers on backgrounding so no provider continues after speech epochs
        // are invalidated, and so partial replies follow the same persistence path.
        // Mark the Activity inactive before stopping AudioRecord. Its completion
        // callback can race with this lifecycle transition on another thread.
        asrActivityForeground = false
        // The one-tap runtime probe can load Whisper and ZONOS3 while holding an
        // exclusive device lease. Cancel it on backgrounding so hidden UI work does
        // not continue heavy inference or model residency after the user leaves.
        if (modelPerformanceTestInProgress) cancelModelPerformanceProbe()
        // The unified suite and its separately consented cloud-provider suite must
        // also stop when the Activity leaves the foreground. Cancelling the active
        // runner alone is insufficient: the orchestrator would otherwise advance to
        // later cases while the Test Center dialog is no longer visible.
        activeTestCenterOrchestrator?.takeIf { it.isRunning() }?.cancel()
        testCenterCloudCancellation?.cancel()
        cancelTestCenterAsrLanguageCheck()
        cancelTestCenterTtsProbe()
        cancelTestCenterOcrProbe()
        cancelTestCenterLocalModelProbe()
        cancelTestCenterStabilityProbe()
        voiceProfilePcmProbeGenerationId?.let { generationId ->
            if (nativeTtsReady) runCatching { NativeVoiceEngine.nativeCancelSpeechGeneration(generationId) }
        }
        // Invalidate callbacks before cancelling the recognizer so late results from
        // a backgrounded session cannot overwrite a newer draft in the composer.
        systemSpeechSessionId += 1
        if (::dictationButton.isInitialized) {
            dictationButton.isEnabled = true
            setDictationButtonState("🎙")
        }
        // The lightweight Android SpeechRecognizer path owns a separate microphone
        // session from OfflineAsrRecorder. Stop and destroy it as soon as this
        // Activity leaves the foreground; otherwise it can keep listening behind
        // another screen even though the offline recorder was correctly stopped.
        activeRecognizer?.let { recognizer ->
            runCatching { recognizer.cancel() }
            runCatching { recognizer.destroy() }
        }
        activeRecognizer = null
        // Keep the current OCR request owned while the Activity is merely stopped.
        // Its worker may safely store the result in the background, but dispatch is
        // deferred until onResume(). onDestroy() and image replacement/removal still
        // invalidate ownership, so stale callbacks cannot publish into a dead screen.
        asrCancelled = true
        // A queued chat-model load must not acquire the process-wide gate while
        // the Activity is stopped. The grant callback also checks foreground state
        // for the narrow grant-to-main-thread handoff race.
        pendingModelLoadRequest?.cancel()
        pendingModelLoadRequest = null
        // A queued ZONOS3 load must not occupy the process-wide gate while the
        // Activity is stopped. Keep its persisted auto-load intent for onResume.
        pendingTtsModelLoadRequest?.cancel()
        pendingTtsModelLoadRequest = null
        pendingBackgroundTtsEvictionRequest?.cancel()
        pendingBackgroundTtsEvictionRequest = null
        val chatWorkActive = pendingChatRequest != null || pendingUserSendAfterModelLoad ||
            chatContextPreparationInProgress ||
            (activeChatLease != null && !memorySendInProgress) ||
            (localEngine.isGenerating && !automaticSummaryInProgress) ||
            cloudTutorProviderClient.isGenerating
        if (voiceConversationTurnActive || chatWorkActive) cancelCurrentResponse()
        else stopSpeechOutputForBackground()
        finishVoiceConversationTurn()
        // ZONOS3 is much larger than Whisper; release it after any active synthesis lease drains.
        scheduleBackgroundTtsEviction()
        // Do not let a queued model installation acquire the exclusive device
        // lease after the Activity moves to the background. The grant callback
        // also checks foreground state for the grant-to-main-thread race.
        pendingAsrInstallRequest?.let { request ->
            if (request.isPending) request.cancel()
        }
        pendingAsrInstallRequest = null
        // A queued request must not acquire the microphone after the Activity
        // moves to the background. Handle both still-pending requests and the
        // narrow grant-to-main-thread handoff window.
        if (pendingAsrRequest != null) {
            if (pendingAsrRequest?.isPending == true) {
                pendingAsrRequest?.cancel()
                cancelAsrOnGrant = false
            } else {
                cancelAsrOnGrant = true
            }
            pendingAsrRequest = null
        }
        queuedAsrLease?.close()
        queuedAsrLease = null
        if (asrRecorder.isCaptureActive() || asrBusy) {
            asrRecorder.stop()
            if (::asrStatus.isInitialized) {
                asrStatus.text = "应用切到后台，已停止录音并请求取消识别。"
            }
        }
        // Whisper's native model can retain substantial RAM after recognition.
        // Queue release behind any active decode on the same single-thread executor;
        // never close the recognizer concurrently with transcribe().
        releaseOfflineAsrEngineAfterCurrentWork()
        super.onStop()
    }

    /**
     * Release the large native TTS weights after speech has been stopped in the
     * background. The exclusive gate waits for any in-flight synthesis to finish;
     * a quick return to the foreground cancels a still-queued eviction.
     */
    private fun scheduleBackgroundTtsEviction() {
        if (!nativeTtsReady) return
        pendingBackgroundTtsEvictionRequest?.cancel()
        pendingBackgroundTtsEvictionRequest = AppWorkGate.request(
            task = AppWorkGate.Task.EXCLUSIVE,
            onRejected = {
                mainHandler.post { pendingBackgroundTtsEvictionRequest = null }
            },
            onGranted = { lease ->
                mainHandler.post {
                    pendingBackgroundTtsEvictionRequest = null
                    if (activityDestroyed || asrActivityForeground || nativeTtsBusy || !nativeTtsReady) {
                        lease.close()
                        return@post
                    }
                    try {
                        verifyExecutor.execute {
                            val shouldUnload = !activityDestroyed && !asrActivityForeground &&
                                !nativeTtsBusy && nativeTtsReady
                            val unloaded = shouldUnload && runCatching {
                                if (!NativeVoiceEngine.ensureLibraryLoaded()) {
                                    throw IllegalStateException(NativeVoiceEngine.errorMessage())
                                }
                                NativeVoiceEngine.nativeUnloadTtsRuntime()
                                true
                            }.getOrDefault(false)
                            if (unloaded) nativeTtsReady = false
                            mainHandler.post {
                                if (!activityDestroyed && ::ttsModelButton.isInitialized && unloaded) {
                                    // The user may have resumed while native unload was already in flight.
                                    // Keep the visible button in sync even if the Activity is foreground again.
                                    ttsModelButton.isEnabled = true
                                    ttsModelButton.text = "检查并加载本地语音模型"
                                    if (asrActivityForeground) {
                                        engineStatus.text = "ZONOS3 已释放；需要朗读时可重新加载本地语音模型。"
                                    }
                                }
                                lease.close()
                            }
                        }
                    } catch (_: java.util.concurrent.RejectedExecutionException) {
                        lease.close()
                    }
                }
            }
        )
    }

    private fun releaseOfflineAsrEngineAfterCurrentWork() {
        mainHandler.removeCallbacks(asrIdleEvictionRunnable)
        mainHandler.removeCallbacks(asrInstallUiRefreshRunnable)
        mainHandler.removeCallbacks(ttsAutoLoadResumeRunnable)
        try {
            asrExecutor.execute {
                closeAsrEngineSynchronously()
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // onDestroy may already have shut down the executor after queuing release.
        }
    }

    private fun resumePendingSpeakerWorkflow() {
        if (activityDestroyed || backupBusy ||
            !VoiceProfileGenerationPolicy.mayUseProfile(
                restoreRecoveryInProgress = AppStorageCoordinator.restoreRecoveryInProgress,
                backupRecoveryFailed = AppStorageCoordinator.backupRecoveryFailed,
                backupRestoreInProgress = AppStorageCoordinator.backupRestoreInProgress
            ) ||
            voiceImportInProgress || voicePrepareInProgress
        ) return

        val pendingPreparationLanguage = voicePrefs.getString("speaker_auto_prepare_language", null)
        if (pendingPreparationLanguage != null &&
            pendingPreparationLanguage != "zh" && pendingPreparationLanguage != "it"
        ) {
            voicePrefs.edit().remove("speaker_auto_prepare_language").commit()
        }
        val pendingExtractionLanguage = voicePrefs.getString("speaker_auto_extract_language", null)
        if (pendingExtractionLanguage != null &&
            pendingExtractionLanguage != "zh" && pendingExtractionLanguage != "it"
        ) {
            voicePrefs.edit().remove("speaker_auto_extract_language").commit()
        }

        if (pendingPreparationLanguage == "zh" || pendingPreparationLanguage == "it") {
            prepareVoiceReference(autoExtract = true, languageOverride = pendingPreparationLanguage)
            return
        }
        if (pendingExtractionLanguage != "zh" && pendingExtractionLanguage != "it") return
        if (activeSpeakerEncoderDownloadId >= 0L || speakerVerificationInProgress) return

        // Process death may happen after the encrypted profile and generation pointer
        // are committed but before the continuation marker is cleared. Validate the
        // saved 192D payload and finish that commit instead of running native extraction twice.
        val savedProfileVerified = runCatching {
            val values = loadVoiceEmbedding(pendingExtractionLanguage)
            try {
                values.size == 192 && values.all { it.isFinite() }
            } finally {
                values.fill(0f)
            }
        }.getOrDefault(false)
        if (savedProfileVerified) {
            val committed = voicePrefs.edit()
                .putBoolean("speaker_pcm_validation_pending_$pendingExtractionLanguage", true)
                .putString(
                    "speaker_pcm_validation_status_$pendingExtractionLanguage",
                    "声音档案已恢复回读；等待 ZONOS3 原生 PCM 检查。"
                )
                .remove("speaker_auto_extract_language")
                .remove("speaker_auto_prepare_language")
                .commit()
            if (committed) mainHandler.post { runPendingVoiceProfilePcmValidations() }
            return
        }

        if (speakerEncoderFile.isFile && ::speakerEncoderButton.isInitialized) {
            verifyDownloadedSpeakerEncoder()
        } else {
            // If the process died after preparation but before enqueueing MECT-B2,
            // resume from the durable extraction marker (which can also start download).
            extractVoiceEmbedding(pendingExtractionLanguage)
        }
    }

    override fun onBackPressed() {
        // Only intercept hardware back while the tools tab is visible; chat and
        // learning tabs keep the default Activity behavior. The stack pops exactly
        // one level per press and de-duplicates repeated entries in the policy.
        if (toolsScrollView.visibility != View.VISIBLE) {
            super.onBackPressed()
            return
        }
        val previous = toolsNavStack.back()
        when {
            previous == null -> super.onBackPressed()
            previous == TOOLS_HOME_KEY -> showToolHomePage()
            previous.startsWith("category/") -> showCategoryPage(previous.removePrefix("category/"))
            previous.startsWith("feature/") -> {
                val rest = previous.removePrefix("feature/")
                showCategoryPage(rest.substringBefore('/'))
            }
            else -> super.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        asrActivityForeground = true
        pendingBackgroundTtsEvictionRequest?.cancel()
        if (nativeTtsReady) mainHandler.post { runPendingVoiceProfilePcmValidations() }
        pendingBackgroundTtsEvictionRequest = null
        if (::speechInputButton.isInitialized && !asrBusy && !asrRecorder.isCaptureActive()) {
            speechInputButton.text = "◉ 语音聊天"
        }
        if (activeDownloadId >= 0L) mainHandler.post(progressCheck)
        if (activeSpeakerEncoderDownloadId >= 0L || activeBackboneDownloadId >= 0L || activeDecoderDownloadId >= 0L) {
            mainHandler.removeCallbacks(downloadStatusRunnable)
            mainHandler.post(downloadStatusRunnable)
        }
        refreshRestoredConversationIfNeeded()
        if (initialMemoryLoaded && AppStorageCoordinator.conversationGeneration > lastSeenConversationRevision) {
            pendingConversationRefresh = true
            refreshConversationHistoryIfNeeded()
        }
        resumePendingSpeakerWorkflow()
        if (::speakerEncoderButton.isInitialized && activeSpeakerEncoderDownloadId < 0L && speakerEncoderFile.isFile && !speakerVerificationInProgress) {
            verifyDownloadedSpeakerEncoder()
        }
        if (::ttsModelButton.isInitialized && (nativeTtsReady || nativeTtsLoadInProgress || voicePrefs.getBoolean("tts_auto_load_pending", false))) {
            ttsModelButton.isEnabled = !nativeTtsLoadInProgress
            ttsModelButton.text = when {
                nativeTtsReady -> "本地语音模型已加载"
                nativeTtsLoadInProgress -> "正在加载语音模型…"
                else -> "正在恢复语音模型加载…"
            }
            mainHandler.removeCallbacks(ttsAutoLoadResumeRunnable)
            mainHandler.post(ttsAutoLoadResumeRunnable)
        }
        if (::ttsModelButton.isInitialized && !nativeTtsReady && !nativeTtsLoadInProgress &&
            !voicePrefs.getBoolean("tts_auto_load_pending", false)
        ) {
            ttsModelButton.isEnabled = pendingTtsAssetVerificationIds.isEmpty()
            ttsModelButton.text = when {
                pendingTtsAssetVerificationIds.isNotEmpty() -> "正在校验语音模型…"
                activeBackboneDownloadId >= 0L || activeDecoderDownloadId >= 0L -> "语音模型下载中…"
                TtsModelStore.file(this, TtsModelStore.backbone).isFile &&
                    TtsModelStore.file(this, TtsModelStore.decoder).isFile -> "检查并加载本地语音模型"
                else -> "下载语音合成模型（约 1.12 GB）"
            }
        }
        if (::asrDownloadButton.isInitialized && ::asrStatus.isInitialized) {
            when {
                asrModelManager.isInstalled() -> {
                    asrDownloadButton.isEnabled = true
                    asrDownloadButton.text = "离线模型已安装"
                    asrStatus.text = "Whisper tiny 多语言模型已校验并安装。可在断网状态下识别。"
                }
                AppStorageCoordinator.asrModelInstallInProgress -> {
                    asrDownloadButton.isEnabled = false
                    asrDownloadButton.text = "正在下载…"
                    asrStatus.text = AppStorageCoordinator.asrModelInstallStatus.ifBlank {
                        "离线语音模型仍在后台安装；页面重建不会取消下载。"
                    }
                    mainHandler.removeCallbacks(asrInstallUiRefreshRunnable)
                    mainHandler.post(asrInstallUiRefreshRunnable)
                }
                else -> {
                    asrDownloadButton.isEnabled = true
                    asrDownloadButton.text = if (asrModelManager.hasPendingArchive()) {
                        "继续下载 / 安装离线模型"
                    } else {
                        "下载离线识别模型"
                    }
                    if (asrModelManager.hasPendingArchive()) {
                        asrStatus.text = "发现上次未完成的下载文件；点击继续即可断点恢复并自动安装。"
                    }
                }
            }
        }
        refreshAsrRuntimeStatus()
        scheduleAutomaticSummary()
        if (tutorOcrSendPending && !tutorOcrInProgress && pendingTutorImage != null) {
            tutorOcrSendPending = false
            sendMessage()
        }
    }

    private fun refreshRestoredConversationIfNeeded() {
        if (backupBusy || AppStorageCoordinator.storageOperationsBlocked || !::memoryStore.isInitialized) return
        if (!initialMemoryLoaded) {
            loadInitialMemoryContext()
            return
        }
        val generation = AppStorageCoordinator.restoreGeneration
        if (generation <= lastSeenRestoreGeneration) return
        lastSeenRestoreGeneration = generation
        runMemoryTask(
            operation = { memoryStore.contextForModel() },
            onSuccess = { context ->
                localEngine.resetConversation(context) { status ->
                    runOnUiThread { if (!activityDestroyed) engineStatus.text = status }
                }
            },
            onFailure = { engineStatus.text = "恢复后刷新记忆上下文失败；本地加密数据仍保留。" }
        )
    }

    private fun onConversationHistoryChanged() {
        if (activityDestroyed || backupBusy || AppStorageCoordinator.storageOperationsBlocked) return
        if (!initialMemoryLoaded) {
            loadInitialMemoryContext()
            return
        }
        if (AppStorageCoordinator.conversationGeneration <= lastSeenConversationRevision) return
        pendingConversationRefresh = true
        refreshConversationHistoryIfNeeded()
    }

    private fun refreshConversationHistoryIfNeeded() {
        if (!pendingConversationRefresh || conversationRefreshQueued || !initialMemoryLoaded ||
            backupBusy || AppStorageCoordinator.storageOperationsBlocked || activityDestroyed
        ) return
        if (memorySendInProgress || chatContextPreparationInProgress) return
        conversationRefreshQueued = true
        runMemoryTask(
            operation = {
                memoryStore.historySnapshot()
            },
            onSuccess = { (savedHistory, revision) ->
                conversationRefreshQueued = false
                if (revision > lastSeenConversationRevision && ::conversation.isInitialized) {
                    conversation.removeAllViews()
                    lastAssistantReply = ""
                    savedHistory.takeLast(80).forEach { saved ->
                        addViewMessage(saved.content, saved.role == "user")
                        if (saved.role == "assistant") lastAssistantReply = saved.content
                    }
                    chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
                    lastSeenConversationRevision = revision
                }
                pendingConversationRefresh =
                    AppStorageCoordinator.conversationGeneration > lastSeenConversationRevision
                if (pendingConversationRefresh) refreshConversationHistoryIfNeeded()
            },
            onFailure = {
                conversationRefreshQueued = false
                pendingConversationRefresh = true
            }
        )
    }

    private fun drainPendingConversationRefresh() {
        if (pendingConversationRefresh) refreshConversationHistoryIfNeeded()
    }

    private fun loadInitialMemoryContext() {
        if (initialMemoryLoaded || initialMemoryLoadQueued || backupBusy ||
            AppStorageCoordinator.storageOperationsBlocked || !::memoryStore.isInitialized
        ) return
        initialMemoryLoadQueued = true
        runMemoryTask(
            operation = {
                val (history, revision) = memoryStore.historySnapshot()
                val context = memoryStore.contextForModel()
                val pendingDraft = memoryStore.pendingChatDraft()
                Triple(history, context, pendingDraft to revision)
            },
            onSuccess = { (savedHistory, context, draftState) ->
                val (pendingDraft, historyRevision) = draftState
                initialMemoryLoadQueued = false
                initialMemoryLoaded = true
                lastSeenRestoreGeneration = AppStorageCoordinator.restoreGeneration
                lastSeenConversationRevision = historyRevision
                if (input.text.isNullOrBlank()) {
                    val draft = pendingDraft.ifBlank {
                        lessonSessionPrefs.getString("pending_prompt", null).orEmpty()
                    }
                    if (draft.isNotBlank()) {
                        input.setText(draft)
                        input.setSelection(input.text.length)
                        engineStatus.text = if (pendingDraft.isNotBlank()) {
                            "已恢复上次未完成的消息草稿。"
                        } else {
                            "已恢复上次未发送的课程教学内容；发送后才会记录为已开始。"
                        }
                    }
                }
                localEngine.configureLearningMode(learningModeEnabled, learningFocus, context, level = learningLevel) { status ->
                    runOnUiThread { if (!activityDestroyed) engineStatus.text = status }
                }
                if (savedHistory.isEmpty()) {
                    addViewMessage(
                        "Benvenuto! Impariamo l'italiano passo dopo passo.\n欢迎！这里专注学习意大利语，中文只用于辅助解释和理解。",
                        false
                    )
                    addViewMessage(
                        "首次使用需要下载一次本地语言模型。下载完成后，聊天推理在手机本地运行。",
                        false
                    )
                } else {
                    savedHistory.takeLast(80).forEach { saved ->
                        addViewMessage(saved.content, saved.role == "user")
                        if (saved.role == "assistant") lastAssistantReply = saved.content
                    }
                }
                if (AppStorageCoordinator.conversationGeneration > historyRevision) {
                    pendingConversationRefresh = true
                    refreshConversationHistoryIfNeeded()
                }
            },
            onFailure = {
                initialMemoryLoadQueued = false
                addViewMessage("本机记忆暂时无法读取，原加密数据已保留。请先查看顶部状态提示。", false)
            }
        )
    }

    override fun onDestroy() {
        AppStorageCoordinator.removeRestoreListener(restoreListener)
        AppStorageCoordinator.removeConversationListener(conversationListener)
        activityDestroyed = true
        activeTestCenterOrchestrator?.cancel()
        activeTestCenterOrchestrator = null
        cancelTestCenterTtsProbe()
        cancelTestCenterOcrProbe()
        cancelTestCenterLocalModelProbe()
        cancelTestCenterStabilityProbe()
        testCenterCloudCancellation?.cancel()
        testCenterCloudCancellation = null
        testCenterCloudLease?.close()
        testCenterCloudLease = null
        modelActivationProbeInProgress.set(false)
        pendingChatRequest?.cancel()
        pendingChatRequest = null
        queuedChatLease?.close()
        queuedChatLease = null
        queuedChatMessage = null
        cancelChatOnGrant = false
        mainHandler.removeCallbacks(asrIdleEvictionRunnable)
        mainHandler.removeCallbacks(asrInstallUiRefreshRunnable)
        mainHandler.removeCallbacks(ttsAutoLoadResumeRunnable)
        mainHandler.removeCallbacks(progressCheck)
        mainHandler.removeCallbacks(downloadStatusRunnable)
        pendingAsrRequest?.cancel()
        pendingAsrRequest = null
        pendingAsrInstallRequest?.cancel()
        pendingAsrInstallRequest = null
        cancelAsrInstallOnGrant = false
        queuedAsrLease?.close()
        queuedAsrLease = null
        cancelAsrOnGrant = false
        pendingTtsRequest?.cancel()
        pendingTtsRequest = null
        pendingTtsModelLoadRequest?.cancel()
        pendingTtsModelLoadRequest = null
        pendingBackgroundTtsEvictionRequest?.cancel()
        pendingBackgroundTtsEvictionRequest = null
        queuedTtsLease?.close()
        queuedTtsLease = null
        cancelTtsOnGrant = false
        pendingModelLoadRequest?.cancel()
        pendingModelLoadRequest = null
        queuedModelLoadLease?.close()
        queuedModelLoadLease = null
        cancelSpeechPlayback()
        voiceProfilePcmProbeGenerationId?.let { generationId ->
            if (nativeTtsReady) runCatching { NativeVoiceEngine.nativeCancelSpeechGeneration(generationId) }
        }
        if (pendingBackupPassword != null) backupBusy = false
        pendingBackupPassword?.fill(0.toChar())
        pendingBackupPassword = null
        asrCancelled = true
        asrRecorder.close()
        // A configuration recreation must not destroy a valid in-flight model transfer.
        // shutdown() lets the current install finish; only an explicit Activity finish cancels it.
        if (isFinishing && !isChangingConfigurations) asrModelManager.cancel()
        if (::cloudTutorProviderClient.isInitialized) cloudTutorProviderClient.close()
        pendingTutorImage?.clear()
        pendingTutorImage = null
        invalidateTutorOcrState()
        clearTutorImagePreview()
        pendingTutorCameraFile?.delete()
        pendingTutorCameraFile = null
        tutorImageExecutor.shutdownNow()
        asrExecutor.execute { closeAsrEngineSynchronously() }
        asrExecutor.shutdown()
        if (::memoryExecutor.isInitialized) memoryExecutor.close()
        mainHandler.removeCallbacks(progressCheck)
        if (receiverRegistered) unregisterReceiver(downloadReceiver)
        // Stop queued streaming speech before tearing down either native runtime.
        // Hold an exclusive teardown lease when possible; an active CHAT/summary lease
        // remains held until both model teardown and the speech worker have completed.
        speechQueueExecutor.shutdownNow()
        val shouldUnloadNativeVoice = isFinishing && !isChangingConfigurations
        val modelTeardownLease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
        val modelClosed = java.util.concurrent.CountDownLatch(1)
        localEngine.close { modelClosed.countDown() }
        try {
            verifyExecutor.execute {
                var interrupted = false
                while (modelClosed.count > 0L) {
                    try {
                        modelClosed.await(1L, java.util.concurrent.TimeUnit.SECONDS)
                    } catch (_: InterruptedException) {
                        interrupted = true
                    }
                }
                while (!speechQueueExecutor.isTerminated) {
                    try {
                        speechQueueExecutor.awaitTermination(1L, java.util.concurrent.TimeUnit.SECONDS)
                    } catch (_: InterruptedException) {
                        interrupted = true
                    }
                }
                activeChatLease?.close()
                activeChatLease = null
                rollingSummaryLease?.close()
                rollingSummaryLease = null
                activeModelLoadLease?.close()
                activeModelLoadLease = null
                modelLoadInProgress = false
                modelTeardownLease?.close()
                if (shouldUnloadNativeVoice) {
                    val unloadLease = AppWorkGate.tryAcquire(AppWorkGate.Task.EXCLUSIVE)
                    if (unloadLease != null) {
                        try {
                            if (NativeVoiceEngine.ensureLibraryLoaded()) {
                                NativeVoiceEngine.nativeUnloadTtsRuntime()
                                NativeVoiceEngine.nativeUnloadSpeakerEncoder()
                                nativeTtsReady = false
                            }
                        } catch (_: Throwable) {
                            // Keep process-global weights resident if native unload fails.
                        } finally {
                            unloadLease.close()
                        }
                    }
                }
                if (interrupted) Thread.currentThread().interrupt()
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            modelTeardownLease?.close()
            // The verification executor is already closed; do not race native unload.
        }
        verifyExecutor.shutdown()
        speakerProfileExecutor.shutdown()
        activeRecognizer?.destroy()
        activeRecognizer = null
        synchronized(audioTrackLock) {
            try { clonedAudioTrack?.pause(); clonedAudioTrack?.flush(); clonedAudioTrack?.release() } catch (_: Exception) {}
            clonedAudioTrack = null
        }
        super.onDestroy()
    }

    companion object {
        private val voiceTempCleanupLock = Any()
        private var voiceTempCleanupDone = false
        private const val SPEECH_REQUEST = 4102
        private const val TOOLS_HOME_KEY = "home"
        private const val OFFLINE_ASR_PERMISSION_REQUEST = 4103
        private const val SYSTEM_SPEECH_PERMISSION_REQUEST = 4104
        private const val TEST_CENTER_ASR_PERMISSION_REQUEST = 4105
        private const val VOICE_AUDIO_PICK_REQUEST = 4105
        private const val BACKUP_CREATE_REQUEST = 4106
        private const val BACKUP_RESTORE_REQUEST = 4107
        private const val TUTOR_IMAGE_PICK_REQUEST = 4108
        private const val TUTOR_CAMERA_CAPTURE_REQUEST = 4109
        private const val MAX_VOICE_AUDIO_DURATION_MS = 5 * 60 * 1000L
        private const val MAX_VOICE_AUDIO_BYTES = 100L * 1024L * 1024L
        private const val SPEAKER_PROFILE_TIMEOUT_MS = 180_000L
        private const val ASR_IDLE_EVICTION_MS = 60_000L
        private const val MODEL_FILE_NAME = "Qwen3-0.6B.litertlm"
        private const val MODEL_SOURCE_REVISION = "e6687177e00897731e7716267eebd4eba0dde7c2"
        private const val SPEAKER_ENCODER_FILE_NAME = "spk-encoder.gguf"
        private const val SPEAKER_ENCODER_SOURCE_REVISION = "d78708d60375ab377501bad854bfe111b0b28d63"
        private const val SPEAKER_ENCODER_URL = "https://huggingface.co/Zyphra/ZONOS3-Mini/resolve/d78708d60375ab377501bad854bfe111b0b28d63/gguf/spk-encoder.gguf"
        private const val SPEAKER_ENCODER_BYTES = 45_385_728L
        private const val MODEL_FILE_BYTES = 613_722_264L
        private const val CHAT_MODEL_DOWNLOAD_ESTIMATE_BYTES = MODEL_FILE_BYTES
        private const val DOWNLOAD_STORAGE_SAFETY_MARGIN_BYTES = 128L * 1024L * 1024L
        private const val SPEAKER_ENCODER_SHA256 = "9539f340b70be246005403b9c254732e180e85e0b3c57fb1973f0d6bc6c59bdc"
        private const val MODEL_URL =
            "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/e6687177e00897731e7716267eebd4eba0dde7c2/Qwen3-0.6B.litertlm"
        private const val EXPECTED_SHA256 =
            "c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108"
    }
}
