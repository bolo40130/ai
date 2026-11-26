package com.personalassistant.ai

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var conversation: LinearLayout
    private lateinit var input: EditText
    private lateinit var modeButton: Button
    private var italianMode = true
    private var tts: TextToSpeech? = null
    private lateinit var engineStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 18)
        }

        val title = TextView(this).apply {
            text = "Personal AI"
            textSize = 26f
        }
        root.addView(title)

        modeButton = Button(this).apply {
            text = "Italiano · 中文"
            setOnClickListener {
                italianMode = !italianMode
                text = if (italianMode) "Italiano · 中文 (Italian practice)" else "中文 · Italiano (Chinese mode)"
            }
        }
        root.addView(modeButton)

        engineStatus = TextView(this).apply {
            text = "本地 AI 引擎：尚未安装模型"
            textSize = 13f
            setPadding(0, 8, 0, 8)
        }
        root.addView(engineStatus)

        val scroll = ScrollView(this)
        conversation = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 12, 0, 12)
        }
        scroll.addView(conversation)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        input = EditText(this).apply {
            hint = "Scrivi in italiano o 中文…"
            minLines = 1
            maxLines = 3
        }
        controls.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        controls.addView(Button(this).apply {
            text = "🎙"
            contentDescription = "Speech input"
            setOnClickListener { startSpeechInput() }
        })
        controls.addView(Button(this).apply {
            text = "Send"
            setOnClickListener { sendMessage() }
        })
        root.addView(controls)

        addViewMessage(
            "Benvenuto! Possiamo imparare italiano e cinese insieme.\n欢迎！这里将支持意大利语和中文学习。",
            false
        )
        addViewMessage(
            "当前是 Android 原生基础框架。AI 对话引擎尚未连接，因此不会伪装成已经接入的 AI。",
            false
        )
        setContentView(root)
    }

    private fun sendMessage() {
        val message = input.text.toString().trim()
        if (message.isEmpty()) return
        addViewMessage(message, true)
        input.text.clear()
        addViewMessage(
            if (italianMode) "Messaggio ricevuto. Il motore AI verrà collegato nella prossima fase."
            else "已收到消息。下一阶段将接入真正的 AI 对话引擎。",
            false
        )
    }

    private fun addViewMessage(message: String, fromUser: Boolean) {
        val bubble = TextView(this).apply {
            text = message
            textSize = 16f
            setPadding(18, 12, 18, 12)
            setBackgroundColor(if (fromUser) 0xFFE3F2FD.toInt() else 0xFFF1F1F1.toInt())
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = 8
            bottomMargin = 8
            gravity = if (fromUser) Gravity.END else Gravity.START
        }
        conversation.addView(bubble, params)
    }

    private fun startSpeechInput() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            addViewMessage("此设备当前没有可用的语音识别服务。", false)
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (italianMode) "it-IT" else "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, if (italianMode) "Parla in italiano" else "请说中文")
        }
        try {
            startActivityForResult(intent, SPEECH_REQUEST)
        } catch (_: Exception) {
            addViewMessage("无法启动语音识别。请检查系统语音服务和麦克风权限。", false)
        }
    }

    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == SPEECH_REQUEST && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) input.setText(spoken)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = if (italianMode) Locale.ITALIAN else Locale.SIMPLIFIED_CHINESE
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    companion object {
        private const val SPEECH_REQUEST = 4102
    }
}
