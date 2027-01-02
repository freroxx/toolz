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

import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AvTimer
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.frerox.toolz.data.settings.PillPageId
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.screens.dashboard.DashShape
import com.frerox.toolz.ui.screens.dashboard.DashSpace
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveSurface

@Immutable
private data class PillIntegration(
    val id: String,
    @androidx.annotation.StringRes val titleRes: Int,
    @androidx.annotation.StringRes val subtitleRes: Int,
    val icon: ImageVector,
    val color: Color,
    val subtitleOverride: String? = null,
)

private val pageIntegrations = listOf(
    PillIntegration(PillPageId.MUSIC, R.string.st_PillStudio_Music, R.string.st_PillStudio_MusicDesc, Icons.Rounded.MusicNote, Color(0xFF2196F3)),
    PillIntegration(PillPageId.TIMER, R.string.st_PillStudio_Timer, R.string.st_PillStudio_TimerDesc, Icons.Rounded.Timer, Color(0xFF4CAF50)),
    PillIntegration(PillPageId.STOPWATCH, R.string.st_PillStudio_Stopwatch, R.string.st_PillStudio_StopwatchDesc, Icons.Rounded.AvTimer, Color(0xFF00BCD4)),
    PillIntegration(PillPageId.POMODORO, R.string.st_PillStudio_Pomodoro, R.string.st_PillStudio_PomodoroDesc, Icons.Rounded.Spa, Color(0xFFF44336)),
    PillIntegration(PillPageId.RECORDER, R.string.st_PillStudio_Recorder, R.string.st_PillStudio_RecorderDesc, Icons.Rounded.FiberManualRecord, Color(0xFFE91E63)),
    PillIntegration(PillPageId.DOWNLOADS, R.string.st_PillStudio_Downloads, R.string.st_PillStudio_DownloadsDesc, Icons.Rounded.Download, Color(0xFF2196F3)),
    PillIntegration(PillPageId.TODO, R.string.st_PillStudio_NextTask, R.string.st_PillStudio_NextTaskDesc, Icons.AutoMirrored.Rounded.PlaylistAddCheck, Color(0xFF673AB7)),
    PillIntegration(PillPageId.STEPS, R.string.st_PillStudio_Steps, R.string.st_PillStudio_StepsDesc, Icons.Rounded.DirectionsWalk, Color(0xFF9C27B0)),
    PillIntegration(PillPageId.BATTERY, R.string.st_PillStudio_Battery, R.string.st_PillStudio_BatteryDesc, Icons.Rounded.BatteryChargingFull, Color(0xFF43A047)),
    PillIntegration(PillPageId.CAFFEINATE, R.string.st_PillStudio_Caffeinate, R.string.st_PillStudio_CaffeinateDesc, Icons.Rounded.Coffee, Color(0xFF795548)),
    PillIntegration(PillPageId.FLASHLIGHT, R.string.st_PillStudio_Flashlight, R.string.st_PillStudio_FlashlightDesc, Icons.Rounded.FlashlightOn, Color(0xFFFFC107)),
    PillIntegration(PillPageId.FOCUS, R.string.st_PillStudio_FocusScore, R.string.st_PillStudio_FocusScoreDesc, Icons.Rounded.CenterFocusStrong, Color(0xFF4CAF50)),
    PillIntegration(PillPageId.ACTIONS, R.string.st_PillStudio_CustomActions, R.string.st_PillStudio_CustomActionsDesc, Icons.Rounded.Bolt, Color(0xFF6750A4)),
)

private val pageMetaById: Map<String, PillIntegration> = pageIntegrations.associateBy { it.id }
private val allPageIds: List<String> = pageIntegrations.map { it.id }

// Fixed geometry is what makes the drag exact: every position is plain arithmetic.
private val RowHeight = 68.dp
private val HeaderAHeight = 56.dp
private val HeaderBHeight = 52.dp
private val HandleWidth = 48.dp
private const val MAX_DOTS = 6

// ─────────────────────────────────────────────────────────────────────────────
// Sheet
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PillStudioSheet(
    viewModel: SettingsViewModel,
    onDismiss: () -> Unit,
) {
    val vibration = LocalVibrationManager.current
    val performanceMode = LocalPerformanceMode.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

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
    val pageOrder by viewModel.pillPageOrder.collectAsState(initial = PillPageId.DEFAULT_ORDER)
    val customActions by viewModel.customActions.collectAsState(initial = emptyList())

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

    // Every known page is always present, even if the stored order predates it.
    val fullOrder = remember(pageOrder) { (pageOrder.filter { it in pageMetaById } + allPageIds).distinct() }
    val storeActive = remember(
        fullOrder, music, timer, stopwatch, pomodoro, recorder, downloads,
        todo, steps, battery, caffeinate, flashlight, focus, actions,
    ) { fullOrder.filter { enabled(it) } }
    val storeInactive = remember(
        fullOrder, music, timer, stopwatch, pomodoro, recorder, downloads,
        todo, steps, battery, caffeinate, flashlight, focus, actions,
    ) { fullOrder.filter { !enabled(it) } }
    val inactiveForCommit = rememberUpdatedState(storeInactive)

    val listState = rememberLazyListState()
    val reorder = remember(listState) {
        PageReorder(
            scope = scope,
            listState = listState,
            rowPx = with(density) { RowHeight.toPx() },
            headerPx = with(density) { HeaderAHeight.toPx() },
            handlePx = with(density) { HandleWidth.toPx() },
            edgePx = with(density) { 56.dp.toPx() },
            onTick = { vibration?.vibrateTick() },
            onCommit = { active -> viewModel.setPillPageOrder(active + inactiveForCommit.value) },
        )
    }
    SideEffect { reorder.store = storeActive }
    LaunchedEffect(storeActive) { reorder.onStoreChanged() }

    fun setPage(id: String, on: Boolean) {
        vibration?.vibrateTick()
        // A page you turn on joins the end of the line; drag it up if it matters more.
        if (on) viewModel.setPillPageOrder(storeActive.filter { it != id } + id + storeInactive.filter { it != id })
        setPageEnabled(viewModel, id, on)
    }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = DashShape.Sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 36.dp),
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { reorder.viewport = it.boundsInRoot() }
                .let {
                    if (performanceMode) it
                    else it.fadingEdges(listState, top = 18.dp, bottom = 32.dp)
                },
        ) {
            item(key = "title") {
                Column {
                    Text(
                        text = stringResource(R.string.st_PillStudio_Title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.st_PillStudio_Subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "stage") {
                Column {
                    Spacer(Modifier.height(16.dp))
                    PillStage(
                        showPill = showPill,
                        active = reorder.display(storeActive),
                        onShowPillChange = {
                            vibration?.vibrateClick()
                            viewModel.setShowToolzPill(it)
                        },
                    )
                }
            }

            item(key = "pages") {
                val shown = reorder.display(storeActive)
                val hidden = fullOrder.filter { it !in shown }
                PageList(
                    reorder = reorder,
                    shown = shown,
                    hidden = hidden,
                    fullOrder = fullOrder,
                    onToggle = ::setPage,
                    actionsSubtitle = when { /* dynamic count/empty state for the ACTIONS page */
                        !actions -> stringResource(R.string.st_PillStudio_ActionsOff)
                        customActions.none { it.pinToPill } -> stringResource(R.string.st_PillStudio_NoPinnedYet)
                        else -> stringResource(R.string.st_PillStudio_PinnedCount, customActions.count { it.pinToPill })
                    },
                )
            }

            item(key = "pill-actions") {
                val orderedActions = customActions.sortedWith(
                    compareBy({ it.sortOrder }, { it.createdAt }, { it.id }),
                )
                val pinnedCount = orderedActions.count { it.pinToPill }
                Column {
                    Spacer(Modifier.height(24.dp))
                    SectionTitle(stringResource(R.string.st_PillStudio_ActionsSection))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.st_PillStudio_ActionsCount, pinnedCount, PillPageId.MAX_PINNED_ACTIONS),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    ExpressiveSurface(
                        shape = DashShape.Card,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(4.dp)) {
                            if (orderedActions.isEmpty()) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Text(
                                        text = stringResource(R.string.st_PillStudio_NoSavedActions),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = stringResource(R.string.st_PillStudio_CreatePinHint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else {
                                orderedActions.forEach { action ->
                                    val atCap = pinnedCount >= PillPageId.MAX_PINNED_ACTIONS
                                    val toggleEnabled = action.pinToPill || !atCap
                                    ToggleRow(
                                        title = action.title,
                                        subtitle = if (!action.pinToPill && atCap) {
                                            stringResource(R.string.st_PillStudio_PillFullMax, PillPageId.MAX_PINNED_ACTIONS)
                                        } else {
                                            action.subtitle?.takeIf { it.isNotBlank() }
                                                ?: stringResource(R.string.st_PillStudio_SavedAction)
                                        },
                                        icon = com.frerox.toolz.data.dashboard.DashboardIconCatalog.resolve(
                                            action.iconName, Icons.Rounded.Bolt,
                                        ),
                                        tint = com.frerox.toolz.ui.screens.dashboard.resolvedAccent(action.colorHex),
                                        checked = action.pinToPill,
                                        enabled = toggleEnabled,
                                        onCheckedChange = { pinned ->
                                            vibration?.vibrateTick()
                                            viewModel.setCustomActionPinnedToPill(action.id, pinned)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "appearance") {
                Column {
                    Spacer(Modifier.height(24.dp))
                    SectionTitle(stringResource(R.string.st_PillStudio_Appearance))
                    Spacer(Modifier.height(8.dp))
                    ExpressiveSurface(
                        shape = DashShape.Card,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(4.dp)) {
                            ToggleRow(
                                title = stringResource(R.string.st_PillStudio_LiquidGlass),
                                subtitle = stringResource(R.string.st_PillStudio_LiquidGlassDesc),
                                icon = Icons.Rounded.BlurOn,
                                tint = MaterialTheme.colorScheme.secondary,
                                checked = liquidGlass,
                                onCheckedChange = {
                                    vibration?.vibrateTick()
                                    viewModel.setPillLiquidGlassEnabled(it)
                                },
                            )
                            ToggleRow(
                                title = stringResource(R.string.st_PillStudio_FillTitle),
                                subtitle = stringResource(R.string.st_PillStudio_FillDesc),
                                icon = Icons.Rounded.AutoAwesome,
                                tint = MaterialTheme.colorScheme.tertiary,
                                checked = fillThePill,
                                onCheckedChange = {
                                    vibration?.vibrateTick()
                                    viewModel.setFillThePillEnabled(it)
                                },
                            )
                        }
                    }
                }
            }

            item(key = "reset") {
                Column {
                    Spacer(Modifier.height(24.dp))
                    com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton(
                        onClick = {
                            vibration?.vibrateClick()
                            reorder.release()
                            viewModel.resetPillToDefaults()
                        },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.st_PillStudio_ResetDefaults))
                    }
                }
            }
        }
    }
}

private fun setPageEnabled(viewModel: SettingsViewModel, id: String, enabled: Boolean) {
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
        PillPageId.ACTIONS -> viewModel.setPillActionsEnabled(enabled)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Stage: master switch + a miniature of the real pill
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun PillStage(
    showPill: Boolean,
    active: List<String>,
    onShowPillChange: (Boolean) -> Unit,
) {
    ExpressiveSurface(
        shape = DashShape.Card,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SettingsShape.Inner)
                    .toggleable(value = showPill, role = Role.Switch, onValueChange = onShowPillChange)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.st_PillStudio_UniversalTitle),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        stringResource(R.string.st_PillStudio_UniversalDesc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CheckSwitch(checked = showPill)
            }
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                PillPreview(active = active, visible = showPill)
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun PillPreview(active: List<String>, visible: Boolean) {
    val colors = MaterialTheme.colorScheme
    val fade = animateFloatAsState(
        targetValue = if (visible) 1f else 0.35f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pillVisible",
    )
    ExpressiveSurface(
        shape = CircleShape,
        color = colors.surfaceContainerHighest,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier
            .graphicsLayer { alpha = fade.value }
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
    ) {
        Row(
            modifier = Modifier
                .height(48.dp)
                .padding(start = 8.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(
                targetState = active.firstOrNull(),
                transitionSpec = {
                    (fadeIn(tween(180, delayMillis = 60)) + slideInVertically(tween(240)) { it / 2 }) togetherWith
                            (fadeOut(tween(90)) + slideOutVertically(tween(200)) { -it / 2 })
                },
                label = "pillTopPage",
            ) { id ->
                val meta = id?.let { pageMetaById[it] }
                val tint = meta?.color ?: colors.primary
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ExpressiveSurface(shape = CircleShape, color = tint.copy(alpha = 0.18f), modifier = Modifier.size(32.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(meta?.icon ?: Icons.Rounded.Home, null, tint = tint, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = meta?.let { stringResource(it.titleRes) } ?: stringResource(R.string.st_Dashboard_Tab_Home),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            AnimatedVisibility(
                visible = active.size > 1,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally(),
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(minOf(active.size, MAX_DOTS)) { index ->
                        val width by animateDpAsState(
                            targetValue = if (index == 0) 14.dp else 5.dp,
                            animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
                            label = "dotWidth",
                        )
                        Box(
                            Modifier
                                .size(width, 5.dp)
                                .clip(CircleShape)
                                .background(
                                    if (index == 0) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.35f),
                                ),
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Page list: one stacked layout, on-pill pages first (draggable), the rest below
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun PageList(
    reorder: PageReorder,
    shown: List<String>,
    hidden: List<String>,
    fullOrder: List<String>,
    onToggle: (String, Boolean) -> Unit,
    actionsSubtitle: String? = null,
) {
    val density = LocalDensity.current
    val rowPx = with(density) { RowHeight.toPx() }
    val headerAPx = with(density) { HeaderAHeight.toPx() }
    val headerBPx = with(density) { HeaderBHeight.toPx() }

    val countA = shown.size
    val countB = hidden.size
    val headerBTop = headerAPx + countA * rowPx
    val total = headerBTop + if (countB > 0) headerBPx + countB * rowPx else 0f

    val spring = spring<Float>(stiffness = Spring.StiffnessMediumLow)
    val totalHeight = animateFloatAsState(total, spring, label = "listHeight")
    val headerBY = animateFloatAsState(headerBTop, spring, label = "headerBY")
    val headerBAlpha = animateFloatAsState(if (countB > 0) 1f else 0f, label = "headerBAlpha")

    StackLayout(
        height = { totalHeight.value.roundToInt() },
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { reorder.stack = it }
            .pointerInput(reorder) {
                // Gesture lives on the (stationary) list, not on the moving row.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val id = reorder.handleAt(down.position) ?: return@awaitEachGesture
                    val slop = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        ?: return@awaitEachGesture
                    reorder.start(id)
                    drag(slop.id) { change ->
                        reorder.dragBy(change.positionChange().y)
                        change.consume()
                    }
                    reorder.finish()
                }
            },
    ) {
        ZoneHeader(
            title = stringResource(R.string.st_PillStudio_OnThePill),
            subtitle = stringResource(
                if (countA == 0) R.string.st_PillStudio_OnThePillEmpty
                else R.string.st_PillStudio_OnThePillHint
            ),
            height = HeaderAHeight,
            y = { 0f },
        )
        ZoneHeader(
            title = stringResource(R.string.st_PillStudio_NotShown),
            subtitle = null,
            height = HeaderBHeight,
            y = { headerBY.value },
            alpha = { headerBAlpha.value },
        )
        fullOrder.forEach { id ->
            val baseMeta = pageMetaById[id]
            val meta = if (id == PillPageId.ACTIONS && actionsSubtitle != null) {
                baseMeta?.copy(subtitleOverride = actionsSubtitle)
            } else baseMeta
            if (meta != null) {
                key(id) {
                    val slotA = shown.indexOf(id)
                    val active = slotA >= 0
                    val targetY = if (active) {
                        headerAPx + slotA * rowPx
                    } else {
                        headerBTop + headerBPx + hidden.indexOf(id) * rowPx
                    }
                    PageRow(
                        meta = meta,
                        active = active,
                        targetY = targetY,
                        dragged = reorder.draggedId == id,
                        lifted = reorder.draggedId == id || reorder.settleId == id,
                        extraOffset = { reorder.extraOffset(id) },
                        onToggle = { onToggle(id, it) },
                        onMove = { reorder.moveBy(id, it) },
                    )
                }
            }
        }
    }
}

/** Stacks every child at the origin; children place themselves with a layer translation. */
@Composable
private fun StackLayout(
    height: () -> Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val width = constraints.maxWidth
        val childConstraints = Constraints.fixedWidth(width)
        val placeables = measurables.map { it.measure(childConstraints) }
        layout(width, height()) { placeables.forEach { it.place(0, 0) } }
    }
}

@Composable
private fun ZoneHeader(
    title: String,
    subtitle: String?,
    height: Dp,
    y: () -> Float,
    alpha: () -> Float = { 1f },
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer {
                translationY = y()
                this.alpha = alpha()
            }
            .padding(bottom = 8.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Column {
            SectionTitle(title)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun PageRow(
    meta: PillIntegration,
    active: Boolean,
    targetY: Float,
    dragged: Boolean,
    lifted: Boolean,
    extraOffset: () -> Float,
    onToggle: (Boolean) -> Unit,
    onMove: (delta: Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val moveUpLabel = stringResource(R.string.st_PillStudio_MoveUp)
    val moveDownLabel = stringResource(R.string.st_PillStudio_MoveDown)

    // The row being dragged follows the finger exactly, so its slot never animates.
    val slotSpec: AnimationSpec<Float> =
        if (dragged) snap() else spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
    val y by animateFloatAsState(targetY, slotSpec, label = "rowY")
    val lift by animateFloatAsState(
        targetValue = if (lifted) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "rowLift",
    )
    val container by animateColorAsState(
        targetValue = when {
            dragged -> colors.surfaceContainerHighest
            active -> colors.surfaceContainer
            else -> colors.surfaceContainer.copy(alpha = 0f)
        },
        label = "rowContainer",
    )
    val contentAlpha by animateFloatAsState(if (active) 1f else 0.62f, label = "rowAlpha")
    val handleWidth by animateDpAsState(
        targetValue = if (active) HandleWidth else 14.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "handleWidth",
    )
    val handleAlpha by animateFloatAsState(if (active) 1f else 0f, label = "handleAlpha")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(RowHeight)
            .zIndex(if (lifted) 1f else 0f)
            .graphicsLayer { translationY = y + extraOffset() }
            .semantics {
                if (active) {
                    customActions = listOf(
                        CustomAccessibilityAction(moveUpLabel) { onMove(-1); true },
                        CustomAccessibilityAction(moveDownLabel) { onMove(1); true },
                    )
                }
            }
            .padding(vertical = 4.dp),
    ) {
        ExpressiveSurface(
            shape = DashShape.Card,
            color = container,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = 1f + 0.025f * lift
                    scaleX = s
                    scaleY = s
                    shadowElevation = 16.dp.toPx() * lift
                    shape = DashShape.Card
                    clip = false
                },
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(handleWidth)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.DragIndicator,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { alpha = handleAlpha },
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .toggleable(value = active, role = Role.Switch, onValueChange = onToggle)
                        .padding(end = 14.dp)
                        .graphicsLayer { alpha = contentAlpha },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExpressiveSurface(
                        shape = RoundedCornerShape(12.dp),
                        color = meta.color.copy(alpha = 0.15f),
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(meta.icon, null, tint = meta.color, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(meta.titleRes),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = meta.subtitleOverride ?: stringResource(meta.subtitleRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    CheckSwitch(checked = active)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Reorder controller
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Drag-to-reorder for the "On the pill" group.
 *
 * Rows have a fixed height, so a row's slot, the swap threshold and the autoscroll
 * compensation are all simple arithmetic on [dragOffset]: no layout info is read and
 * nothing can lag a frame behind the finger. [dragOffset] is relative to the dragged
 * row's current slot and is corrected by one row height on every swap, so the row
 * never jumps.
 */
@Stable
private class PageReorder(
    private val scope: CoroutineScope,
    private val listState: LazyListState,
    private val rowPx: Float,
    private val headerPx: Float,
    private val handlePx: Float,
    private val edgePx: Float,
    private val onTick: () -> Unit,
    private val onCommit: (active: List<String>) -> Unit,
) {
    private val local = mutableStateListOf<String>()
    private var holding by mutableStateOf(false)
    private var dragOffset by mutableFloatStateOf(0f)
    private val settle = Animatable(0f)
    private var autoScrollJob: Job? = null
    private var settleJob: Job? = null

    var draggedId by mutableStateOf<String?>(null)
        private set
    var settleId by mutableStateOf<String?>(null)
        private set

    // Written from composition / layout callbacks, read by gestures and the scroll loop.
    var store: List<String> = emptyList()
    var stack: LayoutCoordinates? = null
    var viewport: Rect = Rect.Zero

    /**
     * What the list should show. While a drag (or its write-back) is in flight the local
     * order wins, unless the set of active pages changed underneath it.
     */
    fun display(store: List<String>): List<String> =
        if (holding && local.size == store.size && local.toSet() == store.toSet()) local else store

    fun onStoreChanged() {
        if (draggedId == null) holding = false
    }

    fun release() {
        holding = false
    }

    fun extraOffset(id: String): Float = when (id) {
        draggedId -> dragOffset
        settleId -> settle.value
        else -> 0f
    }

    /** Which page's drag handle is under [position] (list-local), if any. */
    fun handleAt(position: Offset): String? {
        if (position.x > handlePx) return null
        val relative = position.y - headerPx
        if (relative < 0f) return null
        return display(store).getOrNull((relative / rowPx).toInt())
    }

    fun start(id: String) {
        settleJob?.cancel()
        settleId = null
        local.clear()
        local.addAll(display(store))
        if (id !in local) return
        holding = true
        dragOffset = 0f
        draggedId = id
        onTick()
        autoScrollJob?.cancel()
        autoScrollJob = scope.launch { autoScroll() }
    }

    fun dragBy(dy: Float) {
        if (draggedId == null) return
        dragOffset += dy
        resolveSwaps()
    }

    fun finish() {
        val id = draggedId ?: return
        autoScrollJob?.cancel()
        val from = dragOffset
        settleId = id
        draggedId = null
        dragOffset = 0f
        // UNDISPATCHED: the snap lands before the next frame, so there is no one-frame jump.
        settleJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            settle.snapTo(from)
            settle.animateTo(0f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium))
            settleId = null
        }
        onTick()
        val result = local.toList()
        if (result == store) holding = false else onCommit(result)
    }

    /** Accessibility / non-drag path. */
    fun moveBy(id: String, delta: Int) {
        val list = display(store).toMutableList()
        val from = list.indexOf(id)
        if (from < 0) return
        val to = (from + delta).coerceIn(0, list.lastIndex)
        if (to == from) return
        list.add(to, list.removeAt(from))
        local.clear()
        local.addAll(list)
        holding = true
        onTick()
        onCommit(list)
    }

    private fun resolveSwaps() {
        val id = draggedId ?: return
        var index = local.indexOf(id)
        if (index < 0) return
        val last = local.lastIndex
        dragOffset = dragOffset.coerceIn(-index * rowPx, (last - index) * rowPx)
        while (dragOffset > rowPx / 2f && index < last) {
            local.add(index + 1, local.removeAt(index))
            index++
            dragOffset -= rowPx
            onTick()
        }
        while (dragOffset < -rowPx / 2f && index > 0) {
            local.add(index - 1, local.removeAt(index))
            index--
            dragOffset += rowPx
            onTick()
        }
    }

    private suspend fun autoScroll() {
        var last = withFrameNanos { it }
        while (draggedId != null) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
            last = now

            val id = draggedId ?: return
            val coordinates = stack?.takeIf { it.isAttached } ?: continue
            val viewport = viewport
            if (viewport.isEmpty) continue
            val index = local.indexOf(id)
            if (index < 0) continue

            val top = coordinates.positionInRoot().y + headerPx + index * rowPx + dragOffset
            val bottom = top + rowPx
            val startEdge = viewport.top + edgePx
            val endEdge = viewport.bottom - edgePx
            val speed = when {
                top < startEdge -> -((startEdge - top) / edgePx).coerceIn(0f, 1f) * MAX_SCROLL_PX_PER_SECOND
                bottom > endEdge -> ((bottom - endEdge) / edgePx).coerceIn(0f, 1f) * MAX_SCROLL_PX_PER_SECOND
                else -> 0f
            }
            if (speed != 0f) {
                val consumed = listState.scrollBy(speed * dt)
                if (consumed != 0f) {
                    // Content moved under a stationary finger; the row has to travel with it.
                    dragOffset += consumed
                    resolveSwaps()
                }
            }
        }
    }

    private companion object {
        const val MAX_SCROLL_PX_PER_SECOND = 1_300f
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Small pieces
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .toggleable(
                value = checked,
                role = Role.Switch,
                enabled = enabled,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.55f },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExpressiveSurface(
            shape = RoundedCornerShape(12.dp),
            color = tint.copy(alpha = 0.15f),
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        CheckSwitch(checked = checked, enabled = enabled)
    }
}

/** Display-only: the surrounding row owns the toggle so the whole row is one target. */
@Composable
private fun CheckSwitch(checked: Boolean, enabled: Boolean = true) {
    com.frerox.toolz.ui.components.ExpressiveSwitchDisplay(
        checked = checked,
        enabled = enabled,
    )
}