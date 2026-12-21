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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import com.frerox.toolz.data.periodic.PeriodicElementPalette
import com.frerox.toolz.data.periodic.PeriodicTableRepository
import com.frerox.toolz.data.periodic.TempUnit
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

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
                    text = "Electron shells",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                if (element.shells.isEmpty()) {
                    Text(
                        text = "No shell data stored for ${element.name}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val shellName = SHELL_LABELS.getOrElse(selectedShell) { "n=${selectedShell + 1}" }
                    val shellCount = element.shells.getOrElse(selectedShell) { 0 }
                    val valenceTag = if (selectedShell == element.shells.lastIndex) " (outermost)" else ""
                    Text(
                        text = "Shell $shellName (n=${selectedShell + 1}): $shellCount electron${if (shellCount == 1) "" else "s"}$valenceTag",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!canAnimate) {
                    Text(
                        text = "Orbit motion is off (reduced motion or performance mode).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (canAnimate) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { isPlaying = !isPlaying }
                        .semantics {
                            contentDescription = if (isPlaying) "Pause electron orbit" else "Play electron orbit"
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.28f)
                .clip(RoundedCornerShape(24.dp))
                .background(surfaceColor)
                .semantics {
                    contentDescription = "${element.name} Bohr shell diagram with shells ${element.shells.joinToString(", ")}"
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
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) accentColor else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedShell = idx }
                        .semantics(mergeDescendants = true) {
                            this.selected = selected
                            contentDescription = "Shell ${SHELL_LABELS.getOrElse(idx) { "${idx + 1}" }}, $count electrons"
                        },
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = SHELL_LABELS.getOrElse(idx) { "${idx + 1}" },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = if (selected) onAccent else MaterialTheme.colorScheme.onSurface,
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
    val mp = element.meltingPointK
    val bp = element.boilingPointK
    val solidColor = Color(0xFF5D768B)
    val liquidColor = Color(0xFF2968C8)
    val gasColor = Color(0xFFCC5A17)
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
                text = "Phase range",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "At ${PeriodicTableRepository.formatTemperature(currentTempK, tempUnit)}: ${
                    PeriodicTableRepository.formatPhase(
                        PeriodicTableRepository.phaseAtTemperature(element, currentTempK)
                    )
                }",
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
                "Solid" to solidColor,
                "Liquid" to liquidColor,
                "Gas" to gasColor,
                "Unknown" to unknownColor,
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
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .semantics {
                    contentDescription = buildString {
                        append("${element.name} phase boundaries. ")
                        append("Melt ${PeriodicTableRepository.formatTemperature(mp, tempUnit, element.isThermalPredicted)}, ")
                        append("boil ${PeriodicTableRepository.formatTemperature(bp, tempUnit, element.isThermalPredicted)}. ")
                        append("At ${PeriodicTableRepository.formatTemperature(currentTempK, tempUnit)} it is ${
                            PeriodicTableRepository.formatPhase(PeriodicTableRepository.phaseAtTemperature(element, currentTempK))
                        }.")
                    }
                },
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
                text = "Melt: ${PeriodicTableRepository.formatTemperature(mp, tempUnit, element.isThermalPredicted)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1.4f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${if (mp != null && bp != null && bp < mp) "Subl" else "Boil"}: ${
                    PeriodicTableRepository.formatTemperature(bp, tempUnit, element.isThermalPredicted)
                }",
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
            text = "Visible emission lines (380 to 740 nm)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        if (element.spectralLinesNm.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "No representative visible spectrum stored for ${element.name}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp),
                )
            }
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0A0A0D))
                    .semantics {
                        contentDescription = "Visible emission spectrum with ${element.spectralLinesNm.size} bright lines"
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
                    "380 nm (violet)",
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
                    "740 nm (red)",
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
            text = "Successive ionization energies (kJ/mol)",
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {
                        contentDescription = "$ordinal ionization energy ${String.format(Locale.US, "%.0f", energy)} kilojoules per mole"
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
                            .background(
                                Brush.horizontalGradient(
                                    listOf(accentColor.copy(alpha = 0.72f), accentColor),
                                )
                            ),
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
