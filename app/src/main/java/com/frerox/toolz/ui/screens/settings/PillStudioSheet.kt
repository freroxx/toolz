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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frerox.toolz.data.settings.PillPageId
import com.frerox.toolz.ui.screens.dashboard.DashShape

private data class PillIntegration(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color,
)

private val liveIntegrations = listOf(
    PillIntegration(PillPageId.MUSIC, "Music", "Now playing & quick controls", Icons.Rounded.MusicNote, Color(0xFF2196F3)),
    PillIntegration(PillPageId.TIMER, "Timer", "Running countdown", Icons.Rounded.Timer, Color(0xFF4CAF50)),
    PillIntegration(PillPageId.STOPWATCH, "Stopwatch", "Elapsed time", Icons.Rounded.AvTimer, Color(0xFF00BCD4)),
    PillIntegration(PillPageId.POMODORO, "Pomodoro", "Focus session progress", Icons.Rounded.Spa, Color(0xFFF44336)),
    PillIntegration(PillPageId.RECORDER, "Recorder", "Recording & paused takes", Icons.Rounded.FiberManualRecord, Color(0xFFE91E63)),
    PillIntegration(PillPageId.DOWNLOADS, "Downloads", "Catalog download progress", Icons.Rounded.Download, Color(0xFF2196F3)),
)

private val ambientIntegrations = listOf(
    PillIntegration(PillPageId.TODO, "Next task", "Your next todo, always one tap away", Icons.AutoMirrored.Rounded.PlaylistAddCheck, Color(0xFF673AB7)),
    PillIntegration(PillPageId.STEPS, "Steps", "Live step count while moving", Icons.Rounded.DirectionsWalk, Color(0xFF9C27B0)),
    PillIntegration(PillPageId.BATTERY, "Battery", "Charging & low-battery alerts", Icons.Rounded.BatteryChargingFull, Color(0xFF43A047)),
    PillIntegration(PillPageId.CAFFEINATE, "Caffeinate", "Keep the screen awake", Icons.Rounded.Coffee, Color(0xFF795548)),
    PillIntegration(PillPageId.FLASHLIGHT, "Flashlight", "Torch state & controls", Icons.Rounded.FlashlightOn, Color(0xFFFFC107)),
    PillIntegration(PillPageId.FOCUS, "Focus score", "Productivity score while authorized", Icons.Rounded.CenterFocusStrong, Color(0xFF4CAF50)),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PillStudioSheet(
    viewModel: SettingsViewModel,
    onDismiss: () -> Unit,
) {
    val showPill by viewModel.showToolzPill.collectAsState(initial = true)
    val fillThePill by viewModel.fillThePillEnabled.collectAsState(initial = false)
    val liquidGlass by viewModel.pillLiquidGlassEnabled.collectAsState(initial = true)
    val actions by viewModel.pillActionsEnabled.collectAsState(initial = true)
    val todo by viewModel.pillTodoEnabled.collectAsState(initial = true)
    val music by viewModel.pillMusicEnabled.collectAsState(initial = true)
    val timer by viewModel.pillTimerEnabled.collectAsState(initial = true)
    val stopwatch by viewModel.pillStopwatchEnabled.collectAsState(initial = true)
    val pomodoro by viewModel.pillPomodoroEnabled.collectAsState(initial = true)
    val steps by viewModel.pillStepsEnabled.collectAsState(initial = true)
    val recorder by viewModel.pillRecorderEnabled.collectAsState(initial = true)
    val caffeinate by viewModel.pillCaffeinateEnabled.collectAsState(initial = true)
    val flashlight by viewModel.pillFlashlightEnabled.collectAsState(initial = true)
    val downloads by viewModel.pillCatalogDownloadEnabled.collectAsState(initial = true)
    val battery by viewModel.pillBatteryEnabled.collectAsState(initial = true)
    val focus by viewModel.pillFocusEnabled.collectAsState(initial = false)

    fun enabled(id: String): Boolean = when (id) {
        PillPageId.MUSIC -> music
        PillPageId.TIMER -> timer
        PillPageId.STOPWATCH -> stopwatch
        PillPageId.POMODORO -> pomodoro
        PillPageId.RECORDER -> recorder
        PillPageId.DOWNLOADS -> downloads
        PillPageId.TODO -> todo
        PillPageId.STEPS -> steps
        PillPageId.BATTERY -> battery
        PillPageId.CAFFEINATE -> caffeinate
        PillPageId.FLASHLIGHT -> flashlight
        PillPageId.FOCUS -> focus
        PillPageId.ACTIONS -> actions
        else -> false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = DashShape.Sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
        ) {
            Text(
                text = "Pill Studio",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Choose what the universal pill shows. When nothing is live, it stays a calm home switcher.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(16.dp))
            PillStudioMasterRow(
                checked = showPill,
                onCheckedChange = viewModel::setShowToolzPill,
            )

            Spacer(Modifier.height(14.dp))
            PillStudioPreview(
                isEnabled = { enabled(it) },
                showPill = showPill,
                fillThePill = fillThePill,
            )

            PillStudioSection(
                title = "Live activities",
                subtitle = "Shown while they are actually running.",
            ) {
                liveIntegrations.forEach { item ->
                    PillToggleRow(
                        item = item,
                        checked = enabled(item.id),
                        enabled = showPill,
                        onCheckedChange = { on -> setIntegration(viewModel, item.id, on) },
                    )
                }
            }

            PillStudioSection(
                title = "Ambient",
                subtitle = "Useful context. Next task is on by default; focus score is off.",
            ) {
                ambientIntegrations.forEach { item ->
                    PillToggleRow(
                        item = item,
                        checked = enabled(item.id),
                        enabled = showPill,
                        onCheckedChange = { on -> setIntegration(viewModel, item.id, on) },
                    )
                }
            }

            PillStudioSection(
                title = "Actions",
                subtitle = "Pinned custom actions you created in Actions Studio.",
            ) {
                PillToggleRow(
                    item = PillIntegration(
                        id = PillPageId.ACTIONS,
                        title = "Custom actions",
                        subtitle = "Run pinned actions straight from the pill",
                        icon = Icons.Rounded.Bolt,
                        color = MaterialTheme.colorScheme.primary,
                    ),
                    checked = actions,
                    enabled = showPill,
                    onCheckedChange = viewModel::setPillActionsEnabled,
                )
            }

            PillStudioSection(
                title = "Appearance",
                subtitle = "How the capsule looks and behaves.",
            ) {
                PillToggleRow(
                    item = PillIntegration(
                        id = "glass",
                        title = "Liquid glass",
                        subtitle = "Refract the dashboard behind the pill",
                        icon = Icons.Rounded.BlurOn,
                        color = MaterialTheme.colorScheme.secondary,
                    ),
                    checked = liquidGlass,
                    enabled = showPill,
                    onCheckedChange = viewModel::setPillLiquidGlassEnabled,
                )
                PillToggleRow(
                    item = PillIntegration(
                        id = "fill",
                        title = "Fill the pill",
                        subtitle = "Opt-in suggestions when nothing else is showing",
                        icon = Icons.Rounded.AutoAwesome,
                        color = MaterialTheme.colorScheme.tertiary,
                    ),
                    checked = fillThePill,
                    enabled = showPill,
                    onCheckedChange = viewModel::setFillThePillEnabled,
                )
            }

            Spacer(Modifier.height(20.dp))
            OutlinedButton(
                onClick = viewModel::resetPillToDefaults,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Reset pill to defaults")
            }
        }
    }
}

private fun setIntegration(viewModel: SettingsViewModel, id: String, enabled: Boolean) {
    when (id) {
        PillPageId.MUSIC -> viewModel.setPillMusicEnabled(enabled)
        PillPageId.TIMER -> viewModel.setPillTimerEnabled(enabled)
        PillPageId.STOPWATCH -> viewModel.setPillStopwatchEnabled(enabled)
        PillPageId.POMODORO -> viewModel.setPillPomodoroEnabled(enabled)
        PillPageId.RECORDER -> viewModel.setPillRecorderEnabled(enabled)
        PillPageId.DOWNLOADS -> viewModel.setPillCatalogDownloadEnabled(enabled)
        PillPageId.TODO -> viewModel.setPillTodoEnabled(enabled)
        PillPageId.STEPS -> viewModel.setPillStepsEnabled(enabled)
        PillPageId.BATTERY -> viewModel.setPillBatteryEnabled(enabled)
        PillPageId.CAFFEINATE -> viewModel.setPillCaffeinateEnabled(enabled)
        PillPageId.FLASHLIGHT -> viewModel.setPillFlashlightEnabled(enabled)
        PillPageId.FOCUS -> viewModel.setPillFocusEnabled(enabled)
    }
}

@Composable
private fun PillStudioMasterRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.SmartButton,
                        null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Universal pill", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Floating homes + live tools",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun PillStudioPreview(
    isEnabled: (String) -> Boolean,
    showPill: Boolean,
    fillThePill: Boolean,
) {
    val shown = remember(isEnabled) {
        (liveIntegrations + ambientIntegrations).filter { isEnabled(it.id) }.take(4)
    }
    Surface(
        shape = DashShape.Pill,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(
                            if (showPill) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            CircleShape,
                        ),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        !showPill -> "Pill hidden"
                        shown.isEmpty() -> "Home switcher only"
                        else -> "${shown.size} integration${if (shown.size == 1) "" else "s"} ready"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                if (fillThePill) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (shown.isEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repeat(4) { index ->
                        val selected = index == 0
                        Box(
                            modifier = Modifier
                                .size(if (selected) 26.dp else 22.dp)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                                    CircleShape,
                                )
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(if (selected) 10.dp else 7.dp)
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                        CircleShape,
                                    )
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    shown.forEach { item ->
                        Surface(
                            shape = CircleShape,
                            color = item.color.copy(alpha = 0.16f),
                            contentColor = item.color,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(item.icon, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PillStudioSection(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    Spacer(Modifier.height(20.dp))
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
    Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(4.dp))
    content()
}

@Composable
private fun PillToggleRow(
    item: PillIntegration,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = item.color.copy(alpha = if (enabled) 0.14f else 0.06f),
            modifier = Modifier.size(38.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    item.icon,
                    null,
                    tint = if (enabled) item.color else item.color.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            )
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}
