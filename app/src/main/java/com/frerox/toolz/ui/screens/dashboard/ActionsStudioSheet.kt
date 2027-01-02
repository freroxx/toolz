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

import androidx.annotation.StringRes
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.frerox.toolz.data.dashboard.ActionParamSpec
import com.frerox.toolz.data.dashboard.ActionParamsPayload
import com.frerox.toolz.data.dashboard.CustomActionEntity
import com.frerox.toolz.data.dashboard.DashboardDensity
import com.frerox.toolz.data.dashboard.DashboardHomeEntity
import com.frerox.toolz.data.dashboard.DashboardIconCatalog
import com.frerox.toolz.data.dashboard.DashboardSectionEntity
import com.frerox.toolz.data.dashboard.isSeededGeneral
import com.frerox.toolz.data.dashboard.ToolActionRegistry
import com.frerox.toolz.data.dashboard.ToolActionTemplate
import com.frerox.toolz.data.dashboard.resolveTitle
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
import com.frerox.toolz.ui.components.ToolzWavyCircularProgressIndicator
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt
import com.frerox.toolz.ui.components.ExpressiveAssistChip
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveDropdownMenu
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface

private const val ACTION_TITLE_MAX_LENGTH = 48
private const val ACTION_TEXT_PARAM_MAX_LENGTH = 500

// Hue-ordered palette (red → orange → yellow → green → teal → blue → slate
// → purple → pink), including the template defaults FDD835 / E53935 / 455A64
// that were missing before, so template colors appear as first-class swatches.
private val ACTION_COLOR_SWATCHES: List<Long> = listOf(
    0xFFE53935,
    0xFFFF5252,
    0xFF6F4E37,
    0xFFFB8C00,
    0xFFFDD835,
    0xFFFFD600,
    0xFF43A047,
    0xFF00897B,
    0xFF00ACC1,
    0xFF1976D2,
    0xFF455A64,
    0xFF546E7A,
    0xFF8E24AA,
    0xFFD81B60,
)

private val ACTION_SWATCH_NAMES: Map<Long, Int> = mapOf(
    0xFFE53935L to R.string.st_Actions_ColorRed,
    0xFFFF5252L to R.string.st_Actions_ColorLightRed,
    0xFF6F4E37L to R.string.st_Actions_ColorBrown,
    0xFFFB8C00L to R.string.st_Actions_ColorOrange,
    0xFFFDD835L to R.string.st_Actions_ColorYellow,
    0xFFFFD600L to R.string.st_Actions_ColorAmber,
    0xFF43A047L to R.string.st_Actions_ColorGreen,
    0xFF00897BL to R.string.st_Actions_ColorTeal,
    0xFF00ACC1L to R.string.st_Actions_ColorCyan,
    0xFF1976D2L to R.string.st_Actions_ColorBlue,
    0xFF455A64L to R.string.st_Actions_ColorDarkGray,
    0xFF546E7AL to R.string.st_Actions_ColorSlateGray,
    0xFF8E24AAL to R.string.st_Actions_ColorPurple,
    0xFFD81B60L to R.string.st_Actions_ColorPink,
)

private val ACTION_ICON_NAMES: Map<String, Int> = mapOf(
    "bolt" to R.string.st_Actions_IconBolt,
    "timer" to R.string.st_Tool_Timer,
    "play" to R.string.st_Actions_IconPlay,
    "mic" to R.string.st_Actions_IconMicrophone,
    "flashlight" to R.string.st_Tool_Flashlight,
    "note" to R.string.st_Actions_IconNote,
    "task" to R.string.st_Actions_IconTask,
    "coffee" to R.string.st_Actions_IconCoffee,
    "pomodoro" to R.string.st_Tool_Pomodoro,
    "qr" to R.string.st_Actions_IconQrCode,
    "music" to R.string.st_Actions_IconMusic,
    "key" to R.string.st_Actions_IconKey,
    "cleaning" to R.string.st_Actions_IconCleaning,
    "ai" to R.string.st_Actions_IconAi,
    "compass" to R.string.st_Tool_Compass,
    "calculate" to R.string.st_Tool_Calculator,
    "download" to R.string.st_Actions_IconDownload,
    "speed" to R.string.st_Actions_IconSpeed,
    "schedule" to R.string.st_Actions_IconSchedule,
)

@Composable
private fun actionIconHumanName(iconName: String): String =
    ACTION_ICON_NAMES[iconName]?.let { stringResource(it) }
        ?: stringResource(R.string.st_Actions_IconCd)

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

/** Rotation/process-death saver for [LastTemplateDefaults]: primitives only. */
private val LastTemplateDefaultsSaver: Saver<LastTemplateDefaults?, List<Any?>> = Saver(
    save = { defaults ->
        defaults?.let { d ->
            listOf(d.templateId, d.defaultTitleRes, d.defaultColorHex, d.defaultIconName)
        }
    },
    restore = { saved ->
        if (saved.size < 4) {
            null
        } else {
            val templateId = saved[0] as? String
            if (templateId.isNullOrBlank()) {
                null
            } else {
                LastTemplateDefaults(
                    templateId = templateId,
                    defaultTitleRes = saved[1] as? Int ?: 0,
                    defaultColorHex = saved[2] as? Long ?: 0L,
                    defaultIconName = saved[3] as? String ?: "",
                )
            }
        }
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionsStudioSheet(
    homes: List<DashboardHomeEntity>,
    activeHomeId: String,
    existingActions: List<CustomActionEntity>,
    sections: List<DashboardSectionEntity> = emptyList(),
    density: String = DashboardDensity.MIXED,
    onDismiss: () -> Unit,
    onSaveAction: (
        action: CustomActionEntity,
        placeOnHomeId: String?,
        asWidget: Boolean,
        placeSectionId: String?,
    ) -> Unit,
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
    val focusManager = LocalFocusManager.current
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
    var targetHomeId by rememberSaveable(initialAction?.id) { mutableStateOf(activeHomeId) }
    var targetSectionId by rememberSaveable(initialAction?.id) { mutableStateOf<String?>(null) }
    var showCustomColor by rememberSaveable(initialAction?.id) { mutableStateOf(false) }
    var customHexInput by rememberSaveable(initialAction?.id) { mutableStateOf("") }
    var customHexError by remember { mutableStateOf(false) }
    // Hoisted horizontal scroll states: inline rememberScrollState() inside
    // LazyColumn items reset on recycling; hoisting keeps positions stable.
    val presetScrollState = rememberScrollState()
    val homeChipsScrollState = rememberScrollState()
    val sectionChipsScrollState = rememberScrollState()
    var selectedColorHex by rememberSaveable(initialAction?.id) {
        mutableStateOf(initialAction?.colorHex ?: 0L)
    }
    var selectedIconName by rememberSaveable(initialAction?.id) {
        mutableStateOf(
            initialAction?.let { action ->
                // Same canonical normalization as startEditing: aliased keys
                // resolve, orphans fall back to the template icon then Bolt.
                DashboardIconCatalog.canonical(action.iconName)
                    ?: DashboardIconCatalog.canonical(initialTemplate?.iconName)
                    ?: "bolt"
            } ?: "",
        )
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
    var lastTemplateDefaults by rememberSaveable(stateSaver = LastTemplateDefaultsSaver) {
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

    // Sections of the placement target home, in display order. The default
    // mirrors the repository's General/first resolution so the picker and
    // the saved placement agree when the user never touches section chips.
    val targetSections = remember(sections, targetHomeId) {
        sections.filter { it.homeId == targetHomeId }.sortedBy { it.sortOrder }
    }
    val defaultSectionId = (
        targetSections.firstOrNull { it.isSeededGeneral() }
            ?: targetSections.firstOrNull { it.title.equals("General", ignoreCase = true) }
            ?: targetSections.firstOrNull()
        )?.id
    LaunchedEffect(targetSections, defaultSectionId) {
        if (targetSectionId != null && targetSections.none { it.id == targetSectionId }) {
            targetSectionId = defaultSectionId
        }
    }

    fun refreshAutoTitle() {
        val tpl = selectedTemplate ?: return
        if (titleAuto) {
            customTitle = draftSuggestedTitle(tpl, intParams, context)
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
        // Preserve int/string params whose keys exist in both the old and
        // the new template (values the user dialed in survive a trigger
        // switch); everything else falls back to the new template defaults.
        val oldSpecsTemplate = oldTemplate
            ?: oldDefaults?.templateId?.let { ToolActionRegistry.findById(it) }
        val mergedPayload = if (oldSpecsTemplate != null) {
            val oldIntKeys = oldSpecsTemplate.params.mapNotNull { spec ->
                when (spec) {
                    is ActionParamSpec.DurationMinutes -> spec.key
                    is ActionParamSpec.IntRangeValue -> spec.key
                    is ActionParamSpec.TextValue -> null
                }
            }.toSet()
            val oldTextKeys = oldSpecsTemplate.params.filterIsInstance<ActionParamSpec.TextValue>()
                .map { it.key }.toSet()
            normalizedActionPayload(
                tpl,
                ActionParamsPayload(
                    intValues = intParams.filterKeys { it in oldIntKeys },
                    stringValues = stringParams.filterKeys { it in oldTextKeys },
                ),
            )
        } else {
            normalizedActionPayload(tpl, ActionParamsPayload())
        }
        selectedTemplateId = tpl.id
        selectedToolNameRes = tpl.toolNameRes
        if (titleAuto) {
            customTitle = draftSuggestedTitle(tpl, mergedPayload.intValues, context)
        }
        // !titleAuto: preserve the user's custom label across template picks.
        openAfterRun = !tpl.supportsSilentExecution
        if (colorWasDefault) selectedColorHex = tpl.defaultColorHex
        // Keep the custom-color hex field in sync with the adopted color
        // (the panel may still be open from the previous draft).
        customHexInput = formatHexRgb(
            selectedColorHex.takeIf { it != 0L } ?: tpl.defaultColorHex,
        )
        customHexError = false
        if (iconWasDefault) selectedIconName = tpl.iconName
        savedOnce = false
        intParams = mergedPayload.intValues
        stringParams = mergedPayload.stringValues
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
        // Persisted placeholder titles ("Open %1$s" from the templated-title
        // era) render as the resolved template title; the row itself is not
        // rewritten until the user actually saves.
        if (action.title == PERSISTED_PLACEHOLDER_TITLE) {
            customTitle = tpl.resolveTitle(context)
            titleAuto = true
        } else {
            customTitle = action.title
            titleAuto = false
        }
        openAfterRun = action.openToolAfterRun
        pinToPill = action.pinToPill
        placementMode = "SAVED_ONLY"
        selectedColorHex = action.colorHex
        customHexInput = formatHexRgb(
            action.colorHex.takeIf { it != 0L } ?: tpl.defaultColorHex,
        )
        customHexError = false
        // Normalize aliased/orphaned persisted icons up front so the picker
        // always has a real selected cell (Bolt is the last-resort fallback).
        selectedIconName = DashboardIconCatalog.canonical(action.iconName)
            ?: DashboardIconCatalog.canonical(tpl.iconName)
            ?: "bolt"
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

    /**
     * Clears the configure draft back to create-from-scratch defaults after
     * an editing session. The dirty snapshot still holds the edited action,
     * but dirty checks require a selected template, and the next
     * [selectTemplate] entry re-captures the snapshot — so the reset cannot
     * spuriously prompt. `0L` color is the sentinel the save path resolves
     * to the template default.
     */
    fun resetDraftForCreate() {
        selectedColorHex = 0L
        selectedIconName = ""
        pinToPill = false
        placementMode = "BUTTON"
        titleAuto = true
        customTitle = ""
        lastTemplateDefaults = null
        targetSectionId = null
        showCustomColor = false
        customHexInput = ""
        customHexError = false
    }

    fun performBack() {
        when {
            selectedTemplate != null && editingActionId != null -> {
                // Back from configure while editing returns to the saved list.
                selectedTemplateId = null
                selectedToolNameRes = 0
                editingActionId = null
                resetDraftForCreate()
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
    ExpressiveModalBottomSheet(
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
                        ExpressiveIconButton(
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
                            displayActionTitle(other, context).trim()
                                .equals(footerTrimmedTitle, ignoreCase = true) &&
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
                                displayActionTitle(other, context).trim()
                                    .equals(trimmedTitle, ignoreCase = true)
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
                                    // Placement-aware preview: the mock swaps
                                    // with placementMode (BUTTON 1×1 tile,
                                    // WIDGET 2×2 tile, SAVED_ONLY pill row)
                                    // and animates accent/glyph color changes.
                                    // Performance mode snaps (tween(0)).
                                    val previewIcon = DashboardIconCatalog.resolve(
                                        selectedIconName.ifBlank { template.iconName },
                                        Icons.Rounded.Bolt,
                                    )
                                    val previewTitle = trimmedTitle.ifEmpty {
                                        template.resolveTitle(context)
                                    }
                                    val previewSubtitle = if (previewSummary.isEmpty()) {
                                        stringResource(template.toolNameRes)
                                    } else {
                                        stringResource(
                                            R.string.st_Actions_PreviewSummary,
                                            stringResource(template.toolNameRes),
                                            previewSummary,
                                        )
                                    }
                                    val previewColorSpec: androidx.compose.animation.core.FiniteAnimationSpec<Color> =
                                        if (performanceMode) tween(0) else tween(220)
                                    val animatedPreviewAccent by animateColorAsState(
                                        targetValue = accent,
                                        animationSpec = previewColorSpec,
                                        label = "previewAccent",
                                    )
                                    val animatedPreviewGlyph by animateColorAsState(
                                        targetValue = if (placementMode == "SAVED_ONLY") {
                                            tintedWellGlyph(accent, MaterialTheme.colorScheme.surfaceContainerLow)
                                        } else {
                                            onAccent(accent)
                                        },
                                        animationSpec = previewColorSpec,
                                        label = "previewGlyph",
                                    )
                                    val animatedPreviewFill by animateColorAsState(
                                        targetValue = if (placementMode == "SAVED_ONLY") {
                                            accent.copy(alpha = 0.16f)
                                        } else {
                                            accent
                                        },
                                        animationSpec = previewColorSpec,
                                        label = "previewFill",
                                    )
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        when (placementMode) {
                                            "WIDGET" -> ExpressiveSurface(
                                                shape = DashShape.Card,
                                                color = animatedPreviewFill,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(128.dp),
                                            ) {
                                                Column(modifier = Modifier.padding(14.dp)) {
                                                    Icon(
                                                        previewIcon,
                                                        null,
                                                        tint = animatedPreviewGlyph,
                                                        modifier = Modifier.size(34.dp),
                                                    )
                                                    Spacer(Modifier.weight(1f))
                                                    Row(verticalAlignment = Alignment.Bottom) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = previewTitle,
                                                                style = MaterialTheme.typography.titleSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = animatedPreviewGlyph,
                                                                maxLines = 1,
                                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                            )
                                                            Text(
                                                                text = previewSubtitle,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = animatedPreviewGlyph.copy(alpha = 0.8f),
                                                                maxLines = 1,
                                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                        ExpressiveSurface(
                                                            shape = CircleShape,
                                                            color = animatedPreviewGlyph.copy(alpha = 0.18f),
                                                            modifier = Modifier.size(36.dp),
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    Icons.Rounded.PlayArrow,
                                                                    null,
                                                                    tint = animatedPreviewGlyph,
                                                                    modifier = Modifier.size(20.dp),
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            "SAVED_ONLY" -> ExpressiveSurface(
                                                shape = DashShape.Card,
                                                color = animatedPreviewFill,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    ExpressiveSurface(
                                                        shape = DashShape.Tile,
                                                        color = animatedPreviewAccent.copy(alpha = 0.16f),
                                                        modifier = Modifier.size(44.dp),
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                previewIcon,
                                                                null,
                                                                tint = animatedPreviewGlyph,
                                                                modifier = Modifier.size(24.dp),
                                                            )
                                                        }
                                                    }
                                                    Spacer(Modifier.width(12.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = previewTitle,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            text = previewSubtitle,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                    ExpressiveSurface(
                                                        shape = CircleShape,
                                                        color = animatedPreviewAccent.copy(alpha = 0.16f),
                                                        modifier = Modifier.size(36.dp),
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                Icons.Rounded.PlayArrow,
                                                                null,
                                                                tint = animatedPreviewGlyph,
                                                                modifier = Modifier.size(20.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            else -> if (density == DashboardDensity.DENSE) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(128.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    ExpressiveSurface(
                                                        shape = DashShape.Tile,
                                                        color = animatedPreviewFill,
                                                        modifier = Modifier.size(96.dp),
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.padding(10.dp),
                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                            verticalArrangement = Arrangement.Center,
                                                        ) {
                                                            Icon(
                                                                previewIcon,
                                                                null,
                                                                tint = animatedPreviewGlyph,
                                                                modifier = Modifier.size(34.dp),
                                                            )
                                                            Spacer(Modifier.height(6.dp))
                                                            Text(
                                                                text = previewTitle,
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color = animatedPreviewGlyph,
                                                                maxLines = 1,
                                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                }
                                            } else {
                                                // Wide (2×1-style) mock for non-dense
                                                // densities: glyph left, title+subtitle.
                                                ExpressiveSurface(
                                                    shape = DashShape.Tile,
                                                    color = animatedPreviewFill,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(84.dp),
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Icon(
                                                            previewIcon,
                                                            null,
                                                            tint = animatedPreviewGlyph,
                                                            modifier = Modifier.size(30.dp),
                                                        )
                                                        Spacer(Modifier.width(12.dp))
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = previewTitle,
                                                                style = MaterialTheme.typography.titleSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = animatedPreviewGlyph,
                                                                maxLines = 1,
                                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                            )
                                                            Text(
                                                                text = previewSubtitle,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = animatedPreviewGlyph.copy(alpha = 0.8f),
                                                                maxLines = 1,
                                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (pinToPill) {
                                            val badgeColor = if (pillActionsEnabled) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(8.dp)
                                                    .alpha(if (pillActionsEnabled) 1f else 0.6f),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Box(
                                                    Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(if (pillActionsEnabled) accent else badgeColor),
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = stringResource(R.string.st_Actions_PillBadge),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = badgeColor,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                val titleError = trimmedTitle.isEmpty() || exactDuplicate
                                val suggestedTitle = draftSuggestedTitle(template, sanitized.intValues, context)
                                val showUseSuggested = !titleAuto &&
                                    trimmedTitle != suggestedTitle && suggestedTitle.isNotBlank()
                                val titleWarning = when {
                                    trimmedTitle.isEmpty() ->
                                        stringResource(R.string.st_Actions_LabelEmpty)
                                    exactDuplicate ->
                                        stringResource(R.string.st_Actions_LabelDuplicateExact)
                                    sameLabelExists ->
                                        stringResource(R.string.st_Actions_LabelDuplicateSame)
                                    else -> null
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ExpressiveOutlinedTextField(
                                        value = customTitle,
                                        onValueChange = {
                                            customTitle = it.take(ACTION_TITLE_MAX_LENGTH)
                                            titleAuto = false
                                        },
                                        label = { Text(stringResource(R.string.st_Actions_LabelField)) },
                                        singleLine = true,
                                        isError = titleError,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(
                                            onDone = { focusManager.clearFocus() },
                                        ),
                                        trailingIcon = {
                                            if (customTitle.isNotEmpty()) {
                                                ExpressiveIconButton(
                                                    onClick = {
                                                        customTitle = ""
                                                        titleAuto = false
                                                    },
                                                ) {
                                                    Icon(Icons.Rounded.Close, stringResource(R.string.st_Actions_ClearLabelCd))
                                                }
                                            }
                                        },
                                        supportingText = {
                                            val counter = stringResource(
                                                R.string.st_Actions_LabelCount,
                                                trimmedTitle.length,
                                                ACTION_TITLE_MAX_LENGTH,
                                            )
                                            Text(
                                                text = if (titleWarning != null) {
                                                    stringResource(R.string.st_Actions_PreviewSummary, titleWarning, counter)
                                                } else {
                                                    counter
                                                },
                                                color = if (titleError) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    Color.Unspecified
                                                },
                                            )
                                        },
                                        shape = DashShape.Tile,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    if (showUseSuggested) {
                                        ExpressiveAssistChip(
                                            onClick = {
                                                vibrationManager?.vibrateTick()
                                                customTitle = suggestedTitle
                                                titleAuto = true
                                            },
                                            label = {
                                                Text(stringResource(R.string.st_Actions_UseSuggested))
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.AutoAwesome,
                                                    null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            },
                                        )
                                    }
                                }
                            }

                            items(template.params, key = { it.key }) { spec ->
                                when (spec) {
                                    is ActionParamSpec.DurationMinutes -> {
                                        val mins = (intParams[spec.key] ?: spec.defaultMinutes)
                                            .coerceIn(spec.minMinutes, spec.maxMinutes)
                                        val presetValues = (spec.presets + mins).distinct().sorted()
                                        Column {
                                            Text(
                                                text = stringResource(R.string.st_Actions_DurationValue, stringResource(spec.labelRes), mins),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Row(
                                                modifier = Modifier
                                                    .horizontalScroll(presetScrollState)
                                                    .then(
                                                        if (performanceMode) Modifier
                                                        else Modifier.horizontalFadingEdges(
                                                            presetScrollState,
                                                            left = 14.dp,
                                                            right = 14.dp,
                                                        ),
                                                    ),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                presetValues.forEach { preset ->
                                                    com.frerox.toolz.ui.components.ExpressiveFilterChip(
                                                        selected = mins == preset,
                                                        onClick = {
                                                            vibrationManager?.vibrateTick()
                                                            intParams = intParams + (spec.key to preset)
                                                            refreshAutoTitle()
                                                        },
                                                        label = { Text(stringResource(R.string.st_Actions_MinutesPreset, preset)) },
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            val minsStateDescription = pluralStringResource(R.plurals.st_Actions_MinutesValue, mins, mins)
                                            com.frerox.toolz.ui.components.ExpressiveSlider(
                                                value = mins.toFloat(),
                                                onValueChange = { raw ->
                                                    val rounded = raw.roundToInt()
                                                        .coerceIn(spec.minMinutes, spec.maxMinutes)
                                                    intParams = intParams + (spec.key to rounded)
                                                    refreshAutoTitle()
                                                },
                                                valueRange = spec.minMinutes.toFloat()..spec.maxMinutes.toFloat(),
                                                steps = if (spec.maxMinutes - spec.minMinutes > 60) {
                                                    0
                                                } else {
                                                    (spec.maxMinutes - spec.minMinutes - 1).coerceAtLeast(0)
                                                },
                                                modifier = Modifier.semantics {
                                                    stateDescription = minsStateDescription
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
                                            val valueStateDescription = stringResource(R.string.st_Actions_ValueState, value)
                                            com.frerox.toolz.ui.components.ExpressiveSlider(
                                                value = value.toFloat(),
                                                onValueChange = {
                                                    intParams = intParams + (
                                                        spec.key to it.roundToInt().coerceIn(spec.min, spec.max)
                                                        )
                                                },
                                                valueRange = spec.min.toFloat()..spec.max.toFloat(),
                                                steps = (spec.max - spec.min - 1).coerceAtLeast(0),
                                                modifier = Modifier.semantics {
                                                    stateDescription = valueStateDescription
                                                },
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.st_Actions_RangeValue, spec.min),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = stringResource(R.string.st_Actions_RangeValue, spec.max),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                    is ActionParamSpec.TextValue -> {
                                        val textValue = stringParams[spec.key] ?: ""
                                        ExpressiveOutlinedTextField(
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
                                                Text(stringResource(R.string.st_Actions_LabelCount, textValue.length, ACTION_TEXT_PARAM_MAX_LENGTH))
                                            },
                                            singleLine = !spec.multiline,
                                            maxLines = if (spec.multiline) 4 else 1,
                                            shape = DashShape.Tile,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }

                            item {
                                ExpressiveSurface(
                                    shape = DashShape.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.st_Actions_Color),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.semantics { heading() },
                                        )
                                        // Current custom color leads the grid
                                        // (ringed); the hue-ordered palette follows.
                                        val colorOptions = if (accentHex in ACTION_COLOR_SWATCHES) {
                                            ACTION_COLOR_SWATCHES
                                        } else {
                                            listOf(accentHex) + ACTION_COLOR_SWATCHES
                                        }
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            colorOptions.forEach { hex ->
                                                val isSelected = hex == accentHex
                                                val swatchName = ACTION_SWATCH_NAMES[hex]?.let { stringResource(it) }
                                                    ?: stringResource(R.string.st_Actions_ColorCd)
                                                val swatchScale by animateFloatAsState(
                                                    targetValue = if (isSelected) 1.12f else 1f,
                                                    animationSpec = if (performanceMode) {
                                                        tween(0)
                                                    } else {
                                                        spring(
                                                            Spring.DampingRatioMediumBouncy,
                                                            Spring.StiffnessMedium,
                                                        )
                                                    },
                                                    label = "swatchScale",
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .graphicsLayer {
                                                            scaleX = swatchScale
                                                            scaleY = swatchScale
                                                        }
                                                        .clickable(role = Role.RadioButton) {
                                                            vibrationManager?.vibrateTick()
                                                            selectedColorHex = hex
                                                            customHexInput = formatHexRgb(hex)
                                                            customHexError = false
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
                                                        androidx.compose.animation.AnimatedVisibility(
                                                            visible = isSelected,
                                                            enter = scaleIn(
                                                                spring(Spring.DampingRatioMediumBouncy),
                                                            ) + fadeIn(),
                                                            exit = scaleOut() + fadeOut(),
                                                        ) {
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
                                        // WCAG contrast readouts for the two
                                        // places the accent renders: filled
                                        // tiles (onAccent ink) and tinted wells.
                                        val blendedWell = lerp(
                                            MaterialTheme.colorScheme.surfaceContainerLow,
                                            accent,
                                            0.16f,
                                        )
                                        val tileTextRatio = wcagContrastRatio(onAccent(accent), accent)
                                        val wellRatio = wcagContrastRatio(
                                            tintedWellGlyph(accent, MaterialTheme.colorScheme.surfaceContainerLow),
                                            blendedWell,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(
                                                stringResource(
                                                    R.string.st_Actions_ContrastText,
                                                    tileTextRatio,
                                                    stringResource(contrastStateLabelRes(tileTextRatio)),
                                                ),
                                                stringResource(
                                                    R.string.st_Actions_ContrastWell,
                                                    wellRatio,
                                                    stringResource(contrastStateLabelRes(wellRatio)),
                                                ),
                                            ).forEach { badgeText ->
                                                ExpressiveSurface(
                                                    shape = DashShape.Pill,
                                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                    modifier = Modifier.border(
                                                        1.dp,
                                                        MaterialTheme.colorScheme.outlineVariant,
                                                        DashShape.Pill,
                                                    ),
                                                ) {
                                                    Text(
                                                        text = badgeText,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    )
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(role = Role.Switch) {
                                                    vibrationManager?.vibrateTick()
                                                    showCustomColor = !showCustomColor
                                                    if (showCustomColor) {
                                                        customHexInput = formatHexRgb(accentHex)
                                                        customHexError = false
                                                    }
                                                }
                                                .semantics {
                                                    selected = showCustomColor
                                                }
                                                .padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                stringResource(R.string.st_Actions_CustomColor),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Icon(
                                                if (showCustomColor) {
                                                    Icons.Rounded.ExpandLess
                                                } else {
                                                    Icons.Rounded.ExpandMore
                                                },
                                                null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        AnimatedVisibility(visible = showCustomColor) {
                                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                val hsv = FloatArray(3).also { hsvArray ->
                                                    android.graphics.Color.colorToHSV(accent.toArgb(), hsvArray)
                                                }

                                                fun applyHsv(newHue: Float, newSat: Float, newValue: Float) {
                                                    val argb = android.graphics.Color.HSVToColor(
                                                        floatArrayOf(newHue, newSat, newValue),
                                                    )
                                                    selectedColorHex = argb.toLong() and 0xFFFFFFFFL
                                                    customHexInput = formatHexRgb(selectedColorHex)
                                                    customHexError = false
                                                }

                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                ) {
                                                    Box(
                                                        Modifier
                                                            .size(48.dp)
                                                            .clip(DashShape.Tile)
                                                            .background(accent)
                                                            .border(
                                                                1.dp,
                                                                MaterialTheme.colorScheme.outlineVariant,
                                                                DashShape.Tile,
                                                            ),
                                                    )
                                                    ExpressiveOutlinedTextField(
                                                        value = customHexInput,
                                                        onValueChange = { raw ->
                                                            val clean = raw
                                                                .removePrefix("#")
                                                                .filter { it.isLetterOrDigit() }
                                                                .uppercase()
                                                                .take(6)
                                                            customHexInput = clean
                                                            val parsed = clean.toIntOrNull(16)
                                                            if (parsed != null && clean.length == 6) {
                                                                customHexError = false
                                                                selectedColorHex =
                                                                    0xFF000000L or parsed.toLong()
                                                            } else {
                                                                customHexError = clean.isNotEmpty()
                                                            }
                                                        },
                                                        prefix = { Text(stringResource(R.string.st_Actions_HexPrefix)) },
                                                        label = { Text(stringResource(R.string.st_Actions_HexLabel)) },
                                                        isError = customHexError,
                                                        singleLine = true,
                                                        keyboardOptions = KeyboardOptions(
                                                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters,
                                                            imeAction = ImeAction.Done,
                                                        ),
                                                        keyboardActions = KeyboardActions(
                                                            onDone = { focusManager.clearFocus() },
                                                        ),
                                                        shape = DashShape.Tile,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                                Text(
                                                    stringResource(R.string.st_Actions_Hue),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                val hueStateDescription = stringResource(R.string.st_Actions_HueDegrees, hsv[0].roundToInt())
                                                com.frerox.toolz.ui.components.ExpressiveSlider(
                                                    value = hsv[0],
                                                    onValueChange = { applyHsv(it, hsv[1], hsv[2]) },
                                                    valueRange = 0f..360f,
                                                    modifier = Modifier.semantics {
                                                        stateDescription = hueStateDescription
                                                    },
                                                )
                                                Text(
                                                    stringResource(R.string.st_Actions_Saturation),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                val saturationStateDescription = stringResource(R.string.st_Actions_PercentState, (hsv[1] * 100).roundToInt())
                                                com.frerox.toolz.ui.components.ExpressiveSlider(
                                                    value = hsv[1],
                                                    onValueChange = { applyHsv(hsv[0], it, hsv[2]) },
                                                    valueRange = 0f..1f,
                                                    modifier = Modifier.semantics {
                                                        stateDescription = saturationStateDescription
                                                    },
                                                )
                                                Text(
                                                    stringResource(R.string.st_Actions_Brightness),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                val brightnessStateDescription = stringResource(R.string.st_Actions_PercentState, (hsv[2] * 100).roundToInt())
                                                com.frerox.toolz.ui.components.ExpressiveSlider(
                                                    value = hsv[2],
                                                    onValueChange = { applyHsv(hsv[0], hsv[1], it) },
                                                    valueRange = 0f..1f,
                                                    modifier = Modifier.semantics {
                                                        stateDescription = brightnessStateDescription
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                val effectiveIconName = selectedIconName.ifBlank { template.iconName }
                                val orphanIcon = effectiveIconName.isNotBlank() &&
                                    DashboardIconCatalog.canonical(effectiveIconName) == null
                                ExpressiveSurface(
                                    shape = DashShape.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.st_Actions_Icon),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.semantics { heading() },
                                        )
                                        if (orphanIcon) {
                                            ExpressiveSurface(
                                                shape = DashShape.Tile,
                                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(
                                                    stringResource(R.string.st_Actions_IconUnavailable),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.padding(10.dp),
                                                )
                                            }
                                        }
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            DashboardIconCatalog.actionIcons.forEach { (iconName, icon) ->
                                                val isSelected =
                                                    DashboardIconCatalog.canonical(selectedIconName) == iconName ||
                                                        (selectedIconName.isBlank() &&
                                                            DashboardIconCatalog.canonical(template.iconName) == iconName)
                                                val iconLabel = actionIconHumanName(iconName)
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(DashShape.Tile)
                                                        .background(
                                                            if (isSelected) {
                                                                accent.copy(alpha = 0.16f)
                                                            } else {
                                                                MaterialTheme.colorScheme.surfaceContainerLow
                                                            },
                                                        )
                                                        .border(
                                                            width = if (isSelected) 2.dp else 0.dp,
                                                            color = if (isSelected) {
                                                                tintedWellGlyph(accent, MaterialTheme.colorScheme.surfaceContainerLow)
                                                            } else {
                                                                Color.Transparent
                                                            },
                                                            shape = DashShape.Tile,
                                                        )
                                                        .clickable(role = Role.RadioButton) {
                                                            vibrationManager?.vibrateTick()
                                                            selectedIconName = iconName
                                                        }
                                                        .semantics {
                                                            selected = isSelected
                                                            contentDescription = iconLabel
                                                        },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        icon,
                                                        null,
                                                        tint = when {
                                                            isSelected -> tintedWellGlyph(accent, MaterialTheme.colorScheme.surfaceContainerLow)
                                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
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
                                ExpressiveSurface(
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
                                        // Visual mode cards: mini size glyph, label,
                                        // and the consequence of picking it.
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(
                                                Triple("BUTTON", R.string.st_Actions_PlacementButton, R.string.st_Actions_PlacementButtonHint),
                                                Triple("WIDGET", R.string.st_Actions_PlacementWidget, R.string.st_Actions_PlacementWidgetHint),
                                                Triple("SAVED_ONLY", R.string.st_Actions_PlacementSaveOnly, R.string.st_Actions_PlacementSaveOnlyHint),
                                            ).forEach { (key, labelRes, sublabelRes) ->
                                                val selectedMode = placementMode == key
                                                ExpressiveSurface(
                                                    shape = DashShape.Tile,
                                                    color = if (selectedMode) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                                    modifier = Modifier.weight(1f).clip(DashShape.Tile)
                                                        .border(width = if (selectedMode) 2.dp else 1.dp, color = if (selectedMode) accent else MaterialTheme.colorScheme.outlineVariant, shape = DashShape.Tile)
                                                        .clickable(role = Role.RadioButton) { vibrationManager?.vibrateTick(); placementMode = key }
                                                        .semantics { selected = selectedMode },
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        when (key) {
                                                            "BUTTON" -> Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(accent))
                                                            "WIDGET" -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                                repeat(2) {
                                                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                                        repeat(2) { Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(accent)) }
                                                                    }
                                                                }
                                                            }
                                                            else -> Icon(Icons.Rounded.LibraryBooks, null, tint = tintedWellGlyph(accent, MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.size(20.dp))
                                                        }
                                                        Text(text = stringResource(labelRes), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, maxLines = 1)
                                                        Text(text = stringResource(sublabelRes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                                    }
                                                }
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
                                                modifier = Modifier.horizontalScroll(homeChipsScrollState).then(if (performanceMode) Modifier else Modifier.horizontalFadingEdges(homeChipsScrollState, left = 14.dp, right = 14.dp)),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                homes.forEach { home ->
                                                    com.frerox.toolz.ui.components.ExpressiveFilterChip(
                                                        selected = targetHomeId == home.id,
                                                        onClick = { targetHomeId = home.id },
                                                        label = { Text(home.title) },
                                                    )
                                                }
                                            }
                                        }
                                        if (placementMode != "SAVED_ONLY" && targetSections.size > 1) {
                                            Spacer(Modifier.height(10.dp))
                                            Text(text = stringResource(R.string.st_Actions_Section), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier.horizontalScroll(sectionChipsScrollState).then(if (performanceMode) Modifier else Modifier.horizontalFadingEdges(sectionChipsScrollState, left = 14.dp, right = 14.dp)),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                targetSections.forEach { section ->
                                                    com.frerox.toolz.ui.components.ExpressiveFilterChip(
                                                        selected = (targetSectionId ?: defaultSectionId) == section.id,
                                                        onClick = { targetSectionId = section.id },
                                                        label = { Text(section.title) },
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
                                val maxPinned = com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS
                                val pinFull = otherPinned >= maxPinned
                                val pinEnabled = pillActionsEnabled && (!pinFull || pinToPill)
                                val pinnedMeterCount = otherPinned + if (pinToPill) 1 else 0
                                ExpressiveSurface(
                                    shape = DashShape.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth()
                                                .toggleable(value = pinToPill, role = Role.Switch, enabled = pinEnabled) {
                                                    vibrationManager?.vibrateTick()
                                                    pinToPill = it
                                                }
                                                .padding(vertical = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                Icons.Rounded.PushPin,
                                                null,
                                                tint = if (pinEnabled) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                                modifier = Modifier.size(22.dp),
                                            )
                                            Column(
                                                Modifier.weight(1f).alpha(if (pillActionsEnabled) 1f else 0.55f),
                                            ) {
                                                Text(stringResource(R.string.st_Actions_PinToPill), style = MaterialTheme.typography.bodyMedium)
                                                Text(
                                                    text = when {
                                                        !pillActionsEnabled -> stringResource(R.string.st_Actions_PillOffHint)
                                                        pinFull && !pinToPill -> stringResource(R.string.st_Actions_PillFullHint, maxPinned)
                                                        else -> stringResource(R.string.st_Actions_RunFromPillHint)
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                if (otherPinned > 0 || pinToPill) {
                                                    Text(
                                                        text = stringResource(R.string.st_Actions_OnPillCount, pinnedMeterCount, maxPinned),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                            com.frerox.toolz.ui.components.ExpressiveSwitchDisplay(checked = pinToPill, enabled = pinEnabled)
                                        }
                                        ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                        if (template.supportsSilentExecution) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth()
                                                    .toggleable(value = openAfterRun, role = Role.Switch) {
                                                        vibrationManager?.vibrateTick()
                                                        openAfterRun = it
                                                    }
                                                    .padding(vertical = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(Icons.Rounded.OpenInNew, null, tint = accent, modifier = Modifier.size(22.dp))
                                                Text(stringResource(R.string.st_Actions_OpenAfterRun), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                                com.frerox.toolz.ui.components.ExpressiveSwitchDisplay(checked = openAfterRun)
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).alpha(0.65f),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(Icons.Rounded.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                                                Text(stringResource(R.string.st_Actions_AlwaysOpens), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                                com.frerox.toolz.ui.components.ExpressiveSwitchDisplay(checked = true, enabled = false)
                                            }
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
                                ExpressiveSurface(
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
                                                Text(tpl.resolveTitle(context), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
                                                    ExpressiveAssistChip(
                                                        onClick = {
                                                            vibrationManager?.vibrateTick()
                                                            startEditing(variant)
                                                        },
                                                        label = {
                                                            Text(
                                                                displayActionTitle(variant, context),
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
                                    displayActionTitle(saved, context).contains(query, ignoreCase = true) ||
                                    saved.subtitle?.contains(query, ignoreCase = true) == true
                            }
                        }
                        val filteredToolNames = grouped.keys.filter { tool ->
                            query.isEmpty() ||
                                stringResource(tool).contains(query, ignoreCase = true) ||
                                grouped[tool].orEmpty().any { tpl ->
                                    tpl.resolveTitle(context).contains(query, ignoreCase = true) ||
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
                                ExpressiveOutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    label = { Text(stringResource(R.string.st_Grid_SearchActions)) },
                                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            ExpressiveIconButton(onClick = { searchQuery = "" }) {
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
                                            text = stringResource(R.string.st_Actions_SavedActionsCount, filteredSaved.size),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .padding(vertical = 4.dp)
                                                .semantics { heading() },
                                        )
                                        if (pinnedSavedCount > 0) {
                                            Text(
                                                text = stringResource(
                                                    R.string.st_Actions_OnPillCount,
                                                    pinnedSavedCount,
                                                    com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS,
                                                ),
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
                                    ExpressiveSurface(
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
                                                tint = tintedWellGlyph(accent, MaterialTheme.colorScheme.surfaceContainerLow),
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    displayActionTitle(saved, context),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                )
                                                val onPillSuffix = stringResource(R.string.st_Actions_OnPillSuffix)
                                                val tapToRunText = stringResource(R.string.st_Dashboard_TapToRun)
                                                // Stored subtitle is "<tool> · <summary>"
                                                // for rows saved by the current studio;
                                                // only append the summary when it is not
                                                // already there (legacy tool-only rows).
                                                val storedSubtitle = saved.subtitle?.takeIf { it.isNotBlank() }
                                                val subtitleHasSummary = storedSubtitle != null &&
                                                    savedSummary.isNotEmpty() &&
                                                    (storedSubtitle.endsWith(savedSummary) ||
                                                        storedSubtitle.contains(" \u00b7 $savedSummary"))
                                                val savedSubtitleLine = when {
                                                    savedSummary.isEmpty() -> storedSubtitle ?: tapToRunText
                                                    subtitleHasSummary -> storedSubtitle!!
                                                    else -> stringResource(
                                                        R.string.st_Actions_PreviewSummary,
                                                        storedSubtitle
                                                            ?: savedTemplate?.let { stringResource(it.toolNameRes) }
                                                            ?: tapToRunText,
                                                        savedSummary,
                                                    )
                                                }
                                                Text(
                                                    buildString {
                                                        append(savedSubtitleLine)
                                                        if (saved.pinToPill) append(onPillSuffix)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                )
                                            }
                                            ExpressiveIconButton(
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
                                                    ToolzWavyCircularProgressIndicator(modifier = Modifier.size(20.dp), color = accent)
                                                } else {
                                                    Icon(
                                                        Icons.Rounded.PlayArrow,
                                                        stringResource(R.string.st_Actions_RunActionCd, saved.title),
                                                        tint = accent,
                                                    )
                                                }
                                            }
                                            Box {
                                                ExpressiveIconButton(
                                                    onClick = { menuForId = saved.id },
                                                    enabled = !isExecuting,
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.MoreVert,
                                                        stringResource(R.string.st_Actions_MoreOptionsFor, saved.title),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                ExpressiveDropdownMenu(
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
                                                            text = { Text(stringResource(R.string.st_Actions_PillFullMax, com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS)) },
                                                            enabled = false,
                                                            onClick = {},
                                                        )
                                                    }
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(R.string.st_PillStudio_MoveUp)) },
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
                                                        text = { Text(stringResource(R.string.st_PillStudio_MoveDown)) },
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
                                                        text = { Text(stringResource(R.string.lw_add_to_home)) },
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
                                        com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                                            onClick = {
                                                vibrationManager?.vibrateTick()
                                                scope.launch {
                                                    step1ListState.animateScrollToItem(createHeaderIndex)
                                                }
                                            },
                                        ) {
                                            Text(stringResource(R.string.st_Actions_CreateFirstAction))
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
                                ExpressiveSurface(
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
                                                pluralStringResource(R.plurals.st_Actions_ActionCount, list.size, list.size),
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
                val paramsSummary = actionParamsSummary(tpl, footerSanitized)
                Spacer(Modifier.height(12.dp))
                ExpressiveSurface(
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
                        com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                            onClick = {
                                vibrationManager?.vibrateTick()
                                handleBack()
                            },
                        ) {
                            Text(stringResource(R.string.st_Common_Cancel))
                        }
                        com.frerox.toolz.ui.components.ToolzExpressiveButton(
                            onClick = {
                                if (!footerCanSave || savedOnce) return@ToolzExpressiveButton
                                savedOnce = true
                                vibrationManager?.vibrateClick()
                                val original = editingActionId?.let { editId ->
                                    existingActions.firstOrNull { it.id == editId }
                                        ?: initialAction?.takeIf { it.id == editId }
                                }
                                val toolNameText = context.getString(tpl.toolNameRes)
                                val entity = CustomActionEntity(
                                    id = editingActionId ?: "act_${UUID.randomUUID()}",
                                    toolRoute = tpl.toolRoute,
                                    actionTypeId = tpl.id,
                                    title = footerTrimmedTitle,
                                    subtitle = if (paramsSummary.isBlank()) {
                                        toolNameText
                                    } else {
                                        context.getString(
                                            R.string.st_Actions_PreviewSummary,
                                            toolNameText,
                                            paramsSummary,
                                        )
                                    },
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
                                val sectionId = if (homeId == null) {
                                    null
                                } else {
                                    (targetSectionId ?: defaultSectionId)?.takeIf { chosen ->
                                        targetSections.any { it.id == chosen }
                                    }
                                }
                                onSaveAction(entity, homeId, placementMode == "WIDGET", sectionId)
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
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(stringResource(R.string.st_Actions_DeleteQuestion, actionToDelete.title)) },
            text = {
                Text(stringResource(R.string.st_Actions_DeleteBody))
            },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveButton(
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
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { deleteCandidate = null }) { Text(stringResource(R.string.st_Common_Cancel)) }
            },
        )
    }

    if (showDiscardConfirm) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = {
                showDiscardConfirm = false
                scope.launch { studioSheetState.show() }
            },
            title = { Text(stringResource(R.string.st_Actions_DiscardChangesQuestion)) },
            text = { Text(stringResource(R.string.st_Actions_DiscardChangesBody)) },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveButton(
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
                ) { Text(stringResource(R.string.st_Whisper_Discard)) }
            },
            dismissButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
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

@Composable
private fun actionParamsSummary(template: ToolActionTemplate, payload: ActionParamsPayload): String {
    val parts = mutableListOf<String>()
    for (spec in template.params) {
        val part = when (spec) {
            is ActionParamSpec.DurationMinutes ->
                payload.intValues[spec.key]?.let { stringResource(R.string.st_Actions_MinutesPreset, it) }
            is ActionParamSpec.IntRangeValue ->
                payload.intValues[spec.key]?.let { stringResource(R.string.st_Actions_RangeValue, it) }
            is ActionParamSpec.TextValue ->
                payload.stringValues[spec.key]?.trim()?.takeIf { it.isNotEmpty() }
        }
        if (part != null) parts += part
    }
    var summary = ""
    for (part in parts) {
        summary = if (summary.isEmpty()) {
            part
        } else {
            stringResource(R.string.st_Actions_PreviewSummary, summary, part)
        }
    }
    return summary
}

/** Title persisted by the old templated-title era for open-tool actions. */
private const val PERSISTED_PLACEHOLDER_TITLE = "Open %1\$s"

/**
 * Title a draft would get from the template alone. Only the timer preset
 * embeds its current minutes ("Start 5m timer"); every other template —
 * including other duration templates (caffeinate, calendar) — resolves
 * via [resolveTitle]. Pure given the current int params.
 */
private fun draftSuggestedTitle(
    template: ToolActionTemplate,
    intParams: Map<String, Int>,
    context: Context,
): String {
    val durationSpec = template.params.filterIsInstance<ActionParamSpec.DurationMinutes>().firstOrNull()
    return if (durationSpec != null && template.id == "timer_start_preset") {
        val minutes = (intParams[durationSpec.key] ?: durationSpec.defaultMinutes)
            .coerceIn(durationSpec.minMinutes, durationSpec.maxMinutes)
        context.getString(R.string.st_Actions_StartTimerTitle, minutes)
    } else {
        template.resolveTitle(context)
    }
}

/**
 * Display-side migration for persisted placeholder titles: rows stored as
 * "Open %1$s" render their template's resolved title. No DB write.
 */
private fun displayActionTitle(action: CustomActionEntity, context: Context): String {
    if (action.title == PERSISTED_PLACEHOLDER_TITLE) {
        ToolActionRegistry.findById(action.actionTypeId)?.let { template ->
            return template.resolveTitle(context)
        }
    }
    return action.title
}

/** WCAG 2.x contrast ratio between two colors (1..21). */
private fun wcagContrastRatio(first: Color, second: Color): Float {
    val l1 = first.luminance()
    val l2 = second.luminance()
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

@StringRes
private fun contrastStateLabelRes(ratio: Float): Int = when {
    ratio >= 4.5f -> R.string.st_Actions_ContrastGood
    ratio >= 3f -> R.string.st_Actions_ContrastWeak
    else -> R.string.st_Actions_ContrastLow
}

/** Six-digit uppercase RGB hex (no alpha/channel prefix) for the hex field. */
private fun formatHexRgb(argbHex: Long): String =
    (argbHex and 0xFFFFFFL).toString(16).uppercase().padStart(6, '0')

