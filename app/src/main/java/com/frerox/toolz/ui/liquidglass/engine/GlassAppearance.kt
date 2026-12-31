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
)

private val SizedAnchors = listOf(
    Triple(32.dp, 6.dp, 2.5.dp),
    Triple(40.dp, 8.dp, 3.dp),
    Triple(56.dp, 12.dp, 4.dp),
    Triple(96.dp, 20.dp, 6.dp),
)

/**
 * Scales bevel and extrusion proportionally for glass [height] tall so every
 * component's edge occupies the same share of its shape.
 */
fun GlassAppearance.sizedFor(height: Dp): GlassAppearance {
    val anchors = SizedAnchors
    val (lo, hi) = when {
        height <= anchors.first().first -> return copy(bevelWidth = anchors.first().second, extrusion = anchors.first().third)
        height >= anchors.last().first -> anchors[anchors.size - 2] to anchors.last()
        else -> anchors.zipWithNext().first { (a, b) -> height <= b.first }
    }
    val t = (height - lo.first) / (hi.first - lo.first)
    return copy(
        bevelWidth = lerp(lo.second, hi.second, t),
        extrusion = lerp(lo.third, hi.third, t),
    )
}

/**
 * Bridges Toolz's persisted [LiquidGlassConfig] sliders to [GlassAppearance]
 * without requiring a DataStore schema migration.
 */
fun LiquidGlassConfig.toGlassAppearance(
    base: GlassAppearance = GlassAppearance(),
    lightAngleDeg: Float = 45f,
): GlassAppearance {
    val scale = (refractionDp / LiquidGlassDefaults.REFRACTION_DP).coerceIn(0.25f, 2.25f)
    return base.copy(
        strength = (base.strength * scale).coerceIn(20f, 180f),
        aberration = (base.aberration * scale).coerceIn(0f, 48f),
        blurRadius = blurRadiusDp.coerceIn(0f, LiquidGlassDefaults.BLUR_MAX_DP).dp,
        lightAngleDeg = lightAngleDeg,
    )
}
