package com.personalassistant.ai

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.Button

/**
 * Shared visual tokens for the native app UI.
 * Shared semantic palette: pale-blue editorial Light surfaces and a deliberately designed Dark palette.
 * Keep spacing, radii, and surfaces consistent across chat, learning, and tools.
 */
internal object AppDesignSystem {
    @Volatile
    var isDark: Boolean = false
        private set

    /** Resolve the persisted Light / Dark / Follow system choice before building views. */
    fun resolveTheme(context: Context): Boolean {
        val mode = context.getSharedPreferences("appearance_settings", Context.MODE_PRIVATE)
            .getString("theme_mode", "light") ?: "light"
        val followsDarkSystem = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        isDark = when (mode) {
            "dark" -> true
            "system" -> followsDarkSystem
            else -> false
        }
        return isDark
    }

    object Colors {
        val canvas get() = if (isDark) 0xFF0D1117.toInt() else 0xFFF4F8FC.toInt()
        val surface get() = if (isDark) 0xFF151B23.toInt() else 0xFFFFFFFF.toInt()
        val surfaceSoft get() = if (isDark) 0xFF111821.toInt() else 0xFFF9FBFE.toInt()
        val surfaceMuted get() = if (isDark) 0xFF1C2632.toInt() else 0xFFEEF5FC.toInt()
        val surfaceSelected get() = if (isDark) 0xFF20344B.toInt() else 0xFFE2EFFB.toInt()
        val border get() = if (isDark) 0xFF2C3948.toInt() else 0xFFDFE9F3.toInt()
        val textPrimary get() = if (isDark) 0xFFF2F5F8.toInt() else 0xFF26394D.toInt()
        val textSecondary get() = if (isDark) 0xFFA6B4C3.toInt() else 0xFF59697A.toInt()
        val accent get() = if (isDark) 0xFF79B4F1.toInt() else 0xFF5B91C9.toInt()
        val accentStrong get() = if (isDark) 0xFF8BC2FF.toInt() else 0xFF3670AA.toInt()
        val chatSendBlue get() = 0xFF4D8FE8.toInt()
        val accentSoft get() = if (isDark) 0xFF1D3045.toInt() else 0xFFEAF3FC.toInt()
        val progressTrack get() = if (isDark) 0x6679B4F1.toInt() else 0x668EBBE6.toInt()
        val danger get() = if (isDark) 0xFFFF8A80.toInt() else 0xFF9B3D36.toInt()
        val success get() = if (isDark) 0xFF72D6A3.toInt() else 0xFF18794E.toInt()
        val warning get() = if (isDark) 0xFFFFCC80.toInt() else 0xFFB45309.toInt()
        val caution get() = if (isDark) 0xFFFFD166.toInt() else 0xFF9A6700.toInt()
        val statusDanger get() = if (isDark) 0xFFFF6B6B.toInt() else 0xFFB42318.toInt()
        val warningSoft get() = if (isDark) 0xFF3D2F18.toInt() else 0xFFFFF1D6.toInt()
        val dangerSoft get() = if (isDark) 0xFF3B2424.toInt() else 0xFFFCEBE8.toInt()
        val dangerBorder get() = if (isDark) 0xFF5A3636.toInt() else 0xFFF0D7D1.toInt()
        val stopSoft get() = if (isDark) 0xFF1C2632.toInt() else 0xFFF0F5FA.toInt()
        val stopBorder get() = if (isDark) 0xFF344355.toInt() else 0xFFE0EAF3.toInt()
        val textMuted get() = if (isDark) 0xFF8291A3.toInt() else 0xFF5F7184.toInt()
        val heroTextPrimary get() = if (isDark) 0xFFF2F5F8.toInt() else 0xFF0A2238.toInt()
        val heroTextSecondary get() = if (isDark) 0xFFA6B4C3.toInt() else 0xFF0B243B.toInt()
        val heroStart get() = if (isDark) 0xFF18334D.toInt() else 0xFF5E91C5.toInt()
        val heroEnd get() = if (isDark) 0xFF1D4264.toInt() else 0xFF7BAEDB.toInt()
    }

    object Spacing {
        const val xxs = 4
        const val xs = 8
        const val sm = 12
        const val md = 16
        const val lg = 20
        const val xl = 24
    }

    object Typography {
        const val captionSp = 11f
        const val bodySmallSp = 13f
        const val bodySp = 14f
        const val sectionTitleSp = 17f
        const val pageTitleSp = 23f
    }

    object Radius {
        const val controlDp = 16
        const val cardDp = 21
        const val heroDp = 25
        const val composerDp = 28
        const val pillDp = 999
    }

    fun roundedSurface(
        context: Context,
        radiusDp: Int,
        color: Int,
        strokeColor: Int? = null,
        strokeWidthDp: Int = 1
    ): GradientDrawable {
        val density = context.resources.displayMetrics.density
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusDp * density
            strokeColor?.let { setStroke((strokeWidthDp * density).toInt().coerceAtLeast(1), it) }
        }
    }

    fun heroSurface(context: Context, radiusDp: Int = Radius.heroDp): GradientDrawable {
        val density = context.resources.displayMetrics.density
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Colors.heroStart, Colors.heroEnd)
        ).apply { cornerRadius = radiusDp * density }
    }

    /**
     * Applies the shared, soft action-button treatment to the tools screen.
     * Callers retain click listeners, accessibility labels and enabled state.
     */
    fun styleToolButton(
        context: Context,
        button: Button,
        primary: Boolean = false,
        destructive: Boolean = false
    ) {
        val density = context.resources.displayMetrics.density
        val backgroundColor = when {
            destructive -> Colors.dangerSoft
            primary -> Colors.accentStrong
            else -> Colors.surfaceSoft
        }
        val strokeColor = when {
            destructive -> Colors.dangerBorder
            primary -> null
            else -> Colors.border
        }
        button.isAllCaps = false
        button.textSize = Typography.bodySp
        button.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        button.minimumHeight = (44 * density).toInt()
        button.setPadding(
            (Spacing.md * density).toInt(),
            (Spacing.xs * density).toInt(),
            (Spacing.md * density).toInt(),
            (Spacing.xs * density).toInt()
        )
        button.background = roundedSurface(
            context,
            Radius.controlDp,
            backgroundColor,
            strokeColor
        )
        // Native state-list animators can add a soft shadow/halo to flat controls.
        // Keep the approved crisp surface treatment consistent across screens.
        button.stateListAnimator = null
        button.elevation = 0f
        button.backgroundTintList = null
        button.setTextColor(
            when {
                destructive -> Colors.danger
                primary -> Colors.surface
                else -> Colors.textPrimary
            }
        )
    }
}
