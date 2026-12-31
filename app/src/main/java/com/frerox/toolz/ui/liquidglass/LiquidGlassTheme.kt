/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Uses MaterialGlass engine (MIT License, © 2026 Rikin Marfatia)
 * https://github.com/Rahkeen/MaterialGlass
 */

package com.frerox.toolz.ui.liquidglass

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.frerox.toolz.ui.liquidglass.engine.BackgroundGlassSource
import com.frerox.toolz.ui.liquidglass.engine.GlassAppearance
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.liquidglass.engine.LocalBackgroundGlassSource
import com.frerox.toolz.ui.liquidglass.engine.LocalGlassScope
import com.frerox.toolz.ui.liquidglass.engine.toGlassAppearance
import com.frerox.toolz.ui.theme.LocalPerformanceMode

/**
 * Canonical Liquid Glass defaults and slider ranges. Single source of truth:
 * settings storage, scene roots, the settings card sliders and the reset
 * action all reference these so a default can never drift between layers.
 */
object LiquidGlassDefaults {
    const val BLUR_DP = 6f
    const val TINT_ALPHA = 0.32f
    const val REFRACTION_DP = 16f

    const val BLUR_MIN_DP = 0f
    const val BLUR_MAX_DP = 20f
    const val TINT_MIN = 0.05f
    const val TINT_MAX = 0.80f
    const val REFRACTION_MIN_DP = 4f
    const val REFRACTION_MAX_DP = 36f
}

/**
 * Customization parameters for Liquid Glass mode (controlled by user sliders).
 */
@Immutable
data class LiquidGlassConfig(
    val blurRadiusDp: Float = LiquidGlassDefaults.BLUR_DP,
    val tintAlpha: Float = LiquidGlassDefaults.TINT_ALPHA,
    val refractionDp: Float = LiquidGlassDefaults.REFRACTION_DP,
    val performanceMode: Boolean = false,
)

val LocalLiquidGlassConfig = compositionLocalOf { LiquidGlassConfig() }

/**
 * Specular highlight light angle in degrees. Deliberately static (zero sensor cost).
 */
val LocalLiquidGlassGravityAngle = compositionLocalOf { 45f }

/**
 * True when the user has disabled animations system-wide
 * (`Settings.Global.ANIMATOR_DURATION_SCALE == 0`).
 */
@Composable
fun rememberReducedMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * Whether Liquid Glass mode is active.
 */
val LocalLiquidGlassEnabled = staticCompositionLocalOf { false }

/**
 * Active MaterialGlass [GlassScope] exposed under the existing
 * [LocalLiquidGlassBackdrop] name for seamless compatibility across screens.
 * Null when Liquid Glass is disabled, in performance mode, or outside a scene root.
 */
val LocalLiquidGlassBackdrop = LocalGlassScope

/**
 * Root composable that activates the MaterialGlass scene.
 *
 * When [enabled] is false or performance mode is active, children render
 * directly with zero capture/shader overhead.
 */
@Composable
fun LiquidGlassSceneRoot(
    enabled: Boolean,
    config: LiquidGlassConfig = LocalLiquidGlassConfig.current,
    modifier: Modifier = Modifier,
    appearance: GlassAppearance = config.toGlassAppearance(),
    backgroundSource: BackgroundGlassSource? = null,
    content: @Composable () -> Unit,
) {
    val effectiveEnabled = enabled && !config.performanceMode && !LocalPerformanceMode.current
    val gravityAngle = 135f

    if (!effectiveEnabled) {
        CompositionLocalProvider(
            LocalLiquidGlassEnabled provides enabled,
            LocalLiquidGlassConfig provides config,
            LocalLiquidGlassGravityAngle provides gravityAngle,
            LocalGlassScope provides null,
            LocalBackgroundGlassSource provides null,
            content = content,
        )
        return
    }

    CompositionLocalProvider(
        LocalLiquidGlassEnabled provides true,
        LocalLiquidGlassConfig provides config,
        LocalLiquidGlassGravityAngle provides gravityAngle,
        LocalBackgroundGlassSource provides backgroundSource,
    ) {
        GlassScope(
            modifier = modifier,
            appearance = appearance,
        ) {
            content()
        }
    }
}
