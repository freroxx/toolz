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

package com.frerox.toolz.ui.screens.utils.periodic

import com.frerox.toolz.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frerox.toolz.data.periodic.ChemicalElement
import com.frerox.toolz.data.periodic.ElementPhase
import com.frerox.toolz.data.periodic.PeriodicElementPalette
import com.frerox.toolz.data.periodic.PeriodicTableRepository
import com.frerox.toolz.data.periodic.TempUnit
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import com.frerox.toolz.ui.components.ExpressiveSurface

private val SHELL_LABELS = listOf("K", "L", "M", "N", "O", "P", "Q")

/**
 * Interactive Bohr shell diagram showing K through Q shells, valence highlight,
 * tap-to-inspect shell selection, and an explicit pause/play motion control
 * honoring reduced-motion and performance-mode settings.
 */
@Composable
fun BohrAtomCanvas(
    element: ChemicalElement,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val performanceMode = LocalPerformanceMode.current
    var isPlaying by remember(element.atomicNumber) { mutableStateOf(false) }
    var selectedShell by remember(element.atomicNumber) { mutableStateOf(element.shells.lastIndex) }

    val canAnimate = !reducedMotion && !performanceMode
    // Frame-driven angle: pausing stops the loop and keeps the current
    // angle, so electrons freeze in place instead of snapping back.
    var orbitAngle by remember(element.atomicNumber) { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, canAnimate, element.atomicNumber) {
        if (isPlaying && canAnimate) {
            var last = withFrameNanos { it }
            while (true) {
                val frame = withFrameNanos { it }
                val dtSeconds = ((frame - last) / 1_000_000_000f).coerceIn(0f, 0.1f)
                last = frame
                orbitAngle = (orbitAngle + dtSeconds * (2.0 * PI / 12.0).toFloat()) % (2.0 * PI).toFloat()
            }
        }
    }

    val ringTrackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val electronCoreColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    val onAccent = if (PeriodicElementPalette.contrastRatio(accentColor, Color.White) >= 4.5f) {
        Color.White
    } else {
        Color(0xFF181412)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.ps_electron_shells),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                if (element.shells.isEmpty()) {
                    Text(
                        text = stringResource(R.string.ps_no_shell_data_fmt, element.name),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val shellName = SHELL_LABELS.getOrElse(selectedShell) { "n=${selectedShell + 1}" }
                    val shellCount = element.shells.getOrElse(selectedShell) { 0 }
                    val valenceTag = if (selectedShell == element.shells.lastIndex) stringResource(R.string.ps_outermost_suffix) else ""
                    Text(
                        text = if (shellCount == 1) {
                            stringResource(R.string.ps_shell_line_one_fmt, shellName, selectedShell + 1, valenceTag)
                        } else {
                            stringResource(R.string.ps_shell_line_fmt, shellName, selectedShell + 1, shellCount, valenceTag)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!canAnimate) {
                    Text(
                        text = stringResource(R.string.ps_motion_off_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (canAnimate) {
                val orbitDesc = stringResource(if (isPlaying) R.string.ps_pause_orbit_desc else R.string.ps_play_orbit_desc)
                val playBg by animateColorAsState(
                    targetValue = if (isPlaying) accentColor else MaterialTheme.colorScheme.surfaceContainerHigh,
                    animationSpec = PeriodicMotion.effectsSpring(),
                    label = "bohrPlayBg",
                )
                val playFg = if (isPlaying) onAccent else MaterialTheme.colorScheme.onSurface
                val playCorner by animateDpAsState(
                    targetValue = if (isPlaying) 22.dp else 14.dp,
                    animationSpec = PeriodicMotion.bouncySpatialSpring(),
                    label = "bohrPlayCorner",
                )
                ExpressiveSurface(
                    shape = RoundedCornerShape(playCorner),
                    color = playBg,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(playCorner))
                        .clickable { isPlaying = !isPlaying }
                        .semantics {
                            contentDescription = orbitDesc
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AnimatedContent(
                            targetState = isPlaying,
                            transitionSpec = {
                                (fadeIn(PeriodicMotion.effectsSpring()) + scaleIn(initialScale = 0.72f)) togetherWith
                                    (fadeOut(PeriodicMotion.effectsSpring()) + scaleOut(targetScale = 0.72f))
                            },
                            label = "bohrPlayIcon",
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = playFg,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        val bohrDesc = stringResource(R.string.ps_bohr_desc_fmt, element.name, element.shells.joinToString(", "))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.28f)
                .clip(RoundedCornerShape(24.dp))
                .background(surfaceColor)
                .semantics {
                    contentDescription = bohrDesc
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(element.shells) {
                        detectTapGestures { offset ->
                            val center = Offset(size.width / 2f, size.height / 2f)
                            // Same radii as the drawing code below, so taps
                            // select the shell the user actually tapped.
                            val maxRadius = (minOf(size.width, size.height) / 2f) - 16.dp.toPx()
                            val minRadius = 22.dp.toPx()
                            val dist = hypot(offset.x - center.x, offset.y - center.y)
                            val count = element.shells.size
                            if (count > 0 && dist >= 14.dp.toPx() && dist <= maxRadius + 10.dp.toPx()) {
                                val best = (0 until count).minByOrNull { idx ->
                                    val r = minRadius + (maxRadius - minRadius) * ((idx + 1f) / count)
                                    kotlin.math.abs(dist - r)
                                } ?: count - 1
                                selectedShell = best
                            }
                        }
                    },
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = (minOf(size.width, size.height) / 2f) - 16.dp.toPx()
                val minRadius = 22.dp.toPx()
                val shellCount = element.shells.size.coerceAtLeast(1)

                // Draw rings and electrons
                for (i in element.shells.indices) {
                    val radius = minRadius + (maxRadius - minRadius) * ((i + 1f) / shellCount)
                    val isSelected = i == selectedShell
                    val isValence = i == element.shells.lastIndex
                    drawCircle(
                        color = when {
                            isSelected -> accentColor
                            isValence -> accentColor.copy(alpha = 0.55f)
                            else -> ringTrackColor
                        },
                        radius = radius,
                        center = center,
                        style = Stroke(width = if (isSelected) 2.2.dp.toPx() else 1.2.dp.toPx()),
                    )

                    val eCount = element.shells[i]
                    if (eCount <= 0) continue
                    val speed = if (i % 2 == 0) 1f else -0.7f
                    val baseAngle = orbitAngle * speed + (i * 0.4f)
                    val dotRadius = when {
                        isSelected -> 4.2.dp.toPx()
                        eCount > 20 -> 2.4.dp.toPx()
                        else -> 3.3.dp.toPx()
                    }
                    for (e in 0 until eCount) {
                        val theta = baseAngle + (2.0 * PI * e / eCount).toFloat()
                        val ex = center.x + radius * cos(theta)
                        val ey = center.y + radius * sin(theta)
                        drawCircle(
                            color = if (isSelected || isValence) accentColor else electronCoreColor,
                            radius = dotRadius,
                            center = Offset(ex, ey),
                        )
                    }
                }

                // Nucleus
                drawCircle(color = accentColor, radius = 18.dp.toPx(), center = center)
            }

            // Crisp symbol center label
            Text(
                text = element.symbol,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Black,
                color = onAccent,
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            element.shells.forEachIndexed { idx, count ->
                val selected = idx == selectedShell
                val shellChipDesc = stringResource(
                    R.string.ps_shell_chip_desc_fmt,
                    SHELL_LABELS.getOrElse(idx) { "${idx + 1}" },
                    count,
                )
                val shellBg by animateColorAsState(
                    targetValue = if (selected) accentColor else MaterialTheme.colorScheme.surfaceContainerHigh,
                    animationSpec = if (canAnimate) PeriodicMotion.effectsSpring() else tween(0),
                    label = "shellChipBg",
                )
                val shellCorner by animateDpAsState(
                    targetValue = if (selected) 16.dp else 10.dp,
                    animationSpec = if (canAnimate) PeriodicMotion.bouncySpatialSpring() else tween(0),
                    label = "shellChipCorner",
                )
                val shellTextColor = if (selected) onAccent else MaterialTheme.colorScheme.onSurface
                ExpressiveSurface(
                    shape = RoundedCornerShape(shellCorner),
                    color = shellBg,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(shellCorner))
                        .clickable { selectedShell = idx }
                        .semantics(mergeDescendants = true) {
                            this.selected = selected
                            contentDescription = shellChipDesc
                        },
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = SHELL_LABELS.getOrElse(idx) { "${idx + 1}" },
                            style = MaterialTheme.typography.labelSmall,
                            color = shellTextColor.copy(alpha = if (selected) 0.9f else 0.72f),
                        )
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = shellTextColor,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Horizontal temperature bar displaying Solid, Liquid, and Gas spans along with
 * a live marker for the current simulator temperature (or STP).
 */
@Composable
fun ThermalPhaseBar(
    element: ChemicalElement,
    currentTempK: Double,
    tempUnit: TempUnit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val mp = element.meltingPointK
    val bp = element.boilingPointK
    val solidColor = PeriodicElementPalette.phaseTileColors(ElementPhase.SOLID, isDark).border.copy(alpha = 1f)
    val liquidColor = PeriodicElementPalette.phaseTileColors(ElementPhase.LIQUID, isDark).border.copy(alpha = 1f)
    val gasColor = PeriodicElementPalette.phaseTileColors(ElementPhase.GAS, isDark).border.copy(alpha = 1f)
    val unknownColor = MaterialTheme.colorScheme.outlineVariant
    val markerColor = MaterialTheme.colorScheme.onSurface

    val maxScaleK = remember(mp, bp, currentTempK) {
        maxOf(mp ?: 0.0, bp ?: 0.0, currentTempK, 500.0) * 1.18
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.ps_phase_range_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(
                    R.string.ps_at_temp_fmt,
                    PeriodicTableRepository.formatTemperature(currentTempK, tempUnit),
                    phaseLabelRes(PeriodicTableRepository.phaseAtTemperature(element, currentTempK)),
                ),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(8.dp))
        // Legend: segments are never color-only.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            listOf(
                phaseLabelRes(ElementPhase.SOLID) to solidColor,
                phaseLabelRes(ElementPhase.LIQUID) to liquidColor,
                phaseLabelRes(ElementPhase.GAS) to gasColor,
                phaseLabelRes(ElementPhase.UNKNOWN) to unknownColor,
            ).forEach { (label, color) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(color),
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        val phaseBarDesc = stringResource(
            R.string.ps_phase_bar_desc_fmt,
            element.name,
            PeriodicTableRepository.formatTemperature(mp, tempUnit, element.isThermalPredicted),
            PeriodicTableRepository.formatTemperature(bp, tempUnit, element.isThermalPredicted),
            PeriodicTableRepository.formatTemperature(currentTempK, tempUnit),
            phaseLabelRes(PeriodicTableRepository.phaseAtTemperature(element, currentTempK)),
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .semantics { contentDescription = phaseBarDesc },
        ) {
            val w = size.width
            val h = size.height
            fun xOf(k: Double): Float = ((k / maxScaleK).coerceIn(0.0, 1.0) * w).toFloat()

            if (mp == null && bp == null) {
                drawRoundRect(color = unknownColor, size = size, cornerRadius = CornerRadius(8.dp.toPx()))
            } else if (mp != null && bp != null && bp < mp) {
                // Sublimation directly from solid to gas
                val subX = xOf(bp)
                drawRect(color = solidColor, topLeft = Offset.Zero, size = Size(subX, h))
                drawRect(color = gasColor, topLeft = Offset(subX, 0f), size = Size(w - subX, h))
            } else if (mp != null && bp == null) {
                // No measured/predicted boiling point: the range above the
                // melt point is liquid only for measured melts. Predicted
                // melts (superheavy elements) stay Unknown there.
                val mpX = xOf(mp)
                drawRect(color = solidColor, topLeft = Offset.Zero, size = Size(mpX, h))
                drawRect(
                    color = if (element.isThermalPredicted) unknownColor else liquidColor,
                    topLeft = Offset(mpX, 0f),
                    size = Size(w - mpX, h),
                )
            } else if (mp == null && bp != null) {
                // No melting point: Unknown below the boiling point, gas above.
                val bpX = xOf(bp)
                drawRect(color = unknownColor, topLeft = Offset.Zero, size = Size(bpX, h))
                drawRect(color = gasColor, topLeft = Offset(bpX, 0f), size = Size(w - bpX, h))
            } else {
                val mpX = xOf(mp!!)
                val bpX = xOf(bp!!)
                drawRect(color = solidColor, topLeft = Offset.Zero, size = Size(mpX, h))
                drawRect(color = liquidColor, topLeft = Offset(mpX, 0f), size = Size((bpX - mpX).coerceAtLeast(0f), h))
                drawRect(color = gasColor, topLeft = Offset(bpX, 0f), size = Size((w - bpX).coerceAtLeast(0f), h))
            }

            // Current temperature marker
            val cx = xOf(currentTempK)
            drawRect(
                color = Color.White,
                topLeft = Offset(cx - 2.dp.toPx(), 0f),
                size = Size(4.dp.toPx(), h),
            )
            drawRect(
                color = markerColor,
                topLeft = Offset(cx - 1.dp.toPx(), 0f),
                size = Size(2.dp.toPx(), h),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = PeriodicTableRepository.formatTemperature(0.0, tempUnit),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.ps_melt_fmt, PeriodicTableRepository.formatTemperature(mp, tempUnit, element.isThermalPredicted)),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1.4f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    if (mp != null && bp != null && bp < mp) R.string.ps_subl_fmt else R.string.ps_boil_fmt,
                    PeriodicTableRepository.formatTemperature(bp, tempUnit, element.isThermalPredicted),
                ),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1.4f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Optical emission line strip mapped across 380 nm to 740 nm visible light.
 */
@Composable
fun EmissionSpectrumBar(
    element: ChemicalElement,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.ps_emission_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        if (element.spectralLinesNm.isEmpty()) {
            ExpressiveSurface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.ps_emission_empty_fmt, element.name),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp),
                )
            }
        } else {
            val emissionDesc = stringResource(R.string.ps_emission_desc_fmt, element.spectralLinesNm.size)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0A0A0D))
                    .semantics {
                        contentDescription = emissionDesc
                    },
            ) {
                element.spectralLinesNm.forEach { line ->
                    val frac = ((line.wavelengthNm - 380f) / (740f - 380f)).coerceIn(0f, 1f)
                    val x = frac * size.width
                    val color = PeriodicElementPalette.wavelengthToColor(line.wavelengthNm)
                    val alpha = (0.45f + 0.55f * line.relativeIntensity).coerceIn(0f, 1f)
                    drawLine(
                        color = color.copy(alpha = alpha),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = (1.5f + 2.5f * line.relativeIntensity).dp.toPx(),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.ps_380_violet),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    text = element.spectralLinesNm.sortedByDescending { it.relativeIntensity }
                        .take(3)
                        .joinToString(", ") { "${it.wavelengthNm} nm" },
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.ps_740_red),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Compact bar comparison of successive ionization energies (1st, 2nd, 3rd).
 */
@Composable
fun IonizationMiniChart(
    energiesKjMol: List<Double>,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    if (energiesKjMol.isEmpty()) return
    val reducedMotion = rememberReducedMotionEnabled()
    val performanceMode = LocalPerformanceMode.current
    val animateBars = !reducedMotion && !performanceMode
    val maxE = energiesKjMol.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    val ordinals = listOf("1st", "2nd", "3rd", "4th", "5th", "6th")
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.ps_ionization_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        energiesKjMol.forEachIndexed { idx, energy ->
            val ratio = (energy / maxE).toFloat().coerceIn(0.03f, 1f)
            val animatedRatio by animateFloatAsState(
                targetValue = ratio,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 300f),
                label = "ionizationBar",
            )
            val shownRatio = if (animateBars) animatedRatio else ratio
            val ordinal = ordinals.getOrElse(idx) { "${idx + 1}th" }
            val ionizationDesc = stringResource(R.string.ps_ionization_desc_fmt, ordinal, String.format(Locale.US, "%.0f", energy))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {
                        contentDescription = ionizationDesc
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = ordinal,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(34.dp),
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(shownRatio)
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(accentColor),
                    )
                }
                Text(
                    text = String.format(Locale.US, "%.0f", energy),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(min = 44.dp),
                    maxLines = 1,
                )
            }
        }
    }
}
