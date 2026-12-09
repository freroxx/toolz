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
 * Customization parameters for Liquid Glass mode (controlled by user sliders).
 */
@Immutable
data class LiquidGlassConfig(
    val blurRadiusDp: Float = 8f,
    val tintAlpha: Float = 0.25f,
    val refractionDp: Float = 24f,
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
