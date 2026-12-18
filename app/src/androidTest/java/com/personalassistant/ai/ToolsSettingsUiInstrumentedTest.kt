package com.personalassistant.ai

import android.app.Activity
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class ToolsSettingsUiInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var activity: Activity
    @Volatile private var settingsActivity: Activity? = null
    private val settingsActivityResumed = CountDownLatch(1)
    private val lifecycleMonitor = ActivityLifecycleMonitorRegistry.getInstance()
    private val settingsLifecycleCallback = object : ActivityLifecycleCallback {
        override fun onActivityLifecycleChanged(activity: Activity, stage: Stage) {
            if (activity is CloudProviderSettingsActivity && stage == Stage.RESUMED) {
                settingsActivity = activity
                settingsActivityResumed.countDown()
            }
        }
    }

    @Before
    fun setUp() {
        val context = instrumentation.targetContext
        activity = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        instrumentation.waitForIdleSync()
    }

    @After
    fun tearDown() {
        lifecycleMonitor.removeLifecycleCallback(settingsLifecycleCallback)
        settingsActivity?.let { opened ->
            instrumentation.runOnMainSync { opened.finish() }
        }
        instrumentation.runOnMainSync { activity.finish() }
        instrumentation.waitForIdleSync()
    }

    @Test
    fun toolCategoryCardsCanGrowBeyondTheirMinimumHeight() {
        val root = activity.window.decorView
        val toolsTab = findTextView(root) { it == "工具" }
        assertNotNull("Tools navigation tab should be visible", toolsTab)
        instrumentation.runOnMainSync { toolsTab!!.performClick() }
        instrumentation.waitForIdleSync()
        val expected = listOf(
            "AI 与模型。AI 服务和本地模型",
            "语音中心。识别、合成和声音克隆",
            "图片与 OCR。图片文字识别与讲解",
            "数据与存储。记忆、历史和加密备份",
            "应用设置。外观、语言和学习偏好",
            "性能与测试中心。设备状态和系统测试"
        )
        val minHeight = (154 * activity.resources.displayMetrics.density).toInt()
        val cards = expected.map { description ->
            findView(root) { it.contentDescription?.toString() == description }
        }
        assertTrue("All six Tool Center category cards should be present", cards.all { it != null })
        cards.filterNotNull().forEach { card ->
            assertTrue(
                "Category card should retain the approved minimum height",
                card.minimumHeight >= minHeight
            )
            assertTrue(
                "Category card should be measured after the Tools tab is shown",
                card.isShown && card.height > 0
            )
            assertEquals(
                "Category card height must wrap content so larger font scales are not clipped",
                ViewGroup.LayoutParams.WRAP_CONTENT,
                card.layoutParams.height
            )
        }
        cards.filterNotNull().map { it.parent as ViewGroup }.distinct().forEach { row ->
            assertEquals("Each category row should contain two cards", 2, row.childCount)
            assertEquals(
                "Cards in the same row should stay aligned after content-driven measurement",
                row.getChildAt(0).height,
                row.getChildAt(1).height
            )
        }
    }


    @Test
    fun voiceCenterShowsIndependentChineseAndItalianProfileCards() {
        val root = activity.window.decorView
        val toolsTab = findTextView(root) { it == "工具" }
        assertNotNull("Tools navigation tab should be visible", toolsTab)
        instrumentation.runOnMainSync { toolsTab!!.performClick() }
        instrumentation.waitForIdleSync()

        val voiceCategory = findView(root) {
            it.contentDescription?.toString() == "语音中心。识别、合成和声音克隆"
        }
        assertNotNull("Voice Center category should be visible", voiceCategory)
        instrumentation.runOnMainSync { voiceCategory!!.performClick() }
        instrumentation.waitForIdleSync()

        val voiceFeature = findView(root) {
            it.contentDescription?.toString() == "声音克隆。管理中文和意大利语声音档案。"
        }
        assertNotNull("Voice profile feature should be listed under Voice Center", voiceFeature)
        instrumentation.runOnMainSync { voiceFeature!!.performClick() }
        instrumentation.waitForIdleSync()

        assertNotNull("Voice Center title should be visible", findTextView(root) { it == "我的声音" })
        assertNotNull("Chinese profile card should be visible", findTextView(root) { it == "中文声音档案" })
        assertNotNull("Italian profile card should be visible", findTextView(root) { it == "意大利语声音档案" })

        val chineseStatus = findTextView(root) { it.startsWith("中文声音档案：") }
        val italianStatus = findTextView(root) { it.startsWith("意大利语声音档案：") }
        assertNotNull("Chinese profile must expose its own live status", chineseStatus)
        assertNotNull("Italian profile must expose its own live status", italianStatus)
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, chineseStatus!!.accessibilityLiveRegion)
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, italianStatus!!.accessibilityLiveRegion)
    }

    @Test
    fun testCenterIsReachableAndShowsUnifiedModuleAndHistoryEntries() {
        val root = activity.window.decorView
        val toolsTab = findTextView(root) { it == "工具" }
        assertNotNull("Tools navigation tab should be visible", toolsTab)
        instrumentation.runOnMainSync { toolsTab!!.performClick() }
        instrumentation.waitForIdleSync()

        val testCategory = findView(root) {
            it.contentDescription?.toString() == "性能与测试中心。设备状态和系统测试"
        }
        assertNotNull("Performance and Test Center category should be visible", testCategory)
        instrumentation.runOnMainSync { testCategory!!.performClick() }
        instrumentation.waitForIdleSync()

        val diagnosticsFeature = findView(root) {
            it.contentDescription?.toString() == "系统测试与诊断报告。查看设备资源、模型驻留和运行诊断。"
        }
        assertNotNull("System diagnostics feature should be listed", diagnosticsFeature)
        instrumentation.runOnMainSync { diagnosticsFeature!!.performClick() }
        instrumentation.waitForIdleSync()

        val openCenter = findView(root) {
            it is android.widget.Button && it.text?.toString() == "性能与测试中心"
        }
        assertNotNull("The category feature should open the single Test Center entry", openCenter)
        instrumentation.runOnMainSync { openCenter!!.performClick() }
        instrumentation.waitForIdleSync()

        val activeRoot = instrumentation.uiAutomation.rootInActiveWindow
        assertNotNull("Test Center diagnostics dialog should be the active window", activeRoot)
        assertNotNull("Unified full-system runner should be visible",
            findAccessibilityNode(activeRoot, "运行统一测试流程"))
        assertNotNull("AI routing module selector should be visible",
            findAccessibilityNode(activeRoot, "AI 与服务商"))
        assertNotNull("Unified shared history entry should be visible",
            findAccessibilityNode(activeRoot, "查看统一历史与问题定位"))

        val aiModule = findAccessibilityNode(activeRoot, "AI 与服务商")
        assertNotNull("AI module selector should be clickable", aiModule)
        instrumentation.runOnMainSync {
            aiModule!!.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        instrumentation.waitForIdleSync()
        val moduleRoot = instrumentation.uiAutomation.rootInActiveWindow
        assertNotNull("AI module detail dialog should be active", moduleRoot)
        assertNotNull("AI module detail should show registered fixed test cases",
            findAccessibilityNode(moduleRoot, "AI-T01"))
        assertNotNull("Cloud tests should remain separately consent-gated",
            findAccessibilityNode(moduleRoot, "选择服务商并运行云端 T01–T04"))
    }

    @Test
    fun toolsCenterOpensCurrentGeminiGroqSettings() {
        val root = activity.window.decorView
        val toolsTab = findTextView(root) { it == "工具" }
        assertNotNull("Tools navigation tab should be visible", toolsTab)
        instrumentation.runOnMainSync { toolsTab!!.performClick() }
        instrumentation.waitForIdleSync()

        val aiCategory = findView(root) {
            it.contentDescription?.toString() == "AI 与模型。AI 服务和本地模型"
        }
        assertNotNull("AI and model category should be visible in Tool Center", aiCategory)
        instrumentation.runOnMainSync { aiCategory!!.performClick() }
        instrumentation.waitForIdleSync()

        val cloudFeature = findView(root) {
            it.contentDescription?.toString() == "云端 AI 服务。管理 Gemini、Groq 授权和服务状态。"
        }
        assertNotNull("Cloud AI feature should be listed under AI and models", cloudFeature)
        instrumentation.runOnMainSync { cloudFeature!!.performClick() }
        instrumentation.waitForIdleSync()

        val openSettings = findTextView(root) { it == "管理 Gemini / Groq 设置" }
        assertNotNull("Current Gemini/Groq settings entry should be visible", openSettings)
        val minTouchTargetPx = (44 * activity.resources.displayMetrics.density).toInt()
        assertTrue(
            "Cloud settings action should provide a 44dp touch target",
            ((openSettings as? android.widget.Button)?.minimumHeight ?: 0) >= minTouchTargetPx
        )

        lifecycleMonitor.addLifecycleCallback(settingsLifecycleCallback)
        try {
            instrumentation.runOnMainSync { openSettings!!.performClick() }
            val resumed = settingsActivityResumed.await(30, TimeUnit.SECONDS)
            assertTrue(
                "CloudProviderSettingsActivity did not reach RESUMED within 30 seconds",
                resumed
            )
        } finally {
            lifecycleMonitor.removeLifecycleCallback(settingsLifecycleCallback)
        }

        instrumentation.waitForIdleSync()
        val settingsRoot = settingsActivity!!.window.decorView
        assertNotNull("Cloud AI settings title should be visible", findTextView(settingsRoot) { it == "云端 AI" })
        assertNotNull("Gemini provider card should be visible", findTextView(settingsRoot) { it.contains("Gemini") })
        assertNotNull("Groq provider card should be visible", findTextView(settingsRoot) { it.contains("Groq") })
    }


    private fun findAccessibilityNode(
        root: AccessibilityNodeInfo?,
        text: String
    ): AccessibilityNodeInfo? {
        if (root == null) return null
        if (root.text?.toString()?.contains(text) == true || root.contentDescription?.toString()?.contains(text) == true) return root
        for (index in 0 until root.childCount) {
            findAccessibilityNode(root.getChild(index), text)?.let { return it }
        }
        return null
    }

    private fun findTextView(root: View, predicate: (String) -> Boolean): TextView? {
        if (root is TextView && predicate(root.text?.toString().orEmpty())) return root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                findTextView(root.getChildAt(index), predicate)?.let { return it }
            }
        }
        return null
    }

    private fun findView(root: View, predicate: (View) -> Boolean): View? {
        if (predicate(root)) return root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                findView(root.getChildAt(index), predicate)?.let { return it }
            }
        }
        return null
    }
}
