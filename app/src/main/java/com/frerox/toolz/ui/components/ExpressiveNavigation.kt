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

package com.frerox.toolz.ui.components

import android.content.res.Configuration
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.frerox.toolz.data.dashboard.CustomActionEntity
import com.frerox.toolz.data.dashboard.DashboardHomeEntity
import com.frerox.toolz.data.dashboard.DashboardIconCatalog
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScope
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager
import com.frerox.toolz.ui.theme.ToolzTheme
import kotlinx.coroutines.launch

@Composable
fun ExpressiveNavigationBar(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    tonalElevation: Dp = 0.dp,
    windowInsets: WindowInsets = NavigationBarDefaults.windowInsets,
    content: @Composable RowScope.() -> Unit
) {
    val liquidGlass = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current
    val config = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current

    val barModifier = if (liquidGlass && backdrop != null) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val blurPx = with(density) { config.blurRadiusDp.dp.toPx() }
        val lensHeight = with(density) { (config.refractionDp * 0.6f).dp.toPx() }
        val lensAmount = with(density) { config.refractionDp.dp.toPx() }
        val barShape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        modifier.then(
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { barShape },
                effects = {
                    vibrancy()
                    blur(blurPx)
                    lens(
                        refractionHeight = lensHeight,
                        refractionAmount = lensAmount,
                        depthEffect = true,
                        chromaticAberration = true,
                    )
                },
                highlight = {
                    Highlight(
                        style = com.kyant.backdrop.highlight.HighlightStyle.Default(
                            color = Color.White.copy(alpha = 0.55f),
                            angle = 90f,
                            falloff = 1.8f,
                        )
                    )
                },
                onDrawSurface = { drawRect(containerColor.copy(alpha = config.tintAlpha)) }
            )
        )
    } else {
        modifier
    }

    NavigationBar(
        modifier = barModifier,
        containerColor = if (liquidGlass && backdrop != null) Color.Transparent else containerColor,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        windowInsets = windowInsets,
        content = content
    )
}

@Composable
fun RowScope.ExpressiveNavigationBarItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    selectedIcon: @Composable () -> Unit = icon,
    enabled: Boolean = true,
    label: @Composable (() -> Unit)? = null,
    alwaysShowLabel: Boolean = true,
    colors: NavigationBarItemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        indicatorColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ),
    interactionSource: MutableInteractionSource? = null,
) {
    val performanceMode = LocalPerformanceMode.current
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val resolvedInteractionSource = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by resolvedInteractionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            performanceMode -> 1f
            isPressed -> 0.92f
            selected -> 1.08f
            else -> 1f
        },
        animationSpec = if (performanceMode) tween(durationMillis = 90) else spring(
            dampingRatio = 0.5f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "navItemScale",
    )

    NavigationBarItem(
        selected = selected,
        onClick = {
            haptic.tick()
            currentOnClick()
        },
        icon = {
            Box(modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            }) {
                if (selected) selectedIcon() else icon()
            }
        },
        modifier = modifier,
        enabled = enabled,
        label = label,
        alwaysShowLabel = alwaysShowLabel,
        colors = colors,
        interactionSource = resolvedInteractionSource
    )
}

/**
 * Premium Wide Navigation Rail with expanded/collapsed expressive transitions.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzWideNavigationRail(
    selectedItem: Int,
    onItemSelected: (Int) -> Unit,
    items: List<Pair<String, ImageVector>>,
    modifier: Modifier = Modifier,
    header: @Composable (() -> Unit)? = null,
    expandedHeaderTopPadding: Dp = 64.dp,
) {
    val state = rememberWideNavigationRailState()
    val scope = rememberCoroutineScope()
    val haptic = rememberToolzHapticFeedback()

    WideNavigationRail(
        modifier = modifier,
        state = state,
        header = {
            Column(modifier = Modifier.padding(start = 24.dp, top = expandedHeaderTopPadding)) {
                if (header != null) {
                    header()
                    Spacer(Modifier.height(16.dp))
                }
                IconButton(
                    onClick = {
                        haptic.tick()
                        scope.launch {
                            if (state.targetValue == WideNavigationRailValue.Expanded) {
                                state.collapse()
                            } else {
                                state.expand()
                            }
                        }
                    },
                ) {
                    Icon(
                        if (state.targetValue == WideNavigationRailValue.Expanded)
                            Icons.Rounded.KeyboardDoubleArrowLeft else Icons.Rounded.Menu,
                        contentDescription = "Toggle Rail"
                    )
                }
            }
        },
    ) {
        WideRailItems(
            items = items,
            selectedItem = selectedItem,
            railExpanded = state.targetValue == WideNavigationRailValue.Expanded,
            onItemSelected = onItemSelected,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzModalWideNavigationRail(
    selectedItem: Int,
    onItemSelected: (Int) -> Unit,
    items: List<Pair<String, ImageVector>>,
    modifier: Modifier = Modifier,
    header: @Composable (() -> Unit)? = null,
    expandedHeaderTopPadding: Dp = 64.dp,
) {
    val state = rememberWideNavigationRailState()
    val scope = rememberCoroutineScope()
    val haptic = rememberToolzHapticFeedback()

    ModalWideNavigationRail(
        modifier = modifier,
        state = state,
        expandedHeaderTopPadding = expandedHeaderTopPadding,
        header = {
            Column(modifier = Modifier.padding(start = 24.dp)) {
                if (header != null) {
                    header()
                    Spacer(Modifier.height(16.dp))
                }
                IconButton(
                    onClick = {
                        haptic.tick()
                        scope.launch {
                            if (state.targetValue == WideNavigationRailValue.Expanded) {
                                state.collapse()
                            } else {
                                state.expand()
                            }
                        }
                    },
                ) {
                    Icon(
                        if (state.targetValue == WideNavigationRailValue.Expanded)
                            Icons.Rounded.KeyboardDoubleArrowLeft else Icons.Rounded.Menu,
                        contentDescription = "Toggle Rail",
                    )
                }
            }
        },
    ) {
        WideRailItems(
            items = items,
            selectedItem = selectedItem,
            railExpanded = state.targetValue == WideNavigationRailValue.Expanded,
            onItemSelected = onItemSelected,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ToolzFloatingToolbar(
    homes: List<DashboardHomeEntity>,
    selectedHomeId: String,
    onHomeSelected: (String) -> Unit,
    onOpenHomeManager: () -> Unit = {},
    modifier: Modifier = Modifier,
    backdropOverride: Backdrop? = null,
    // Universal Pill Props
    musicState: com.frerox.toolz.ui.screens.media.MusicUiState? = null,
    musicViewModel: com.frerox.toolz.ui.screens.media.MusicPlayerViewModel? = null,
    timerState: com.frerox.toolz.ui.screens.time.TimerState? = null,
    timerViewModel: com.frerox.toolz.ui.screens.time.TimerViewModel? = null,
    stopwatchState: com.frerox.toolz.ui.screens.time.StopwatchState? = null,
    stopwatchViewModel: com.frerox.toolz.ui.screens.time.StopwatchViewModel? = null,
    pomodoroState: com.frerox.toolz.ui.screens.time.PomodoroState? = null,
    pomodoroViewModel: com.frerox.toolz.ui.screens.time.PomodoroViewModel? = null,
    stepsState: com.frerox.toolz.ui.screens.sensors.StepState? = null,
    stepsViewModel: com.frerox.toolz.ui.screens.sensors.StepCounterViewModel? = null,
    recordingState: com.frerox.toolz.ui.screens.sensors.RecordingState? = null,
    recorderViewModel: com.frerox.toolz.ui.screens.sensors.VoiceRecorderViewModel? = null,
    catalogState: com.frerox.toolz.ui.screens.media.catalog.CatalogUiState? = null,
    todoViewModel: com.frerox.toolz.ui.screens.todo.TodoViewModel? = null,
    caffeinateViewModel: com.frerox.toolz.ui.screens.focus.CaffeinateViewModel? = null,
    focusViewModel: com.frerox.toolz.ui.screens.focus.FocusFlowViewModel? = null,
    pillCustomActions: List<CustomActionEntity> = emptyList(),
    onExecuteAction: (CustomActionEntity) -> Unit = {},
    featuredSuggestions: List<com.frerox.toolz.data.dashboard.FeaturedSuggestion> = emptyList(),
    batteryLevel: Int = 100,
    isBatteryCharging: Boolean = false,
    fillThePill: Boolean = false,
    onNavigate: (String) -> Unit = {},
    offlineState: com.frerox.toolz.util.OfflineState = com.frerox.toolz.util.OfflineState.ONLINE,
    settingsRepository: com.frerox.toolz.data.settings.SettingsRepository? = null,
    showToolzPill: Boolean = true,
) {
    // Master switch: render nothing at all so the homes strip never floats on
    // its own when the user has turned the pill off.
    if (!showToolzPill) return
    val haptic = rememberToolzHapticFeedback()
    val performanceMode = LocalPerformanceMode.current
    val glassEnabledGlobal = LocalLiquidGlassEnabled.current
    val glassConfig = LocalLiquidGlassConfig.current
    val pillGlassEnabled by settingsRepository?.pillLiquidGlassEnabled?.collectAsState(true)
        ?: remember { mutableStateOf(true) }
    val activeBackdrop = backdropOverride ?: LocalLiquidGlassBackdrop.current
    val useLiquidGlass = glassEnabledGlobal && pillGlassEnabled && activeBackdrop != null

    val isPillCollapsed by settingsRepository?.pillCollapsed?.collectAsState(false)
        ?: remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val setPillCollapsed: (Boolean) -> Unit = { collapsed ->
        coroutineScope.launch { settingsRepository?.setPillCollapsed(collapsed) }
    }

    val isCaffeinated by caffeinateViewModel?.isServiceRunning?.collectAsState(false) ?: remember { mutableStateOf(false) }
    val flashlightRepository = com.frerox.toolz.MainActivity.LocalFlashlightRepository.current
    val isFlashlightOn by flashlightRepository?.isOn?.collectAsState(false) ?: remember { mutableStateOf(false) }
    val todoState by todoViewModel?.uiState?.collectAsState(null) ?: remember { mutableStateOf(null) }
    val isFocusAuthorized by focusViewModel?.isFullyAuthorized?.collectAsState(false) ?: remember { mutableStateOf(false) }

    val toolbarLifecycleEvent = rememberLifecycleEvent()
    LaunchedEffect(toolbarLifecycleEvent) {
        if (toolbarLifecycleEvent == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
            try { focusViewModel?.refreshStats() } catch (_: Exception) { }
        }
    }

    val pillTodoEnabled by settingsRepository?.pillTodoEnabled?.collectAsState(true) ?: remember { mutableStateOf(true) }
    val pillFocusEnabled by settingsRepository?.pillFocusEnabled?.collectAsState(false) ?: remember { mutableStateOf(false) }
    val pillMusicEnabled by settingsRepository?.pillMusicEnabled?.collectAsState(true) ?: remember { mutableStateOf(true) }
    val pillTimerEnabled by settingsRepository?.pillTimerEnabled?.collectAsState(true) ?: remember { mutableStateOf(true) }
    val pillStopwatchEnabled by settingsRepository?.pillStopwatchEnabled?.collectAsState(true) ?: remember { mutableStateOf(true) }
    val pillPomodoroEnabled by settingsRepository?.pillPomodoroEnabled?.collectAsState(true) ?: remember { mutableStateOf(true) }
    val pillStepsEnabled by settingsRepository?.pillStepsEnabled?.collectAsState(true) ?: remember { mutableStateOf(true) }
    val pillRecorderEnabled by settingsRepository?.pillRecorderEnabled?.collectAsState(true) ?: remember { mutableStateOf(true) }
    val pillCaffeinateEnabled by settingsRepository?.pillCaffeinateEnabled?.collectAsState(true) ?: remember { mutableStateOf(true) }
    val pillFlashlightEnabled by settingsRepository?.pillFlashlightEnabled?.collectAsState(true) ?: remember { mutableStateOf(true) }
    val pillCatalogDownloadEnabled by settingsRepository?.pillCatalogDownloadEnabled?.collectAsState(true) ?: remember { mutableStateOf(true) }
    val pillBatteryEnabled by settingsRepository?.pillBatteryEnabled?.collectAsState(true) ?: remember { mutableStateOf(true) }
    val pillActionsEnabled by settingsRepository?.pillActionsEnabled?.collectAsState(true) ?: remember { mutableStateOf(true) }

    val activeServicesCount = remember(
        musicState?.isPlaying, timerState?.isRunning, timerState?.isRinging,
        stopwatchState?.isRunning, pomodoroState?.isRunning, recordingState?.isRecording,
        isCaffeinated, isFlashlightOn, catalogState?.downloadingTracks?.size,
        pillMusicEnabled, pillTimerEnabled, pillStopwatchEnabled, pillPomodoroEnabled,
        pillRecorderEnabled, pillCaffeinateEnabled, pillFlashlightEnabled, pillCatalogDownloadEnabled,
    ) {
        listOf(
            pillMusicEnabled && musicState?.isPlaying == true,
            pillTimerEnabled && (timerState?.isRunning == true || timerState?.isRinging == true),
            pillStopwatchEnabled && stopwatchState?.isRunning == true,
            pillPomodoroEnabled && pomodoroState?.isRunning == true,
            pillRecorderEnabled && recordingState?.isRecording == true,
            pillCaffeinateEnabled && isCaffeinated,
            pillFlashlightEnabled && isFlashlightOn,
            pillCatalogDownloadEnabled && catalogState?.downloadingTracks?.isNotEmpty() == true,
        ).count { it }
    }

    val hasAnyPillPage = (pillCatalogDownloadEnabled && catalogState?.downloadingTracks?.isNotEmpty() == true) ||
            (pillMusicEnabled && (musicState?.isPlaying == true || musicState?.currentTrack != null)) ||
            (pillTimerEnabled && (timerState?.isRunning == true || timerState?.isRinging == true || (timerState?.remainingTime ?: 0L) > 0L)) ||
            (pillStopwatchEnabled && (stopwatchState?.isRunning == true || (stopwatchState?.elapsedTime ?: 0L) > 0L)) ||
            (pillPomodoroEnabled && pomodoroState?.isRunning == true) ||
            (pillRecorderEnabled && (recordingState?.isRecording == true || recordingState?.isPaused == true)) ||
            (pillTodoEnabled && todoState?.tasks?.isNotEmpty() == true) ||
            (pillCaffeinateEnabled && isCaffeinated) ||
            (pillFlashlightEnabled && isFlashlightOn) ||
            (pillFocusEnabled && isFocusAuthorized) ||
            (pillStepsEnabled && stepsState?.isSensorPresent == true && stepsState?.isEnabledInSettings == true) ||
            (pillBatteryEnabled && (isBatteryCharging || batteryLevel in 1..15)) ||
            (pillActionsEnabled && pillCustomActions.isNotEmpty())

    val hasActiveService = showToolzPill && activeServicesCount > 0
    // Idle = calm home switcher. Only a genuinely running service (or the
    // opt-in fill suggestion) expands the capsule into a live row.
    val showExpandedPill = showToolzPill && !isPillCollapsed && (hasActiveService || fillThePill)
    val showCollapsedChip = showToolzPill && isPillCollapsed && (hasActiveService || hasAnyPillPage || fillThePill)

    val toolbarWidth by animateDpAsState(
        targetValue = when {
            showExpandedPill -> 348.dp
            showCollapsedChip -> 304.dp
            else -> 280.dp
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "toolbarWidth"
    )

    val toolbarHeight by animateDpAsState(
        targetValue = when {
            showExpandedPill -> 152.dp
            showCollapsedChip -> 98.dp
            else -> 72.dp
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "toolbarHeight"
    )

    val cornerRadius by animateDpAsState(
        targetValue = 32.dp,
        animationSpec = com.frerox.toolz.ui.screens.dashboard.DashMotion.settled(),
        label = "toolbarCorner"
    )
    val toolbarShape = com.frerox.toolz.ui.screens.dashboard.DashShape.Pill
    val uiSensor = if (useLiquidGlass) com.kyant.backdrop.catalog.utils.rememberUISensor() else null
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    val baseModifier = modifier
        .padding(bottom = 20.dp)
        .navigationBarsPadding()
        .width(toolbarWidth)
        .height(toolbarHeight)
        .pointerInput(isPillCollapsed, showToolzPill) {
            if (!showToolzPill) return@pointerInput
            var dragAccum = 0f
            detectVerticalDragGestures(
                onDragStart = { dragAccum = 0f },
                onVerticalDrag = { _, dragAmount ->
                    dragAccum += dragAmount
                    if (dragAccum > 36f && !isPillCollapsed) {
                        haptic.tick()
                        setPillCollapsed(true)
                        dragAccum = 0f
                    } else if (dragAccum < -36f && isPillCollapsed) {
                        haptic.tick()
                        setPillCollapsed(false)
                        dragAccum = 0f
                    }
                }
            )
        }

    val surfaceModifier = if (useLiquidGlass && activeBackdrop != null) {
        val effBlur = if (performanceMode || glassConfig.performanceMode) 4f else glassConfig.blurRadiusDp.coerceIn(6f, 18f)
        val effRefract = if (performanceMode || glassConfig.performanceMode) 8f else glassConfig.refractionDp.coerceIn(10f, 26f)
        baseModifier
            .drawBackdrop(
                backdrop = activeBackdrop,
                shape = { toolbarShape },
                effects = {
                    if (!performanceMode && !glassConfig.performanceMode) vibrancy()
                    blur(effBlur.dp.toPx())
                    lens(
                        refractionHeight = (effRefract * 0.6f).dp.toPx(),
                        refractionAmount = effRefract.dp.toPx(),
                        depthEffect = !performanceMode,
                        chromaticAberration = !performanceMode,
                    )
                },
                highlight = {
                    Highlight(
                        style = HighlightStyle.Default(
                            color = Color.White.copy(alpha = if (performanceMode) 0.35f else 0.6f),
                            angle = if (performanceMode || uiSensor == null) 135f else uiSensor.gravityAngle,
                            falloff = 1.4f,
                        )
                    )
                },
                shadow = { Shadow(radius = if (performanceMode) 8.dp else 18.dp, color = Color.Black.copy(alpha = 0.22f)) },
                innerShadow = { InnerShadow(radius = 4.dp, color = Color.White.copy(alpha = 0.16f)) },
                onDrawSurface = {
                    drawRect(Color.White.copy(alpha = glassConfig.tintAlpha.coerceIn(0.12f, 0.42f)))
                },
            )
            .then(
                if (hasActiveService) {
                    Modifier.border(
                        width = 1.6.dp,
                        brush = Brush.sweepGradient(listOf(primaryColor, secondaryColor, primaryColor)),
                        shape = toolbarShape,
                    )
                } else Modifier
            )
    } else {
        baseModifier
            .clip(toolbarShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f))
            .border(
                width = if (hasActiveService) 1.8.dp else 1.dp,
                brush = if (hasActiveService) Brush.sweepGradient(listOf(primaryColor, secondaryColor, primaryColor))
                else SolidColor(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                shape = toolbarShape,
            )
    }

    Box(
        modifier = surfaceModifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize(),
        ) {
            // Collapsed compact chip
            AnimatedVisibility(
                visible = showCollapsedChip,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .bouncyClick {
                            haptic.tick()
                            setPillCollapsed(false)
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (hasActiveService) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (activeServicesCount > 0) "$activeServicesCount active · Swipe up" else "Pill minimized · Tap",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Expanded Pill Content
            AnimatedVisibility(
                visible = showExpandedPill,
                enter = expandVertically(spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(),
            ) {
                Box(
                    modifier = Modifier
                        .height(78.dp)
                        .fillMaxWidth()
                ) {
                    if (musicState != null && musicViewModel != null &&
                        timerState != null && timerViewModel != null &&
                        stopwatchState != null && stopwatchViewModel != null &&
                        pomodoroState != null && pomodoroViewModel != null &&
                        stepsState != null && stepsViewModel != null &&
                        recordingState != null && recorderViewModel != null &&
                        catalogState != null && todoViewModel != null &&
                        caffeinateViewModel != null && settingsRepository != null
                    ) {
                        com.frerox.toolz.ui.screens.dashboard.UniversalPill(
                            musicState = musicState,
                            musicViewModel = musicViewModel,
                            timerState = timerState,
                            timerViewModel = timerViewModel,
                            stopwatchState = stopwatchState,
                            stopwatchViewModel = stopwatchViewModel,
                            pomodoroState = pomodoroState,
                            pomodoroViewModel = pomodoroViewModel,
                            stepsState = stepsState,
                            stepsViewModel = stepsViewModel,
                            recordingState = recordingState,
                            recorderViewModel = recorderViewModel,
                            catalogState = catalogState,
                            todoViewModel = todoViewModel,
                            caffeinateViewModel = caffeinateViewModel,
                            focusViewModel = focusViewModel ?: hiltViewModel(),
                            pillCustomActions = pillCustomActions,
                            onExecuteAction = onExecuteAction,
                            featuredSuggestions = featuredSuggestions,
                            batteryLevel = batteryLevel,
                            isBatteryCharging = isBatteryCharging,
                            fillThePill = fillThePill,
                            onNavigate = onNavigate,
                            offlineState = offlineState,
                            settingsRepository = settingsRepository,
                            modifier = Modifier.fillMaxSize(),
                            isEmbedded = true,
                        )
                    }
                }
            }

            // Dynamic Homes Navigation Strip
            if (showExpandedPill || showCollapsedChip) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                )
            }
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                val homesScrollState = rememberScrollState()
                Row(
                    modifier = Modifier
                        .let {
                            if (performanceMode) it
                            else it.horizontalFadingEdges(homesScrollState, left = 14.dp, right = 14.dp)
                        }
                        .horizontalScroll(homesScrollState)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                homes.forEach { home ->
                    val selected = selectedHomeId == home.id
                    val accent = home.accentColorHex?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
                    val iconColor by animateColorAsState(
                        targetValue = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        animationSpec = tween(240),
                        label = "homeTabColor",
                    )
                    val containerColor by animateColorAsState(
                        targetValue = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
                        animationSpec = tween(240),
                        label = "homeTabBg",
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                        label = "homeTabScale",
                    )

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(containerColor)
                            .combinedClickable(
                                onClick = {
                                    haptic.tick()
                                    onHomeSelected(home.id)
                                },
                                onLongClick = {
                                    haptic.tick()
                                    onOpenHomeManager()
                                },
                            )
                            .padding(horizontal = if (selected) 12.dp else 9.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = DashboardIconCatalog.resolve(home.iconName),
                            contentDescription = home.title,
                            tint = iconColor,
                            modifier = Modifier
                                .size(21.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                },
                        )
                        AnimatedVisibility(
                            visible = selected && homes.size <= 6,
                            enter = expandHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                            exit = shrinkHorizontally(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(),
                        ) {
                            Text(
                                text = home.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

/**
 * Adaptive Navigation Suite Scaffold for Toolz.
 */
@Composable
fun ToolzNavigationSuiteScaffold(
    navigationSuiteItems: NavigationSuiteScope.() -> Unit,
    modifier: Modifier = Modifier,
    windowAdaptiveInfo: WindowAdaptiveInfo = currentWindowAdaptiveInfo(),
    content: @Composable () -> Unit,
) {
    val layoutType = NavigationSuiteScaffoldDefaults
        .calculateFromAdaptiveInfo(windowAdaptiveInfo)

    NavigationSuiteScaffold(
        navigationSuiteItems = navigationSuiteItems,
        layoutType = layoutType,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        navigationSuiteColors = NavigationSuiteDefaults.colors(
            navigationBarContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            navigationRailContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        modifier = modifier,
        content = content
    )
}

/**
 * Floating Action Button Menu for complex multi-action entries.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveFabMenu(
    items: List<Triple<String, ImageVector, () -> Unit>>,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    var expanded by remember { mutableStateOf(false) }
    val haptic = rememberToolzHapticFeedback()

    FloatingActionButtonMenu(
        modifier = modifier,
        expanded = expanded,
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = {
                    haptic.tick()
                    expanded = it
                },
            ) {
                val imageVector by remember {
                    derivedStateOf {
                        if (checkedProgress > 0.5f) Icons.Rounded.Close else Icons.Rounded.Add
                    }
                }
                Icon(
                    painter = rememberVectorPainter(imageVector),
                    contentDescription = contentDescription,
                    modifier = Modifier.animateIcon({ checkedProgress }),
                )
            }
        },
    ) {
        items.forEach { item ->
            FloatingActionButtonMenuItem(
                onClick = {
                    haptic.click()
                    expanded = false
                    item.third()
                },
                icon = { Icon(item.second, contentDescription = null) },
                text = {
                    Text(
                        text = item.first,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WideRailItems(
    items: List<Pair<String, ImageVector>>,
    selectedItem: Int,
    railExpanded: Boolean,
    onItemSelected: (Int) -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnItemSelected by rememberUpdatedState(onItemSelected)
    items.forEachIndexed { index, item ->
        WideNavigationRailItem(
            railExpanded = railExpanded,
            icon = { Icon(item.second, contentDescription = item.first) },
            label = { Text(item.first) },
            selected = selectedItem == index,
            onClick = {
                haptic.click()
                currentOnItemSelected(index)
            },
        )
    }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExpressiveNavigationPreview() {
    ToolzTheme(dynamicColor = false) {
        Row(modifier = Modifier.fillMaxSize()) {
            ToolzWideNavigationRail(
                selectedItem = 0,
                onItemSelected = {},
                items = listOf("Dashboard" to Icons.Rounded.Dashboard, "Settings" to Icons.Rounded.Settings),
                header = { Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(32.dp)) }
            )

            Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ExpressiveFabMenu(
                        items = listOf(
                            Triple("Add Item", Icons.Rounded.Add, {}),
                            Triple("Save", Icons.Rounded.Save, {})
                        )
                    )
                    Spacer(Modifier.height(16.dp))
                    ExpressiveNavigationBar {
                        ExpressiveNavigationBarItem(
                            selected = true,
                            onClick = {},
                            icon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                            label = { Text("Profile") }
                        )
                        ExpressiveNavigationBarItem(
                            selected = false,
                            onClick = {},
                            icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                            label = { Text("Settings") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ToolzNavigationRail(
    modifier: Modifier = Modifier,
    containerColor: Color = NavigationRailDefaults.ContainerColor,
    contentColor: Color = contentColorFor(containerColor),
    header: @Composable (ColumnScope.() -> Unit)? = null,
    windowInsets: WindowInsets = NavigationRailDefaults.windowInsets,
    content: @Composable ColumnScope.() -> Unit,
) {
    NavigationRail(
        modifier = modifier,
        containerColor = containerColor,
        contentColor = contentColor,
        header = header,
        windowInsets = windowInsets,
        content = content,
    )
}

@Composable
fun ToolzNavigationRailItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: @Composable (() -> Unit)? = null,
    alwaysShowLabel: Boolean = true,
    colors: NavigationRailItemColors = NavigationRailItemDefaults.colors(),
    interactionSource: MutableInteractionSource? = null,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val resolvedInteractionSource = interactionSource ?: remember { MutableInteractionSource() }

    NavigationRailItem(
        selected = selected,
        onClick = {
            haptic.click()
            currentOnClick()
        },
        icon = icon,
        modifier = modifier.expressivePressScale(resolvedInteractionSource, enabled),
        enabled = enabled,
        label = label,
        alwaysShowLabel = alwaysShowLabel,
        colors = colors,
        interactionSource = resolvedInteractionSource,
    )
}
