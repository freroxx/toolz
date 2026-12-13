/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Uses backdrop library © Kyant, Apache License 2.0
 * https://github.com/Kyant0/AndroidLiquidGlass
 */

package com.frerox.toolz.ui.liquidglass

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.kyant.backdrop.Backdrop

/**
 * Canonical Liquid Glass defaults and slider ranges. Single source of truth:
 * settings storage, scene roots, the settings card sliders and the reset
 * action all reference these so a default can never drift between layers.
 *
 * The defaults sit well below the old ones (blur 8, refraction 24): a 6dp
 * blur with a 16dp lens reads as the same glass shelf over Toolz's mostly
 * flat surfaces, keeps button/card text calm instead of wobbling it at the
 * refraction band, and costs less per frame on every glass surface.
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
 * Specular highlight gravity angle. Deliberately static (135°, top-lit):
 * a live accelerometer angle recomposes every glass surface at sensor rate
 * for no visible benefit, so no sensor is registered anywhere.
 */
val LocalLiquidGlassGravityAngle = compositionLocalOf { 135f }

/**
 * True when the user has disabled animations system-wide
 * (`Settings.Global.ANIMATOR_DURATION_SCALE == 0`, the "Remove animations"
 * accessibility setting). Glass motion must collapse to instant/static in
 * that case. Read once per composition entry (cached per context); the
 * activation overlay re-reads it on every show.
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
 * Read by every Expressive component to decide between glass and normal rendering.
 */
val LocalLiquidGlassEnabled = staticCompositionLocalOf { false }

/**
 * The shared [Backdrop] provided by [LiquidGlassSceneRoot].
 * Glass components read this to access the blurred content behind them.
 * Null outside a scene root (safe — components check [LocalLiquidGlassEnabled] first).
 */
val LocalLiquidGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Root composable that activates the Liquid Glass scene.
 *
 * Place this around any screen/surface that has a rendered background
 * (wallpaper, gradient, etc.). It provides the [Backdrop] context that
 * makes blur/refraction/lens effects work for every child component.
 *
 * When [enabled] is false the children render with their normal styles.
 */
@Composable
fun LiquidGlassSceneRoot(
    enabled: Boolean,
    backdrop: Backdrop,
    config: LiquidGlassConfig = LocalLiquidGlassConfig.current,
    content: @Composable () -> Unit,
) {
    // Static 135f angle: zero sensor cost, no per-frame recompositions.
    val gravityAngle = 135f
    CompositionLocalProvider(
        LocalLiquidGlassEnabled provides enabled,
        LocalLiquidGlassBackdrop provides if (enabled) backdrop else null,
        LocalLiquidGlassConfig provides config,
        LocalLiquidGlassGravityAngle provides gravityAngle,
        content = content,
    )
}
