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

/** Minimal real BYOK settings. No cloud provider is enabled by default. */
class CloudProviderSettingsActivity : Activity() {
    private lateinit var store: CloudProviderCredentialStore
    private lateinit var status: TextView
    private val statusViews = mutableMapOf<CloudTutorProvider, TextView>()
    private val keyInputs = mutableMapOf<CloudTutorProvider, EditText>()
    private val consentChecks = mutableMapOf<CloudTutorProvider, CheckBox>()
    private val freeTierChecks = mutableMapOf<CloudTutorProvider, CheckBox>()
    private val enableButtons = mutableMapOf<CloudTutorProvider, Button>()
    private val quotaRetryButtons = mutableMapOf<CloudTutorProvider, Button>()
    private val testButtons = mutableMapOf<CloudTutorProvider, Button>()
    @Volatile private var activeTestClient: CloudTutorProviderClient? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = CloudProviderCredentialStore(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
            setBackgroundColor(AppDesignSystem.Colors.canvas)
        }
        root.addView(TextView(this).apply {
            text = "云端 AI"
            textSize = 24f
            setTextColor(AppDesignSystem.Colors.textPrimary)
            typeface = Typeface.create("sans-serif-semibold", Typeface.NORMAL)
        })
        root.addView(TextView(this).apply {
            text = "Gemini 主力 · Groq 备用 · 本地 Qwen 兜底。默认全部关闭；只有你配置密钥、同意对应服务商的数据处理并确认免费方案后，云端才会启用。"
            textSize = 13f
            setTextColor(AppDesignSystem.Colors.textSecondary)
            setPadding(0, dp(5), 0, dp(12))
        })

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        content.addView(providerCard(CloudTutorProvider.GEMINI))
        content.addView(providerCard(CloudTutorProvider.GROQ))
        content.addView(card().apply {
            addView(TextView(this@CloudProviderSettingsActivity).apply {
                text = "云端失败后的本地回退"
                textSize = 16f
                setTextColor(AppDesignSystem.Colors.textPrimary)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            })
            addView(TextView(this@CloudProviderSettingsActivity).apply {
                text = "Gemini 或 Groq 的文字请求失败、且尚未收到部分回复时，可选择由本机 Qwen 重新回答。不会把内容发送给其他云端服务商；图片请求和已有部分回复不会自动重放。"
                textSize = 12.5f
                setTextColor(AppDesignSystem.Colors.textSecondary)
                setPadding(0, dp(5), 0, dp(5))
            })
            addView(CheckBox(this@CloudProviderSettingsActivity).apply {
                text = "云端文字请求失败后，自动改用本地 Qwen"
                setTextColor(AppDesignSystem.Colors.textPrimary)
                isChecked = store.shouldFallbackToLocal()
                setOnCheckedChangeListener { _, checked ->
                    store.setFallbackToLocal(checked)
                    status.text = if (checked) {
                        "已允许云端文字请求失败后回退到本地 Qwen。"
                    } else {
                        "已关闭自动本地回退；云端请求失败时会保留错误提示，不会自动切换。"
                    }
                }
            })
        })
        content.addView(card().apply {
            addView(TextView(this@CloudProviderSettingsActivity).apply {
                text = "费用保护说明"
                textSize = 16f
                setTextColor(AppDesignSystem.Colors.textPrimary)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            })
            addView(TextView(this@CloudProviderSettingsActivity).apply {
                text = "应用无法读取或验证服务商账户的实际账单方案。你必须确认账户当前处于免费方案；如果你后来升级、添加付款方式或改变账单设置，请先关闭该服务。此版本不会替你升级套餐，也没有启用付费模式的开关。免费额度可能变化，不能保证永久免费。"
                textSize = 12.5f
                setTextColor(AppDesignSystem.Colors.textSecondary)
                setPadding(0, dp(5), 0, 0)
            })
        })
        content.addView(Button(this).apply {
            text = "重置全部云端配置"
            AppDesignSystem.styleToolButton(this@CloudProviderSettingsActivity, this, destructive = true)
            setOnClickListener { confirmResetAll() }
        })
        status = TextView(this).apply {
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary)
            setPadding(dp(4), dp(8), dp(4), dp(8))
            text = "云端服务默认关闭。你仍可使用本地 Qwen 和离线语音功能。"
        }
        content.addView(status)

        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(Button(this).apply {
            text = "完成"
            setOnClickListener { finish() }
            AppDesignSystem.styleToolButton(this@CloudProviderSettingsActivity, this, primary = true)
        }, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        refreshStatuses()
    }

    private fun providerCard(provider: CloudTutorProvider): LinearLayout {
        val gemini = provider == CloudTutorProvider.GEMINI
        val title = if (gemini) "Google Gemini · 主力模型" else "Groq · 备用模型"
        val apiUrl = if (gemini) "https://aistudio.google.com/app/apikey" else "https://console.groq.com/keys"
        val card = card()
        card.addView(TextView(this).apply {
            text = title
            textSize = 17f
            setTextColor(AppDesignSystem.Colors.textPrimary)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        val state = TextView(this).apply {
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary)
            setPadding(0, dp(4), 0, dp(8))
        }
        statusViews[provider] = state
        card.addView(state)

        card.addView(Button(this).apply {
            text = if (gemini) "获取 Gemini API Key" else "获取 Groq API Key"
            AppDesignSystem.styleToolButton(this@CloudProviderSettingsActivity, this)
            setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(apiUrl))) }
        })

        val keyInput = EditText(this).apply {
            hint = "粘贴 API Key（保存后不会再次显示）"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = AppDesignSystem.roundedSurface(
                this@CloudProviderSettingsActivity, AppDesignSystem.Radius.controlDp,
                AppDesignSystem.Colors.surfaceSoft, AppDesignSystem.Colors.border
            )
            backgroundTintList = null
        }
        keyInputs[provider] = keyInput
        card.addView(keyInput, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })

        val save = Button(this).apply {
            text = "加密保存 API Key"
            AppDesignSystem.styleToolButton(this@CloudProviderSettingsActivity, this)
            setOnClickListener { saveKey(provider) }
        }
        card.addView(save)

        card.addView(TextView(this).apply {
            text = if (gemini) {
                "数据说明：使用 Gemini 免费层时，你发送的提示词、对话内容和图片会传给 Google；免费层数据可能被 Google 用于改进产品，并可能由人工审核。请勿发送密码、证件号或其他敏感信息。"
            } else {
                "数据说明：Groq 仅作为备用模型。只有 Gemini 明确报告额度/速率限制或临时服务故障，且尚未输出任何回复时，文字请求才可能转发给 Groq；API Key、权限、模型名称或其他配置错误不会触发切换。Groq 必须由你单独启用、授权并确认免费方案；Gemini 未配置或未启用时不会把 Groq 当作默认主模型。Groq 可能为安全与滥用调查临时保留部分输入/输出，最长可达 30 天（具体以账户的数据保留设置和政策为准）。"
            }
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary)
            setPadding(0, dp(5), 0, dp(5))
        })

        val consent = CheckBox(this).apply {
            text = if (gemini) {
                "我已阅读上方说明，并单独同意将本次教学内容发送给 Google Gemini"
            } else {
                "我已阅读上方说明，并单独同意在备用切换时将文字发送给 Groq"
            }
            setTextColor(AppDesignSystem.Colors.textPrimary)
            isChecked = store.hasDataConsent(provider)
            setOnCheckedChangeListener { _, checked ->
                store.setDataConsent(provider, checked)
                if (!checked) status.text = "${providerLabel(provider)} 已关闭：数据处理授权已撤回。"
                refreshStatuses()
            }
        }
        consentChecks[provider] = consent
        card.addView(consent)

        val freeTier = CheckBox(this).apply {
            text = "我确认该账户当前为免费方案，没有启用付费账单"
            setTextColor(AppDesignSystem.Colors.textPrimary)
            isChecked = store.isFreeTierOnlyConfirmed(provider)
            setOnCheckedChangeListener { _, checked ->
                store.setFreeTierOnlyConfirmed(provider, checked)
                if (!checked) status.text = "${providerLabel(provider)} 已关闭：免费方案确认已撤回。"
                refreshStatuses()
            }
        }
        freeTierChecks[provider] = freeTier
        card.addView(freeTier)

        val enable = Button(this).apply {
            text = if (store.isEnabled(provider)) "关闭服务" else "启用服务"
            AppDesignSystem.styleToolButton(this@CloudProviderSettingsActivity, this, primary = gemini)
            setOnClickListener { toggleProvider(provider) }
        }
        enableButtons[provider] = enable
        card.addView(enable)

        val retryQuota = Button(this).apply {
            text = "额度可能已刷新，允许重新尝试"
            AppDesignSystem.styleToolButton(this@CloudProviderSettingsActivity, this)
            visibility = if (store.isQuotaExhausted(provider)) View.VISIBLE else View.GONE
            setOnClickListener {
                AlertDialog.Builder(this@CloudProviderSettingsActivity)
                    .setTitle("重新允许 ${providerLabel(provider)} 请求？")
                    .setMessage("应用无法查询服务商额度是否已经恢复。继续后只会解除本机暂停；下一次正常请求会重新验证，若仍然超限就再次暂停。该请求可能消耗免费额度。")
                    .setNegativeButton("暂不恢复", null)
                    .setPositiveButton("确认重新尝试") { _, _ ->
                        store.clearQuotaBlockAfterUserConfirmation(provider)
                        status.text = "${providerLabel(provider)} 的本机限额暂停已解除；下一次请求将验证服务是否恢复。"
                        refreshStatuses()
                    }
                    .show()
            }
        }
        quotaRetryButtons[provider] = retryQuota
        card.addView(retryQuota)

        val testButton = Button(this).apply {
            text = "真实模型连接测试"
            AppDesignSystem.styleToolButton(this@CloudProviderSettingsActivity, this)
            setOnClickListener { confirmAndTest(provider) }
        }
        testButtons[provider] = testButton
        card.addView(testButton)
        card.addView(Button(this).apply {
            text = "删除本机密钥"
            AppDesignSystem.styleToolButton(this@CloudProviderSettingsActivity, this, destructive = true)
            setOnClickListener { confirmDelete(provider) }
        })
        card.addView(TextView(this).apply {
            text = if (gemini) {
                "Gemini 可处理文字和图片。图片只会发送给 Gemini，不会转发给 Groq 或本地文本模型。"
            } else {
                "Groq 只作为备用服务。仅当 Gemini 明确报告额度/速率限制或临时服务故障，且尚未输出回复时，才可能切换；API Key、权限或模型配置错误不会触发切换。Groq 仍须由你单独启用、授权并确认免费方案；Gemini 未启用或未配置时，不会把 Groq 当作默认主模型。"
            }
            textSize = 12f
            setTextColor(AppDesignSystem.Colors.textSecondary)
            setPadding(0, dp(6), 0, 0)
        })
        return card
    }

    private fun saveKey(provider: CloudTutorProvider): Boolean {
        val key = keyInputs[provider]?.text?.toString().orEmpty()
        if (key.isBlank()) {
            status.text = "请先粘贴 API Key。"
            return false
        }
        return runCatching { store.saveApiKey(provider, key) }.fold(
            onSuccess = {
                keyInputs[provider]?.setText("")
                status.text = "${providerLabel(provider)} API Key 已使用 Android Keystore 加密保存。"
                refreshStatuses()
                true
            },
            onFailure = {
                status.text = it.message ?: "密钥保存失败。"
                false
            }
        )
    }

    private fun toggleProvider(provider: CloudTutorProvider) {
        if (store.isEnabled(provider)) {
            store.setEnabled(provider, false)
            status.text = "${providerLabel(provider)} 已关闭；新消息不会发送给该服务商。"
            refreshStatuses()
            return
        }
        val hasKey = runCatching { !store.loadApiKey(provider).isNullOrBlank() }.getOrDefault(false)
        if (!hasKey) {
            status.text = "请先保存 ${providerLabel(provider)} API Key。"
            return
        }
        if (!store.hasDataConsent(provider)) {
            status.text = "请先单独勾选并确认该服务商的数据处理政策。"
            return
        }
        if (!store.isFreeTierOnlyConfirmed(provider)) {
            status.text = "请先确认该账户当前处于免费方案；无法确认时请保持关闭。"
            return
        }
        runCatching { store.setEnabled(provider, true) }.fold(
            onSuccess = {
                status.text = "${providerLabel(provider)} 已启用。"
                refreshStatuses()
            },
            onFailure = {
                status.text = it.message ?: "无法启用该服务商。"
                refreshStatuses()
            }
        )
    }

    private fun confirmAndTest(provider: CloudTutorProvider) {
        if (activeTestClient != null) {
            status.text = "已有真实模型测试正在进行，请等待完成后再测试。"
            return
        }
        if (isProviderTestQuotaBlocked(provider)) return
        val key = runCatching { store.loadApiKey(provider) }.getOrNull()
        if (key.isNullOrBlank()) {
            status.text = "请先保存 API Key，再进行真实模型测试。"
            return
        }
        if (!store.hasDataConsent(provider) || !store.isFreeTierOnlyConfirmed(provider)) {
            status.text = "测试前必须单独同意数据处理政策，并确认账户处于免费方案。"
            return
        }
        AlertDialog.Builder(this)
            .setTitle("真实模型连接测试")
            .setMessage("测试会向 ${providerLabel(provider)} 发送一条简短消息并调用一次模型，可能消耗该账户的免费额度。应用无法核验账户账单方案。确定继续？")
            .setNegativeButton("取消", null)
            .setPositiveButton("开始测试") { _, _ -> performTest(provider) }
            .show()
    }

    private fun performTest(provider: CloudTutorProvider) {
        if (activeTestClient != null) {
            status.text = "已有真实模型测试正在进行，请等待完成后再测试。"
            return
        }
        if (isProviderTestQuotaBlocked(provider)) return
        val apiKey = runCatching { store.loadApiKey(provider) }.getOrNull()
        if (apiKey.isNullOrBlank()) {
            status.text = "API Key 已不可用，请重新保存后再测试。"
            return
        }
        if (!store.hasDataConsent(provider) || !store.isFreeTierOnlyConfirmed(provider)) {
            status.text = "测试授权或免费方案确认已撤回，未发送请求。"
            return
        }
        status.text = "正在向 ${providerLabel(provider)} 发送真实推理测试…"
        val client = CloudTutorProviderClient()
        activeTestClient = client
        testButtons.values.forEach { it.isEnabled = false }
        val answer = StringBuilder()
        val prompt = TutorPrompt(
            system = "You are a connection test. Reply with exactly: OK",
            user = "Reply with OK.",
            depth = TutorDepth.FAST
        )
        client.stream(provider, apiKey, prompt, callbacks = CloudTutorProviderClient.Callbacks(
            onChunk = { answer.append(it) },
            onComplete = {
                store.clearQuotaBlockAfterSuccessfulRequest(provider)
                runOnUiThread {
                    if (!isFinishing && !isDestroyed && activeTestClient === client) {
                        status.text = "${providerLabel(provider)} 真实模型推理成功：${answer.toString().trim().take(80)}"
                        refreshStatuses()
                    }
                }
            },
            onError = { failure ->
                if (failure.quotaLimited) store.markQuotaExhausted(provider)
                runOnUiThread {
                    if (!isFinishing && !isDestroyed && activeTestClient === client) {
                        status.text = "${providerLabel(provider)} 测试失败：${failure.message}"
                        refreshStatuses()
                    }
                }
            },
            onCancelled = {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed && activeTestClient === client) {
                        status.text = "真实模型测试已取消。"
                    }
                }
            },
            onSettled = { runOnUiThread { finishTest(client) } }
        ))
    }

    private fun finishTest(client: CloudTutorProviderClient) {
        if (activeTestClient === client) {
            activeTestClient = null
            testButtons.forEach { (provider, button) ->
                button.isEnabled = !store.isQuotaExhausted(provider)
            }
        }
        client.close()
    }

    private fun isProviderTestQuotaBlocked(provider: CloudTutorProvider): Boolean {
        if (!store.isQuotaExhausted(provider)) return false
        status.text = "${providerLabel(provider)} 已被额度保护暂停。请先确认服务商额度可能已恢复，并使用上方的恢复按钮解除本机暂停后再测试。"
        return true
    }

    override fun onDestroy() {
        activeTestClient?.let { client ->
            activeTestClient = null
            client.close()
        }
        super.onDestroy()
    }

    private fun confirmResetAll() {
        AlertDialog.Builder(this)
            .setTitle("重置全部云端配置？")
            .setMessage("这会删除本机保存的 Gemini 和 Groq API Key、关闭两个服务，并清除各自的授权与额度暂停状态。适用于密钥文件损坏或 Android Keystore 密钥失效后恢复。此操作不可撤销。")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除并重置") { _, _ ->
                runCatching { store.clearAll() }.fold(
                    onSuccess = {
                        keyInputs.values.forEach { it.setText("") }
                        consentChecks.values.forEach { it.isChecked = false }
                        freeTierChecks.values.forEach { it.isChecked = false }
                        status.text = "全部云端配置已重置。需要重新保存密钥并逐项授权后才能启用。"
                        refreshStatuses()
                    },
                    onFailure = { status.text = "重置失败：${it.message ?: "未知错误"}" }
                )
            }
            .show()
    }

    private fun confirmDelete(provider: CloudTutorProvider) {
        AlertDialog.Builder(this)
            .setTitle("删除 ${providerLabel(provider)} 密钥？")
            .setMessage("将删除本机加密保存的 API Key 并关闭服务。此操作不可撤销。")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                runCatching { store.clearApiKey(provider) }.fold(
                    onSuccess = {
                        keyInputs[provider]?.setText("")
                        status.text = "${providerLabel(provider)} API Key 已从本机配置中删除。"
                        refreshStatuses()
                    },
                    onFailure = { status.text = it.message ?: "删除失败。" }
                )
            }
            .show()
    }

    private fun refreshStatuses() {
        listOf(CloudTutorProvider.GEMINI, CloudTutorProvider.GROQ).forEach { provider ->
            val enabled = store.isEnabled(provider)
            val keyRead = runCatching { !store.loadApiKey(provider).isNullOrBlank() }
            val configured = keyRead.getOrDefault(false)
            val credentialError = keyRead.exceptionOrNull()
            val consent = store.hasDataConsent(provider)
            val freeTier = store.isFreeTierOnlyConfirmed(provider)
            val quota = store.isQuotaExhausted(provider)
            statusViews[provider]?.text = when {
                credentialError != null -> "密钥无法读取：${credentialError.message ?: "加密文件或系统密钥异常"}。请检查配置，必要时使用“重置全部云端配置”。"
                quota -> "已暂停：服务商返回了限额/速率限制。不会自动重试。"
                enabled -> "已启用 · Key 已加密保存 · 免费方案由用户确认"
                configured && consent && freeTier -> "已配置 · 授权完整 · 当前关闭"
                configured -> "Key 已保存 · 尚未完成授权/免费方案确认"
                else -> "未配置"
            }
            enableButtons[provider]?.text = if (enabled) "关闭服务" else "启用服务"
            quotaRetryButtons[provider]?.visibility = if (quota) View.VISIBLE else View.GONE
            testButtons[provider]?.isEnabled = activeTestClient == null && !quota
        }
    }

    private fun providerLabel(provider: CloudTutorProvider) =
        if (provider == CloudTutorProvider.GEMINI) "Gemini" else "Groq"

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(15), dp(13), dp(15), dp(13))
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(AppDesignSystem.Colors.surface)
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), AppDesignSystem.Colors.border)
        }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
