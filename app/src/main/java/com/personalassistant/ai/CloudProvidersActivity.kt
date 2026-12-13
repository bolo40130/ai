package com.personalassistant.ai

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Real BYOK configuration screen. Keys are never echoed back into the UI. */
class CloudProvidersActivity : Activity() {
    private lateinit var store: CloudProviderSettingsStore
    private lateinit var status: TextView
    private lateinit var diagnostics: TextView
    private val keyInputs = mutableMapOf<CloudModelProvider, EditText>()
    private val modelInputs = mutableMapOf<CloudModelProvider, EditText>()
    private val enabledChecks = mutableMapOf<CloudModelProvider, CheckBox>()
    private val providerStatus = mutableMapOf<CloudModelProvider, TextView>()
    private val preferredButtons = mutableMapOf<CloudModelProvider, Button>()
    private val consentPrefs by lazy { getSharedPreferences("cloud_provider_consent_v1", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = CloudProviderSettingsStore(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(18))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        root.addView(TextView(this).apply {
            text = "云端 AI"
            textSize = 25f
            setTextColor(AppDesignSystem.Colors.textPrimary)
            typeface = Typeface.create("sans-serif-semibold", Typeface.NORMAL)
        })
        root.addView(TextView(this).apply {
            text = "Gemini 主力 · Groq 备用。Gemini 可用时优先使用；若未启用 Gemini，已单独启用的 Groq 也可独立使用。API Key 只保存在本机加密空间。"
            textSize = 13f
            setTextColor(AppDesignSystem.Colors.textSecondary)
            setPadding(0, dp(5), 0, dp(12))
        })
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        content.addView(card().apply {
            addView(TextView(this@CloudProvidersActivity).apply {
                text = "自动托管服务"
                textSize = 17f
                setTextColor(AppDesignSystem.Colors.textPrimary)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            })
            addView(TextView(this@CloudProvidersActivity).apply {
                text = "尚未部署可用的公共服务，暂不可启用。当前版本不会假装连接，也不会在后台替你消耗云端额度。"
                textSize = 13f
                setTextColor(AppDesignSystem.Colors.textSecondary)
                setPadding(0, dp(5), 0, 0)
            })
            addView(TextView(this@CloudProvidersActivity).apply {
                text = "暂未开放"
                textSize = 12f
                setTextColor(AppDesignSystem.Colors.textSecondary)
                setPadding(0, dp(8), 0, 0)
            })
        })
        content.addView(card().apply {
            addView(TextView(this@CloudProvidersActivity).apply {
                text = "还没有 API Key？"
                textSize = 16f
                setTextColor(AppDesignSystem.Colors.textPrimary)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            })
            addView(TextView(this@CloudProvidersActivity).apply {
                text = "在官方平台登录并创建个人 API Key，复制后粘贴到下方对应服务。平台可能要求账号验证或账单设置；免费额度并非所有账户都保证可用。"
                textSize = 12f
                setTextColor(AppDesignSystem.Colors.textSecondary)
                setPadding(0, dp(4), 0, dp(8))
            })
            addView(Button(this@CloudProvidersActivity).apply {
                text = "打开 Google AI Studio · 获取 Gemini Key"
                isAllCaps = false
                setOnClickListener {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey")))
                }
                AppDesignSystem.styleToolButton(this@CloudProvidersActivity, this, primary = true)
            })
            addView(Button(this@CloudProvidersActivity).apply {
                text = "打开 Groq Console · 获取 Groq Key"
                isAllCaps = false
                setOnClickListener {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.groq.com/keys")))
                }
                AppDesignSystem.styleToolButton(this@CloudProvidersActivity, this)
            })
        })
                CloudModelProvider.values().filter { it == CloudModelProvider.GEMINI || it == CloudModelProvider.GROQ }.forEach { provider -> content.addView(providerCard(provider)) }
        content.addView(card().apply {
            val fallback = CheckBox(this@CloudProvidersActivity).apply {
                text = "云端失败时回退到本地 Qwen（默认开启）"
                isChecked = store.isLocalFallbackEnabled()
                setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                setOnCheckedChangeListener { _, checked -> store.setLocalFallbackEnabled(checked) }
            }
            addView(fallback)
            val groqFallback = CheckBox(this@CloudProvidersActivity).apply {
                text = "Gemini 无响应时，允许自动将本次请求转发给 Groq（默认关闭）"
                isChecked = store.isGroqFallbackEnabled()
                setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
            }
            groqFallback.setOnCheckedChangeListener { _, checked ->
                if (!checked) {
                    store.setGroqFallbackEnabled(false)
                } else {
                    AlertDialog.Builder(this@CloudProvidersActivity)
                        .setTitle("允许备用服务接收请求？")
                        .setMessage("只有 Gemini 在尚未返回任何回答内容时失败，应用才会把同一条消息和必要的近期上下文发送给 Groq。图片不会转发给 Groq。Groq 可能收费或受额度限制；不同服务商的数据处理政策不同。是否允许？")
                        .setNegativeButton("不允许") { _, _ ->
                            groqFallback.isChecked = false
                            store.setGroqFallbackEnabled(false)
                        }
                        .setPositiveButton("我已了解，允许") { _, _ ->
                            store.setGroqFallbackEnabled(true)
                        }
                        .setOnCancelListener {
                            groqFallback.isChecked = false
                            store.setGroqFallbackEnabled(false)
                        }
                        .show()
                }
            }
            addView(groqFallback)
            val shareMemory = CheckBox(this@CloudProvidersActivity).apply {
                text = "允许云端服务读取本机长期学习记忆（默认关闭）"
                isChecked = store.shouldShareMemory()
                setTextColor(AppDesignSystem.Colors.textPrimary.toInt())
                setOnCheckedChangeListener { _, checked -> store.setShareMemory(checked) }
            }
            addView(shareMemory)
            addView(TextView(this@CloudProvidersActivity).apply {
                text = "关闭时只发送当前对话所需的近期上下文；开启后才会附带长期记忆。Gemini 是主力。若 Gemini 已启用，只有你明确允许且它尚未输出内容时，才会将文本请求转发给 Groq；若 Gemini 未启用，单独启用的 Groq 可直接提供云端回答。没有可用云端服务时使用本地模型。"
                textSize = 12f
                setTextColor(AppDesignSystem.Colors.textSecondary.toInt())
                setPadding(0, dp(4), 0, 0)
            })
        })
        content.addView(card().apply {
            addView(TextView(this@CloudProvidersActivity).apply {
                text = "隐私与费用"
                textSize = 16f
                setTextColor(AppDesignSystem.Colors.textPrimary)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            })
            addView(TextView(this@CloudProvidersActivity).apply {
                text = "云端请求可能产生费用，并受服务商免费额度、速率限制和条款影响；应用无法保证永久免费或阻止服务商按账户规则计费。不同服务商和套餐的数据处理规则也不同，部分免费层可能将提交内容用于改进服务。不要发送密码、证件号或其他不希望交给服务商的内容。关闭云端后，新消息不会发送给这些服务商。"
                textSize = 12.5f
                setTextColor(AppDesignSystem.Colors.textSecondary)
                setPadding(0, dp(5), 0, 0)
            })
        })
        diagnostics = TextView(this).apply {
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary)
            setPadding(dp(4), dp(4), dp(4), dp(8))
            text = CloudAiRouter(this@CloudProvidersActivity, store).diagnostics()
        }
        content.addView(diagnostics)
        status = TextView(this).apply {
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary)
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        content.addView(status)
        val done = Button(this).apply {
            text = "完成"
            setOnClickListener { finish() }
            AppDesignSystem.styleToolButton(this@CloudProvidersActivity, this, primary = true)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(done, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        refreshAll()
    }

    private fun providerCard(provider: CloudModelProvider): LinearLayout {
        val saved = runCatching { store.load(provider) }.getOrNull()
        val card = card()
        card.addView(TextView(this).apply {
            text = when (provider) {
                CloudModelProvider.GEMINI -> "Google Gemini"
                CloudModelProvider.GROQ -> "Groq"
                else -> "兼容服务"
            }
            textSize = 17f
            setTextColor(AppDesignSystem.Colors.textPrimary)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        card.addView(TextView(this).apply {
            text = when (provider) {
                CloudModelProvider.GEMINI -> "适合复杂讲解与综合教学"
                CloudModelProvider.GROQ -> "Gemini 故障时备用；也可在未启用 Gemini 时单独使用"
                else -> "兼容接口暂不在此页面开放"
            }
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary)
            setPadding(0, dp(3), 0, dp(8))
        })
        val state = TextView(this).apply {
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary)
        }
        providerStatus[provider] = state
        card.addView(state)
        val key = EditText(this).apply {
            hint = if (saved == null) "粘贴 API Key" else "已保存密钥（留空则保留原密钥）"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText("")
            setPadding(dp(13), dp(10), dp(13), dp(10))
            background = AppDesignSystem.roundedSurface(
                this@CloudProvidersActivity, AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.surfaceSoft, AppDesignSystem.Colors.border
            )
            backgroundTintList = null
        }
        keyInputs[provider] = key
        card.addView(key, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
        val model = EditText(this).apply {
            hint = "模型名称"
            setSingleLine(true)
            setText(saved?.model ?: provider.defaultModel)
            setPadding(dp(13), dp(10), dp(13), dp(10))
            background = AppDesignSystem.roundedSurface(
                this@CloudProvidersActivity, AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.surfaceSoft, AppDesignSystem.Colors.border
            )
            backgroundTintList = null
        }
        modelInputs[provider] = model
        card.addView(model, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })
        val enabled = CheckBox(this).apply {
            text = "启用此服务（云端请求可能产生费用）"
            isChecked = store.isEnabled(provider) && saved != null
            setTextColor(AppDesignSystem.Colors.textPrimary)
            setOnCheckedChangeListener { _, checked ->
                if (checked) requestEnable(provider) else {
                    store.setEnabled(provider, false)
                    status.text = "${provider.displayName} 已关闭。"
                    refreshAll()
                }
            }
        }
        enabledChecks[provider] = enabled
        card.addView(enabled)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply {
            text = "保存"
            isAllCaps = false
            setOnClickListener { saveProvider(provider) }
            AppDesignSystem.styleToolButton(this@CloudProvidersActivity, this, primary = true)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(Button(this).apply {
            text = "测试连接"
            isAllCaps = false
            setOnClickListener { testProvider(provider) }
            AppDesignSystem.styleToolButton(this@CloudProvidersActivity, this)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(Button(this).apply {
            text = "删除"
            isAllCaps = false
            setOnClickListener { confirmDelete(provider) }
            AppDesignSystem.styleToolButton(this@CloudProvidersActivity, this, destructive = true)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(actions)
        val preferredButton = Button(this).apply {
            text = if (store.preferredProvider() == provider) "当前优先服务" else "设为优先服务"
            setOnClickListener {
                if (!store.isEnabled(provider)) {
                    status.text = "请先配置并启用该服务，再设为优先。"
                } else {
                    store.setPreferredProvider(provider)
                    refreshAll()
                    status.text = "${provider.displayName} 已设为优先服务。"
                }
            }
            AppDesignSystem.styleToolButton(this@CloudProvidersActivity, this)
        }
        preferredButtons[provider] = preferredButton
        // Gemini remains the fixed primary route; Groq is a consent-gated backup.
        preferredButton.visibility = View.GONE
        return card
    }

    private fun requestEnable(provider: CloudModelProvider) {
        val credential = runCatching { store.load(provider) }.getOrNull()
        if (credential == null) {
            enabledChecks[provider]?.isChecked = false
            status.text = "请先保存 ${provider.displayName} 的 API Key。"
            return
        }
        if (consentPrefs.getBoolean("accepted_${provider.name}", false)) {
            store.setEnabled(provider, true)
            refreshAll()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("启用 ${provider.displayName}？")
            .setMessage("启用后，你发送的消息和教学上下文会传给 ${provider.displayName}；使用 Gemini 图片教学时，所选图片也会上传给 Google。服务商可能按账户规则收费或限制请求；部分免费层也可能按其政策使用提交内容改进服务。应用无法保证免费。是否继续？")
            .setNegativeButton("取消") { _, _ ->
                enabledChecks[provider]?.isChecked = false
            }
            .setPositiveButton("我已了解，启用") { _, _ ->
                consentPrefs.edit().putBoolean("accepted_${provider.name}", true).apply()
                store.setEnabled(provider, true)
                refreshAll()
            }
            .setOnCancelListener { enabledChecks[provider]?.isChecked = false }
            .show()
    }

    private fun saveProvider(provider: CloudModelProvider): Boolean {
        val enteredKey = keyInputs[provider]?.text?.toString()?.trim().orEmpty()
        val old = runCatching { store.load(provider) }.getOrNull()
        val key = enteredKey.ifBlank { old?.apiKey.orEmpty() }
        if (key.isBlank()) {
            status.text = "请先粘贴 ${provider.displayName} 的 API Key。"
            return false
        }
        val model = modelInputs[provider]?.text?.toString()?.trim().orEmpty().ifBlank { provider.defaultModel }
        return runCatching {
            store.save(CloudProviderCredential(provider, key, model))
        }.fold(
            onSuccess = {
                keyInputs[provider]?.setText("")
                keyInputs[provider]?.hint = "已保存密钥（留空则保留原密钥）"
                status.text = "${provider.displayName} 配置已加密保存；尚未测试连接。"
                refreshAll()
                true
            },
            onFailure = {
                status.text = it.message ?: "保存失败，请检查 API Key 和模型名称。"
                false
            }
        )
    }

    private fun testProvider(provider: CloudModelProvider) {
        AlertDialog.Builder(this)
            .setTitle("测试 ${provider.displayName} 连接？")
            .setMessage("测试会向服务商发送一条简短请求并调用一次模型。服务商可能按账户规则计费或扣除额度。是否继续？")
            .setNegativeButton("取消", null)
            .setPositiveButton("开始测试") { _, _ -> performProviderTest(provider) }
            .show()
    }

    private fun performProviderTest(provider: CloudModelProvider) {
        if (!saveProvider(provider)) return
        val credential = runCatching { store.load(provider) }.getOrNull()
        if (credential == null) {
            status.text = "请先保存 API Key，再测试连接。"
            return
        }
        status.text = "正在向 ${provider.displayName} 发送一次简短连接测试请求…"
        val client = CloudProviderClient()
        val prompt = TutorPrompt(
            system = "You are a connection test. Reply with exactly: OK",
            user = "Reply with OK.",
            depth = TutorDepth.FAST
        )
        client.stream(credential, prompt, callbacks = CloudProviderClient.Callbacks(
            onChunk = {},
            onComplete = {
                runOnUiThread {
                    if (!isFinishing) {
                        status.text = "${provider.displayName} 已成功返回模型响应，API 连接和模型调用可用。"
                        refreshAll()
                    }
                    client.close()
                }
            },
            onError = { message ->
                runOnUiThread {
                    if (!isFinishing) status.text = "${provider.displayName} 测试失败：$message"
                    client.close()
                }
            },
            onCancelled = { client.close() }
        ))
    }

    private fun confirmDelete(provider: CloudModelProvider) {
        AlertDialog.Builder(this)
            .setTitle("删除 ${provider.displayName} 配置？")
            .setMessage("将删除本机保存的 API Key，并关闭该服务。此操作不可撤销。")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                runCatching { store.remove(provider) }.fold(
                    onSuccess = {
                        enabledChecks[provider]?.isChecked = false
                        keyInputs[provider]?.setText("")
                        status.text = "${provider.displayName} 的密钥已从本机配置中删除。"
                        refreshAll()
                    },
                    onFailure = {
                        status.text = it.message ?: "删除失败，原配置仍保留。"
                    }
                )
            }
            .show()
    }

    private fun refreshAll() {
        if (::diagnostics.isInitialized) {
            diagnostics.text = CloudAiRouter(this, store).diagnostics()
        }
        CloudModelProvider.values().filter { it == CloudModelProvider.GEMINI || it == CloudModelProvider.GROQ }.forEach { provider ->
            val configured = runCatching { store.load(provider) != null }.getOrDefault(false)
            val enabled = configured && store.isEnabled(provider)
            enabledChecks[provider]?.let {
                it.setOnCheckedChangeListener(null)
                it.isChecked = enabled
                it.setOnCheckedChangeListener { _, checked ->
                    if (checked) requestEnable(provider) else {
                        store.setEnabled(provider, false)
                        refreshAll()
                    }
                }
            }
            providerStatus[provider]?.text = when {
                enabled -> "已启用 · API Key 已加密保存"
                configured -> "已配置 · 当前关闭"
                else -> "未配置"
            }
            preferredButtons[provider]?.text =
                if (store.preferredProvider() == provider) "当前优先服务" else "设为优先服务"
        }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(15), dp(13), dp(15), dp(13))
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(AppDesignSystem.Colors.surface.toInt())
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), AppDesignSystem.Colors.border.toInt())
        }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
