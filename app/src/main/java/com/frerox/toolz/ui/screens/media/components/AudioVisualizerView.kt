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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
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
    FLUID_WAVE("FLUID_WAVE", "Fluid Wave"),
    ORBITAL_PULSE("ORBITAL_PULSE", "Orbital Pulse"),
    MIRROR_BARS("MIRROR_BARS", "Mirror Bars");

    companion object {
        fun fromWire(value: String?): VisualizerStyle =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: RADIAL_BARS
    }
}

enum class VisualizerSmoothing(val wire: String, val label: String, val attackTau: Float, val releaseTau: Float, val springK: Float, val springD: Float) {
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
 * Multi-style M3 Expressive audio visualizer driven by a single frame-rate-independent
 * `withFrameNanos` spring-chase loop. Reads [bandsProvider] and [bassEnergyProvider]
 * exclusively inside the frame loop / draw phase for zero recompositions per frame.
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
    var onsetRing by remember { mutableFloatStateOf(0f) }
    var idlePhase by remember { mutableFloatStateOf(0f) }

    val livePlaying by rememberUpdatedState(isPlaying)
    val liveSmoothing by rememberUpdatedState(smoothing)
    val liveBandsProvider by rememberUpdatedState(bandsProvider)
    val liveBassProvider by rememberUpdatedState(bassEnergyProvider)
    val liveFrameVersion by rememberUpdatedState(frameVersionProvider)

    LaunchedEffect(Unit) {
        var lastNanos = withFrameNanos { it }
        var lastVer = -1
        while (isActive) {
            val now = withFrameNanos { it }
            val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = now

            val playing = livePlaying
            val sm = liveSmoothing
            val src = liveBandsProvider()
            val curVer = liveFrameVersion()
            val bass = liveBassProvider().coerceIn(0f, 1f)

            if (playing && src.isNotEmpty()) {
                // Light neighbor blend for cohesive wave movement without losing transients.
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
                    val k = if (d > 0f) sm.springK * 1.2f else sm.springK
                    velocity[i] += (d * k - velocity[i] * sm.springD) * dt
                    val nextVal = (displayed[i] + velocity[i] * dt).coerceIn(0f, 1f)
                    val blendRate = if (target > nextVal) attack else release
                    displayed[i] = nextVal + (target - nextVal) * (blendRate * 0.35f)
                }
                if (bass > 0.45f && bass > onsetRing) onsetRing = bass
                onsetRing = (onsetRing - dt * 1.8f).coerceAtLeast(0f)
                val targetScale = 1f + bass * 0.048f
                bassScale += (targetScale - bassScale) * (1f - exp(-dt / 0.07f))
                lastVer = curVer
            } else {
                // Subtle calm idle ripple that settles cleanly.
                idlePhase = (idlePhase + dt * (2f * PI.toFloat() / 6.5f)) % (2f * PI.toFloat())
                val settleRate = 1f - exp(-dt / 0.42f)
                for (i in 0 until V_BARS) {
                    val phase = (i.toFloat() / V_BARS) * 2f * PI.toFloat()
                    val idle = (sin(idlePhase - phase) * 0.5f + 0.5f) * 0.07f
                    displayed[i] += (idle - displayed[i]) * settleRate
                    velocity[i] = 0f
                }
                onsetRing = (onsetRing - dt * 2.2f).coerceAtLeast(0f)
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
    val secondaryPath = remember { Path() }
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
                rotationZ = if (style == VisualizerStyle.MIRROR_BARS) 0f else rotation * 0.12f
            }
    ) {
        @Suppress("UNUSED_EXPRESSION") drawTick
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = size.minDimension / 2.18f

        when (style) {
            VisualizerStyle.RADIAL_BARS -> {
                val minLen = 3.dp.toPx()
                val maxLen = (size.minDimension * 0.14f).coerceAtLeast(24.dp.toPx())
                val minW = 2.5.dp.toPx()
                val maxW = (size.minDimension * 0.020f).coerceIn(4.dp.toPx(), 7.dp.toPx())
                val corner = CornerRadius(maxW / 2f, maxW / 2f)
                mainPath.reset()
                secondaryPath.reset()

                for (i in 0 until V_BARS) {
                    val amp = displayed[i].coerceIn(0f, 1f)
                    val len = minLen + (maxLen - minLen) * amp
                    val width = minW + (maxW - minW) * amp
                    val dx = barDirs[i * 2]
                    val dy = barDirs[i * 2 + 1]
                    val midR = baseRadius + len / 2f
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
                    if (!reducedEffects && isPlaying && amp > 0.5f) {
                        secondaryPath.addPath(scratchPath)
                    }
                }
                if (!secondaryPath.isEmpty) {
                    drawPath(secondaryPath, brush = sweepBrush, alpha = 0.28f)
                }
                drawPath(mainPath, brush = sweepBrush, alpha = if (isPlaying) 0.92f else 0.42f)
                drawCircle(
                    color = primary.copy(alpha = 0.20f),
                    radius = baseRadius,
                    center = center,
                    style = Stroke(1.dp.toPx())
                )
            }

            VisualizerStyle.FLUID_WAVE -> {
                val maxAmp = (size.minDimension * 0.12f).coerceAtLeast(18.dp.toPx())
                buildClosedWavePath(mainPath, center, baseRadius + 4.dp.toPx(), maxAmp, displayed, 1.0f, 0)
                drawPath(mainPath, brush = sweepBrush, alpha = if (isPlaying) 0.24f else 0.10f)
                drawPath(
                    mainPath,
                    brush = sweepBrush,
                    alpha = if (isPlaying) 0.90f else 0.45f,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
                if (!reducedEffects) {
                    buildClosedWavePath(secondaryPath, center, baseRadius + 10.dp.toPx(), maxAmp * 0.65f, displayed, 0.8f, 6)
                    drawPath(
                        secondaryPath,
                        color = secondary.copy(alpha = if (isPlaying) 0.45f else 0.20f),
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            VisualizerStyle.ORBITAL_PULSE -> {
                var lowAvg = 0f
                var midAvg = 0f
                var highAvg = 0f
                for (i in 0 until 8) lowAvg += displayed[i]
                for (i in 8 until 20) midAvg += displayed[i]
                for (i in 20 until V_BARS) highAvg += displayed[i]
                lowAvg /= 8f; midAvg /= 12f; highAvg /= (V_BARS - 20)

                val bassR = baseRadius + (4.dp.toPx() + lowAvg * 24.dp.toPx())
                val midR = baseRadius + (10.dp.toPx() + midAvg * 34.dp.toPx())
                val highR = baseRadius + (16.dp.toPx() + highAvg * 42.dp.toPx())

                drawCircle(
                    color = primary.copy(alpha = if (isPlaying) 0.82f else 0.35f),
                    radius = bassR,
                    center = center,
                    style = Stroke(width = (2.5f + lowAvg * 3.5f).dp.toPx())
                )
                drawCircle(
                    color = tertiary.copy(alpha = if (isPlaying) 0.58f else 0.24f),
                    radius = midR,
                    center = center,
                    style = Stroke(width = (1.6f + midAvg * 2.2f).dp.toPx())
                )
                if (!reducedEffects) {
                    drawCircle(
                        color = secondary.copy(alpha = if (isPlaying) 0.42f else 0.16f),
                        radius = highR,
                        center = center,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                    if (onsetRing > 0.05f) {
                        val expand = (1f - onsetRing) * 44.dp.toPx()
                        drawCircle(
                            color = primary.copy(alpha = onsetRing * 0.45f),
                            radius = baseRadius + 14.dp.toPx() + expand,
                            center = center,
                            style = Stroke(width = (1.5f + onsetRing * 2f).dp.toPx())
                        )
                    }
                }
            }

            VisualizerStyle.MIRROR_BARS -> {
                val barCount = 24
                val usableW = size.width * 0.86f
                val startX = (size.width - usableW) / 2f
                val stepX = usableW / barCount
                val barW = (stepX * 0.58f).coerceIn(2.5.dp.toPx(), 8.dp.toPx())
                val maxHalfH = size.height * 0.38f
                val corner = CornerRadius(barW / 2f, barW / 2f)

                for (i in 0 until barCount) {
                    val distFromCenter = kotlin.math.abs(i - (barCount - 1) / 2f) / ((barCount - 1) / 2f)
                    val idx = ((1f - distFromCenter) * (V_BARS - 1)).toInt().coerceIn(0, V_BARS - 1)
                    val amp = displayed[idx].coerceIn(0f, 1f)
                    val halfH = (3.dp.toPx() + amp * maxHalfH).coerceAtLeast(3.dp.toPx())
                    val x = startX + i * stepX + (stepX - barW) / 2f
                    val color = lerp(primary, secondary, distFromCenter)
                    drawRoundRect(
                        color = color.copy(alpha = if (isPlaying) 0.88f else 0.38f),
                        topLeft = Offset(x, center.y - halfH),
                        size = Size(barW, halfH * 2f),
                        cornerRadius = corner
                    )
                }
            }
        }
    }
}

private fun buildClosedWavePath(
    path: Path,
    center: Offset,
    baseRadius: Float,
    maxAmp: Float,
    values: FloatArray,
    scale: Float,
    shift: Int
) {
    path.reset()
    val n = values.size
    val ptsX = FloatArray(n)
    val ptsY = FloatArray(n)
    for (i in 0 until n) {
        val angle = -PI / 2.0 + (2.0 * PI * i / n)
        val amp = values[(i + shift) % n] * scale
        val r = baseRadius + amp * maxAmp
        ptsX[i] = center.x + (cos(angle) * r).toFloat()
        ptsY[i] = center.y + (sin(angle) * r).toFloat()
    }
    val startX = (ptsX[n - 1] + ptsX[0]) / 2f
    val startY = (ptsY[n - 1] + ptsY[0]) / 2f
    path.moveTo(startX, startY)
    for (i in 0 until n) {
        val next = (i + 1) % n
        val midX = (ptsX[i] + ptsX[next]) / 2f
        val midY = (ptsY[i] + ptsY[next]) / 2f
        path.quadraticTo(ptsX[i], ptsY[i], midX, midY)
    }
    path.close()
}
