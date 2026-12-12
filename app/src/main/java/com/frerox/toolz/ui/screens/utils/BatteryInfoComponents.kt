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
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
    statusLabel: String,
    isLow: Boolean,
    modifier: Modifier = Modifier,
) {
    val performanceMode = LocalPerformanceMode.current
    val colorScheme = MaterialTheme.colorScheme
    val animatedFraction by animateFloatAsState(
        targetValue = ((level ?: 0) / 100f).coerceIn(0f, 1f),
        animationSpec = if (performanceMode) {
            tween<Float>(90)
        } else {
            tween<Float>(650, easing = FastOutSlowInEasing)
        },
        label = "batteryGaugeFraction",
    )
    val animatedInt by animateIntAsState(
        targetValue = level ?: 0,
        animationSpec = if (performanceMode) {
            tween<Int>(90)
        } else {
            tween<Int>(650, easing = FastOutSlowInEasing)
        },
        label = "batteryGaugeLevel",
    )
    val animatedColor by animateColorAsState(
        targetValue = if (isLow) colorScheme.error else colorScheme.primary,
        animationSpec = if (performanceMode) tween(90) else tween(300),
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
            .size(260.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(level?.toFloat() ?: 0f, 0f..100f)
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .align(Alignment.Center)
                .size(240.dp),
        ) {
            val strokeWidth = 14.dp.toPx()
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
        Text(
            text = "0",
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 24.dp, bottom = 28.dp),
        )
        Text(
            text = "100",
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 28.dp),
        )
        if (level != null) {
            Text(
                text = "$animatedInt%",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontFeatureSettings = "tnum",
                ),
                color = colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        } else {
            Text(
                text = "—",
                style = MaterialTheme.typography.displayMedium,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun BatteryInfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Color.Unspecified,
    demoted: Boolean = false,
) {
    val resolvedValueColor = if (valueColor == Color.Unspecified) {
        MaterialTheme.colorScheme.onSurface
    } else {
        valueColor
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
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
            color = resolvedValueColor,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
fun BatteryHistoryChart(
    samples: List<BatterySnapshot>,
    description: String,
    range: HistoryRange,
    startMs: Long,
    endMs: Long,
    modifier: Modifier = Modifier,
) {
    val points = samples
        .mapNotNull { sample -> sample.level?.let { sample.timestampMs to it } }
        .filter { it.first >= startMs && it.first <= endMs }
        .sortedBy { it.first }

    val primary = MaterialTheme.colorScheme.primary
    val guideColor = MaterialTheme.colorScheme.outlineVariant
    val dotColor = MaterialTheme.colorScheme.onSurfaceVariant
    val performanceMode = LocalPerformanceMode.current

    var revealTarget by remember(range, samples.size) { mutableStateOf(0f) }
    LaunchedEffect(range, samples.size) { revealTarget = 1f }
    val reveal by animateFloatAsState(
        targetValue = revealTarget,
        animationSpec = if (performanceMode) {
            tween(90)
        } else {
            tween(450, easing = FastOutSlowInEasing)
        },
        label = "batteryHistoryReveal",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(160.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (points.size < 2) return@Canvas

            val spanMs = (endMs - startMs).coerceAtLeast(1L)

            fun xFor(timestampMs: Long): Float =
                ((timestampMs - startMs).toFloat() / spanMs.toFloat()) * size.width

            // Inset the plot so a flat 0%/100% line (and its end dot) never
            // clips against the chart edges.
            val topInset = 8.dp.toPx()
            val bottomInset = 8.dp.toPx()
            fun yFor(level: Int): Float =
                topInset + (size.height - topInset - bottomInset) *
                    (1f - level.coerceIn(0, 100) / 100f)

            clipRect(right = size.width * reveal.coerceIn(0f, 1f)) {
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

                val offsets = points.map { (timestampMs, level) ->
                    Offset(xFor(timestampMs), yFor(level))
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

                drawPath(
                    path = linePath,
                    color = primary,
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )

                val minIndex = points.indices.minByOrNull { points[it].second } ?: 0
                val maxIndex = points.indices.maxByOrNull { points[it].second } ?: 0
                drawCircle(
                    color = dotColor,
                    radius = 3.5.dp.toPx(),
                    center = offsets[minIndex],
                )
                drawCircle(
                    color = dotColor,
                    radius = 3.5.dp.toPx(),
                    center = offsets[maxIndex],
                )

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
        val labelStyle = MaterialTheme.typography.labelSmall
        Text(
            text = "100%",
            style = labelStyle,
            color = dotColor,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 4.dp),
        )
        Text(
            text = "50%",
            style = labelStyle,
            color = dotColor,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp),
        )
        Text(
            text = "0%",
            style = labelStyle,
            color = dotColor,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 4.dp),
        )
    }
}
