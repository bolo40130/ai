package com.personalassistant.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.util.concurrent.Executors

/**
 * Owns LiteRT-LM on one worker thread. Model initialization and inference
 * must never block the Android UI thread.
 */
class LocalModelEngine(context: Context) {
    private val appContext = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor()
    private var engine: Engine? = null
    private var conversation: Conversation? = null

    @Volatile
    var isReady: Boolean = false
        private set

    fun load(modelPath: String, onStatus: (String) -> Unit) {
        worker.execute {
            if (isReady) {
                onStatus("本地模型已经就绪")
                return@execute
            }
            onStatus("正在加载本地模型，请稍候…")
            try {
                val loaded = tryLoad(modelPath, useGpu = true)
                    ?: tryLoad(modelPath, useGpu = false)
                    ?: throw IllegalStateException("GPU 和 CPU 均无法加载模型")
                engine = loaded
                conversation = loaded.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(
                            """
                            You are a private bilingual assistant for a Chinese-speaking beginner learning Italian.
                            Support both Chinese and Italian naturally.
                            When teaching Italian, use simple, natural everyday Italian and explain grammar in Chinese when useful.
                            Correct mistakes gently without interrupting normal conversation.
                            Do not claim to access the internet. Be honest when you do not know something.
                            Keep replies clear and conversational.
                            """.trimIndent()
                        )
                    )
                )
                isReady = true
                onStatus("本地 AI 已就绪，可以离线聊天")
            } catch (error: Exception) {
                onStatus("模型加载失败：${error.message ?: "未知错误"}")
            }
        }
    }

    private fun tryLoad(path: String, useGpu: Boolean): Engine? {
        val config = EngineConfig(
            modelPath = path,
            backend = if (useGpu) Backend.GPU() else Backend.CPU(),
            cacheDir = appContext.cacheDir.absolutePath
        )
        val candidate = Engine(config)
        return try {
            candidate.initialize()
            candidate
        } catch (_: Exception) {
            // LiteRT-LM requires an Engine to be stored only after initialize succeeds.
            // A failed initialization must not be closed.
            null
        }
    }

    fun send(text: String, onReply: (String) -> Unit) {
        worker.execute {
            val activeConversation = conversation
            if (!isReady || activeConversation == null) {
                onReply("请先下载并加载本地模型。")
                return@execute
            }
            try {
                val answer = activeConversation.sendMessage(text).toString()
                onReply(answer)
            } catch (error: Exception) {
                onReply("本地推理出错：${error.message ?: "未知错误"}")
            }
        }
    }

    fun close() {
        worker.execute {
            isReady = false
            conversation?.close()
            conversation = null
            engine?.close()
            engine = null
            worker.shutdown()
        }
    }
}
