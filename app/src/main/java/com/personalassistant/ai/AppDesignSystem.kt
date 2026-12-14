package com.personalassistant.ai

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.Button

/**
 * Shared visual tokens for the native app UI.
 * 1.1.1 confirmed brand direction: pale blue, white surfaces and blue-grey text.
 * Keep spacing, radii, and surfaces consistent across chat, learning, and tools.
 */
internal object AppDesignSystem {
    object Colors {
        val canvas = 0xFFF4F8FC.toInt()
        val surface = 0xFFFFFFFF.toInt()
        val surfaceSoft = 0xFFF9FBFE.toInt()
        val surfaceMuted = 0xFFEEF5FC.toInt()
        val surfaceSelected = 0xFFE2EFFB.toInt()
        val border = 0xFFDFE9F3.toInt()
        val textPrimary = 0xFF26394D.toInt()
        val textSecondary = 0xFF718397.toInt()
        val accent = 0xFF5B91C9.toInt()
        val accentStrong = 0xFF3F7DBB.toInt()
        val chatSendBlue = 0xFF4D8FE8.toInt()
        val accentSoft = 0xFFEAF3FC.toInt()
        val progressTrack = 0x668EBBE6.toInt()
        val danger = 0xFF9B3D36.toInt()
        val success = 0xFF18794E.toInt()
        val warning = 0xFFB45309.toInt()
        val caution = 0xFF9A6700.toInt()
        val statusDanger = 0xFFB42318.toInt()
        val warningSoft = 0xFFFFF1D6.toInt()
        val dangerSoft = 0xFFFCEBE8.toInt()
        val dangerBorder = 0xFFF0D7D1.toInt()
        val stopSoft = 0xFFF0F5FA.toInt()
        val stopBorder = 0xFFE0EAF3.toInt()
        val textMuted = 0xFF8799AD.toInt()
        val heroStart = 0xFF5E91C5.toInt()
        val heroEnd = 0xFF7BAEDB.toInt()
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
            primary -> Colors.accent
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
