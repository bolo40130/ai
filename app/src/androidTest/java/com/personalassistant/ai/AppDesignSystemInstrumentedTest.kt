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
            assertTrue(
                "Light secondary text must meet WCAG AA on the canvas",
                contrastRatio(AppDesignSystem.Colors.textSecondary, AppDesignSystem.Colors.canvas) >= 4.5
            )
            assertTrue(
                "Light muted text must meet WCAG AA on cards",
                contrastRatio(AppDesignSystem.Colors.textMuted, AppDesignSystem.Colors.surface) >= 4.5
            )
            assertTrue(
                "Light accent text must meet WCAG AA on cards",
                contrastRatio(AppDesignSystem.Colors.accentStrong, AppDesignSystem.Colors.surface) >= 4.5
            )
            assertTrue(
                "Light standard accent must meet WCAG AA on selected cards",
                contrastRatio(AppDesignSystem.Colors.accent, AppDesignSystem.Colors.surfaceSelected) >= 4.5
            )
            assertTrue(
                "Light hero secondary text must remain readable across the gradient",
                contrastRatio(AppDesignSystem.Colors.heroTextSecondary, AppDesignSystem.Colors.heroStart) >= 4.5 &&
                    contrastRatio(AppDesignSystem.Colors.heroTextSecondary, AppDesignSystem.Colors.heroEnd) >= 4.5
            )
            assertTrue(
                "Light hero primary text must remain readable across the gradient",
                contrastRatio(AppDesignSystem.Colors.heroTextPrimary, AppDesignSystem.Colors.heroStart) >= 4.5 &&
                    contrastRatio(AppDesignSystem.Colors.heroTextPrimary, AppDesignSystem.Colors.heroEnd) >= 4.5
            )

            preferences.edit().putString("theme_mode", "dark").commit()
            assertTrue(AppDesignSystem.resolveTheme(context))
            assertEquals(0xFF0D1117.toInt(), AppDesignSystem.Colors.canvas)
            assertEquals(0xFF151B23.toInt(), AppDesignSystem.Colors.surface)
            assertEquals(0xFFF2F5F8.toInt(), AppDesignSystem.Colors.textPrimary)
            assertTrue(
                "Dark secondary text must meet WCAG AA on cards",
                contrastRatio(AppDesignSystem.Colors.textSecondary, AppDesignSystem.Colors.surface) >= 4.5
            )
            assertTrue(
                "Dark accent must meet WCAG AA on selected cards",
                contrastRatio(AppDesignSystem.Colors.accent, AppDesignSystem.Colors.surfaceSelected) >= 4.5
            )
            assertTrue(
                "Dark muted text must meet WCAG AA on cards",
                contrastRatio(AppDesignSystem.Colors.textMuted, AppDesignSystem.Colors.surface) >= 4.5
            )
            assertTrue(
                "Dark hero secondary text must remain readable across the gradient",
                contrastRatio(AppDesignSystem.Colors.heroTextSecondary, AppDesignSystem.Colors.heroStart) >= 4.5 &&
                    contrastRatio(AppDesignSystem.Colors.heroTextSecondary, AppDesignSystem.Colors.heroEnd) >= 4.5
            )
            assertTrue(
                "Dark hero primary text must remain readable across the gradient",
                contrastRatio(AppDesignSystem.Colors.heroTextPrimary, AppDesignSystem.Colors.heroStart) >= 4.5 &&
                    contrastRatio(AppDesignSystem.Colors.heroTextPrimary, AppDesignSystem.Colors.heroEnd) >= 4.5
            )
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

    private fun contrastRatio(foreground: Int, background: Int): Double {
        fun channel(value: Int): Double {
            val normalized = value / 255.0
            return if (normalized <= 0.04045) normalized / 12.92
            else Math.pow((normalized + 0.055) / 1.055, 2.4)
        }
        fun luminance(color: Int): Double =
            0.2126 * channel(android.graphics.Color.red(color)) +
                0.7152 * channel(android.graphics.Color.green(color)) +
                0.0722 * channel(android.graphics.Color.blue(color))

        val first = luminance(foreground)
        val second = luminance(background)
        val lighter = maxOf(first, second)
        val darker = minOf(first, second)
        return (lighter + 0.05) / (darker + 0.05)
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
            assertTrue(
                "Primary tool-button fill must support readable white text",
                contrastRatio(android.graphics.Color.WHITE, AppDesignSystem.Colors.accentStrong) >= 4.5
            )
            assertTrue(button.isEnabled)
            button.performClick()
            assertTrue(clicked.get())
        }
    }
}
