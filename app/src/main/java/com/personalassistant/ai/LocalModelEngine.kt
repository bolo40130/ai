package com.personalassistant.ai

import android.content.Context
import android.os.SystemClock
import android.os.Debug
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.MessageCallback
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Serializes LiteRT-LM access on one worker and exposes token/chunk callbacks.
 * The UI never waits for model initialization or decoding.
 */
data class ModelPerformanceMetrics(
    val timeToFirstChunkMs: Long?,
    val totalMs: Long,
    val chunkCount: Int,
    val characterCount: Int,
    val processPssKb: Long? = null,
    val processPssDeltaKb: Long? = null
) {
    val charactersPerSecond: Double
        get() = if (totalMs <= 0L) 0.0 else characterCount * 1000.0 / totalMs
}

class LocalModelEngine(context: Context) {
    private val appContext = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor()
    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var activeModelPath: String? = null
    private var usingGpu = false

    @Volatile private var learningModeEnabled = false
    @Volatile private var learningFocus = "餐厅工作"

    @Volatile var isReady: Boolean = false
        private set
    @Volatile var isGenerating: Boolean = false
        private set
    @Volatile private var activeCancellation: AtomicBoolean? = null
    @Volatile private var activeConversationForGeneration: Conversation? = null
    private val closeRequested = AtomicBoolean(false)

    /** Change the conversation's teaching policy without changing model weights or saved memory. */
    fun configureLearningMode(
        enabled: Boolean,
        focus: String,
        memoryContext: String = "",
        onStatus: (String) -> Unit = {}
    ) {
        learningModeEnabled = enabled
        learningFocus = ItalianLearningPolicy.normalizeTopic(focus)
        worker.execute {
            if (!isReady || engine == null) {
                onStatus(if (enabled) "意大利语学习模式已开启；模型加载后生效。" else "已切换为普通聊天模式。")
                return@execute
            }
            if (isGenerating) {
                onStatus("当前回复尚未结束，学习模式将在下一次切换时更新。")
                return@execute
            }
            try {
                conversation?.close()
                conversation = createConversation(engine!!)
                onStatus(
                    if (enabled) "意大利语学习模式已开启 · 主题：$focus"
                    else "已切换为普通聊天模式。"
                )
            } catch (error: Exception) {
                onStatus("切换学习模式失败：${error.message ?: "未知错误"}")
            }
        }
    }

    /**
     * Cancels native decoding. LiteRT-LM marks the active Conversation unusable after
     * cancelProcess(), so the callback path replaces it before allowing the next turn.
     */
    fun cancelGeneration(): Boolean {
        val token = activeCancellation ?: return false
        val active = activeConversationForGeneration ?: return false
        if (!token.compareAndSet(false, true)) return true
        return try {
            active.cancelProcess()
            true
        } catch (_: Throwable) {
            token.set(false)
            false
        }
    }

    fun load(modelPath: String, memoryContext: String = "", onStatus: (String) -> Unit) {
        worker.execute {
            if (isReady && activeModelPath == modelPath) {
                onStatus("本地模型已经就绪")
                return@execute
            }
            if (isGenerating) {
                onStatus("当前回复尚未结束，暂不能切换模型；请等待或先停止回复。")
                return@execute
            }
            // Release a previously loaded model before allocating another one.
            // Keeping both native engines alive can cause avoidable RAM/GPU spikes.
            if (engine != null || conversation != null) {
                releaseResources()
                activeModelPath = null
            }
            onStatus("正在加载本地模型，请稍候…")
            try {
                val gpuEngine = tryLoad(modelPath, useGpu = true)
                val loaded = gpuEngine ?: tryLoad(modelPath, useGpu = false)
                    ?: throw IllegalStateException("GPU 和 CPU 均无法加载模型")
                engine = loaded
                usingGpu = gpuEngine != null
                activeModelPath = modelPath
                conversation = createConversation(loaded)
                isReady = true
                onStatus(if (usingGpu) "本地 AI 已就绪（GPU）" else "本地 AI 已就绪（CPU）")
            } catch (error: Exception) {
                releaseResources()
                onStatus("模型加载失败：${error.message ?: "未知错误"}")
            }
        }
    }

    private fun tryLoad(path: String, useGpu: Boolean): Engine? {
        val candidate = Engine(
            EngineConfig(
                modelPath = path,
                backend = if (useGpu) Backend.GPU() else Backend.CPU(),
                cacheDir = appContext.cacheDir.absolutePath
            )
        )
        return try {
            candidate.initialize()
            candidate
        } catch (_: Exception) {
            // GPU initialization can fail after allocating native resources. Close the
            // partial candidate before attempting the CPU fallback to avoid RAM/GPU leaks.
            runCatching { candidate.close() }
            null
        }
    }

    private fun createConversation(activeEngine: Engine): Conversation =
        activeEngine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(
                    ItalianLearningPolicy.systemInstruction(
                        learningModeEnabled, learningFocus
                    )
                )
            )
        )

    fun resetConversation(memoryContext: String = "", onStatus: (String) -> Unit = {}) {
        worker.execute {
            val activeEngine = engine
            if (!isReady || activeEngine == null) {
                onStatus("本地模型尚未就绪")
                return@execute
            }
            try {
                conversation?.close()
                conversation = createConversation(activeEngine)
                onStatus("当前对话上下文已清除；长期记忆仍保留")
            } catch (error: Exception) {
                onStatus("清除对话上下文失败：${error.message ?: "未知错误"}")
            }
        }
    }

    /** Streams model output as it arrives. onChunk may be called many times. */
    fun sendStreaming(
        text: String,
        memoryContext: String = "",
        onChunk: (String) -> Unit,
        onDone: () -> Unit,
        onError: (Throwable) -> Unit,
        onCancelled: () -> Unit = {},
        onMetrics: (ModelPerformanceMetrics) -> Unit = {}
    ) {
        worker.execute {
            val activeConversation = conversation
            if (!isReady || activeConversation == null) {
                onError(IllegalStateException("请先下载并加载本地模型。"))
                return@execute
            }
            if (isGenerating) {
                onError(IllegalStateException("上一条回复仍在生成，请稍候。"))
                return@execute
            }
            isGenerating = true
            val startedAt = SystemClock.elapsedRealtime()
            val startPssKb = runCatching { Debug.getPss().toLong() }.getOrNull()
            val firstChunkAt = AtomicLong(0L)
            val chunkCount = AtomicInteger(0)
            val characterCount = AtomicInteger(0)
            val completed = AtomicBoolean(false)
            val cancelled = AtomicBoolean(false)
            activeCancellation = cancelled
            activeConversationForGeneration = activeConversation

            fun finishCancelled() {
                if (!completed.compareAndSet(false, true)) return
                // cancelProcess() poisons the current native session. Rebuild the
                // conversation from the latest encrypted memory snapshot before the
                // UI is told that cancellation is complete and another turn is allowed.
                try {
                    worker.execute {
                        var recoveryError: Throwable? = null
                        try {
                            if (conversation === activeConversation) {
                                try { activeConversation.close() } catch (_: Exception) {}
                                val activeEngine = engine
                                    ?: throw IllegalStateException("本地模型已关闭，无法恢复对话。")
                                // Each new turn injects one fresh encrypted-memory snapshot.
                                conversation = createConversation(activeEngine)
                            }
                        } catch (error: Throwable) {
                            recoveryError = error
                            isReady = false
                        } finally {
                            isGenerating = false
                            activeCancellation = null
                            activeConversationForGeneration = null
                        }
                        if (recoveryError == null) onCancelled.invoke()
                        else onError.invoke(recoveryError)
                    }
                } catch (_: java.util.concurrent.RejectedExecutionException) {
                    // Activity teardown may have shut down the worker after queuing
                    // native cancellation but before LiteRT-LM reports completion.
                    isGenerating = false
                    activeCancellation = null
                    activeConversationForGeneration = null
                    onCancelled.invoke()
                }
            }

            fun finishNormally(error: Throwable? = null) {
                if (!completed.compareAndSet(false, true)) return
                isGenerating = false
                activeCancellation = null
                activeConversationForGeneration = null
                if (error == null) {
                    onDone.invoke()
                    val firstAt = firstChunkAt.get()
                    runCatching {
                        val endPssKb = Debug.getPss().toLong()
                        onMetrics(
                            ModelPerformanceMetrics(
                                timeToFirstChunkMs = firstAt.takeIf { it > 0L }?.minus(startedAt),
                                totalMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L),
                                chunkCount = chunkCount.get(),
                                characterCount = characterCount.get(),
                                processPssKb = endPssKb,
                                processPssDeltaKb = startPssKb?.let { endPssKb - it }
                            )
                        )
                    }
                } else onError.invoke(error)
            }

            val callback = object : MessageCallback {
                override fun onMessage(message: com.google.ai.edge.litertlm.Message) {
                    val chunk = message.toString()
                    // Native runtimes may deliver a late token after onDone; ignore it once the turn is terminal.
                    if (chunk.isNotEmpty() && !cancelled.get() && !completed.get()) {
                        firstChunkAt.compareAndSet(0L, SystemClock.elapsedRealtime())
                        chunkCount.incrementAndGet()
                        characterCount.addAndGet(chunk.length)
                        onChunk(chunk)
                    }
                }
                override fun onDone() {
                    if (cancelled.get()) finishCancelled() else finishNormally()
                }
                override fun onError(throwable: Throwable) {
                    if (cancelled.get() || throwable is java.util.concurrent.CancellationException) {
                        finishCancelled()
                    } else {
                        finishNormally(throwable)
                    }
                }
            }
            try {
                val prompt = ItalianLearningPolicy.buildUserPrompt(text, memoryContext)
                activeConversation.sendMessageAsync(prompt, callback, maxOutputToken = 256)
            } catch (error: Throwable) {
                if (cancelled.get()) finishCancelled() else finishNormally(error)
            }
        }
    }

    private fun releaseResources() {
        isReady = false
        try { conversation?.close() } catch (_: Exception) {}
        conversation = null
        try { engine?.close() } catch (_: Exception) {}
        engine = null
        usingGpu = false
    }

    /** Release the loaded chat model while keeping the worker reusable for a later reload. */
    fun unload(onComplete: (Boolean) -> Unit = {}) {
        worker.execute {
            if (isGenerating) {
                onComplete(false)
            } else {
                releaseResources()
                activeModelPath = null
                onComplete(true)
            }
        }
    }

    fun close() {
        if (!closeRequested.compareAndSet(false, true)) return
        // Do not leave native decoding running while the Activity is being torn down.
        val active = activeConversationForGeneration
        if (isGenerating && active != null) {
            runCatching { active.cancelProcess() }
        }
        try {
            worker.execute {
                releaseResources()
                activeModelPath = null
                activeConversationForGeneration = null
                activeCancellation = null
                isGenerating = false
                worker.shutdown()
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // A concurrent close already shut the executor down. Keep teardown idempotent.
            isReady = false
            isGenerating = false
            activeConversationForGeneration = null
            activeCancellation = null
        }
    }
}
