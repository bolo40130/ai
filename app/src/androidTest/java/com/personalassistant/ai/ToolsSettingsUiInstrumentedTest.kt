package com.personalassistant.ai

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ToolsSettingsUiInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var activity: Activity
    private var settingsActivity: Activity? = null
    private var settingsMonitor: Instrumentation.ActivityMonitor? = null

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
        settingsActivity?.let { opened ->
            instrumentation.runOnMainSync { opened.finish() }
        }
        instrumentation.runOnMainSync { activity.finish() }
        settingsMonitor?.let(instrumentation::removeMonitor)
        instrumentation.waitForIdleSync()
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

        settingsMonitor = instrumentation.addMonitor(
            CloudProviderSettingsActivity::class.java.name, null, false
        )
        instrumentation.runOnMainSync { openSettings!!.performClick() }
        settingsActivity = instrumentation.waitForMonitorWithTimeout(settingsMonitor, 5_000)
        assertNotNull("CloudProviderSettingsActivity should open from the Tool Center", settingsActivity)
        instrumentation.waitForIdleSync()

        val settingsRoot = settingsActivity!!.window.decorView
        assertNotNull("Cloud AI settings title should be visible", findTextView(settingsRoot) { it == "云端 AI" })
        assertNotNull("Gemini provider card should be visible", findTextView(settingsRoot) { it.contains("Gemini") })
        assertNotNull("Groq provider card should be visible", findTextView(settingsRoot) { it.contains("Groq") })
        assertTrue(
            "Settings screen should not expose the retired provider",
            findTextView(settingsRoot) { it.contains("DeepSeek", ignoreCase = true) } == null
        )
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
