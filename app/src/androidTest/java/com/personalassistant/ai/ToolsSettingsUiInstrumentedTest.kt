package com.personalassistant.ai

import android.app.Activity
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ToolsSettingsUiInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var activity: Activity
    private lateinit var cloudStore: CloudAiSettingsStore
    private lateinit var deepSeekStore: DeepSeekTutorSettingsStore

    @Before
    fun setUp() {
        val context = instrumentation.targetContext
        cloudStore = CloudAiSettingsStore(context)
        deepSeekStore = DeepSeekTutorSettingsStore(context)
        cloudStore.clear()
        deepSeekStore.clear()
        activity = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        instrumentation.waitForIdleSync()
    }

    @After
    fun tearDown() {
        instrumentation.runOnMainSync { activity.finish() }
        instrumentation.waitForIdleSync()
        cloudStore.clear()
        deepSeekStore.clear()
    }

    @Test
    fun toolsSettingsControlsPersistChangesThroughVisibleUi() {
        val root = activity.window.decorView
        val toolsTab = findTextView(root) { it == "工具" }
        assertNotNull("Tools navigation tab should be visible", toolsTab)
        instrumentation.runOnMainSync { toolsTab!!.performClick() }
        instrumentation.waitForIdleSync()

        val shareMemory = findTextView(root) {
            it.startsWith("允许发送筛选后的长期记忆")
        } as? CheckBox
        assertNotNull("Memory-sharing checkbox should be present", shareMemory)
        assertFalse(shareMemory!!.isChecked)
        instrumentation.runOnMainSync { shareMemory.performClick() }
        instrumentation.waitForIdleSync()
        assertTrue("Toggling the visible checkbox must persist the preference", cloudStore.shouldShareMemory())
        instrumentation.runOnMainSync { shareMemory.performClick() }
        instrumentation.waitForIdleSync()
        assertFalse(cloudStore.shouldShareMemory())

        val fallback = findTextView(root) {
            it.startsWith("Cloudflare / DeepSeek 联网教学失败时")
        } as? CheckBox
        assertNotNull("Local-fallback checkbox should be present", fallback)
        assertTrue(fallback!!.isChecked)
        instrumentation.runOnMainSync { fallback.performClick() }
        instrumentation.waitForIdleSync()
        assertFalse(cloudStore.shouldFallbackToLocal())
        instrumentation.runOnMainSync { fallback.performClick() }
        instrumentation.waitForIdleSync()
        assertTrue(cloudStore.shouldFallbackToLocal())

        val deepSeekToggle = findButton(root) {
            it == "启用 DeepSeek 意大利语教师" || it == "DeepSeek 教师：已启用"
        }
        assertNotNull("DeepSeek mode button should be present", deepSeekToggle)
        val minTouchTargetPx = (44 * activity.resources.displayMetrics.density).toInt()
        assertFalse("Tools action labels should not be forced to all caps", deepSeekToggle!!.isAllCaps)
        assertTrue("Tools action buttons should provide a 44dp touch target", deepSeekToggle.minimumHeight >= minTouchTargetPx)
        instrumentation.runOnMainSync { deepSeekToggle!!.performClick() }
        instrumentation.waitForIdleSync()
        assertTrue("DeepSeek toggle must persist the enabled state", deepSeekStore.isPreferred())
        instrumentation.runOnMainSync { deepSeekToggle!!.performClick() }
        instrumentation.waitForIdleSync()
        assertFalse(deepSeekStore.isPreferred())

        val depthButton = findButton(root) { it.startsWith("讲解深度：") }
        assertNotNull("Explanation-depth button should be present", depthButton)
        val originalDepth = deepSeekStore.depth()
        instrumentation.runOnMainSync { depthButton!!.performClick() }
        instrumentation.waitForIdleSync()
        assertTrue("Explanation-depth button must change the stored value", deepSeekStore.depth() != originalDepth)
        instrumentation.runOnMainSync { depthButton!!.performClick() }
        instrumentation.waitForIdleSync()
        assertEquals(originalDepth, deepSeekStore.depth())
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

    private fun findButton(root: View, predicate: (String) -> Boolean): Button? {
        if (root is Button && predicate(root.text?.toString().orEmpty())) return root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                findButton(root.getChildAt(index), predicate)?.let { return it }
            }
        }
        return null
    }
}
