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

import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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

private val ACTION_SWATCH_NAMES: Map<Long, String> = mapOf(
    0xFF43A047L to "Green",
    0xFFFF5252L to "Red",
    0xFFFB8C00L to "Orange",
    0xFFFFD600L to "Yellow",
    0xFFD81B60L to "Pink",
    0xFF8E24AAL to "Purple",
    0xFF1976D2L to "Blue",
    0xFF00ACC1L to "Cyan",
    0xFF00897BL to "Teal",
    0xFF546E7AL to "Gray",
    0xFF6F4E37L to "Brown",
)

private val ACTION_ICON_NAMES: Map<String, String> = mapOf(
    "bolt" to "Bolt",
    "timer" to "Timer",
    "play" to "Play",
    "mic" to "Microphone",
    "flashlight" to "Flashlight",
    "note" to "Note",
    "task" to "Task",
    "coffee" to "Coffee",
    "pomodoro" to "Pomodoro",
    "qr" to "QR code",
    "music" to "Music",
    "key" to "Key",
    "cleaning" to "Cleaning",
    "ai" to "AI",
    "compass" to "Compass",
    "calculate" to "Calculator",
    "download" to "Download",
    "speed" to "Speed",
)

private fun actionIconHumanName(iconName: String): String =
    ACTION_ICON_NAMES[iconName] ?: iconName.replaceFirstChar { it.uppercase() }

private data class DraftSnapshot(
    val templateId: String?,
    val intParams: Map<String, Int>,
    val stringParams: Map<String, String>,
    val title: String,
    val colorHex: Long,
    val iconName: String,
    val placementMode: String,
    val homeId: String,
    val pinToPill: Boolean,
    val openAfterRun: Boolean,
)

/**
 * Rotation/process-death saver for [DraftSnapshot]: params ride as one
 * normalized JSON string (parsed back via [ActionParamsPayload.fromJson]),
 * everything else as primitives. Null snapshot saves as null.
 */
private val DraftSnapshotSaver: Saver<DraftSnapshot?, List<Any?>> = Saver(
    save = { snapshot ->
        snapshot?.let { snap ->
            listOf(
                snap.templateId ?: "",
                ActionParamsPayload(
                    intValues = snap.intParams,
                    stringValues = snap.stringParams,
                ).toJson(),
                snap.title,
                snap.colorHex,
                snap.iconName,
                snap.placementMode,
                snap.homeId,
                snap.pinToPill,
                snap.openAfterRun,
            )
        }
    },
    restore = { saved ->
        if (saved.size < 9) {
            null
        } else {
            val payload = ActionParamsPayload.fromJson(saved[1] as? String ?: "")
            DraftSnapshot(
                templateId = (saved[0] as? String)?.takeIf { it.isNotEmpty() },
                intParams = payload.intValues,
                stringParams = payload.stringValues,
                title = saved[2] as? String ?: "",
                colorHex = saved[3] as? Long ?: 0L,
                iconName = saved[4] as? String ?: "",
                placementMode = saved[5] as? String ?: "",
                homeId = saved[6] as? String ?: "",
                pinToPill = saved[7] as? Boolean ?: false,
                openAfterRun = saved[8] as? Boolean ?: false,
            )
        }
    },
)

private data class LastTemplateDefaults(
    val templateId: String,
    @androidx.annotation.StringRes val defaultTitleRes: Int,
    val defaultColorHex: Long,
    val defaultIconName: String,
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
    executingIds: Set<String> = emptySet(),
    onPinActionToHomeClick: (String) -> Unit = {},
    onReorderActions: (List<String>) -> Unit = {},
    allTools: List<ToolItem> = emptyList(),
    initialToolRoute: String? = null,
) {
    val vibrationManager = LocalVibrationManager.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    val performanceMode = LocalPerformanceMode.current
    val context = androidx.compose.ui.platform.LocalContext.current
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
    var selectedToolNameRes by rememberSaveable(initialAction?.id) { mutableIntStateOf(initialTemplate?.toolNameRes ?: 0) }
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
    var menuForId by remember { mutableStateOf<String?>(null) }
    var draftSnapshot by rememberSaveable(stateSaver = DraftSnapshotSaver) {
        mutableStateOf(
            if (initialAction != null && initialTemplate != null) {
                DraftSnapshot(
                    templateId = initialTemplate.id,
                    intParams = initialNormalized.intValues,
                    stringParams = initialNormalized.stringValues,
                    title = initialAction.title,
                    colorHex = initialAction.colorHex,
                    iconName = initialAction.iconName,
                    placementMode = "SAVED_ONLY",
                    homeId = activeHomeId,
                    pinToPill = initialAction.pinToPill,
                    openAfterRun = initialAction.openToolAfterRun,
                )
            } else {
                null
            },
        )
    }
    var showDiscardConfirm by rememberSaveable { mutableStateOf(false) }
    var pendingDiscardDismiss by rememberSaveable { mutableStateOf(false) }
    // Defaults of the last template shown in configure; survives performBack
    // clearing selectedTemplateId so re-pick adoption can still compare
    // against them. Seeded from the parent-opened template when present.
    var lastTemplateDefaults by remember {
        mutableStateOf(
            initialTemplate?.let { tpl ->
                LastTemplateDefaults(tpl.id, tpl.titleRes, tpl.defaultColorHex, tpl.iconName)
            },
        )
    }

    // Per-step saveable list states (rememberLazyListState is saveable).
    val step1ListState = rememberLazyListState()
    val step2ListState = rememberLazyListState()
    val configureListState = rememberLazyListState()

    fun captureSnapshot() {
        draftSnapshot = DraftSnapshot(
            templateId = selectedTemplateId,
            intParams = intParams,
            stringParams = stringParams,
            title = customTitle,
            colorHex = selectedColorHex,
            iconName = selectedIconName,
            placementMode = placementMode,
            homeId = targetHomeId,
            pinToPill = pinToPill,
            openAfterRun = openAfterRun,
        )
    }

    // homeId is stored in the snapshot but not dirty-compared: the async
    // homes fix-up can legitimately retarget it after capture.
    val isConfigureDirty: Boolean = draftSnapshot?.let { snapshot ->
        selectedTemplate != null && (
            snapshot.templateId != selectedTemplateId ||
                snapshot.intParams != intParams ||
                snapshot.stringParams != stringParams ||
                snapshot.title != customTitle ||
                snapshot.colorHex != selectedColorHex ||
                snapshot.iconName != selectedIconName ||
                snapshot.placementMode != placementMode ||
                snapshot.pinToPill != pinToPill ||
                snapshot.openAfterRun != openAfterRun
            )
    } ?: false

    LaunchedEffect(homes, activeHomeId) {
        if (homes.isNotEmpty() && homes.none { it.id == targetHomeId }) {
            targetHomeId = homes.firstOrNull { it.id == activeHomeId }?.id ?: homes.first().id
        }
    }

    fun applyAutoTitleForMinutes(minutes: Int) {
        if (titleAuto) {
            customTitle = context.getString(R.string.st_Actions_StartTimerTitle, minutes)
        }
    }

    fun selectTemplate(tpl: ToolActionTemplate) {
        // Same-id re-pick is a no-op: preserve params/color/icon/label.
        if (tpl.id == selectedTemplateId && selectedTemplate != null) return
        val oldTemplate = selectedTemplate
        // When configure was cleared by back navigation, fall back to the
        // last shown template's defaults for the adoption comparisons.
        val oldDefaults = oldTemplate?.let { old ->
            LastTemplateDefaults(old.id, old.titleRes, old.defaultColorHex, old.iconName)
        } ?: lastTemplateDefaults
        // Adopt new template defaults only when the current look was never
        // customized away from the old template's defaults.
        val colorWasDefault = oldDefaults == null || selectedColorHex == 0L ||
            selectedColorHex == oldDefaults.defaultColorHex
        val iconWasDefault = oldDefaults == null || selectedIconName.isBlank() ||
            selectedIconName == oldDefaults.defaultIconName
        selectedTemplateId = tpl.id
        selectedToolNameRes = tpl.toolNameRes
        if (titleAuto) {
            customTitle = context.getString(tpl.titleRes)
        } else if (editingActionId == null && oldTemplate == null) {
            // Keep the user's label when re-picking a trigger while editing.
            customTitle = context.getString(tpl.titleRes)
            titleAuto = true
        }
        openAfterRun = !tpl.supportsSilentExecution
        if (colorWasDefault) selectedColorHex = tpl.defaultColorHex
        if (iconWasDefault) selectedIconName = tpl.iconName
        savedOnce = false
        val defaults = normalizedActionPayload(tpl, ActionParamsPayload())
        intParams = defaults.intValues
        stringParams = defaults.stringValues
        lastTemplateDefaults = LastTemplateDefaults(
            tpl.id,
            tpl.titleRes,
            tpl.defaultColorHex,
            tpl.iconName,
        )
        if (oldTemplate == null) captureSnapshot()
    }

    fun startEditing(action: CustomActionEntity) {
        val tpl = ToolActionRegistry.findById(action.actionTypeId) ?: return
        editingActionId = action.id
        selectedTemplateId = tpl.id
        selectedToolNameRes = tpl.toolNameRes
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
        lastTemplateDefaults = LastTemplateDefaults(
            tpl.id,
            tpl.titleRes,
            tpl.defaultColorHex,
            tpl.iconName,
        )
        captureSnapshot()
    }

    fun performBack() {
        when {
            selectedTemplate != null && editingActionId != null -> {
                // Back from configure while editing returns to the saved list.
                selectedTemplateId = null
                selectedToolNameRes = 0
                editingActionId = null
            }
            selectedTemplate != null -> {
                selectedTemplateId = null
                // Single-template tools were flattened straight to configure,
                // so there is no template step to return to.
                if (selectedToolNameRes == 0 ||
                    grouped[selectedToolNameRes].orEmpty().size == 1
                ) {
                    selectedToolNameRes = 0
                    editingActionId = null
                }
            }
            selectedToolNameRes != 0 -> {
                selectedToolNameRes = 0
                editingActionId = null
            }
            else -> onDismiss()
        }
    }

    fun handleBack() {
        if (showDiscardConfirm) return
        if (selectedTemplate != null && isConfigureDirty) {
            pendingDiscardDismiss = false
            showDiscardConfirm = true
        } else {
            performBack()
        }
    }

    LaunchedEffect(initialToolRoute) {
        val route = initialToolRoute ?: return@LaunchedEffect
        if (selectedTemplate != null || selectedToolNameRes != 0) return@LaunchedEffect
        val seeded = ToolActionRegistry.templatesForRoute(route)
        val templates = seeded.ifEmpty {
            ToolActionRegistry.templates.filter { tpl ->
                tpl.toolRoute == route ||
                    route.startsWith(tpl.toolRoute.substringBefore('?'))
            }
        }
        if (templates.size == 1) {
            val tpl = templates.first()
            selectedToolNameRes = tpl.toolNameRes
            selectTemplate(tpl)
        } else if (templates.isNotEmpty()) {
            selectedToolNameRes = templates.first().toolNameRes
        }
    }

    val studioSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = {
            if (selectedTemplate != null && isConfigureDirty) {
                pendingDiscardDismiss = true
                showDiscardConfirm = true
            } else {
                onDismiss()
            }
        },
        sheetState = studioSheetState,
        shape = DashShape.Sheet,
        containerColor = if (glassEnabled) {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        // Registered inside the sheet dialog so the activity back dispatcher
        // reaches this handler instead of the dialog's own dismiss path.
        BackHandler(enabled = true) {
            handleBack()
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selectedTemplate != null || selectedToolNameRes != 0) {
                        IconButton(
                            onClick = {
                                vibrationManager?.vibrateTick()
                                handleBack()
                            }
                        ) {
                            Icon(Icons.Rounded.ArrowBack, stringResource(R.string.st_Actions_Back))
                        }
                    }
                    Column {
                        Text(
                            text = when {
                                selectedTemplate != null ->
                                    stringResource(if (editingActionId != null) R.string.st_Actions_EditTitle else R.string.st_Actions_ConfigureTitle)
                                selectedToolNameRes != 0 -> stringResource(selectedToolNameRes)
                                else -> stringResource(R.string.st_Actions_Title)
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = when {
                                selectedTemplate != null -> stringResource(R.string.st_Actions_CustomizeSubtitle)
                                selectedToolNameRes != 0 -> stringResource(R.string.st_Actions_PickForTool, stringResource(selectedToolNameRes))
                                else -> stringResource(R.string.st_Actions_DefaultSubtitle)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            val configureTemplateForFooter = selectedTemplate
            val footerAccentHex = configureTemplateForFooter?.let { tpl ->
                selectedColorHex.takeIf { it != 0L } ?: tpl.defaultColorHex
            } ?: 0L
            val footerAccent = resolvedAccent(footerAccentHex)
            val footerTrimmedTitle = customTitle.trim()
            val footerSanitized = configureTemplateForFooter?.let { tpl ->
                normalizedActionPayload(
                    tpl,
                    ActionParamsPayload(intValues = intParams, stringValues = stringParams),
                )
            } ?: ActionParamsPayload()
            val draftFingerprint = footerSanitized.toJson()
            val footerExactDuplicate = remember(
                existingActions,
                configureTemplateForFooter?.id,
                footerTrimmedTitle,
                draftFingerprint,
                editingActionId,
            ) {
                configureTemplateForFooter != null &&
                    footerTrimmedTitle.isNotEmpty() && existingActions.any { other ->
                        other.id != editingActionId &&
                            other.actionTypeId == configureTemplateForFooter.id &&
                            other.title.trim().equals(footerTrimmedTitle, ignoreCase = true) &&
                            normalizedActionPayload(
                                configureTemplateForFooter,
                                ActionParamsPayload.fromJson(other.paramsJson),
                            ) == footerSanitized
                    }
            }
            val footerCanSave = configureTemplateForFooter != null &&
                footerTrimmedTitle.isNotEmpty() && !footerExactDuplicate && !savedOnce
            val stepIndex = when {
                selectedTemplate != null -> 2
                selectedToolNameRes != 0 -> 1
                else -> 0
            }

            AnimatedContent(
                targetState = stepIndex,
                // Configure step: take the Column's remaining height (header
                // and footer are measured first) so the pinned footer never
                // starves the list. fill=false lets Steps 1-2 keep wrapping.
                modifier = if (stepIndex == 2) Modifier.weight(1f, fill = false) else Modifier,
                transitionSpec = {
                    val direction = if (targetState >= initialState) 1 else -1
                    (fadeIn() + slideInHorizontally { direction * it / 3 }) togetherWith
                        (fadeOut() + slideOutHorizontally { -direction * it / 3 })
                },
                label = "actionsStudioStep",
            ) { step ->
                when {
                    // Step 3: Configure selected action
                    step == 2 && selectedTemplate != null -> {
                        val template = selectedTemplate!!
                        val accentHex = selectedColorHex.takeIf { it != 0L } ?: template.defaultColorHex
                        val accent = resolvedAccent(accentHex)
                        val trimmedTitle = footerTrimmedTitle
                        val sanitized = footerSanitized
                        val exactDuplicate = footerExactDuplicate
                        val sameLabelExists = trimmedTitle.isNotEmpty() && existingActions.any { other ->
                            other.id != editingActionId &&
                                other.title.trim().equals(trimmedTitle, ignoreCase = true)
                        }
                        val canSave = footerCanSave
                        val previewSummary = actionParamsSummary(template, sanitized)
                        LazyColumn(
                            state = configureListState,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(bottom = DashSpace.Xl),
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (performanceMode) Modifier
                                    else Modifier.fadingEdges(
                                        configureListState,
                                        top = DashSpace.M,
                                        bottom = DashSpace.Xxl,
                                    ),
                                ),
                        ) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = stringResource(R.string.st_Actions_Preview),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.semantics { heading() },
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
                                            ToolIconWell(
                                                icon = DashboardIconCatalog.resolve(
                                                    selectedIconName.ifBlank { template.iconName },
                                                    Icons.Rounded.Bolt,
                                                ),
                                                wellSize = 38.dp,
                                                tint = accent,
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = trimmedTitle.ifEmpty { stringResource(template.titleRes) },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = if (previewSummary.isEmpty()) {
                                                        stringResource(template.toolNameRes)
                                                    } else {
                                                        stringResource(R.string.st_Actions_PreviewSummary, stringResource(template.toolNameRes), previewSummary)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                )
                                            }
                                            if (pinToPill) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Box(
                                                        Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(accent),
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = stringResource(R.string.st_Actions_PillBadge),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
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
                                    label = { Text(stringResource(R.string.st_Actions_LabelField)) },
                                    singleLine = true,
                                    isError = titleError,
                                    supportingText = {
                                        Text(
                                            when {
                                                trimmedTitle.isEmpty() ->
                                                    stringResource(R.string.st_Actions_LabelEmpty)
                                                exactDuplicate ->
                                                    stringResource(R.string.st_Actions_LabelDuplicateExact)
                                                sameLabelExists ->
                                                    stringResource(R.string.st_Actions_LabelDuplicateSame)
                                                else ->
                                                    stringResource(R.string.st_Actions_LabelCount, trimmedTitle.length, ACTION_TITLE_MAX_LENGTH)
                                            },
                                        )
                                    },
                                    shape = DashShape.Tile,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            items(template.params, key = { it.key }) { spec ->
                                when (spec) {
                                    is ActionParamSpec.DurationMinutes -> {
                                        val mins = (intParams[spec.key] ?: spec.defaultMinutes)
                                            .coerceIn(spec.minMinutes, spec.maxMinutes)
                                        val presetValues = if (mins in spec.presets) {
                                            spec.presets
                                        } else {
                                            spec.presets + mins
                                        }
                                        Column {
                                            Text(
                                                text = stringResource(R.string.st_Actions_DurationValue, stringResource(spec.labelRes), mins),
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
                                                            applyAutoTitleForMinutes(preset)
                                                        },
                                                        label = { Text(stringResource(R.string.st_Actions_MinutesPreset, preset)) },
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                text = "$mins min",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Slider(
                                                value = mins.toFloat(),
                                                onValueChange = { raw ->
                                                    val rounded = raw.roundToInt()
                                                        .coerceIn(spec.minMinutes, spec.maxMinutes)
                                                    intParams = intParams + (spec.key to rounded)
                                                    applyAutoTitleForMinutes(rounded)
                                                },
                                                valueRange = spec.minMinutes.toFloat()..spec.maxMinutes.toFloat(),
                                                steps = if (spec.maxMinutes - spec.minMinutes > 60) {
                                                    0
                                                } else {
                                                    (spec.maxMinutes - spec.minMinutes - 1).coerceAtLeast(0)
                                                },
                                                modifier = Modifier.semantics {
                                                    stateDescription = "$mins min"
                                                },
                                            )
                                        }
                                    }
                                    is ActionParamSpec.IntRangeValue -> {
                                        val value = (intParams[spec.key] ?: spec.defaultValue)
                                            .coerceIn(spec.min, spec.max)
                                        Column {
                                            Text(
                                                text = stringResource(R.string.st_Actions_ValueLabel, stringResource(spec.labelRes), value),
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
                                        val textValue = stringParams[spec.key] ?: ""
                                        OutlinedTextField(
                                            value = textValue,
                                            onValueChange = {
                                                stringParams = stringParams + (
                                                    spec.key to it.take(ACTION_TEXT_PARAM_MAX_LENGTH)
                                                    )
                                            },
                                            label = { Text(stringResource(spec.labelRes)) },
                                            placeholder = {
                                                if (spec.placeholderRes != 0) {
                                                    Text(stringResource(spec.placeholderRes))
                                                }
                                            },
                                            supportingText = {
                                                Text("${textValue.length}/$ACTION_TEXT_PARAM_MAX_LENGTH")
                                            },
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
                                        text = stringResource(R.string.st_Actions_Color),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.semantics { heading() },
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
                                            val swatchName = ACTION_SWATCH_NAMES[hex]
                                                ?: stringResource(R.string.st_Actions_ColorCd)
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clickable(role = Role.RadioButton) {
                                                        vibrationManager?.vibrateTick()
                                                        selectedColorHex = hex
                                                    }
                                                    .semantics {
                                                        selected = isSelected
                                                        contentDescription = swatchName
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(CircleShape)
                                                        .background(resolvedAccent(hex))
                                                        .border(
                                                            width = if (isSelected) 3.dp else 0.dp,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            shape = CircleShape,
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (isSelected) {
                                                        Icon(
                                                            Icons.Rounded.Check,
                                                            null,
                                                            tint = onAccent(resolvedAccent(hex)),
                                                            modifier = Modifier.size(20.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.st_Actions_Icon),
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
                                                    .size(48.dp)
                                                    .clickable(role = Role.RadioButton) {
                                                        vibrationManager?.vibrateTick()
                                                        selectedIconName = iconName
                                                    }
                                                    .semantics {
                                                        selected = isSelected
                                                        contentDescription = actionIconHumanName(iconName)
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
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
                                                        ),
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
                            }

                            item {
                                Surface(
                                    shape = DashShape.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(
                                            text = stringResource(R.string.st_Actions_Placement),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        if (editingActionId != null) {
                                            Text(
                                                text = stringResource(R.string.st_Actions_PlacementEditingHint),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        } else {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(
                                                "BUTTON" to R.string.st_Actions_PlacementButton,
                                                "WIDGET" to R.string.st_Actions_PlacementWidget,
                                                "SAVED_ONLY" to R.string.st_Actions_PlacementSaveOnly,
                                            ).forEach { (key, labelRes) ->
                                                FilterChip(
                                                    selected = placementMode == key,
                                                    onClick = {
                                                        vibrationManager?.vibrateTick()
                                                        placementMode = key
                                                    },
                                                    label = { Text(stringResource(labelRes)) },
                                                )
                                            }
                                        }

                                        if (placementMode != "SAVED_ONLY" && homes.size > 1) {
                                            Spacer(Modifier.height(10.dp))
                                            Text(
                                                text = stringResource(R.string.st_Actions_TargetHome),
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
                                            Text(stringResource(R.string.st_Actions_PinToPill), style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                text = when {
                                                    !pillActionsEnabled -> stringResource(R.string.st_Actions_PillOffHint)
                                                    pinFull && !pinToPill -> stringResource(R.string.st_Actions_PillFullHint, com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS)
                                                    else -> stringResource(R.string.st_Actions_RunFromPillHint)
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
                                            Text(stringResource(R.string.st_Actions_OpenAfterRun), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                            Switch(checked = openAfterRun, onCheckedChange = null)
                                        }
                                    }
                                }
                            }

                        }
                    }

                    // Step 2: Pick action for selected tool
                    step == 1 && selectedToolNameRes != 0 -> {
                        val toolTemplates = grouped[selectedToolNameRes].orEmpty()
                        LazyColumn(
                            state = step2ListState,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .heightIn(max = 420.dp)
                                .then(
                                    if (performanceMode) Modifier
                                    else Modifier.fadingEdges(
                                        step2ListState,
                                        top = DashSpace.M,
                                        bottom = DashSpace.Xxl,
                                    ),
                                ),
                        ) {
                            items(toolTemplates, key = { it.id }) { tpl ->
                                val accent = resolvedAccent(tpl.defaultColorHex)
                                val variants = existingActions.filter { it.actionTypeId == tpl.id }
                                Surface(
                                    shape = DashShape.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(placementSpec = DashMotion.spatial())
                                        .bouncyClick {
                                            vibrationManager?.vibrateTick()
                                            selectTemplate(tpl)
                                        },
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            ToolIconWell(
                                                icon = DashboardIconCatalog.resolve(tpl.iconName, Icons.Rounded.Bolt),
                                                wellSize = 42.dp,
                                                tint = accent,
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(stringResource(tpl.titleRes), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Text(
                                                    stringResource(tpl.descriptionRes),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (variants.isNotEmpty()) {
                                            Spacer(Modifier.height(10.dp))
                                            Row(
                                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                variants.forEach { variant ->
                                                    AssistChip(
                                                        onClick = {
                                                            vibrationManager?.vibrateTick()
                                                            startEditing(variant)
                                                        },
                                                        label = {
                                                            Text(
                                                                variant.title,
                                                                maxLines = 1,
                                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                            )
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Step 1: Browse tools + Saved actions
                    else -> {
                        val query = searchQuery.trim()
                        val sortedSaved = existingActions.sortedWith(
                            compareBy({ it.sortOrder }, { it.createdAt }, { it.id }),
                        )
                        val pinnedSavedCount = sortedSaved.count { it.pinToPill }
                        val filteredSaved = if (query.isEmpty()) {
                            sortedSaved
                        } else {
                            sortedSaved.filter { saved ->
                                saved.title.contains(query, ignoreCase = true) ||
                                    saved.subtitle?.contains(query, ignoreCase = true) == true
                            }
                        }
                        val filteredToolNames = grouped.keys.filter { tool ->
                            query.isEmpty() ||
                                stringResource(tool).contains(query, ignoreCase = true) ||
                                grouped[tool].orEmpty().any { tpl ->
                                    stringResource(tpl.titleRes).contains(query, ignoreCase = true) ||
                                        stringResource(tpl.descriptionRes).contains(query, ignoreCase = true)
                                }
                        }
                        // Index of the "Create by tool" header in this list:
                        // search field, [saved header + rows + spacer],
                        // [empty state | no-match], then the header below.
                        val createHeaderIndex = 1 +
                            (if (filteredSaved.isNotEmpty()) filteredSaved.size + 2 else 0) +
                            (if (query.isEmpty() && existingActions.isEmpty()) 1 else 0) +
                            (if (query.isNotEmpty() && filteredSaved.isEmpty() &&
                                filteredToolNames.isEmpty()
                            ) 1 else 0)
                        LazyColumn(
                            state = step1ListState,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .heightIn(max = 440.dp)
                                .then(
                                    if (performanceMode) Modifier
                                    else Modifier.fadingEdges(
                                        step1ListState,
                                        top = DashSpace.M,
                                        bottom = DashSpace.Xxl,
                                    ),
                                ),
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
                                                Icon(Icons.Rounded.Close, stringResource(R.string.cd_Whisper_ClearSearch))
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
                                    Column {
                                        Text(
                                            text = "${stringResource(R.string.st_Actions_SavedActions)} · ${filteredSaved.size}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .padding(vertical = 4.dp)
                                                .semantics { heading() },
                                        )
                                        if (pinnedSavedCount > 0) {
                                            Text(
                                                text = "$pinnedSavedCount of ${com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS} on pill",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                items(filteredSaved, key = { it.id }) { saved ->
                                    val accent = resolvedAccent(saved.colorHex)
                                    val isExecuting = executingIds.contains(saved.id)
                                    val savedIndex = sortedSaved.indexOfFirst { it.id == saved.id }
                                    val pillFull = pinnedSavedCount >=
                                        com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS
                                    val savedTemplate = ToolActionRegistry.findById(saved.actionTypeId)
                                    val savedSummary = savedTemplate?.let { tpl ->
                                        actionParamsSummary(
                                            tpl,
                                            normalizedActionPayload(
                                                tpl,
                                                ActionParamsPayload.fromJson(saved.paramsJson),
                                            ),
                                        )
                                    }.orEmpty()
                                    Surface(
                                        shape = DashShape.Card,
                                        color = accent.copy(alpha = 0.10f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem(placementSpec = DashMotion.spatial())
                                            .bouncyClick(enabled = !isExecuting) {
                                                vibrationManager?.vibrateTick()
                                                startEditing(saved)
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            ToolIconWell(
                                                icon = DashboardIconCatalog.resolve(saved.iconName, Icons.Rounded.Bolt),
                                                wellSize = 38.dp,
                                                tint = accent,
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    saved.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                )
                                                val onPillSuffix = stringResource(R.string.st_Actions_OnPillSuffix)
                                                val tapToRunText = stringResource(R.string.st_Dashboard_TapToRun)
                                                Text(
                                                    buildString {
                                                        append(saved.subtitle ?: tapToRunText)
                                                        if (savedSummary.isNotEmpty()) {
                                                            append(" \u00b7 ")
                                                            append(savedSummary)
                                                        }
                                                        if (saved.pinToPill) append(onPillSuffix)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    vibrationManager?.vibrateTick()
                                                    // Dismiss first: execution may navigate
                                                    // or post feedback, both hidden under the sheet.
                                                    onDismiss()
                                                    onExecuteAction(saved)
                                                },
                                                enabled = !isExecuting,
                                            ) {
                                                if (isExecuting) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(20.dp),
                                                        color = accent,
                                                        strokeWidth = 2.dp,
                                                    )
                                                } else {
                                                    Icon(
                                                        Icons.Rounded.PlayArrow,
                                                        stringResource(R.string.st_Actions_RunActionCd, saved.title),
                                                        tint = accent,
                                                    )
                                                }
                                            }
                                            Box {
                                                IconButton(
                                                    onClick = { menuForId = saved.id },
                                                    enabled = !isExecuting,
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.MoreVert,
                                                        "More options for ${saved.title}",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = menuForId == saved.id,
                                                    onDismissRequest = { menuForId = null },
                                                ) {
                                                    val pinEnabled = saved.pinToPill || !pillFull
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                if (saved.pinToPill) {
                                                                    stringResource(
                                                                        R.string.st_Actions_UnpinFromPill,
                                                                        saved.title,
                                                                    )
                                                                } else {
                                                                    stringResource(R.string.st_Actions_PinToPill)
                                                                },
                                                            )
                                                        },
                                                        enabled = pinEnabled,
                                                        onClick = {
                                                            menuForId = null
                                                            vibrationManager?.vibrateTick()
                                                            onTogglePin(saved, !saved.pinToPill)
                                                        },
                                                    )
                                                    if (!saved.pinToPill && pillFull) {
                                                        DropdownMenuItem(
                                                            text = { Text("Pill full (${com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS} max)") },
                                                            enabled = false,
                                                            onClick = {},
                                                        )
                                                    }
                                                    DropdownMenuItem(
                                                        text = { Text("Move up") },
                                                        enabled = savedIndex > 0,
                                                        onClick = {
                                                            menuForId = null
                                                            vibrationManager?.vibrateTick()
                                                            if (savedIndex > 0) {
                                                                val reordered = sortedSaved.toMutableList()
                                                                val moved = reordered.removeAt(savedIndex)
                                                                reordered.add(savedIndex - 1, moved)
                                                                onReorderActions(reordered.map { it.id })
                                                            }
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Move down") },
                                                        enabled = savedIndex >= 0 && savedIndex < sortedSaved.lastIndex,
                                                        onClick = {
                                                            menuForId = null
                                                            vibrationManager?.vibrateTick()
                                                            if (savedIndex >= 0 && savedIndex < sortedSaved.lastIndex) {
                                                                val reordered = sortedSaved.toMutableList()
                                                                val moved = reordered.removeAt(savedIndex)
                                                                reordered.add(savedIndex + 1, moved)
                                                                onReorderActions(reordered.map { it.id })
                                                            }
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Pin to home screen") },
                                                        onClick = {
                                                            menuForId = null
                                                            vibrationManager?.vibrateTick()
                                                            onPinActionToHomeClick(saved.id)
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(R.string.st_Actions_EditActionCd, saved.title)) },
                                                        onClick = {
                                                            menuForId = null
                                                            vibrationManager?.vibrateTick()
                                                            startEditing(saved)
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                stringResource(R.string.st_Actions_DeleteActionCd, saved.title),
                                                                color = MaterialTheme.colorScheme.error,
                                                            )
                                                        },
                                                        onClick = {
                                                            menuForId = null
                                                            vibrationManager?.vibrateTick()
                                                            deleteCandidate = saved
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                item { Spacer(Modifier.height(6.dp)) }
                            }

                            if (query.isEmpty() && existingActions.isEmpty()) {
                                item {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        ToolIconWell(
                                            icon = Icons.Rounded.Bolt,
                                            wellSize = 48.dp,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = stringResource(R.string.st_Actions_NoSavedYet),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        )
                                        FilledTonalButton(
                                            onClick = {
                                                vibrationManager?.vibrateTick()
                                                scope.launch {
                                                    step1ListState.animateScrollToItem(createHeaderIndex)
                                                }
                                            },
                                        ) {
                                            Text("Create your first action")
                                        }
                                    }
                                }
                            }

                            if (query.isNotEmpty() && filteredSaved.isEmpty() && filteredToolNames.isEmpty()) {
                                item {
                                    Text(
                                        text = stringResource(R.string.st_Actions_NoMatchQuery, query),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                }
                            }

                            if (filteredToolNames.isNotEmpty()) {
                                item {
                                    Text(
                                        text = stringResource(R.string.st_Actions_CreateByTool),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .padding(vertical = 4.dp)
                                            .semantics { heading() },
                                    )
                                }
                            }

                            items(filteredToolNames, key = { it }) { tool ->
                                val list = grouped[tool].orEmpty()
                                val first = list.first()
                                val accent = resolvedAccent(first.defaultColorHex)
                                val catalogTool = allTools.firstOrNull { catalog ->
                                    catalog.route == first.toolRoute ||
                                        first.toolRoute.startsWith(
                                            catalog.route.substringBefore('?') + "?",
                                        )
                                }
                                Surface(
                                    shape = DashShape.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(placementSpec = DashMotion.spatial())
                                        .bouncyClick {
                                            vibrationManager?.vibrateTick()
                                            // Flatten on the grouped list Step 2
                                            // would show, not a route subset.
                                            if (list.size == 1) {
                                                selectedToolNameRes = tool
                                                selectTemplate(list.first())
                                            } else {
                                                selectedToolNameRes = tool
                                            }
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ToolIconWell(
                                            icon = catalogTool?.icon
                                                ?: DashboardIconCatalog.resolve(first.iconName, Icons.Rounded.Bolt),
                                            wellSize = 40.dp,
                                            tint = if (catalogTool != null &&
                                                catalogTool.color != Color.Unspecified
                                            ) {
                                                catalogTool.color
                                            } else {
                                                accent
                                            },
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(stringResource(tool), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                stringResource(if (list.size == 1) R.string.st_Actions_ActionCountOne else R.string.st_Actions_ActionCountMany, list.size),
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

            if (configureTemplateForFooter != null) {
                val tpl = configureTemplateForFooter
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = DashShape.Card,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = {
                                vibrationManager?.vibrateTick()
                                handleBack()
                            },
                        ) {
                            Text(stringResource(R.string.st_Common_Cancel))
                        }
                        Button(
                            onClick = {
                                if (!footerCanSave || savedOnce) return@Button
                                savedOnce = true
                                vibrationManager?.vibrateClick()
                                val original = editingActionId?.let { editId ->
                                    existingActions.firstOrNull { it.id == editId }
                                        ?: initialAction?.takeIf { it.id == editId }
                                }
                                val entity = CustomActionEntity(
                                    id = editingActionId ?: "act_${UUID.randomUUID()}",
                                    toolRoute = tpl.toolRoute,
                                    actionTypeId = tpl.id,
                                    title = footerTrimmedTitle,
                                    subtitle = context.getString(tpl.toolNameRes),
                                    iconName = selectedIconName.ifBlank { tpl.iconName },
                                    colorHex = footerAccentHex,
                                    paramsJson = footerSanitized.toJson(),
                                    openToolAfterRun = openAfterRun,
                                    pinToPill = pinToPill,
                                    runCount = original?.runCount ?: 0,
                                    lastRunAt = original?.lastRunAt,
                                    createdAt = original?.createdAt ?: System.currentTimeMillis(),
                                    sortOrder = original?.sortOrder
                                        ?: (existingActions.maxOfOrNull { it.sortOrder } ?: -1) + 1,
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
                            enabled = footerCanSave,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = footerAccent,
                                contentColor = onAccent(footerAccent),
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                        ) {
                            Icon(Icons.Rounded.Check, null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(
                                    if (editingActionId != null) {
                                        R.string.st_Actions_SaveChanges
                                    } else {
                                        R.string.st_Actions_SaveAction
                                    },
                                ),
                                fontWeight = FontWeight.Bold,
                            )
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
        val deletedMessage = stringResource(R.string.st_Actions_DeletedMessage, actionToDelete.title)
        val undoLabel = stringResource(R.string.st_TodoScreen_undo)
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(stringResource(R.string.st_Actions_DeleteQuestion, actionToDelete.title)) },
            text = {
                Text(stringResource(R.string.st_Actions_DeleteBody))
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteCandidate = null
                        onDeleteActionWithUndo(actionToDelete.id) {
                            scope.launch {
                                val result = snackbarHostState.showSnackbar(
                                    message = deletedMessage,
                                    actionLabel = undoLabel,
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
                ) { Text(stringResource(R.string.lw_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text(stringResource(R.string.st_Common_Cancel)) }
            },
        )
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = {
                showDiscardConfirm = false
                scope.launch { studioSheetState.show() }
            },
            title = { Text("Discard changes?") },
            text = { Text("Your edits to this action have not been saved.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardConfirm = false
                        if (pendingDiscardDismiss) {
                            onDismiss()
                        } else {
                            performBack()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text("Discard") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDiscardConfirm = false
                        scope.launch { studioSheetState.show() }
                    },
                ) {
                    Text(stringResource(R.string.st_Common_Cancel))
                }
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
                ints[spec.key] = (payload.intValues[spec.key] ?: spec.defaultMinutes)
                    .coerceIn(spec.minMinutes, spec.maxMinutes)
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

