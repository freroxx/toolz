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
import com.frerox.toolz.R
import com.frerox.toolz.data.dashboard.CustomActionEntity
import com.frerox.toolz.data.dashboard.DashboardHomeEntity
import com.frerox.toolz.data.dashboard.DashboardIconCatalog
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.screens.time.isPillVisible
import com.frerox.toolz.ui.screens.time.isPillVisible as isPomodoroPillVisible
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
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
    val performanceMode = LocalPerformanceMode.current

    // Performance mode (global or glass-specific) renders the bar flat: the
    // old "reduced" blur+lens still recorded a backdrop layer every frame,
    // which is the opposite of what performance mode promises. The branch
    // below also makes the container opaque via containerColor.
    val glassPerformanceMode = performanceMode || config.performanceMode
    val barModifier = if (liquidGlass && backdrop != null && !glassPerformanceMode) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val barShape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        val blurRadius = (config.blurRadiusDp * 0.6f).coerceIn(1f, 12f)
        val refraction = config.refractionDp.coerceIn(4f, 32f)
        val barTintAlpha = config.tintAlpha
        // Rebuild only when the material inputs change. Re-creating the
        // drawBackdrop node on every recomposition re-records its offscreen
        // layer, which made the always-on navigation bar a steady frame cost.
        val glassModifier = remember(backdrop, blurRadius, refraction, barTintAlpha, barShape, containerColor, density) {
            val blurPx = with(density) { blurRadius.dp.toPx() }
            val lensHeight = with(density) { (refraction * 0.6f).dp.toPx() }
            val lensAmount = with(density) { refraction.dp.toPx() }
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { barShape },
                effects = {
                    vibrancy()
                    blur(blurPx)
                    lens(
                        refractionHeight = lensHeight,
                        refractionAmount = lensAmount,
                        depthEffect = false,
                        chromaticAberration = false,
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
                onDrawSurface = { drawRect(containerColor.copy(alpha = barTintAlpha)) }
            )
        }
        modifier.then(glassModifier)
    } else {
        modifier
    }

    NavigationBar(
        modifier = barModifier,
        containerColor = if (liquidGlass && backdrop != null && !glassPerformanceMode) Color.Transparent else containerColor,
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
                        contentDescription = stringResource(R.string.st_WifiTweaksScreen_toggle_nav)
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
                        contentDescription = stringResource(R.string.st_WifiTweaksScreen_toggle_nav),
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
    executingActionIds: Set<String> = emptySet(),
    onEditCustomAction: (CustomActionEntity) -> Unit = {},
    featuredSuggestions: List<com.frerox.toolz.data.dashboard.FeaturedSuggestion> = emptyList(),
    batteryLevel: Int = 100,
    isBatteryCharging: Boolean = false,
    fillThePill: Boolean = false,
    onNavigate: (String) -> Unit = {},
    offlineState: com.frerox.toolz.util.OfflineState = com.frerox.toolz.util.OfflineState.ONLINE,
    settingsRepository: com.frerox.toolz.data.settings.SettingsRepository? = null,
    showToolzPill: Boolean = true,
    pagerPositionProvider: (() -> Float)? = null,
) {
    // No early return on !showToolzPill: the only caller composes this inside
    // an AnimatedVisibility keyed on the same switch, and returning empty
    // here would make that exit animation run on an already-blank toolbar.
    // Staying composed lets the outer slide/fade exit animate real content;
    // the inner AnimatedVisibilities below gate on showToolzPill-derived
    // state (showExpandedPill / showCollapsedChip) and fade it out. When the
    // outer visibility is fully hidden this content is not composed at all.
    val haptic = rememberToolzHapticFeedback()
    val performanceMode = LocalPerformanceMode.current
    val glassEnabledGlobal = LocalLiquidGlassEnabled.current
    val glassConfig = LocalLiquidGlassConfig.current
    val pillGlassEnabled by settingsRepository?.pillLiquidGlassEnabled?.collectAsState(true)
        ?: remember { mutableStateOf(true) }
    val activeBackdrop = backdropOverride ?: LocalLiquidGlassBackdrop.current
    // Performance mode (global or glass-specific) drops the pill to its
    // solid surface instead of running a reduced blur+lens every frame.
    val useLiquidGlass = glassEnabledGlobal && pillGlassEnabled && activeBackdrop != null &&
        !performanceMode && !glassConfig.performanceMode

    val isPillCollapsed by settingsRepository?.pillCollapsed?.collectAsState(false)
        ?: remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val setPillCollapsed: (Boolean) -> Unit = { collapsed ->
        coroutineScope.launch { settingsRepository?.setPillCollapsed(collapsed) }
    }

    // User explicitly expanded the pill (chip tap / swipe up) while only
    // inert pages exist (todo, steps, battery, focus, custom actions).
    // Without this, expanding from the collapsed chip landed on the idle
    // homes strip with no way to reach those pages.
    var pillManuallyExpanded by remember { mutableStateOf(false) }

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

    val pomodoroPillVisible = pomodoroState?.isPomodoroPillVisible == true

    // Bucketed remember keys for activeServicesCount: only the booleans the
    // count actually reads (track presence, timer visibility deps, elapsed>0),
    // never whole ticking state objects / raw times.
    val navMusicTrackPresent = musicState?.currentTrack != null
    val navTimerHasRemaining = (timerState?.remainingTime ?: 0L) > 0L
    val navTimerBelowInitial = timerState != null && timerState.remainingTime < timerState.initialTime
    val navStopwatchHasElapsed = (stopwatchState?.elapsedTime ?: 0L) > 0L

    val activeServicesCount = remember(
        musicState?.isPlaying, navMusicTrackPresent,
        timerState?.isRunning, timerState?.isRinging, navTimerHasRemaining,
        navTimerBelowInitial, timerState?.hasRun,
        stopwatchState?.isRunning, navStopwatchHasElapsed,
        pomodoroPillVisible,
        recordingState?.isRecording, recordingState?.isPaused,
        isCaffeinated, isFlashlightOn, catalogState?.downloadingTracks?.size,
        pillMusicEnabled, pillTimerEnabled, pillStopwatchEnabled, pillPomodoroEnabled,
        pillRecorderEnabled, pillCaffeinateEnabled, pillFlashlightEnabled, pillCatalogDownloadEnabled,
    ) {
        listOf(
            pillMusicEnabled && (musicState?.isPlaying == true || musicState?.currentTrack != null),
            pillTimerEnabled && timerState?.isPillVisible == true,
            pillStopwatchEnabled && (stopwatchState?.isRunning == true || (stopwatchState?.elapsedTime ?: 0L) > 0L),
            pillPomodoroEnabled && pomodoroPillVisible,
            pillRecorderEnabled && (recordingState?.isRecording == true || recordingState?.isPaused == true),
            pillCaffeinateEnabled && isCaffeinated,
            pillFlashlightEnabled && isFlashlightOn,
            pillCatalogDownloadEnabled && catalogState?.downloadingTracks?.isNotEmpty() == true,
        ).count { it }
    }

    val hasAnyPillPage = (pillCatalogDownloadEnabled && catalogState?.downloadingTracks?.isNotEmpty() == true) ||
            (pillMusicEnabled && (musicState?.isPlaying == true || musicState?.currentTrack != null)) ||
            (pillTimerEnabled && timerState?.isPillVisible == true) ||
            (pillStopwatchEnabled && (stopwatchState?.isRunning == true || (stopwatchState?.elapsedTime ?: 0L) > 0L)) ||
            (pillPomodoroEnabled && pomodoroPillVisible) ||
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
    // opt-in fill suggestion) expands the capsule into a live row — plus a
    // manual user expand, which is how inert pages (todo/steps/battery/…)
    // stay reachable from the collapsed chip.
    val showExpandedPill = showToolzPill && !isPillCollapsed &&
        (hasActiveService || fillThePill || pillManuallyExpanded)
    val showCollapsedChip = showToolzPill && isPillCollapsed && (hasActiveService || hasAnyPillPage || fillThePill)

    // Fixed widths overflow narrow screens (348dp expanded on a 320dp-wide
    // device); cap every state at the screen width minus side margins.
    val maxPillWidth = ((androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 24)
        .coerceAtLeast(240)).dp

    val toolbarWidth by animateDpAsState(
        targetValue = when {
            showExpandedPill -> minOf(348.dp, maxPillWidth)
            showCollapsedChip -> minOf(304.dp, maxPillWidth)
            else -> minOf(280.dp, maxPillWidth)
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "toolbarWidth"
    )

    val toolbarHeight by animateDpAsState(
        targetValue = when {
            showExpandedPill -> 152.dp
            showCollapsedChip -> 104.dp
            else -> 72.dp
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "toolbarHeight"
    )

    val toolbarShape = com.frerox.toolz.ui.screens.dashboard.DashShape.Pill
    val gravityAngle = if (useLiquidGlass && !performanceMode) {
        com.frerox.toolz.ui.liquidglass.LocalLiquidGlassGravityAngle.current
    } else 135f
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    // Single hoisted artwork extraction for the whole toolbar: the embedded
    // pill receives this same list (externalArtworkColors) and the collapsed/
    // idle fallback below selects it while playing, so live and fallback
    // music colors can never diverge. Keyed on the track uri whether or not
    // it is playing so colors are ready (and seeded) before playback resumes.
    val musicArtworkColors = rememberTrackArtworkColors(
        trackKey = musicState?.currentTrack?.uri,
        artworkUri = musicState?.currentTrack?.thumbnailUri,
        fallbackPrimary = primaryColor,
        fallbackSecondary = secondaryColor,
        fallbackTertiary = tertiaryColor,
    )
    val activeHomeAccent = homes.firstOrNull { it.id == selectedHomeId }?.accentColorHex?.let { Color(it) }
    val hasPausedService = !hasActiveService && (
        (pillMusicEnabled && musicState?.isPlaying == false && musicState.currentTrack != null) ||
            (pillTimerEnabled && timerState?.isPillVisible == true && timerState.isRunning == false) ||
            (pillStopwatchEnabled && stopwatchState?.isRunning == false && (stopwatchState.elapsedTime > 0L)) ||
            (pillPomodoroEnabled && pomodoroState?.isRunning == false && pomodoroPillVisible) ||
            (pillRecorderEnabled && recordingState?.isPaused == true)
        )
    val fallbackPillColors = remember(
        musicState?.isPlaying,
        musicState?.currentTrack != null,
        musicArtworkColors,
        timerState?.isRunning,
        timerState?.isRinging,
        pomodoroState?.isRunning,
        recordingState?.isRecording,
        recordingState?.isPaused,
        isCaffeinated,
        isFlashlightOn,
        isFocusAuthorized,
        isBatteryCharging,
        batteryLevel in 1..15,
        activeHomeAccent,
        primaryColor,
        secondaryColor,
        tertiaryColor,
    ) {
        when {
            musicState?.isPlaying == true && musicState.currentTrack != null -> musicArtworkColors
            recordingState?.isRecording == true -> listOf(Color(0xFFFF453A), Color(0xFFFF9F0A), primaryColor, secondaryColor)
            pomodoroState?.isRunning == true -> listOf(Color(0xFF9C27B0), tertiaryColor, primaryColor, secondaryColor)
            timerState?.isRinging == true -> listOf(Color(0xFFFF453A), Color(0xFFFF9F0A), tertiaryColor, primaryColor)
            timerState?.isRunning == true -> listOf(Color(0xFF32ADE6), primaryColor, secondaryColor, tertiaryColor)
            isCaffeinated -> listOf(Color(0xFFFFB300), Color(0xFFD84315), tertiaryColor, primaryColor)
            isFlashlightOn -> listOf(Color(0xFFFFE082), primaryColor, tertiaryColor, secondaryColor)
            isBatteryCharging -> listOf(Color(0xFF30D158), Color(0xFF32ADE6), primaryColor, tertiaryColor)
            batteryLevel in 1..15 -> listOf(Color(0xFFFF453A), Color(0xFFFF9F0A), primaryColor, secondaryColor)
            activeHomeAccent != null -> listOf(activeHomeAccent, primaryColor, secondaryColor, tertiaryColor)
            else -> listOf(primaryColor, secondaryColor, tertiaryColor, primaryColor)
        }
    }
    var livePillColors by remember { mutableStateOf<List<Color>?>(null) }
    var livePillActive by remember { mutableStateOf<Boolean?>(null) }
    var livePillPaused by remember { mutableStateOf<Boolean?>(null) }
    val pillAccentColors = if (showExpandedPill && livePillColors != null) {
        livePillColors!!
    } else {
        fallbackPillColors
    }
    val effectiveBorderActive = (showExpandedPill && livePillActive == true) || hasActiveService
    val effectiveBorderPaused = !effectiveBorderActive && ((showExpandedPill && livePillPaused == true) || hasPausedService)

    val baseModifier = modifier
        .padding(bottom = 20.dp)
        .navigationBarsPadding()
        .width(toolbarWidth)
        .height(toolbarHeight)
        .pointerInput(isPillCollapsed, showToolzPill, showExpandedPill) {
            if (!showToolzPill) return@pointerInput
            var dragAccum = 0f
            detectVerticalDragGestures(
                onDragStart = { dragAccum = 0f },
                onVerticalDrag = { _, dragAmount ->
                    dragAccum += dragAmount
                    if (dragAccum > 36f && !isPillCollapsed) {
                        haptic.tick()
                        pillManuallyExpanded = false
                        setPillCollapsed(true)
                        dragAccum = 0f
                    } else if (dragAccum < -36f && isPillCollapsed) {
                        haptic.tick()
                        pillManuallyExpanded = true
                        setPillCollapsed(false)
                        dragAccum = 0f
                    } else if (dragAccum < -36f && !isPillCollapsed && !showExpandedPill) {
                        // Idle strip swipe-up: manually expand so inert
                        // pages become reachable (mirrors the chip tap).
                        haptic.tick()
                        pillManuallyExpanded = true
                        dragAccum = 0f
                    }
                }
            )
        }

    val animatedGlassTint by animateColorAsState(
        targetValue = if (hasActiveService) primaryColor.copy(alpha = 0.11f) else primaryColor.copy(alpha = 0.03f),
        animationSpec = tween(durationMillis = if (performanceMode) 0 else 350, easing = FastOutSlowInEasing),
        label = "pillGlassTint",
    )
    val solidSurfaceColor by animateColorAsState(
        targetValue = androidx.compose.ui.graphics.lerp(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            primaryColor,
            if (hasActiveService) 0.09f else 0.02f,
        ).copy(alpha = 0.96f),
        animationSpec = tween(durationMillis = if (performanceMode) 0 else 350, easing = FastOutSlowInEasing),
        label = "pillSolidColor",
    )

    val surfaceModifier = if (useLiquidGlass && activeBackdrop != null) {
        val effBlur = glassConfig.blurRadiusDp.coerceIn(2f, 20f)
        val effRefract = glassConfig.refractionDp.coerceIn(4f, 32f)
        baseModifier
            .drawBackdrop(
                backdrop = activeBackdrop,
                shape = { toolbarShape },
                effects = {
                    vibrancy()
                    blur(effBlur.dp.toPx())
                    lens(
                        refractionHeight = (effRefract * 0.6f).dp.toPx(),
                        refractionAmount = effRefract.dp.toPx(),
                        depthEffect = true,
                        chromaticAberration = true,
                    )
                },
                highlight = {
                    Highlight(
                        style = HighlightStyle.Default(
                            color = Color.White.copy(alpha = if (isDarkSurface) 0.38f else 0.65f),
                            angle = gravityAngle,
                            falloff = 1.4f,
                        )
                    )
                },
                shadow = { Shadow(radius = 16.dp, color = Color.Black.copy(alpha = 0.20f)) },
                innerShadow = {
                    InnerShadow(radius = 3.dp, color = Color.White.copy(alpha = if (isDarkSurface) 0.14f else 0.22f))
                },
                onDrawSurface = {
                    val baseTint = if (isDarkSurface) {
                        Color(0xFF141822).copy(alpha = (glassConfig.tintAlpha * 1.15f).coerceIn(0.18f, 0.44f))
                    } else {
                        Color.White.copy(alpha = (glassConfig.tintAlpha * 0.88f).coerceIn(0.16f, 0.38f))
                    }
                    drawRect(baseTint)
                    drawRect(animatedGlassTint)
                },
            )
            .then(
                if (effectiveBorderActive || effectiveBorderPaused) {
                    Modifier.expressivePillBorder(
                        shape = toolbarShape,
                        accentColors = pillAccentColors,
                        isActive = effectiveBorderActive,
                        isPaused = effectiveBorderPaused,
                        performanceMode = performanceMode,
                        activeWidth = 2.8.dp,
                    )
                } else Modifier
            )
    } else {
        baseModifier
            .clip(toolbarShape)
            .background(solidSurfaceColor)
            .expressivePillBorder(
                shape = toolbarShape,
                accentColors = pillAccentColors,
                isActive = effectiveBorderActive,
                isPaused = effectiveBorderPaused,
                performanceMode = performanceMode,
                activeWidth = 2.8.dp,
                idleWidth = 1.2.dp,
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
            // Collapsed compact chip. Fade only: the outer toolbar width/
            // height springs already own every size morph, expand/shrink
            // here double-animated the same axis.
            AnimatedVisibility(
                visible = showCollapsedChip,
                enter = fadeIn(tween(180, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(120, easing = FastOutSlowInEasing)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .bouncyClick {
                            haptic.tick()
                            pillManuallyExpanded = true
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
                        text = if (activeServicesCount > 0) {
                            stringResource(R.string.st_Dashboard_PillActiveSwipeUp, activeServicesCount)
                        } else {
                            stringResource(R.string.st_Dashboard_PillMinimizedTap)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Expanded Pill Content (fade only, see collapsed chip above)
            AnimatedVisibility(
                visible = showExpandedPill,
                enter = fadeIn(tween(180, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(120, easing = FastOutSlowInEasing)),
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
                            executingActionIds = executingActionIds,
                            onEditCustomAction = onEditCustomAction,
                            featuredSuggestions = featuredSuggestions,
                            batteryLevel = batteryLevel,
                            isBatteryCharging = isBatteryCharging,
                            fillThePill = fillThePill,
                            onNavigate = onNavigate,
                            offlineState = offlineState,
                            settingsRepository = settingsRepository,
                            modifier = Modifier.fillMaxSize(),
                            isEmbedded = true,
                            externalArtworkColors = musicArtworkColors,
                            onPillVisualStateChanged = { colors, active, paused ->
                                livePillColors = colors
                                livePillActive = active
                                livePillPaused = paused
                            },
                        )
                    }
                }
            }

            // Dynamic Homes Navigation Strip divider: same fade as the pill
            // content above so it never pops in/out on expand/collapse.
            AnimatedVisibility(
                visible = showExpandedPill || showCollapsedChip,
                enter = fadeIn(tween(180, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(120, easing = FastOutSlowInEasing)),
            ) {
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
                val density = LocalDensity.current
                val selectedHomeIndex = remember(homes, selectedHomeId) {
                    homes.indexOfFirst { it.id == selectedHomeId }.coerceAtLeast(0)
                }
                val fallbackPos by animateFloatAsState(
                    targetValue = selectedHomeIndex.toFloat(),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 420f,
                    ),
                    label = "homeStripFallbackPos",
                )
                val tabBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
                var viewportWidthPx by remember { mutableFloatStateOf(0f) }

                LaunchedEffect(selectedHomeIndex, homes.size, tabBounds.size, viewportWidthPx) {
                    if (homes.size > 1 && homesScrollState.maxValue > 0 && viewportWidthPx > 0f) {
                        val bounds = tabBounds[selectedHomeIndex]
                        if (bounds != null) {
                            val center = bounds.first + bounds.second * 0.5f
                            val target = (center - viewportWidthPx * 0.5f)
                                .toInt()
                                .coerceIn(0, homesScrollState.maxValue)
                            homesScrollState.animateScrollTo(
                                target,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = 420f,
                                ),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .onGloballyPositioned { viewportWidthPx = it.size.width.toFloat() }
                        .let {
                            if (performanceMode) it
                            else it.horizontalFadingEdges(homesScrollState, left = 18.dp, right = 18.dp)
                        }
                        .horizontalScroll(homesScrollState)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    val primaryDefault = MaterialTheme.colorScheme.primary
                    val capsuleHeight = 40.dp
                    val tabBoundsReady = homes.isNotEmpty() && tabBounds.containsKey(0)

                    if (tabBoundsReady) {
                        val rawPos = (pagerPositionProvider?.invoke() ?: fallbackPos)
                            .coerceIn(0f, (homes.size - 1).coerceAtLeast(0).toFloat())
                        val floorIdx = rawPos.toInt().coerceIn(0, (homes.size - 1).coerceAtLeast(0))
                        val ceilIdx = (floorIdx + 1).coerceAtMost((homes.size - 1).coerceAtLeast(0))
                        val frac = (rawPos - floorIdx).coerceIn(0f, 1f)
                        val bA = tabBounds[floorIdx] ?: (0f to 0f)
                        val bB = tabBounds[ceilIdx] ?: bA
                        val indicatorX = lerp(bA.first, bB.first, frac)
                        val indicatorW = lerp(bA.second, bB.second, frac).coerceAtLeast(1f)
                        val accentA = homes.getOrNull(floorIdx)?.accentColorHex?.let { Color(it) } ?: primaryDefault
                        val accentB = homes.getOrNull(ceilIdx)?.accentColorHex?.let { Color(it) } ?: primaryDefault
                        val capsuleAccent = lerp(accentA, accentB, frac)

                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .height(capsuleHeight)
                                .width(with(density) { indicatorW.toDp() })
                                .graphicsLayer { translationX = indicatorX }
                                .clip(CircleShape)
                                .background(capsuleAccent.copy(alpha = 0.14f)),
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        homes.forEachIndexed { index, home ->
                            key(home.id) {
                                val accent = home.accentColorHex?.let { Color(it) } ?: primaryDefault
                                val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.54f)
                                val rawPos = (pagerPositionProvider?.invoke() ?: fallbackPos)
                                    .coerceIn(0f, (homes.size - 1).coerceAtLeast(0).toFloat())
                                val proximity = (1f - abs(rawPos - index)).coerceIn(0f, 1f)
                                val iconColor = lerp(inactiveColor, accent, proximity)

                                Box(
                                    modifier = Modifier
                                        .height(capsuleHeight)
                                        .widthIn(min = 42.dp)
                                        .onGloballyPositioned { coords ->
                                            val x = coords.positionInParent().x
                                            val w = coords.size.width.toFloat()
                                            if (tabBounds[index] != (x to w)) {
                                                tabBounds[index] = x to w
                                            }
                                        }
                                        .clip(CircleShape)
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
                                        .padding(horizontal = 11.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = DashboardIconCatalog.resolve(home.iconName),
                                        contentDescription = home.title,
                                        tint = iconColor,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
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
