/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.engine

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.frerox.toolz.ui.liquidglass.LiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.LiquidGlassDefaults

/**
 * Tunable glass surface parameters: bevel width, extrusion height, refraction
 * strength, chromatic aberration (px at full refraction), backdrop blur radius,
 * and static specular light angle in degrees.
 */
@Immutable
data class GlassAppearance(
    val bevelWidth: Dp = 20.dp,
    val extrusion: Dp = 6.dp,
    val strength: Float = 100f,
    val aberration: Float = 32f,
    val blurRadius: Dp = 2.dp,
    val lightAngleDeg: Float = 45f,
    val rimStrength: Float = 1f,
)

private data class SizedAnchor(
    val height: Dp,
    val bevel: Dp,
    val extrusion: Dp,
    val strengthScale: Float,
    val aberrationScale: Float,
)

private val SizedAnchors = listOf(
    SizedAnchor(24.dp, 5.dp, 2.0.dp, 0.34f, 0.25f),
    SizedAnchor(32.dp, 6.dp, 2.5.dp, 0.45f, 0.35f),
    SizedAnchor(40.dp, 8.dp, 3.0.dp, 0.58f, 0.45f),
    SizedAnchor(56.dp, 12.dp, 4.0.dp, 0.80f, 0.65f),
    SizedAnchor(96.dp, 20.dp, 6.0.dp, 1.00f, 1.00f),
)

/**
 * Scales bevel, extrusion, refraction strength, and chromatic aberration
 * proportionally for glass [height] tall so small pills and thumbs stay crisp
 * optical lenses instead of over-warped rainbow blobs.
 */
fun GlassAppearance.sizedFor(height: Dp): GlassAppearance {
    val anchors = SizedAnchors
    val (lo, hi) = when {
        height <= anchors.first().height -> {
            val a = anchors.first()
            return copy(
                bevelWidth = a.bevel,
                extrusion = a.extrusion,
                strength = strength * a.strengthScale,
                aberration = aberration * a.aberrationScale,
            )
        }
        height >= anchors.last().height -> {
            val a = anchors.last()
            return copy(
                bevelWidth = a.bevel,
                extrusion = a.extrusion,
            )
        }
        else -> anchors.zipWithNext().first { (_, b) -> height <= b.height }
    }
    val t = ((height - lo.height) / (hi.height - lo.height)).coerceIn(0f, 1f)
    return copy(
        bevelWidth = lerp(lo.bevel, hi.bevel, t),
        extrusion = lerp(lo.extrusion, hi.extrusion, t),
        strength = strength * (lo.strengthScale + (hi.strengthScale - lo.strengthScale) * t),
        aberration = aberration * (lo.aberrationScale + (hi.aberrationScale - lo.aberrationScale) * t),
    )
}

/**
 * Bridges Toolz's persisted [LiquidGlassConfig] sliders to [GlassAppearance]
 * without requiring a DataStore schema migration. Maps Toolz's 6dp default blur
 * to MaterialGlass's crisp ~2.4dp optical sweet spot while keeping the slider
 * responsive across its full 0..20dp range.
 */
fun LiquidGlassConfig.toGlassAppearance(
    base: GlassAppearance = GlassAppearance(),
    lightAngleDeg: Float = 45f,
): GlassAppearance {
    val scale = (refractionDp / LiquidGlassDefaults.REFRACTION_DP).coerceIn(0.25f, 2.25f)
    val opticalBlur = (blurRadiusDp * 0.40f).coerceIn(0f, 8f)
    return base.copy(
        strength = (base.strength * scale).coerceIn(18f, 160f),
        aberration = (base.aberration * scale).coerceIn(0f, 40f),
        blurRadius = opticalBlur.dp,
        lightAngleDeg = lightAngleDeg,
    )
}
