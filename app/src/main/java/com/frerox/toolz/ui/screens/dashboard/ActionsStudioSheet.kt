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

package com.frerox.toolz.ui.screens.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frerox.toolz.data.dashboard.ActionParamSpec
import com.frerox.toolz.data.dashboard.ActionParamsPayload
import com.frerox.toolz.data.dashboard.CustomActionEntity
import com.frerox.toolz.data.dashboard.DashboardHomeEntity
import com.frerox.toolz.data.dashboard.DashboardIconCatalog
import com.frerox.toolz.data.dashboard.ToolActionRegistry
import com.frerox.toolz.data.dashboard.ToolActionTemplate
import androidx.compose.foundation.lazy.rememberLazyListState
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionsStudioSheet(
    homes: List<DashboardHomeEntity>,
    activeHomeId: String,
    existingActions: List<CustomActionEntity>,
    onDismiss: () -> Unit,
    onSaveAction: (action: CustomActionEntity, placeOnHomeId: String?, asWidget: Boolean) -> Unit,
    onExecuteAction: (CustomActionEntity) -> Unit,
    onDeleteAction: (String) -> Unit,
) {
    val vibrationManager = LocalVibrationManager.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    val grouped = remember { ToolActionRegistry.groupedByTool() }

    var selectedToolName by remember { mutableStateOf<String?>(null) }
    var selectedTemplate by remember { mutableStateOf<ToolActionTemplate?>(null) }

    // Parameter state
    val intParams = remember { mutableStateMapOf<String, Int>() }
    val stringParams = remember { mutableStateMapOf<String, String>() }
    var customTitle by remember { mutableStateOf("") }
    var openAfterRun by remember { mutableStateOf(false) }
    var pinToPill by remember { mutableStateOf(false) }
    var placementMode by remember { mutableStateOf("BUTTON") } // "BUTTON", "WIDGET", "SAVED_ONLY"
    var targetHomeId by remember(activeHomeId) { mutableStateOf(activeHomeId) }

    fun selectTemplate(tpl: ToolActionTemplate) {
        selectedTemplate = tpl
        customTitle = tpl.title
        openAfterRun = !tpl.supportsSilentExecution
        intParams.clear()
        stringParams.clear()
        tpl.params.forEach { spec ->
            when (spec) {
                is ActionParamSpec.DurationMinutes -> intParams[spec.key] = spec.defaultMinutes
                is ActionParamSpec.IntRangeValue -> intParams[spec.key] = spec.defaultValue
                is ActionParamSpec.TextValue -> stringParams[spec.key] = spec.defaultValue
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = DashShape.Sheet,
        containerColor = if (glassEnabled) {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selectedTemplate != null || selectedToolName != null) {
                        IconButton(
                            onClick = {
                                vibrationManager?.vibrateTick()
                                if (selectedTemplate != null) selectedTemplate = null
                                else selectedToolName = null
                            }
                        ) {
                            Icon(Icons.Rounded.ArrowBack, "Back")
                        }
                    }
                    Column {
                        Text(
                            text = when {
                                selectedTemplate != null -> "Configure action"
                                selectedToolName != null -> selectedToolName!!
                                else -> "Toolz Actions"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = when {
                                selectedTemplate != null -> "Customize and place on your dashboard"
                                selectedToolName != null -> "Pick an action for $selectedToolName"
                                else -> "Build 1-tap buttons, widgets & pill shortcuts"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            AnimatedContent(
                targetState = Triple(selectedToolName, selectedTemplate, existingActions.size),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "actionsStudioStep",
            ) { (toolName, template, _) ->
                when {
                    // Step 3: Configure selected action
                    template != null -> {
                        val accent = Color(template.defaultColorHex)
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.heightIn(max = 460.dp),
                        ) {
                            item {
                                OutlinedTextField(
                                    value = customTitle,
                                    onValueChange = { customTitle = it },
                                    label = { Text("Action label") },
                                    singleLine = true,
                                    shape = DashShape.Tile,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            items(template.params) { spec ->
                                when (spec) {
                                    is ActionParamSpec.DurationMinutes -> {
                                        val mins = intParams[spec.key] ?: spec.defaultMinutes
                                        Column {
                                            Text(
                                                text = "${spec.label}: ${mins}m",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Row(
                                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                spec.presets.forEach { preset ->
                                                    FilterChip(
                                                        selected = mins == preset,
                                                        onClick = {
                                                            vibrationManager?.vibrateTick()
                                                            intParams[spec.key] = preset
                                                            if (customTitle == template.title || customTitle.endsWith("timer")) {
                                                                customTitle = "Start ${preset}m timer"
                                                            }
                                                        },
                                                        label = { Text("${preset}m") },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    is ActionParamSpec.IntRangeValue -> {
                                        val value = intParams[spec.key] ?: spec.defaultValue
                                        Column {
                                            Text(
                                                text = "${spec.label}: $value",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Slider(
                                                value = value.toFloat(),
                                                onValueChange = { intParams[spec.key] = it.toInt() },
                                                valueRange = spec.min.toFloat()..spec.max.toFloat(),
                                            )
                                        }
                                    }
                                    is ActionParamSpec.TextValue -> {
                                        OutlinedTextField(
                                            value = stringParams[spec.key] ?: "",
                                            onValueChange = { stringParams[spec.key] = it },
                                            label = { Text(spec.label) },
                                            placeholder = { Text(spec.placeholder) },
                                            singleLine = true,
                                            shape = DashShape.Tile,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }

                            item {
                                Surface(
                                    shape = DashShape.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(
                                            text = "Placement",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(
                                                "BUTTON" to "Button",
                                                "WIDGET" to "Widget",
                                                "SAVED_ONLY" to "Save only",
                                            ).forEach { (key, label) ->
                                                FilterChip(
                                                    selected = placementMode == key,
                                                    onClick = {
                                                        vibrationManager?.vibrateTick()
                                                        placementMode = key
                                                    },
                                                    label = { Text(label) },
                                                )
                                            }
                                        }

                                        if (placementMode != "SAVED_ONLY" && homes.size > 1) {
                                            Spacer(Modifier.height(10.dp))
                                            Text(
                                                text = "Target Home",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                homes.forEach { home ->
                                                    FilterChip(
                                                        selected = targetHomeId == home.id,
                                                        onClick = { targetHomeId = home.id },
                                                        label = { Text(home.title) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Pin to Universal Pill", style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = pinToPill, onCheckedChange = { pinToPill = it })
                                }
                                if (template.supportsSilentExecution) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("Open tool after running", style = MaterialTheme.typography.bodyMedium)
                                        Switch(checked = openAfterRun, onCheckedChange = { openAfterRun = it })
                                    }
                                }
                            }

                            item {
                                Button(
                                    onClick = {
                                        vibrationManager?.vibrateClick()
                                        val payload = ActionParamsPayload(
                                            intValues = intParams.toMap(),
                                            stringValues = stringParams.toMap(),
                                        ).toJson()
                                        val entity = CustomActionEntity(
                                            id = "act_${UUID.randomUUID().toString().take(8)}",
                                            toolRoute = template.toolRoute,
                                            actionTypeId = template.id,
                                            title = customTitle.trim().ifEmpty { template.title },
                                            subtitle = template.toolName,
                                            iconName = template.iconName,
                                            colorHex = template.defaultColorHex,
                                            paramsJson = payload,
                                            openToolAfterRun = openAfterRun,
                                            pinToPill = pinToPill,
                                        )
                                        val homeId = if (placementMode == "SAVED_ONLY") null else targetHomeId
                                        onSaveAction(entity, homeId, placementMode == "WIDGET")
                                        onDismiss()
                                    },
                                    shape = RoundedCornerShape(24.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                ) {
                                    Icon(Icons.Rounded.Check, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Save action", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Step 2: Pick action for selected tool
                    toolName != null -> {
                        val toolTemplates = grouped[toolName].orEmpty()
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.heightIn(max = 420.dp),
                        ) {
                            items(toolTemplates, key = { it.id }) { tpl ->
                                val accent = Color(tpl.defaultColorHex)
                                Surface(
                                    shape = DashShape.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bouncyClick {
                                            vibrationManager?.vibrateTick()
                                            selectTemplate(tpl)
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            shape = DashShape.Tile,
                                            color = accent.copy(alpha = 0.16f),
                                            modifier = Modifier.size(42.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    DashboardIconCatalog.resolve(tpl.iconName, Icons.Rounded.Bolt),
                                                    null,
                                                    tint = accent,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(tpl.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                tpl.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    // Step 1: Browse tools + Saved actions
                    else -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.heightIn(max = 440.dp),
                        ) {
                            if (existingActions.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Saved actions",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                }
                                items(existingActions, key = { it.id }) { saved ->
                                    val accent = Color(saved.colorHex)
                                    Surface(
                                        shape = DashShape.Card,
                                        color = accent.copy(alpha = 0.10f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .bouncyClick {
                                                vibrationManager?.vibrateClick()
                                                onExecuteAction(saved)
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Surface(
                                                shape = DashShape.Tile,
                                                color = accent.copy(alpha = 0.18f),
                                                modifier = Modifier.size(38.dp),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        DashboardIconCatalog.resolve(saved.iconName, Icons.Rounded.Bolt),
                                                        null,
                                                        tint = accent,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(saved.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Text(
                                                    saved.subtitle ?: "Tap to run",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(onClick = { onExecuteAction(saved) }) {
                                                Icon(Icons.Rounded.PlayArrow, "Run", tint = accent)
                                            }
                                            IconButton(onClick = { onDeleteAction(saved.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, "Delete", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                                item { Spacer(Modifier.height(6.dp)) }
                            }

                            item {
                                Text(
                                    text = "Create by tool",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 4.dp),
                                )
                            }

                            items(grouped.keys.toList(), key = { it }) { tool ->
                                val list = grouped[tool].orEmpty()
                                val first = list.first()
                                val accent = Color(first.defaultColorHex)
                                Surface(
                                    shape = DashShape.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bouncyClick {
                                            vibrationManager?.vibrateTick()
                                            selectedToolName = tool
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            shape = DashShape.Tile,
                                            color = accent.copy(alpha = 0.16f),
                                            modifier = Modifier.size(40.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    DashboardIconCatalog.resolve(first.iconName, Icons.Rounded.Bolt),
                                                    null,
                                                    tint = accent,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(tool, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                "${list.size} ${if (list.size == 1) "action" else "actions"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
