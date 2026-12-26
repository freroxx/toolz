/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.ui.screens.media.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.screens.media.rememberDynamicColors
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

enum class VisualizerStyle(val wire: String, val label: String) {
    RADIAL_BARS("RADIAL_BARS", "Radial Bars"),
    MIRROR_BARS("MIRROR_BARS", "Mirror Bars");

    companion object {
        fun fromWire(value: String?): VisualizerStyle =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: RADIAL_BARS
    }
}

enum class VisualizerSmoothing(
    val wire: String,
    val label: String,
    val attackTau: Float,
    val releaseTau: Float,
    val springK: Float,
    val springD: Float
) {
    SNAPPY("SNAPPY", "Snappy", 0.020f, 0.14f, 140f, 22f),
    BALANCED("BALANCED", "Balanced", 0.038f, 0.22f, 95f, 19f),
    SMOOTH("SMOOTH", "Smooth", 0.065f, 0.34f, 65f, 16f);

    companion object {
        fun fromWire(value: String?): VisualizerSmoothing =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: BALANCED
    }
}

private const val V_BARS = 32

/**
 * Clean, restrained audio visualizer supporting Radial Bars (wraps album art)
 * and Mirror Bars (horizontal bar strip placed cleanly below album art).
 */
@Composable
fun AudioVisualizerView(
    bandsProvider: () -> FloatArray,
    bassEnergyProvider: () -> Float,
    frameVersionProvider: () -> Int,
    isPlaying: Boolean,
    style: VisualizerStyle,
    smoothing: VisualizerSmoothing,
    thumbnailUri: String?,
    rotation: Float = 0f,
    artShape: String = "CIRCLE",
    modifier: Modifier = Modifier
) {
    val dynamicColors = rememberDynamicColors(thumbnailUri, LocalIsDarkTheme.current)
    val primary = dynamicColors.primary
    val secondary = dynamicColors.secondary
    val tertiary = lerp(primary, secondary, 0.5f)
    val reducedEffects = LocalPerformanceMode.current

    val displayed = remember { FloatArray(V_BARS) }
    val velocity = remember { FloatArray(V_BARS) }
    val blended = remember { FloatArray(V_BARS) }
    var drawTick by remember { mutableIntStateOf(0) }
    var bassScale by remember { mutableFloatStateOf(1f) }
    var idlePhase by remember { mutableFloatStateOf(0f) }

    val livePlaying by rememberUpdatedState(isPlaying)
    val liveSmoothing by rememberUpdatedState(smoothing)
    val liveBandsProvider by rememberUpdatedState(bandsProvider)
    val liveBassProvider by rememberUpdatedState(bassEnergyProvider)
    val liveFrameVersion by rememberUpdatedState(frameVersionProvider)

    LaunchedEffect(Unit) {
        var lastNanos = withFrameNanos { it }
        while (isActive) {
            val now = withFrameNanos { it }
            val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = now

            val playing = livePlaying
            val sm = liveSmoothing
            val src = liveBandsProvider()
            @Suppress("UNUSED_VARIABLE") val curVer = liveFrameVersion()
            val bass = liveBassProvider().coerceIn(0f, 1f)

            if (playing && src.isNotEmpty()) {
                val n = minOf(src.size, V_BARS)
                for (i in 0 until V_BARS) {
                    val idx = i % n
                    val prev = src[(idx - 1 + n) % n]
                    val next = src[(idx + 1) % n]
                    blended[i] = (src[idx] * 0.72f + (prev + next) * 0.14f).coerceIn(0f, 1f)
                }

                val attack = 1f - exp(-dt / sm.attackTau)
                val release = 1f - exp(-dt / sm.releaseTau)
                for (i in 0 until V_BARS) {
                    val target = sqrt(blended[i])
                    val d = target - displayed[i]
                    val k = if (d > 0f) sm.springK * 1.15f else sm.springK
                    velocity[i] += (d * k - velocity[i] * sm.springD) * dt
                    val nextVal = (displayed[i] + velocity[i] * dt).coerceIn(0f, 1f)
                    val blendRate = if (target > nextVal) attack else release
                    displayed[i] = nextVal + (target - nextVal) * (blendRate * 0.35f)
                }
                val targetScale = if (style == VisualizerStyle.RADIAL_BARS) 1f + bass * 0.036f else 1f
                bassScale += (targetScale - bassScale) * (1f - exp(-dt / 0.08f))
            } else {
                // Settle calmly to minimal resting bars.
                idlePhase = (idlePhase + dt * (2f * PI.toFloat() / 8f)) % (2f * PI.toFloat())
                val settleRate = 1f - exp(-dt / 0.35f)
                for (i in 0 until V_BARS) {
                    val phase = (i.toFloat() / V_BARS) * 2f * PI.toFloat()
                    val idle = (sin(idlePhase - phase) * 0.5f + 0.5f) * 0.045f
                    displayed[i] += (idle - displayed[i]) * settleRate
                    velocity[i] = 0f
                }
                bassScale += (1f - bassScale) * (1f - exp(-dt / 0.25f))
            }

            drawTick++
        }
    }

    val barDirs = remember {
        FloatArray(V_BARS * 2).also { arr ->
            val step = (2.0 * PI / V_BARS)
            for (i in 0 until V_BARS) {
                val a = -PI / 2.0 + i * step
                arr[i * 2] = cos(a).toFloat()
                arr[i * 2 + 1] = sin(a).toFloat()
            }
        }
    }
    val mainPath = remember { Path() }
    val scratchPath = remember { Path() }
    val scratchMatrix = remember { Matrix() }
    val sweepBrush = remember(primary, secondary, tertiary) {
        Brush.sweepGradient(listOf(primary, tertiary, secondary, tertiary, primary))
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .semantics { invisibleToUser() }
            .graphicsLayer {
                scaleX = bassScale
                scaleY = bassScale
                rotationZ = if (style == VisualizerStyle.MIRROR_BARS || reducedEffects) 0f else rotation * 0.10f
            }
    ) {
        @Suppress("UNUSED_EXPRESSION") drawTick
        val center = Offset(size.width / 2f, size.height / 2f)

        when (style) {
            VisualizerStyle.RADIAL_BARS -> {
                val baseHalf = size.minDimension / 2.18f
                val cornerFrac = when (artShape) {
                    "CIRCLE" -> 1.0f
                    "SQUIRCLE" -> 0.48f
                    else -> 0.18f
                }
                val minLen = 3.dp.toPx()
                val maxLen = (size.minDimension * 0.13f).coerceAtLeast(20.dp.toPx())
                val minW = 2.5.dp.toPx()
                val maxW = (size.minDimension * 0.018f).coerceIn(3.5.dp.toPx(), 6.dp.toPx())
                val corner = CornerRadius(maxW / 2f, maxW / 2f)
                val artCornerPx = baseHalf * cornerFrac
                mainPath.reset()

                for (i in 0 until V_BARS) {
                    val amp = displayed[i].coerceIn(0f, 1f)
                    val len = minLen + (maxLen - minLen) * amp
                    val width = minW + (maxW - minW) * amp
                    val dx = barDirs[i * 2]
                    val dy = barDirs[i * 2 + 1]
                    // Project bar base onto the matching rounded-rect / circle perimeter
                    // so square and squircle art never clip over circular bars.
                    val perimeterR = rayToRoundedRectDistance(dx, dy, baseHalf, baseHalf, artCornerPx)
                    val midR = perimeterR + 4.dp.toPx() + len / 2f
                    val midX = center.x + dx * midR
                    val midY = center.y + dy * midR
                    val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

                    val rect = Rect(midX - len / 2f, midY - width / 2f, midX + len / 2f, midY + width / 2f)
                    scratchMatrix.reset()
                    scratchMatrix.translate(midX, midY, 0f)
                    scratchMatrix.rotateZ(deg)
                    scratchMatrix.translate(-midX, -midY, 0f)

                    scratchPath.reset()
                    scratchPath.addRoundRect(RoundRect(rect, corner))
                    scratchPath.transform(scratchMatrix)
                    mainPath.addPath(scratchPath)
                }
                drawPath(mainPath, brush = sweepBrush, alpha = if (isPlaying) 0.90f else 0.32f)
                if (artShape == "CIRCLE") {
                    drawCircle(
                        color = primary.copy(alpha = 0.18f),
                        radius = baseHalf,
                        center = center,
                        style = Stroke(1.dp.toPx())
                    )
                } else {
                    drawRoundRect(
                        color = primary.copy(alpha = 0.18f),
                        topLeft = Offset(center.x - baseHalf, center.y - baseHalf),
                        size = Size(baseHalf * 2f, baseHalf * 2f),
                        cornerRadius = CornerRadius(artCornerPx, artCornerPx),
                        style = Stroke(1.dp.toPx())
                    )
                }
            }

            VisualizerStyle.MIRROR_BARS -> {
                val barCount = 28
                val usableW = size.width * 0.92f
                val startX = (size.width - usableW) / 2f
                val stepX = usableW / barCount
                val barW = (stepX * 0.56f).coerceIn(2.5.dp.toPx(), 6.dp.toPx())
                val maxHalfH = (size.height * 0.44f).coerceAtLeast(4.dp.toPx())
                val corner = CornerRadius(barW / 2f, barW / 2f)

                for (i in 0 until barCount) {
                    val distFromCenter = kotlin.math.abs(i - (barCount - 1) / 2f) / ((barCount - 1) / 2f)
                    val idx = ((1f - distFromCenter) * (V_BARS - 1)).toInt().coerceIn(0, V_BARS - 1)
                    val amp = displayed[idx].coerceIn(0f, 1f)
                    val halfH = (2.5.dp.toPx() + amp * maxHalfH).coerceAtLeast(2.5.dp.toPx())
                    val x = startX + i * stepX + (stepX - barW) / 2f
                    val color = lerp(primary, secondary, distFromCenter)
                    drawRoundRect(
                        color = color.copy(alpha = if (isPlaying) 0.90f else 0.35f),
                        topLeft = Offset(x, center.y - halfH),
                        size = Size(barW, halfH * 2f),
                        cornerRadius = corner
                    )
                }
            }
        }
    }
}

/** Computes distance from center along unit ray (dx, dy) to a centered rounded rectangle. */
private fun rayToRoundedRectDistance(dx: Float, dy: Float, halfW: Float, halfH: Float, cornerR: Float): Float {
    val ax = kotlin.math.abs(dx)
    val ay = kotlin.math.abs(dy)
    val r = cornerR.coerceIn(0f, minOf(halfW, halfH))
    val tx = if (ax > 1e-5f) halfW / ax else Float.MAX_VALUE
    val ty = if (ay > 1e-5f) halfH / ay else Float.MAX_VALUE
    val tBox = minOf(tx, ty)
    val px = ax * tBox
    val py = ay * tBox
    val cx = halfW - r
    val cy = halfH - r
    if (px <= cx || py <= cy || r <= 0.01f) return tBox
    // Ray-circle intersection for the corner arc centered at (cx, cy).
    val b = ax * cx + ay * cy
    val c = cx * cx + cy * cy - r * r
    val disc = (b * b - c).coerceAtLeast(0f)
    return b + sqrt(disc)
}
