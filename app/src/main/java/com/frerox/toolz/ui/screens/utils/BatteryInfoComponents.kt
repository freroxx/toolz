/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.ui.screens.utils

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frerox.toolz.R
import com.frerox.toolz.data.battery.BatteryHealth
import com.frerox.toolz.data.battery.BatterySnapshot
import com.frerox.toolz.data.battery.BatteryStatus
import com.frerox.toolz.data.battery.PowerSource
import androidx.compose.material3.CircularProgressIndicator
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
    isChargingOrFull: Boolean,
    isDischarging: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val progressColor = when {
        isDischarging && (level ?: 100) <= 20 -> colorScheme.error
        isChargingOrFull -> colorScheme.primary
        else -> colorScheme.primary
    }
    val unavailableLabel = stringResource(R.string.st_Battery2_LevelUnavailable)
    val description = if (level != null) {
        stringResource(R.string.st_Battery2_GaugeDescription, level, statusLabel)
    } else {
        unavailableLabel
    }

    Box(
        modifier = modifier
            .size(230.dp)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        // Plain determinate indicator: the expressive wavy variant animates
        // its wave continuously, which a static charge gauge must not do.
        CircularProgressIndicator(
            progress = { ((level ?: 0) / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxSize(),
            color = progressColor,
            trackColor = colorScheme.surfaceContainerHighest,
            strokeWidth = 10.dp,
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = level?.let { "$it%" } ?: unavailableLabel,
                style = if (level != null) {
                    MaterialTheme.typography.displayMedium
                } else {
                    MaterialTheme.typography.headlineSmall
                },
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
            )
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.bodyMedium,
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
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun BatteryHistoryChart(
    samples: List<BatterySnapshot>,
    description: String,
    modifier: Modifier = Modifier,
) {
    val points = samples
        .mapNotNull { sample -> sample.level?.let { sample.timestampMs to it } }
        .sortedBy { it.first }

    val primary = MaterialTheme.colorScheme.primary
    val guideColor = MaterialTheme.colorScheme.surfaceVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(130.dp)
            .semantics { contentDescription = description },
    ) {
        if (points.size < 2) return@Canvas

        val firstMs = points.first().first
        val lastMs = points.last().first
        val spanMs = (lastMs - firstMs).coerceAtLeast(1L)

        fun xFor(timestampMs: Long): Float =
            ((timestampMs - firstMs).toFloat() / spanMs.toFloat()) * size.width

        fun yFor(level: Int): Float =
            size.height * (1f - level.coerceIn(0, 100) / 100f)

        // Horizontal guides at 0, 50 and 100.
        listOf(0, 50, 100).forEach { guideLevel ->
            val y = yFor(guideLevel)
            drawLine(
                color = guideColor.copy(alpha = 0.6f),
                start = androidx.compose.ui.geometry.Offset(0f, y),
                end = androidx.compose.ui.geometry.Offset(size.width, y),
                strokeWidth = 1.dp.toPx(),
            )
        }

        val linePath = Path().apply {
            points.forEachIndexed { index, (timestampMs, level) ->
                val point = androidx.compose.ui.geometry.Offset(xFor(timestampMs), yFor(level))
                if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(xFor(lastMs), size.height)
            lineTo(xFor(firstMs), size.height)
            close()
        }
        drawPath(path = fillPath, color = primary.copy(alpha = 0.15f))

        drawPath(
            path = linePath,
            color = primary,
            style = Stroke(
                width = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}
