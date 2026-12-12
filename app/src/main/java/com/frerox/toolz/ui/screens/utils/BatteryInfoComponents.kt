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

package com.frerox.toolz.ui.screens.utils

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frerox.toolz.R
import com.frerox.toolz.data.battery.BatteryHealth
import com.frerox.toolz.data.battery.BatterySnapshot
import com.frerox.toolz.data.battery.BatteryStatus
import com.frerox.toolz.data.battery.PowerSource
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@StringRes
fun BatteryStatus.labelRes(): Int = when (this) {
    BatteryStatus.CHARGING -> R.string.st_BatteryInfoScreen_status_charging
    BatteryStatus.FULL -> R.string.st_BatteryInfoScreen_status_full
    BatteryStatus.DISCHARGING -> R.string.st_BatteryInfoScreen_status_discharging
    BatteryStatus.NOT_CHARGING -> R.string.st_BatteryInfoScreen_status_not_charging
    BatteryStatus.UNKNOWN -> R.string.st_BatteryInfoScreen_status_unknown
}

@StringRes
fun BatteryHealth.labelRes(): Int = when (this) {
    BatteryHealth.GOOD -> R.string.st_BatteryInfoScreen_health_good
    BatteryHealth.OVERHEAT -> R.string.st_BatteryInfoScreen_health_overheat
    BatteryHealth.DEAD -> R.string.st_BatteryInfoScreen_health_dead
    BatteryHealth.OVER_VOLTAGE -> R.string.st_BatteryInfoScreen_health_over_voltage
    BatteryHealth.FAILURE -> R.string.st_BatteryInfoScreen_health_failure
    BatteryHealth.COLD -> R.string.st_BatteryInfoScreen_health_cold
    BatteryHealth.UNKNOWN -> R.string.st_BatteryInfoScreen_health_unknown
}

@StringRes
fun PowerSource.labelRes(): Int = when (this) {
    PowerSource.AC -> R.string.st_BatteryInfoScreen_power_ac
    PowerSource.USB -> R.string.st_BatteryInfoScreen_power_usb
    PowerSource.WIRELESS -> R.string.st_BatteryInfoScreen_power_wireless
    PowerSource.DOCK -> R.string.st_BatteryInfoScreen_power_dock
    PowerSource.BATTERY -> R.string.st_BatteryInfoScreen_power_battery
}

/** "650 mA" below 1 A, "1.8 A" at or above it. Magnitude only; direction is labeled by the caller. */
fun formatCurrent(ua: Int): String {
    val ma = abs(ua.toLong()) / 1000.0
    return if (ma >= 1000.0) {
        String.format(Locale.US, "%.1f A", ma / 1000.0)
    } else {
        "${ma.roundToInt()} mA"
    }
}

fun formatCurrentMa(ma: Int): String = formatCurrent(ma * 1000)

fun formatTemperatureC(temperatureC: Float): String =
    String.format(Locale.US, "%.1f °C", temperatureC)

fun formatGrouped(value: Long): String = NumberFormat.getInstance().format(value)

@Composable
fun formatDuration(minutes: Int): String {
    val hours = minutes / 60
    val remainingMinutes = minutes % 60
    return if (hours > 0) {
        stringResource(R.string.st_Battery2_DurationHm, hours, remainingMinutes)
    } else {
        stringResource(R.string.st_Battery2_DurationUnderHour, remainingMinutes)
    }
}

@Composable
fun BatteryGauge(
    level: Int?,
    ringSize: Dp = 160.dp,
    isLow: Boolean = false,
    statusLabel: String,
    modifier: Modifier = Modifier,
) {
    val performanceMode = LocalPerformanceMode.current
    val fontScale = LocalDensity.current.fontScale
    val colorScheme = MaterialTheme.colorScheme
    var lastLevel by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(level) { lastLevel = level }
    val gaugeAnimationSpec = remember(level, performanceMode) {
        when {
            performanceMode -> tween<Float>(90)
            level == null || lastLevel == null -> tween<Float>(90)
            abs(level - lastLevel!!) <= 1 -> tween<Float>(90)
            abs(level - lastLevel!!) <= 10 -> tween<Float>(250, easing = FastOutSlowInEasing)
            else -> tween<Float>(450, easing = FastOutSlowInEasing)
        }
    }
    val animatedFraction by animateFloatAsState(
        targetValue = ((level ?: 0) / 100f).coerceIn(0f, 1f),
        animationSpec = gaugeAnimationSpec,
        label = "gaugeFraction",
    )
    val displayedInt = (animatedFraction * 100f).roundToInt()
    val animatedColor by animateColorAsState(
        targetValue = if (isLow) colorScheme.error else colorScheme.primary,
        animationSpec = if (performanceMode) tween(90) else tween(250, easing = FastOutSlowInEasing),
        label = "batteryGaugeColor",
    )
    val unavailableLabel = stringResource(R.string.st_Battery2_LevelUnavailable)
    val description = if (level != null) {
        stringResource(R.string.st_Battery2_GaugeDescription, level, statusLabel)
    } else {
        unavailableLabel
    }

    Box(
        modifier = modifier
            .size(ringSize)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(level?.toFloat() ?: 0f, 0f..100f)
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .align(Alignment.Center)
                .size(ringSize),
        ) {
            val strokeWidth = 10.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            drawArc(
                color = colorScheme.surfaceContainerHighest,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth),
            )
            drawArc(
                color = animatedColor,
                startAngle = -90f,
                sweepAngle = animatedFraction * 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }
        if (level != null) {
            Text(
                text = "$displayedInt%",
                style = (if (fontScale > 1.2f) {
                    MaterialTheme.typography.headlineMedium
                } else {
                    MaterialTheme.typography.displaySmall
                }).copy(
                    fontFeatureSettings = "tnum",
                ),
                color = colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        } else {
            Text(
                text = "—",
                style = if (fontScale > 1.2f) {
                    MaterialTheme.typography.headlineSmall
                } else {
                    MaterialTheme.typography.displaySmall
                },
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun BatteryInfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    demoted: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = if (demoted) {
                MaterialTheme.typography.bodyMedium
            } else {
                MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum")
            },
            color = valueColor,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
fun BatteryHistoryChart(
    samples: List<BatterySnapshot>,
    description: String,
    range: HistoryRange,
    flatMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val points = samples
        .mapNotNull { sample -> sample.level?.let { sample.timestampMs to it } }
        .sortedBy { it.first }

    val primary = MaterialTheme.colorScheme.primary
    val guideColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val performanceMode = LocalPerformanceMode.current

    var revealTarget by remember(range) { mutableStateOf(0f) }
    LaunchedEffect(range) { revealTarget = 1f }
    val reveal by animateFloatAsState(
        targetValue = revealTarget,
        animationSpec = if (performanceMode) {
            tween(90)
        } else {
            tween(350, easing = FastOutSlowInEasing)
        },
        label = "batteryHistoryReveal",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (flatMode) 44.dp else 112.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (points.size < 2) return@Canvas

            val firstSampleTs = points.first().first
            val lastSampleTs = points.last().first
            val spanMs = (lastSampleTs - firstSampleTs).coerceAtLeast(1L)
            val xInset = 6.dp.toPx()

            fun xFor(timestampMs: Long): Float =
                xInset + ((timestampMs - firstSampleTs).toFloat() / spanMs.toFloat()) *
                    (size.width - xInset * 2f)

            // Inset the plot so a flat 0%/100% line (and its end dot) never
            // clips against the chart edges.
            val topInset = 8.dp.toPx()
            val bottomInset = 8.dp.toPx()
            fun yFor(level: Int): Float =
                topInset + (size.height - topInset - bottomInset) *
                    (1f - level.coerceIn(0, 100) / 100f)

            val centreY = size.height / 2f

            clipRect(right = size.width * reveal.coerceIn(0f, 1f)) {
                if (flatMode) {
                    drawLine(
                        color = guideColor.copy(alpha = 0.7f),
                        start = Offset(0f, centreY),
                        end = Offset(size.width, centreY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                    )
                } else {
                    listOf(0, 50, 100).forEach { guideLevel ->
                        val y = yFor(guideLevel)
                        drawLine(
                            color = guideColor.copy(alpha = 0.7f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                        )
                    }
                }

                val offsets = points.map { (timestampMs, level) ->
                    Offset(xFor(timestampMs), if (flatMode) centreY else yFor(level))
                }

                val linePath = Path().apply {
                    moveTo(offsets.first().x, offsets.first().y)
                    if (offsets.size == 2) {
                        lineTo(offsets.last().x, offsets.last().y)
                    } else {
                        for (index in 1 until offsets.lastIndex) {
                            val current = offsets[index]
                            val next = offsets[index + 1]
                            val mid = Offset(
                                x = (current.x + next.x) / 2f,
                                y = (current.y + next.y) / 2f,
                            )
                            quadraticBezierTo(current.x, current.y, mid.x, mid.y)
                        }
                        lineTo(offsets.last().x, offsets.last().y)
                    }
                }

                if (!flatMode) {
                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(offsets.last().x, size.height)
                        lineTo(offsets.first().x, size.height)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(primary.copy(alpha = 0.25f), Color.Transparent),
                            startY = 0f,
                            endY = size.height,
                        ),
                    )
                }

                drawPath(
                    path = linePath,
                    color = primary,
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )

                // Flat data sits exactly on the centre guide, so redraw the
                // guide over the solid line or it is completely hidden.
                if (flatMode) {
                    drawLine(
                        color = guideColor.copy(alpha = 0.7f),
                        start = Offset(0f, centreY),
                        end = Offset(size.width, centreY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                    )
                }

                if (!flatMode) {
                    val paired = points.zip(offsets)
                    val minOffset = paired.minByOrNull { it.first.second }?.second
                    val maxOffset = paired.maxByOrNull { it.first.second }?.second
                    if (minOffset != null) {
                        drawCircle(color = labelColor, radius = 3.5.dp.toPx(), center = minOffset)
                    }
                    if (maxOffset != null) {
                        drawCircle(color = labelColor, radius = 3.5.dp.toPx(), center = maxOffset)
                    }
                }

                val lastPoint = offsets.last()
                drawCircle(
                    color = primary.copy(alpha = 0.25f),
                    radius = 9.dp.toPx(),
                    center = lastPoint,
                )
                drawCircle(
                    color = primary,
                    radius = 5.dp.toPx(),
                    center = lastPoint,
                )
            }
        }
        if (!flatMode) {
            val labelStyle = MaterialTheme.typography.bodySmall
            Text(
                text = "100%",
                style = labelStyle,
                color = labelColor,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 4.dp)
                    .graphicsLayer { alpha = reveal },
            )
            Text(
                text = "50%",
                style = labelStyle,
                color = labelColor,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 4.dp)
                    .graphicsLayer { alpha = reveal },
            )
            Text(
                text = "0%",
                style = labelStyle,
                color = labelColor,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 4.dp)
                    .graphicsLayer { alpha = reveal },
            )
        }
    }
}
