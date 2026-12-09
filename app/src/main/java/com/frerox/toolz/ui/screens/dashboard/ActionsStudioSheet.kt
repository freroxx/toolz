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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

private const val ACTION_TITLE_MAX_LENGTH = 48
private const val ACTION_TEXT_PARAM_MAX_LENGTH = 500

private val ACTION_COLOR_SWATCHES: List<Long> = listOf(
    0xFF43A047,
    0xFFFF5252,
    0xFFFB8C00,
    0xFFFFD600,
    0xFFD81B60,
    0xFF8E24AA,
    0xFF1976D2,
    0xFF00ACC1,
    0xFF00897B,
    0xFF546E7A,
    0xFF6F4E37,
)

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
    initialAction: CustomActionEntity? = null,
    pillActionsEnabled: Boolean = true,
    onTogglePin: (CustomActionEntity, Boolean) -> Unit = { _, _ -> },
    onDeleteActionWithUndo: (String, () -> Unit) -> Unit = { id, done -> onDeleteAction(id); done() },
    onUndoDeleteAction: () -> Unit = {},
) {
    val vibrationManager = LocalVibrationManager.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    val grouped = remember { ToolActionRegistry.groupedByTool() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Editing an existing action (e.g. from a dashboard tile's options)
    // pre-fills the configure step; the saved id is kept so Save upserts
    // instead of creating a duplicate action.
    val initialTemplate = remember(initialAction) {
        initialAction?.let { ToolActionRegistry.findById(it.actionTypeId) }
    }
    val initialPayload = remember(initialAction) {
        initialAction?.let { ActionParamsPayload.fromJson(it.paramsJson) }
    }
    val initialNormalized = remember(initialTemplate, initialPayload) {
        if (initialTemplate != null) {
            normalizedActionPayload(initialTemplate, initialPayload ?: ActionParamsPayload())
        } else {
            initialPayload ?: ActionParamsPayload()
        }
    }
    // Saveable state: rotation / process death mid-configure restores the
    // draft. The initialAction id keys the restore so opening a different
    // action re-seeds the draft.
    var editingActionId by rememberSaveable(initialAction?.id) { mutableStateOf(initialAction?.id) }
    var selectedToolName by rememberSaveable(initialAction?.id) { mutableStateOf(initialTemplate?.toolName) }
    var selectedTemplateId by rememberSaveable(initialAction?.id) { mutableStateOf(initialTemplate?.id) }
    val selectedTemplate = remember(selectedTemplateId) {
        selectedTemplateId?.let { ToolActionRegistry.findById(it) }
    }

    // Parameter state
    var intParams by rememberSaveable(initialAction?.id) {
        mutableStateOf<Map<String, Int>>(initialNormalized.intValues)
    }
    var stringParams by rememberSaveable(initialAction?.id) {
        mutableStateOf<Map<String, String>>(initialNormalized.stringValues)
    }
    var customTitle by rememberSaveable(initialAction?.id) { mutableStateOf(initialAction?.title ?: "") }
    var titleAuto by rememberSaveable(initialAction?.id) { mutableStateOf(initialAction == null) }
    var openAfterRun by rememberSaveable(initialAction?.id) {
        mutableStateOf(initialAction?.openToolAfterRun ?: false)
    }
    var pinToPill by rememberSaveable(initialAction?.id) {
        mutableStateOf(initialAction?.pinToPill ?: false)
    }
    var placementMode by rememberSaveable(initialAction?.id) {
        mutableStateOf(if (initialAction != null) "SAVED_ONLY" else "BUTTON")
    } // "BUTTON", "WIDGET", "SAVED_ONLY"
    var targetHomeId by rememberSaveable { mutableStateOf(activeHomeId) }
    var selectedColorHex by rememberSaveable(initialAction?.id) {
        mutableStateOf(initialAction?.colorHex ?: 0L)
    }
    var selectedIconName by rememberSaveable(initialAction?.id) {
        mutableStateOf(initialAction?.iconName ?: "")
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var savedOnce by rememberSaveable(initialAction?.id) { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<CustomActionEntity?>(null) }

    LaunchedEffect(homes, activeHomeId) {
        if (homes.isNotEmpty() && homes.none { it.id == targetHomeId }) {
            targetHomeId = homes.firstOrNull { it.id == activeHomeId }?.id ?: homes.first().id
        }
    }

    fun selectTemplate(tpl: ToolActionTemplate) {
        selectedTemplateId = tpl.id
        // Keep the user's label when re-picking a trigger while editing.
        if (editingActionId == null) {
            customTitle = tpl.title
            titleAuto = true
        }
        openAfterRun = !tpl.supportsSilentExecution
        selectedColorHex = tpl.defaultColorHex
        selectedIconName = tpl.iconName
        savedOnce = false
        val defaults = normalizedActionPayload(tpl, ActionParamsPayload())
        intParams = defaults.intValues
        stringParams = defaults.stringValues
    }

    fun startEditing(action: CustomActionEntity) {
        val tpl = ToolActionRegistry.findById(action.actionTypeId) ?: return
        editingActionId = action.id
        selectedTemplateId = tpl.id
        selectedToolName = tpl.toolName
        customTitle = action.title
        titleAuto = false
        openAfterRun = action.openToolAfterRun
        pinToPill = action.pinToPill
        placementMode = "SAVED_ONLY"
        selectedColorHex = action.colorHex
        selectedIconName = action.iconName.ifBlank { tpl.iconName }
        savedOnce = false
        val normalized = normalizedActionPayload(tpl, ActionParamsPayload.fromJson(action.paramsJson))
        intParams = normalized.intValues
        stringParams = normalized.stringValues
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
                                if (selectedTemplate != null) selectedTemplateId = null
                                else {
                                    selectedToolName = null
                                    editingActionId = null
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.ArrowBack, "Back")
                        }
                    }
                    Column {
                        Text(
                            text = when {
                                selectedTemplate != null ->
                                    if (editingActionId != null) "Edit action" else "Configure action"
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
                        val accentHex = selectedColorHex.takeIf { it != 0L } ?: template.defaultColorHex
                        val accent = Color(accentHex)
                        val trimmedTitle = customTitle.trim()
                        val sanitized = normalizedActionPayload(
                            template,
                            ActionParamsPayload(intValues = intParams, stringValues = stringParams),
                        )
                        val exactDuplicate = trimmedTitle.isNotEmpty() && existingActions.any { other ->
                            other.id != editingActionId &&
                                other.actionTypeId == template.id &&
                                other.title.trim().equals(trimmedTitle, ignoreCase = true) &&
                                normalizedActionPayload(
                                    template,
                                    ActionParamsPayload.fromJson(other.paramsJson),
                                ) == sanitized
                        }
                        val sameLabelExists = trimmedTitle.isNotEmpty() && existingActions.any { other ->
                            other.id != editingActionId &&
                                other.title.trim().equals(trimmedTitle, ignoreCase = true)
                        }
                        val canSave = trimmedTitle.isNotEmpty() && !exactDuplicate && !savedOnce
                        val previewSummary = actionParamsSummary(template, sanitized)
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.heightIn(max = 460.dp),
                        ) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Preview",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Surface(
                                        shape = DashShape.Card,
                                        color = accent.copy(alpha = 0.10f),
                                        modifier = Modifier.fillMaxWidth(),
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
                                                        DashboardIconCatalog.resolve(
                                                            selectedIconName.ifBlank { template.iconName },
                                                            Icons.Rounded.Bolt,
                                                        ),
                                                        null,
                                                        tint = accent,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = trimmedTitle.ifEmpty { template.title },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = if (previewSummary.isEmpty()) {
                                                        template.toolName
                                                    } else {
                                                        "${template.toolName} · $previewSummary"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                )
                                            }
                                            if (pinToPill) {
                                                Text(
                                                    text = "Pill",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accent,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                val titleError = trimmedTitle.isEmpty() || exactDuplicate
                                OutlinedTextField(
                                    value = customTitle,
                                    onValueChange = {
                                        customTitle = it.take(ACTION_TITLE_MAX_LENGTH)
                                        titleAuto = false
                                    },
                                    label = { Text("Action label") },
                                    singleLine = true,
                                    isError = titleError,
                                    supportingText = {
                                        Text(
                                            when {
                                                trimmedTitle.isEmpty() ->
                                                    "Give this action a label"
                                                exactDuplicate ->
                                                    "An identical saved action already exists"
                                                sameLabelExists ->
                                                    "You already have an action with this label"
                                                else ->
                                                    "${trimmedTitle.length} / $ACTION_TITLE_MAX_LENGTH"
                                            },
                                        )
                                    },
                                    shape = DashShape.Tile,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            items(template.params) { spec ->
                                when (spec) {
                                    is ActionParamSpec.DurationMinutes -> {
                                        val mins = (intParams[spec.key] ?: spec.defaultMinutes).coerceIn(1, 180)
                                        val presetValues = if (mins in spec.presets) {
                                            spec.presets
                                        } else {
                                            spec.presets + mins
                                        }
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
                                                presetValues.forEach { preset ->
                                                    FilterChip(
                                                        selected = mins == preset,
                                                        onClick = {
                                                            vibrationManager?.vibrateTick()
                                                            intParams = intParams + (spec.key to preset)
                                                            if (titleAuto) {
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
                                        val value = (intParams[spec.key] ?: spec.defaultValue)
                                            .coerceIn(spec.min, spec.max)
                                        Column {
                                            Text(
                                                text = "${spec.label}: $value",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Slider(
                                                value = value.toFloat(),
                                                onValueChange = {
                                                    intParams = intParams + (
                                                        spec.key to it.roundToInt().coerceIn(spec.min, spec.max)
                                                        )
                                                },
                                                valueRange = spec.min.toFloat()..spec.max.toFloat(),
                                                steps = (spec.max - spec.min - 1).coerceAtLeast(0),
                                                modifier = Modifier.semantics {
                                                    stateDescription = "$value"
                                                },
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = "${spec.min}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = "${spec.max}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                    is ActionParamSpec.TextValue -> {
                                        OutlinedTextField(
                                            value = stringParams[spec.key] ?: "",
                                            onValueChange = {
                                                stringParams = stringParams + (
                                                    spec.key to it.take(ACTION_TEXT_PARAM_MAX_LENGTH)
                                                    )
                                            },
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
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Color",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    val colorOptions = if (accentHex in ACTION_COLOR_SWATCHES) {
                                        ACTION_COLOR_SWATCHES
                                    } else {
                                        ACTION_COLOR_SWATCHES + accentHex
                                    }
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        colorOptions.forEach { hex ->
                                            val isSelected = hex == accentHex
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(hex))
                                                    .border(
                                                        width = if (isSelected) 3.dp else 0.dp,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        shape = CircleShape,
                                                    )
                                                    .clickable {
                                                        vibrationManager?.vibrateTick()
                                                        selectedColorHex = hex
                                                    }
                                                    .semantics {
                                                        role = Role.RadioButton
                                                        selected = isSelected
                                                        contentDescription = "Action color"
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        Icons.Rounded.Check,
                                                        null,
                                                        tint = contentOnColorHex(hex),
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "Icon",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        DashboardIconCatalog.actionIcons.forEach { (iconName, icon) ->
                                            val isSelected = selectedIconName == iconName ||
                                                (selectedIconName.isBlank() && template.iconName == iconName)
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(DashShape.Tile)
                                                    .background(
                                                        if (isSelected) {
                                                            accent.copy(alpha = 0.18f)
                                                        } else {
                                                            MaterialTheme.colorScheme.surfaceContainer
                                                        },
                                                    )
                                                    .border(
                                                        width = if (isSelected) 2.dp else 0.dp,
                                                        color = accent,
                                                        shape = DashShape.Tile,
                                                    )
                                                    .clickable {
                                                        vibrationManager?.vibrateTick()
                                                        selectedIconName = iconName
                                                    }
                                                    .semantics {
                                                        role = Role.RadioButton
                                                        selected = isSelected
                                                        contentDescription = iconName
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    icon,
                                                    null,
                                                    tint = if (isSelected) {
                                                        accent
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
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
                                        if (editingActionId != null) {
                                            Text(
                                                text = "Editing keeps this action's current dashboard placement. Its pill pin below can still change.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        } else {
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
                            }

                            item {
                                val otherPinned = existingActions.count { it.pinToPill && it.id != editingActionId }
                                val pinFull = otherPinned >= com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .toggleable(
                                                value = pinToPill,
                                                role = Role.Switch,
                                                enabled = !pinFull || pinToPill,
                                            ) {
                                                vibrationManager?.vibrateTick()
                                                pinToPill = it
                                            }
                                            .padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Pin to Universal Pill", style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                text = when {
                                                    !pillActionsEnabled -> "Pill actions are off — enable them in Pill Studio"
                                                    pinFull && !pinToPill -> "Pill is full (max ${com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS}) — unpin one first"
                                                    else -> "Run this action from the pill"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Switch(
                                            checked = pinToPill,
                                            onCheckedChange = null,
                                            enabled = !pinFull || pinToPill,
                                        )
                                    }
                                    if (template.supportsSilentExecution) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .toggleable(value = openAfterRun, role = Role.Switch) {
                                                    vibrationManager?.vibrateTick()
                                                    openAfterRun = it
                                                }
                                                .padding(vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("Open tool after running", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                            Switch(checked = openAfterRun, onCheckedChange = null)
                                        }
                                    }
                                }
                            }

                            item {
                                Button(
                                    onClick = {
                                        if (!canSave || savedOnce) return@Button
                                        savedOnce = true
                                        vibrationManager?.vibrateClick()
                                        val original = editingActionId?.let { editId ->
                                            existingActions.firstOrNull { it.id == editId }
                                                ?: initialAction?.takeIf { it.id == editId }
                                        }
                                        val entity = CustomActionEntity(
                                            id = editingActionId ?: "act_${UUID.randomUUID()}",
                                            toolRoute = template.toolRoute,
                                            actionTypeId = template.id,
                                            title = trimmedTitle,
                                            subtitle = template.toolName,
                                            iconName = selectedIconName.ifBlank { template.iconName },
                                            colorHex = accentHex,
                                            paramsJson = sanitized.toJson(),
                                            openToolAfterRun = openAfterRun,
                                            pinToPill = pinToPill,
                                            runCount = original?.runCount ?: 0,
                                            lastRunAt = original?.lastRunAt,
                                            createdAt = original?.createdAt ?: System.currentTimeMillis(),
                                        )
                                        val validHomeId = targetHomeId.takeIf { id ->
                                            homes.any { it.id == id }
                                        } ?: activeHomeId.takeIf { id ->
                                            homes.any { it.id == id }
                                        } ?: homes.firstOrNull()?.id
                                        val homeId = if (
                                            editingActionId != null || placementMode == "SAVED_ONLY"
                                        ) {
                                            null
                                        } else {
                                            validHomeId
                                        }
                                        onSaveAction(entity, homeId, placementMode == "WIDGET")
                                        onDismiss()
                                    },
                                    enabled = canSave,
                                    shape = RoundedCornerShape(24.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                ) {
                                    Icon(Icons.Rounded.Check, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        if (editingActionId != null) "Save changes" else "Save action",
                                        fontWeight = FontWeight.Bold,
                                    )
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
                        val query = searchQuery.trim()
                        val filteredSaved = if (query.isEmpty()) {
                            existingActions
                        } else {
                            existingActions.filter { saved ->
                                saved.title.contains(query, ignoreCase = true) ||
                                    saved.subtitle?.contains(query, ignoreCase = true) == true
                            }
                        }
                        val filteredToolNames = grouped.keys.filter { tool ->
                            query.isEmpty() ||
                                tool.contains(query, ignoreCase = true) ||
                                grouped[tool].orEmpty().any { tpl ->
                                    tpl.title.contains(query, ignoreCase = true) ||
                                        tpl.description.contains(query, ignoreCase = true)
                                }
                        }
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.heightIn(max = 440.dp),
                        ) {
                            item {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    label = { Text("Search actions") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                Icon(Icons.Rounded.Close, "Clear search")
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = DashShape.Tile,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (filteredSaved.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Saved actions",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                }
                                items(filteredSaved, key = { it.id }) { saved ->
                                    val accent = Color(saved.colorHex)
                                    Surface(
                                        shape = DashShape.Card,
                                        color = accent.copy(alpha = 0.10f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .bouncyClick {
                                                vibrationManager?.vibrateClick()
                                                // Dismiss first: execution may navigate
                                                // or post feedback, both hidden under the sheet.
                                                onDismiss()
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
                                                    buildString {
                                                        append(saved.subtitle ?: "Tap to run")
                                                        if (saved.pinToPill) append(" · On pill")
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(onClick = {
                                                vibrationManager?.vibrateTick()
                                                onTogglePin(saved, !saved.pinToPill)
                                            }) {
                                                Icon(
                                                    Icons.Rounded.PushPin,
                                                    if (saved.pinToPill) "Unpin ${saved.title} from pill" else "Pin ${saved.title} to pill",
                                                    tint = if (saved.pinToPill) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(onClick = {
                                                vibrationManager?.vibrateTick()
                                                startEditing(saved)
                                            }) {
                                                Icon(Icons.Rounded.Edit, "Edit ${saved.title}", tint = accent)
                                            }
                                            IconButton(onClick = {
                                                onDismiss()
                                                onExecuteAction(saved)
                                            }) {
                                                Icon(Icons.Rounded.PlayArrow, "Run ${saved.title}", tint = accent)
                                            }
                                            IconButton(onClick = {
                                                vibrationManager?.vibrateTick()
                                                deleteCandidate = saved
                                            }) {
                                                Icon(Icons.Rounded.DeleteOutline, "Delete ${saved.title}", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                                item { Spacer(Modifier.height(6.dp)) }
                            }

                            if (query.isEmpty() && existingActions.isEmpty()) {
                                item {
                                    Text(
                                        text = "No saved actions yet. Pick a tool below to create your first 1-tap action.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                }
                            }

                            if (query.isNotEmpty() && filteredSaved.isEmpty() && filteredToolNames.isEmpty()) {
                                item {
                                    Text(
                                        text = "No actions match \"$query\".",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                }
                            }

                            if (filteredToolNames.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Create by tool",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                }
                            }

                            items(filteredToolNames, key = { it }) { tool ->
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

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }

    deleteCandidate?.let { actionToDelete ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete \"${actionToDelete.title}\"?") },
            text = {
                Text("This removes the action and its dashboard tiles. You can undo right after deleting.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteCandidate = null
                        onDeleteActionWithUndo(actionToDelete.id) {
                            scope.launch {
                                val result = snackbarHostState.showSnackbar(
                                    message = "Deleted \"${actionToDelete.title}\"",
                                    actionLabel = "Undo",
                                    duration = SnackbarDuration.Long,
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    onUndoDeleteAction()
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") }
            },
        )
    }
}

private fun normalizedActionPayload(
    template: ToolActionTemplate,
    payload: ActionParamsPayload,
): ActionParamsPayload {
    val ints = mutableMapOf<String, Int>()
    val strs = mutableMapOf<String, String>()
    template.params.forEach { spec ->
        when (spec) {
            is ActionParamSpec.DurationMinutes ->
                ints[spec.key] = (payload.intValues[spec.key] ?: spec.defaultMinutes).coerceIn(1, 180)
            is ActionParamSpec.IntRangeValue ->
                ints[spec.key] = (payload.intValues[spec.key] ?: spec.defaultValue)
                    .coerceIn(spec.min, spec.max)
            is ActionParamSpec.TextValue ->
                strs[spec.key] = (payload.stringValues[spec.key] ?: spec.defaultValue).trim()
        }
    }
    return ActionParamsPayload(intValues = ints, stringValues = strs)
}

private fun actionParamsSummary(template: ToolActionTemplate, payload: ActionParamsPayload): String =
    template.params.mapNotNull { spec ->
        when (spec) {
            is ActionParamSpec.DurationMinutes ->
                payload.intValues[spec.key]?.let { "${it}m" }
            is ActionParamSpec.IntRangeValue ->
                payload.intValues[spec.key]?.let { "$it" }
            is ActionParamSpec.TextValue ->
                payload.stringValues[spec.key]?.trim()?.takeIf { it.isNotEmpty() }
        }
    }.joinToString(" · ")

private fun contentOnColorHex(hex: Long): Color {
    val red = ((hex shr 16) and 0xFF) / 255f
    val green = ((hex shr 8) and 0xFF) / 255f
    val blue = (hex and 0xFF) / 255f
    val luminance = 0.299f * red + 0.587f * green + 0.114f * blue
    return if (luminance > 0.6f) Color.Black else Color.White
}
