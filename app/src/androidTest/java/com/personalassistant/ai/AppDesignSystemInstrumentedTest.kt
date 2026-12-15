package com.personalassistant.ai

import android.content.Context
import android.widget.Button
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(AndroidJUnit4::class)
class AppDesignSystemInstrumentedTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private lateinit var context: Context
    private lateinit var preferences: android.content.SharedPreferences
    private var originalMode: String? = null
    private var hadOriginalMode = false

    @Before
    fun captureAppearancePreference() {
        context = instrumentation.targetContext
        preferences = context.getSharedPreferences("appearance_settings", Context.MODE_PRIVATE)
        hadOriginalMode = preferences.contains("theme_mode")
        originalMode = preferences.getString("theme_mode", null)
    }

    @After
    fun restoreAppearancePreference() {
        if (hadOriginalMode) {
            preferences.edit().putString("theme_mode", originalMode).commit()
        } else {
            preferences.edit().remove("theme_mode").commit()
        }
        instrumentation.runOnMainSync { AppDesignSystem.resolveTheme(context) }
    }

    @Test
    fun lightAndDarkSelectionsResolveTheirOwnSemanticPalettes() {
        instrumentation.runOnMainSync {
            preferences.edit().putString("theme_mode", "light").commit()
            assertFalse(AppDesignSystem.resolveTheme(context))
            assertEquals(0xFFF4F8FC.toInt(), AppDesignSystem.Colors.canvas)
            assertEquals(0xFFFFFFFF.toInt(), AppDesignSystem.Colors.surface)

            preferences.edit().putString("theme_mode", "dark").commit()
            assertTrue(AppDesignSystem.resolveTheme(context))
            assertEquals(0xFF0D1117.toInt(), AppDesignSystem.Colors.canvas)
            assertEquals(0xFF151B23.toInt(), AppDesignSystem.Colors.surface)
            assertEquals(0xFFF2F5F8.toInt(), AppDesignSystem.Colors.textPrimary)
        }
    }

    @Test
    fun followSystemUsesTheCurrentAndroidNightConfiguration() {
        instrumentation.runOnMainSync {
            preferences.edit().putString("theme_mode", "system").commit()
            val systemIsDark = (context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES

            assertEquals(systemIsDark, AppDesignSystem.resolveTheme(context))
            assertEquals(systemIsDark, AppDesignSystem.isDark)
        }
    }

    @Test
    fun sharedToolButtonStyleKeepsItsActionAndMinimumTouchTarget() {
        val clicked = AtomicBoolean(false)
        instrumentation.runOnMainSync {
            val button = Button(context).apply {
                text = "测试操作"
                setOnClickListener { clicked.set(true) }
            }
            AppDesignSystem.styleToolButton(context, button, primary = true)

            assertFalse(button.isAllCaps)
            assertTrue(button.minimumHeight >=
                (44 * context.resources.displayMetrics.density).toInt())
            assertEquals(0f, button.elevation)
            assertTrue(button.isEnabled)
            button.performClick()
            assertTrue(clicked.get())
        }
    }
}
