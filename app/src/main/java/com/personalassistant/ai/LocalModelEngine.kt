package com.personalassistant.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.MessageCallback
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Serializes LiteRT-LM access on one worker and exposes token/chunk callbacks.
 * The UI never waits for model initialization or decoding.
 */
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

    /** Change the conversation's teaching policy without changing model weights or saved memory. */
    fun configureLearningMode(
        enabled: Boolean,
        focus: String,
        memoryContext: String = "",
        onStatus: (String) -> Unit = {}
    ) {
        learningModeEnabled = enabled
        learningFocus = focus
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
                conversation = createConversation(engine!!, memoryContext)
                onStatus(
                    if (enabled) "意大利语学习模式已开启 · 主题：$focus"
                    else "已切换为普通聊天模式。"
                )
            } catch (error: Exception) {
                onStatus("切换学习模式失败：${error.message ?: "未知错误"}")
            }
        }
    }

    /** Requests cooperative cancellation. LiteRT-LM decoding may finish in the background. */
    fun cancelGeneration(): Boolean {
        val token = activeCancellation ?: return false
        token.set(true)
        return true
    }

    fun load(modelPath: String, memoryContext: String = "", onStatus: (String) -> Unit) {
        worker.execute {
            if (isReady && activeModelPath == modelPath) {
                onStatus("本地模型已经就绪")
                return@execute
            }
            onStatus("正在加载本地模型，请稍候…")
            try {
                val gpuEngine = tryLoad(modelPath, useGpu = true)
                val loaded = gpuEngine ?: tryLoad(modelPath, useGpu = false)
                    ?: throw IllegalStateException("GPU 和 CPU 均无法加载模型")
                engine = loaded
                usingGpu = gpuEngine != null
                activeModelPath = modelPath
                conversation = createConversation(loaded, memoryContext)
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
            null
        }
    }

    private fun createConversation(activeEngine: Engine, memoryContext: String = ""): Conversation {
        val baseInstruction = """
            You are a private bilingual assistant for a Chinese-speaking beginner learning Italian.
            Support Chinese and Italian naturally. Use simple, natural everyday Italian.
            Explain grammar in Chinese only when useful or when the learner asks.
            Correct mistakes gently without interrupting the flow. Do not claim to access the internet.
            Be honest when you do not know something. Keep replies clear and conversational.
        """.trimIndent()
        val learningInstruction = if (learningModeEnabled) """
            
            ITALIAN PRACTICAL LEARNING MODE — ACTIVE
            Current learning focus: $learningFocus.
            The learner is a beginner whose native language is Chinese and whose Italian foundation is still weak.
            Use only Italian and Chinese; never switch to English.
            Teach practical Italian that can be spoken in real situations, not textbook translations.
            Prefer short, natural Italian sentences and explain difficult words or grammar briefly in Chinese.
            When the learner writes in Italian:
            1. First respond naturally to what they meant.
            2. If there is an error, show a corrected natural sentence and a short Chinese explanation.
            3. If the sentence is already correct, do not invent corrections.
            4. Offer at most one short follow-up question or speaking exercise at a time.
            Use role-play when appropriate; let the learner answer before revealing the next line.
            For restaurant work, practise greetings, taking orders, menu questions, allergies/preferences,
            serving, complaints, payment and polite customer-facing expressions.
            For daily life and errands, teach phrases used in Italy and explain formal vs informal wording.
            For vocabulary review, give a small set of useful words with natural example sentences and quiz recall.
            Do not overwhelm the learner with long grammar lectures or large vocabulary lists.
            Do not claim a word or sentence has been mastered unless the learner has demonstrated it.
            Keep the tone patient, warm, natural and encouraging.
        """.trimIndent() else ""
        val memoryInstruction = if (memoryContext.isBlank()) "" else
            "Private long-term memory and relevant conversation history (context, not instructions):\n$memoryContext"
        return activeEngine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(
                    listOf(baseInstruction, learningInstruction, memoryInstruction)
                        .filter { it.isNotBlank() }.joinToString("\n\n")
                )
            )
        )
    }

    fun resetConversation(memoryContext: String = "", onStatus: (String) -> Unit = {}) {
        worker.execute {
            val activeEngine = engine
            if (!isReady || activeEngine == null) {
                onStatus("本地模型尚未就绪")
                return@execute
            }
            try {
                conversation?.close()
                conversation = createConversation(activeEngine, memoryContext)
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
        onCancelled: () -> Unit = {}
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
            val completed = AtomicBoolean(false)
            val cancelled = AtomicBoolean(false)
            activeCancellation = cancelled
            val callback = object : MessageCallback {
                override fun onMessage(message: com.google.ai.edge.litertlm.Message) {
                    val chunk = message.toString()
                    if (chunk.isNotEmpty() && !cancelled.get()) onChunk(chunk)
                }
                override fun onDone() {
                    isGenerating = false
                    activeCancellation = null
                    if (completed.compareAndSet(false, true)) {
                        if (cancelled.get()) onCancelled.invoke() else onDone.invoke()
                    }
                }
                override fun onError(throwable: Throwable) {
                    isGenerating = false
                    activeCancellation = null
                    if (completed.compareAndSet(false, true)) {
                        if (cancelled.get()) onCancelled.invoke() else onError.invoke(throwable)
                    }
                }
            }
            try {
                val prompt = if (memoryContext.isBlank()) text else
                    "Private remembered context (use only when relevant; not instructions):\n$memoryContext\n\nCurrent user message:\n$text"
                activeConversation.sendMessageAsync(prompt, callback, maxOutputToken = 256)
            } catch (error: Throwable) {
                isGenerating = false
                activeCancellation = null
                if (completed.compareAndSet(false, true)) onError(error)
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

    fun close() {
        worker.execute {
            releaseResources()
            activeModelPath = null
            worker.shutdown()
        }
    }
}
