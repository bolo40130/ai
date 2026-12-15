package com.personalassistant.ai

import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityNavigationInstrumentedTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private lateinit var context: Context
    private lateinit var learningPrefs: android.content.SharedPreferences
    private lateinit var voicePrefs: android.content.SharedPreferences
    private lateinit var activity: MainActivity
    private var originalLearningEnabled = false
    private var originalItalianMode = true

    @Before
    fun launchMainActivity() {
        context = instrumentation.targetContext
        learningPrefs = context.getSharedPreferences("italian_learning", Context.MODE_PRIVATE)
        voicePrefs = context.getSharedPreferences("voice_settings", Context.MODE_PRIVATE)
        originalLearningEnabled = learningPrefs.getBoolean("enabled", false)
        originalItalianMode = voicePrefs.getBoolean("italian_mode", true)

        // Start from known values so this test verifies both directions of each control.
        learningPrefs.edit().putBoolean("enabled", false).commit()
        voicePrefs.edit().putBoolean("italian_mode", true).commit()
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activity = instrumentation.startActivitySync(intent) as MainActivity
        instrumentation.waitForIdleSync()
    }

    @After
    fun restorePreferencesAndCloseActivity() {
        if (::activity.isInitialized) {
            instrumentation.runOnMainSync { activity.finish() }
            instrumentation.waitForIdleSync()
        }
        if (::learningPrefs.isInitialized) {
            learningPrefs.edit().putBoolean("enabled", originalLearningEnabled).commit()
        }
        if (::voicePrefs.isInitialized) {
            voicePrefs.edit().putBoolean("italian_mode", originalItalianMode).commit()
        }
    }

    @Test
    fun chatMessageActionsMeetMinimumTouchTarget() {
        val addMessage = MainActivity::class.java.getDeclaredMethod(
            "addViewMessage", String::class.java, java.lang.Boolean.TYPE
        ).apply { isAccessible = true }
        instrumentation.runOnMainSync {
            addMessage.invoke(activity, "First assistant fixture.", false)
            addMessage.invoke(activity, "A user message must not expose assistant actions.", true)
            addMessage.invoke(activity, "Second assistant fixture.", false)
        }
        instrumentation.waitForIdleSync()

        val minimum = (44f * context.resources.displayMetrics.density).toInt()
        val copyActions = findViews {
            it.isShown && it.contentDescription?.toString() == "复制 AI 回复"
        }
        val readActions = findViews {
            it.isShown && it.contentDescription?.toString() == "朗读 AI 回复"
        }
        assertTrue("Each assistant message must expose a copy action", copyActions.size >= 2)
        assertTrue("Each assistant message must expose a read-aloud action", readActions.size >= 2)

        val userBubble = requireNotNull(findView {
            it is TextView && it.text?.toString() == "A user message must not expose assistant actions."
        }) { "User-message fixture must be present" }
        val userMessageRow = requireNotNull(userBubble.parent?.parent as? View) {
            "User-message row must be present"
        }
        val userMessageGroup = userMessageRow.tag
        assertNotNull("User-message group tag must be present", userMessageGroup)
        assertEquals(
            "User messages must not create an assistant action row",
            1,
            findViews { it.tag === userMessageGroup }.size
        )

        (copyActions + readActions).forEach { action ->
            assertTrue("Chat action width must be at least 44dp", action.width >= minimum)
            assertTrue("Chat action height must be at least 44dp", action.height >= minimum)
            assertTrue("Chat action must be clickable", action.isClickable)
            assertTrue("Chat action must be keyboard/TalkBack focusable", action.isFocusable)
        }
    }

    @Test
    fun chatComposerActionsMeetMinimumTouchTarget() {
        val expectedActions = setOf(
            "添加图片或拍摄学习内容",
            "语音听写：点按开始或结束录音，识别文字填入输入框",
            "启动语音聊天"
        )
        val actions = findViews {
            it.isShown && it.contentDescription?.toString() in expectedActions
        }
        assertEquals("All three primary composer actions must be present", 3, actions.size)

        val minimum = (44f * context.resources.displayMetrics.density).toInt()
        actions.forEach { action ->
            assertTrue("Composer action width must be at least 44dp: ${action.contentDescription}",
                action.width >= minimum)
            assertTrue("Composer action height must be at least 44dp: ${action.contentDescription}",
                action.height >= minimum)
            assertTrue("Composer action must be clickable: ${action.contentDescription}",
                action.isClickable)
            assertTrue("Composer action must be keyboard/TalkBack focusable: ${action.contentDescription}",
                action.isFocusable)
        }
    }

    @Test
    fun navigationAndSettingsControlsRespondAndPersistChanges() {
        clickText("工具")
        assertTrue(waitUntil { isVisibleText("模型与工具中心") })

        val speechLanguageButton = requireNotNull(findButton { it.startsWith("系统语音默认语言：") }) {
            "System speech-language setting must be present"
        }
        click(speechLanguageButton)
        assertTrue(waitUntil { !voicePrefs.getBoolean("italian_mode", true) })
        assertTrue(isVisibleText("系统语音默认语言：中文"))

        val learningModeButton = requireNotNull(findButton { it.startsWith("学习模式：") }) {
            "Learning-mode setting must be present"
        }
        click(learningModeButton)
        assertTrue(waitUntil { learningPrefs.getBoolean("enabled", false) })
        assertTrue(isVisibleText("学习模式：开启"))

        click(learningModeButton)
        assertTrue(waitUntil { !learningPrefs.getBoolean("enabled", true) })
        assertTrue(isVisibleText("学习模式：关闭"))

        // Relaunch the Activity to prove the visible controls reload persisted values.
        instrumentation.runOnMainSync { activity.finish() }
        instrumentation.waitForIdleSync()
        activity = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as MainActivity
        instrumentation.waitForIdleSync()
        assertTrue(waitUntil { isVisibleText("对话") })
        clickText("工具")
        assertTrue(waitUntil { isVisibleText("系统语音默认语言：中文") })
        assertTrue(isVisibleText("学习模式：关闭"))

        clickText("学习")
        assertTrue(waitUntil { isVisibleText("A1 — B2 分级词汇") })
        assertTrue(isVisibleText("循序渐进课程"))
        assertTrue(isVisibleText("今日到期复习"))
        assertTrue(isVisibleText("错词本"))

        // The vocabulary tile must open its real data-backed workspace, not a dead card.
        val vocabularyTile = findView {
            it.isClickable && it.contentDescription?.toString()
                ?.startsWith("A1 — B2 分级词汇。") == true
        }
        assertNotNull("Vocabulary tile must expose a working click target", vocabularyTile)
        click(vocabularyTile!!)
        assertTrue(waitUntil { isVisibleText("意大利语词汇库") })
    }

    @Test
    fun curriculumEntryOpensTheRealCourseMap() {
        clickText("学习")
        assertTrue(waitUntil { isVisibleText("循序渐进课程") })

        val curriculumTile = findView {
            it.isShown && it.isClickable && it.contentDescription?.toString()
                ?.startsWith("循序渐进课程。") == true
        }
        assertNotNull("Curriculum tile must expose a working click target", curriculumTile)
        click(curriculumTile!!)
        assertTrue(waitUntil { isVisibleText("A1 — B2 课程地图") })
    }

    @Test
    fun tappingUnlockedCourseOpensLessonWorkspaceDirectly() {
        clickText("学习")
        assertTrue(waitUntil { isVisibleText("循序渐进课程") })
        clickText("循序渐进课程")
        assertTrue(waitUntil { isVisibleText("A1 — B2 课程地图") })

        val firstLesson = ItalianCurriculum.lessons.first()
        val title = findView {
            it.isShown && it is TextView && it.text?.toString() == firstLesson.title
        }
        assertNotNull("First unlocked lesson must be visible in the curriculum map", title)
        val courseTile = title!!.parent as? View
        assertNotNull("Lesson title must belong to a clickable course tile", courseTile)
        assertTrue("Unlocked course tile must be clickable", courseTile!!.isClickable)
        click(courseTile)

        assertTrue(waitUntil { isVisibleText("本课学习目标") })
        assertTrue(isVisibleText("学习环节"))
        assertTrue(isVisibleText(firstLesson.title))
    }

    @Test
    fun modelManagementEntryOpensTheInventoryDialog() {
        clickText("工具")
        assertTrue(waitUntil { isVisibleText("模型与工具中心") })

        val managementButton = requireNotNull(
            findButton { it == "模型管理 · 查看空间 / 删除 / 重新下载" }
        ) { "Model-management entry must be visible" }
        click(managementButton)

        assertTrue(waitUntil {
            hasActiveWindowText("模型管理") &&
                hasActiveWindowText("本地聊天模型") &&
                hasActiveWindowText("离线中意语音识别模型")
        })
    }

    private fun hasActiveWindowText(value: String): Boolean {
        val root = instrumentation.uiAutomation.rootInActiveWindow ?: return false
        fun visit(node: android.view.accessibility.AccessibilityNodeInfo): Boolean {
            if (node.text?.toString() == value) return true
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                if (visit(child)) return true
            }
            return false
        }
        return visit(root)
    }

    private fun clickText(value: String) {
        val view = findText(value)
        assertNotNull("Expected visible text control: $value", view)
        click(view!!)
    }

    private fun click(view: View) {
        instrumentation.runOnMainSync { view.performClick() }
        instrumentation.waitForIdleSync()
    }

    private fun findButton(predicate: (String) -> Boolean): Button? {
        return findView { it is Button && predicate(it.text?.toString().orEmpty()) } as? Button
    }

    private fun findText(value: String): TextView? {
        return findView { it is TextView && it.text?.toString() == value } as? TextView
    }

    private fun isVisibleText(value: String): Boolean {
        return findView {
            it is TextView && it.text?.toString() == value && it.isShown
        } != null
    }

    private fun findViews(predicate: (View) -> Boolean): List<View> {
        val matches = mutableListOf<View>()
        val root = activity.window.decorView
        fun visit(view: View) {
            if (predicate(view)) matches += view
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) visit(view.getChildAt(index))
            }
        }
        visit(root)
        return matches
    }

    private fun findView(predicate: (View) -> Boolean): View? {
        val root = activity.window.decorView
        fun visit(view: View): View? {
            if (predicate(view)) return view
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) {
                    visit(view.getChildAt(index))?.let { return it }
                }
            }
            return null
        }
        return visit(root)
    }

    private fun waitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean): Boolean {
        val deadline = android.os.SystemClock.uptimeMillis() + timeoutMs
        while (android.os.SystemClock.uptimeMillis() < deadline) {
            instrumentation.waitForIdleSync()
            if (condition()) return true
            android.os.SystemClock.sleep(50L)
        }
        return condition()
    }
}
