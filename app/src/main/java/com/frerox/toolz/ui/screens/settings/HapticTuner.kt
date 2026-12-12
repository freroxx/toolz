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

package com.frerox.toolz.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frerox.toolz.R
import com.frerox.toolz.ui.theme.LocalVibrationManager
import com.frerox.toolz.util.haptics.HapticKind
import kotlin.math.abs

@Composable
fun HapticTuner(
    intensity: Float,
    onIntensityChange: (Float) -> Unit,
    widgetHaptics: Boolean,
    onWidgetHapticsChange: (Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val vibrationManager = LocalVibrationManager.current
    val hasVibrator = remember(vibrationManager) {
        vibrationManager?.hasVibrator() == true
    }
    val hasAmplitudeControl = remember(vibrationManager) {
        vibrationManager?.hasAmplitudeControl() == true
    }

    var sliderValue by remember { mutableFloatStateOf(intensity.coerceIn(0.1f, 1f)) }
    var lastDetent by remember { mutableIntStateOf((intensity.coerceIn(0.1f, 1f) * 20f).toInt()) }
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()

    LaunchedEffect(intensity) {
        if (!isDragged) {
            sliderValue = intensity.coerceIn(0.1f, 1f)
        }
    }

    val intensityLabel = stringResource(R.string.st_Haptic_Intensity)

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                intensityLabel,
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant,
            )
            Text(
                "${(sliderValue * 100).toInt()}%",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = cs.primary,
            )
        }

        Slider(
            value = sliderValue,
            onValueChange = { next ->
                sliderValue = next
                val detent = (next * 20f).toInt()
                if (detent != lastDetent) {
                    lastDetent = detent
                    if (isDragged) {
                        vibrationManager?.preview(HapticKind.TICK, next)
                    }
                }
            },
            onValueChangeFinished = {
                onIntensityChange(sliderValue)
                vibrationManager?.preview(HapticKind.CLICK, sliderValue)
            },
            valueRange = 0.1f..1f,
            colors = SliderDefaults.colors(
                thumbColor = cs.primary,
                activeTrackColor = cs.primary,
                inactiveTrackColor = cs.surfaceVariant,
            ),
            interactionSource = interactionSource,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = intensityLabel },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                R.string.st_Haptic_Soft to 0.2f,
                R.string.st_Haptic_Crisp to 0.5f,
                R.string.st_Haptic_Strong to 1.0f,
            ).forEach { (labelRes, target) ->
                val isSelected = abs(sliderValue - target) < 0.06f
                Surface(
                    onClick = {
                        sliderValue = target
                        lastDetent = (target * 20f).toInt()
                        onIntensityChange(target)
                        vibrationManager?.preview(HapticKind.CLICK, target)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .semantics(mergeDescendants = true) { selected = isSelected },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) cs.primaryContainer else cs.surfaceContainerHigh,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) cs.primary.copy(alpha = 0.45f)
                        else cs.outlineVariant.copy(alpha = 0.2f),
                    ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Surface(
            onClick = { vibrationManager?.preview(HapticKind.CLICK, sliderValue) },
            enabled = hasVibrator,
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp)
                .semantics(mergeDescendants = true) {},
            shape = MaterialTheme.shapes.medium,
            color = cs.surfaceContainerHigh,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.35f)),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.st_Haptic_PreviewPad),
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                R.string.st_Haptic_Preview_Tick to HapticKind.TICK,
                R.string.st_Haptic_Preview_Long to HapticKind.LONG_CLICK,
                R.string.st_Haptic_Preview_Success to HapticKind.SUCCESS,
                R.string.st_Haptic_Preview_Error to HapticKind.ERROR,
            ).forEach { (labelRes, kind) ->
                Surface(
                    onClick = { vibrationManager?.preview(kind, sliderValue) },
                    enabled = hasVibrator,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surfaceContainerHigh,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.2f)),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (vibrationManager != null && !hasVibrator) {
            Text(
                stringResource(R.string.st_Haptic_NoVibrator),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }

        if (vibrationManager != null && hasVibrator && !hasAmplitudeControl) {
            Text(
                stringResource(R.string.st_Settings_HapticTuner_NoAmplitude),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }

        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

        SettingsToggleItem(
            title = stringResource(R.string.st_Haptic_WidgetTaps),
            subtitle = stringResource(R.string.st_Haptic_WidgetTaps_Desc),
            icon = Icons.Rounded.Vibration,
            checked = widgetHaptics,
            onCheckedChange = onWidgetHapticsChange,
        )
    }
}
