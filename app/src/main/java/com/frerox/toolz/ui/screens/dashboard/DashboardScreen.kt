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

import android.content.Intent
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.frerox.toolz.R
import com.frerox.toolz.data.dashboard.DashboardDensity
import com.frerox.toolz.data.notepad.Note
import com.frerox.toolz.data.settings.PillPageId
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.ui.components.*
import com.frerox.toolz.ui.liquidglass.LiquidGlassIconButton
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.components.expressivePillBorder
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.ui.screens.developer.components.SpoofQuickFixDialog
import com.frerox.toolz.ui.screens.developer.components.SpoofQuickFixViewModel
import com.frerox.toolz.ui.screens.developer.components.SpoofSandboxStar
import com.frerox.toolz.ui.screens.developer.components.routeToDevTool
import com.frerox.toolz.ui.screens.focus.CaffeinateViewModel
import com.frerox.toolz.ui.screens.focus.FocusFlowViewModel
import com.frerox.toolz.ui.screens.media.MusicPlayerViewModel
import com.frerox.toolz.ui.screens.media.MusicUiState
import com.frerox.toolz.ui.screens.media.catalog.CatalogUiState
import com.frerox.toolz.ui.screens.media.catalog.CatalogViewModel
import com.frerox.toolz.ui.screens.media.isCurrentNoteTrack
import com.frerox.toolz.ui.screens.news.ToolzNewsPopup
import com.frerox.toolz.ui.screens.notepad.NotepadViewModel
import com.frerox.toolz.ui.screens.pdf.PdfViewModel
import com.frerox.toolz.ui.screens.sensors.RecordingState
import com.frerox.toolz.ui.screens.sensors.StepCounterViewModel
import com.frerox.toolz.ui.screens.sensors.StepState
import com.frerox.toolz.ui.screens.sensors.VoiceRecorderViewModel
import com.frerox.toolz.ui.screens.time.PomodoroMode
import com.frerox.toolz.ui.screens.time.PomodoroState
import com.frerox.toolz.ui.screens.time.PomodoroViewModel
import com.frerox.toolz.ui.screens.time.StopwatchState
import com.frerox.toolz.ui.screens.time.StopwatchViewModel
import com.frerox.toolz.ui.screens.time.TimerState
import com.frerox.toolz.ui.screens.time.TimerViewModel
import com.frerox.toolz.ui.screens.time.isPillVisible
import com.frerox.toolz.ui.screens.time.isPillVisible as isPomodoroPillVisible
import com.frerox.toolz.ui.screens.todo.TodoViewModel
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager
import com.frerox.toolz.ui.theme.ToolzTheme
import com.frerox.toolz.ui.theme.toolzBackground
import com.frerox.toolz.util.OfflineState
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.absoluteValue
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

// Design tokens (DashShape, DashSpace, DashMotion) live in DashboardDesignTokens.kt

/**
 * First-appearance entrance (fade + rise), staggered by [index].
 *
 * Plays exactly ONCE per item: the "already played" flag is rememberSaveable,
 * and LazyColumn keeps that state for keyed items that scroll off-screen, so
 * scrolling back never replays it. Skipped entirely in performance mode
 * or when reduced motion is enabled.
 */
@Composable
private fun Modifier.dashEntrance(index: Int): Modifier {
    val reducedMotion = rememberReducedMotionEnabled()
    if (LocalPerformanceMode.current || reducedMotion) return this
    var played by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (played) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!played) {
            // Mark played BEFORE animating: if this item leaves composition
            // mid-flight (fast scroll) and returns, it must not replay the
            // whole staggered entrance again.
            played = true
            delay((index * 40L).coerceAtMost(280L))
            progress.animateTo(1f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessLow))
        }
    }
    return this.graphicsLayer {
        val p = progress.value.coerceIn(0f, 1f)
        alpha = p
        translationY = (1f - p) * 20.dp.toPx()
        val s = 0.97f + 0.03f * p
        scaleX = s
        scaleY = s
    }
}

/** Gentle looping scale for "this is live" elements. No-op in performance mode or reduced motion. */
@Composable
private fun Modifier.breathing(enabled: Boolean, amount: Float = 0.05f): Modifier {
    val reducedMotion = rememberReducedMotionEnabled()
    if (!enabled || LocalPerformanceMode.current || reducedMotion) return this
    val t = rememberInfiniteTransition(label = "breath")
    val s by t.animateFloat(
        1f, 1f + amount,
        infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathScale"
    )
    return this.graphicsLayer { scaleX = s; scaleY = s }
}

/**
 * Scale + fade visibility with NO implicit layout-scope receiver. Calling
 * AnimatedVisibility directly inside a Box/Row nested in a Column makes Kotlin
 * resolve to ColumnScope.AnimatedVisibility, which the scope marker rejects.
 */
@Composable
private fun PopVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = scaleIn(DashMotion.spatial()) + fadeIn(tween(220)),
        exit = scaleOut(DashMotion.spatial()) + fadeOut(tween(160)),
    ) { content() }
}

/**
 * Per-character rolling digits (slot-machine style). Characters are keyed by
 * distance from the END so the seconds digit keeps identity when the string
 * length changes. Monospace so width never jitters. Plain text in performance mode.
 */
@Composable
private fun RollingText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    countsUp: Boolean = true,
) {
    if (LocalPerformanceMode.current) {
        Text(text, modifier = modifier, style = style, color = color, fontFamily = FontFamily.Monospace)
        return
    }
    val dir = if (countsUp) 1 else -1
    Row(modifier) {
        text.forEachIndexed { i, ch ->
            key(text.length - i) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (slideInVertically(tween(220, easing = FastOutSlowInEasing)) { dir * it / 2 } +
                                fadeIn(tween(180)))
                            .togetherWith(
                                slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { -dir * it / 2 } +
                                        fadeOut(tween(120))
                            )
                    },
                    modifier = Modifier.clipToBounds(),
                    label = "rollChar"
                ) { c ->
                    Text(c.toString(), style = style, color = color, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

/** Three-bar music equalizer. */
@Composable
private fun MiniEqualizer(color: Color, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "eq")
    val a = t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "eqA")
    val b = t.animateFloat(0.4f, 1f, infiniteRepeatable(tween(560, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "eqB")
    val c = t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(340, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "eqC")
    Row(
        // The Row translation reproduces the old variable-height Row's
        // centred bottom edge exactly (shift up by (18dp - tallest*18dp)/2),
        // so bar positions are unchanged.
        modifier = modifier.graphicsLayer {
            val tallest = maxOf(a.value, b.value, c.value)
            translationY = -(1f - tallest) * 9.dp.toPx()
        },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        // Fixed layout size with the bar height applied as a draw-phase scale
        // (bottom-anchored, same endpoints as the old animated height): the
        // infinite values are read inside graphicsLayer, so the equalizer no
        // longer recomposes and relayouts every frame while music plays.
        listOf(a, b, c).forEach { h ->
            Box(
                Modifier
                    .size(width = 3.dp, height = 18.dp)
                    .graphicsLayer {
                        scaleY = h.value
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// DATA MODELS
// ─────────────────────────────────────────────────────────────────────────────

sealed class PillPage {
    data object Music      : PillPage()
    data object Timer      : PillPage()
    data object Stopwatch  : PillPage()
    data object Pomodoro   : PillPage()
    data object Steps      : PillPage()
    data object Recorder   : PillPage()
    data object Todo       : PillPage()
    data object Caffeinate : PillPage()
    data object Flashlight : PillPage()
    data object Focus      : PillPage()
    data class  CatalogDownload(val progress: Float, val count: Int) : PillPage()
    data class  CustomAction(val action: com.frerox.toolz.data.dashboard.CustomActionEntity) : PillPage()
    data class  BatteryAlert(val level: Int, val isCharging: Boolean) : PillPage()
    data class  FeaturedTip(val suggestion: com.frerox.toolz.data.dashboard.FeaturedSuggestion) : PillPage()
    data class  Tip(val tip: AppTip) : PillPage()
}

/** Stable id used by the Pill Studio priority list. */
private fun PillPage.orderKey(): String = when (this) {
    PillPage.Music -> PillPageId.MUSIC
    PillPage.Timer -> PillPageId.TIMER
    PillPage.Stopwatch -> PillPageId.STOPWATCH
    PillPage.Pomodoro -> PillPageId.POMODORO
    PillPage.Steps -> PillPageId.STEPS
    PillPage.Recorder -> PillPageId.RECORDER
    PillPage.Todo -> PillPageId.TODO
    PillPage.Caffeinate -> PillPageId.CAFFEINATE
    PillPage.Flashlight -> PillPageId.FLASHLIGHT
    PillPage.Focus -> PillPageId.FOCUS
    is PillPage.CatalogDownload -> PillPageId.DOWNLOADS
    is PillPage.CustomAction -> PillPageId.ACTIONS
    is PillPage.BatteryAlert -> PillPageId.BATTERY
    is PillPage.FeaturedTip, is PillPage.Tip -> "fill"
}

/**
 * Stable pager identity per page: type-only for singleton pages (volatile
 * payloads like track uri / battery level / download progress must NOT churn
 * the key), per-entity for the multi-instance pages.
 */
private fun PillPage.stableId(): String = when (this) {
    is PillPage.CustomAction -> "action:${action.id}"
    is PillPage.FeaturedTip -> "featured:${suggestion.tool.route}"
    is PillPage.Tip -> "tip:${tip.route}"
    else -> orderKey()
}

/** Route each pill page opens — feeds the sandbox star via [isRouteSandboxed]. */
private fun PillPage.toolRoute(): String = when (this) {
    PillPage.Music -> Screen.MusicPlayer.route
    is PillPage.CatalogDownload -> Screen.MusicPlayer.route
    PillPage.Timer -> Screen.Timer.route
    PillPage.Stopwatch -> Screen.Stopwatch.route
    PillPage.Pomodoro -> Screen.Pomodoro.route
    PillPage.Steps -> Screen.StepCounter.route
    PillPage.Recorder -> Screen.VoiceRecorder.route
    PillPage.Todo -> Screen.Todo.route
    PillPage.Caffeinate -> Screen.Caffeinate.route
    PillPage.Flashlight -> Screen.Flashlight.route
    PillPage.Focus -> Screen.FocusFlow.route
    is PillPage.BatteryAlert -> Screen.BatteryInfo.route
    is PillPage.CustomAction -> action.toolRoute
    is PillPage.FeaturedTip -> suggestion.tool.route
    is PillPage.Tip -> tip.route
}

data class AppTip(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val icon: ImageVector,
    val route: String,
    val color: Color,
)

// ─────────────────────────────────────────────────────────────────────────────
// SCREEN ENTRY POINT
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class,
    ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DashboardScreen(
    onNavigate: (String) -> Unit,
    viewModel: DashboardViewModel            = hiltViewModel(),
    musicViewModel: MusicPlayerViewModel     = hiltViewModel(),
    timerViewModel: TimerViewModel           = hiltViewModel(),
    stopwatchViewModel: StopwatchViewModel   = hiltViewModel(),
    pomodoroViewModel: PomodoroViewModel     = hiltViewModel(),
    stepsViewModel: StepCounterViewModel     = hiltViewModel(),
    recorderViewModel: VoiceRecorderViewModel = hiltViewModel(),
    notepadViewModel: NotepadViewModel       = hiltViewModel(),
    todoViewModel: TodoViewModel             = hiltViewModel(),
    caffeinateViewModel: CaffeinateViewModel = hiltViewModel(),
    catalogViewModel: CatalogViewModel       = hiltViewModel(),
    pdfViewModel: PdfViewModel               = hiltViewModel(),
    focusViewModel: FocusFlowViewModel       = hiltViewModel(),
    newsViewModel: com.frerox.toolz.ui.screens.news.NewsViewModel = hiltViewModel(),
    settingsRepository: SettingsRepository,
) {
    val vibrationManager = LocalVibrationManager.current
    val musicState      by musicViewModel.uiState.collectAsStateWithLifecycle()
    val catalogState    by catalogViewModel.uiState.collectAsStateWithLifecycle()
    val timerState      by timerViewModel.uiState.collectAsStateWithLifecycle()
    val stopwatchState  by stopwatchViewModel.uiState.collectAsStateWithLifecycle()
    val pomodoroState   by pomodoroViewModel.uiState.collectAsStateWithLifecycle()
    val stepsState      by stepsViewModel.uiState.collectAsStateWithLifecycle()
    val recordingState  by recorderViewModel.uiState.collectAsStateWithLifecycle()

    val showPill     by settingsRepository.showToolzPill.collectAsState(true)
    val fillThePill  by settingsRepository.fillThePillEnabled.collectAsState(true)
    val userName     by settingsRepository.userName.collectAsState("")
    val pinnedTools  by settingsRepository.pinnedTools.collectAsState(emptySet())
    val recentTools  by settingsRepository.recentTools.collectAsState(emptyList())
    val recentToolsRows by settingsRepository.recentToolsRows.collectAsState(1)
    // Dashboard sections are always shown. Their settings toggles were
    // removed: in Grid mode they only seeded the layout once, then did
    // nothing. Section visibility is managed in the home editor instead.
    val showRecent   = true
    val showNotes    = true
    val showStats    = true
    val savedView    by settingsRepository.dashboardView.collectAsState("DEFAULT")

    // Privileged setup snapshot for the status warning. Authorized state is
    // a live flow; installed/running/root are re-read on every resume so
    // returning from the Shizuku app updates the warning immediately.
    val privilegedMaster by settingsRepository.privilegedMasterEnabled.collectAsState(true)
    val shizukuAuthorized by com.frerox.toolz.util.shizuku.ShizukuHelper.authorizedState.collectAsStateWithLifecycle()
    val dashboardContext = LocalContext.current
    var privilegedResumeTick by remember { mutableIntStateOf(0) }
    val dashboardLifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(dashboardLifecycleOwner) {
        snapshotFlow { dashboardLifecycleOwner.lifecycle.currentState }.collect { state ->
            if (state.isAtLeast(Lifecycle.State.RESUMED)) privilegedResumeTick++
        }
    }
    val shizukuInstalled = remember(privilegedResumeTick, shizukuAuthorized) {
        com.frerox.toolz.util.shizuku.ShizukuHelper.isInstalled(dashboardContext)
    }
    val shizukuRunning = remember(privilegedResumeTick, shizukuAuthorized) {
        com.frerox.toolz.util.shizuku.ShizukuHelper.isRunningRaw()
    }
    val privIsSui = remember(privilegedResumeTick, shizukuAuthorized) {
        com.frerox.toolz.util.shizuku.ShizukuHelper.isSuiRaw()
    }
    val rootSuAvailable = remember(privilegedResumeTick, shizukuAuthorized) {
        com.frerox.toolz.util.shizuku.ShizukuHelper.isRootBinaryAvailableRaw()
    }

    val searchQuery    by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isAiSearching  by viewModel.isAiSearching.collectAsStateWithLifecycle()
    val isAiThinking   by viewModel.isAiThinking.collectAsStateWithLifecycle()
    val aiResponse     by viewModel.aiResponse.collectAsStateWithLifecycle()
    val aiRoutes       by viewModel.aiSuggestedRoutes.collectAsStateWithLifecycle()
    val aiSearchChatEnabled by viewModel.aiSearchChatEnabled.collectAsStateWithLifecycle()
    val stats          by viewModel.dashboardStats.collectAsStateWithLifecycle()
    val updateVersion  by viewModel.updateAvailableVersion.collectAsStateWithLifecycle(null)
    val offlineState   by viewModel.offlineState.collectAsStateWithLifecycle()
    val manualOffline  by viewModel.manualOfflineMode.collectAsStateWithLifecycle()
    val notes          by notepadViewModel.notes.collectAsStateWithLifecycle()
    val categories     by viewModel.categories.collectAsStateWithLifecycle()

    val navigate: (String) -> Unit = remember {
        { route ->
            vibrationManager?.vibrateClick()
            viewModel.addRecentTool(route)
            onNavigate(route)
        }
    }

    val spotlightTool by viewModel.spotlightTool.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val tabCategories by viewModel.tabCategories.collectAsStateWithLifecycle()
    val homes by viewModel.homes.collectAsStateWithLifecycle()
    val selectedHomeId by viewModel.selectedHomeId.collectAsStateWithLifecycle()
    val allGridItems by viewModel.allGridItems.collectAsStateWithLifecycle()
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val statusVisible by viewModel.dashboardStatusVisible.collectAsStateWithLifecycle()
    val controlBarIds by viewModel.dashboardControlBarItems.collectAsStateWithLifecycle()
    val developerModeActive by settingsRepository.developerModeEnabled.collectAsState(false)
    val todoState by todoViewModel.uiState.collectAsStateWithLifecycle()
    val customActions by viewModel.customActions.collectAsStateWithLifecycle()
    val executingActionIds by viewModel.executingActionIds.collectAsStateWithLifecycle()
    val pillCustomActions by viewModel.pillCustomActions.collectAsStateWithLifecycle()
    val pillActionsEnabledRoot by settingsRepository.pillActionsEnabled.collectAsState(true)
    val featuredSuggestions by viewModel.featuredSuggestions.collectAsStateWithLifecycle()
    val isEditMode by viewModel.isEditMode.collectAsStateWithLifecycle()
    val gridColumns by settingsRepository.dashboardGridColumns.collectAsState(4)
    val dashboardDensity by settingsRepository.dashboardDensity.collectAsState(DashboardDensity.MIXED)
    val showToolLabels by settingsRepository.dashboardShowToolLabels.collectAsState(false)
    val featuredShowReasons by settingsRepository.featuredShowReasons.collectAsState(true)
    val featuredEngineEnabled by settingsRepository.featuredEngineEnabled.collectAsState(true)
    val newsUnread by newsViewModel.unreadCount.collectAsStateWithLifecycle()
    val newsPopup by newsViewModel.popup.collectAsStateWithLifecycle()
    val newsPopupVisible by newsViewModel.popupVisible.collectAsStateWithLifecycle()
    val newsMasterOn by newsViewModel.newsEnabled.collectAsStateWithLifecycle()

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.actionFeedback.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    var showHomeManager by remember { mutableStateOf(false) }
    var showActionsStudio by rememberSaveable { mutableStateOf(false) }
    var editingActionId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingInitialToolRoute by rememberSaveable { mutableStateOf<String?>(null) }
    val editingAction = editingActionId?.let { id ->
        customActions.firstOrNull { it.id == id }
    }
    LaunchedEffect(editingActionId, customActions) {
        val id = editingActionId
        if (id != null && customActions.isNotEmpty() &&
            customActions.none { it.id == id }
        ) {
            editingActionId = null
        }
    }
    var showAddToHome by remember { mutableStateOf(false) }
    var addToHomeSectionId by remember { mutableStateOf<String?>(null) }
    var showControlBarEditor by remember { mutableStateOf(false) }
    var inspectedGridItem by remember {
        mutableStateOf<com.frerox.toolz.data.dashboard.DashboardGridItemEntity?>(null)
    }

    val activeHomeTitle = remember(homes, selectedHomeId) {
        homes.firstOrNull { it.id == selectedHomeId }?.title ?: ""
    }
    val dueTasksCount = remember(todoState.tasks) {
        // The status headline promises tasks "ready today": count only
        // overdue or due-today tasks, not every open task (future/undated
        // tasks are not due today).
        val now = System.currentTimeMillis()
        todoState.tasks.count { task ->
            !task.isCompleted && task.dueDate != null &&
                (task.dueDate <= now || com.frerox.toolz.util.CalendarUtils.isSameDay(task.dueDate, now))
        }
    }
    val pomodoroPhaseLabel = stringResource(pomodoroState.mode.labelRes)
    val statusEvidenceContext = remember(
        userName,
        activeHomeTitle,
        pomodoroPhaseLabel,
        musicState.isPlaying,
        musicState.currentTrack?.title,
        musicState.currentTrack?.artist,
        timerState.isRunning,
        timerState.isRinging,
        timerState.remainingTime,
        pomodoroState.isRunning,
        pomodoroState.mode,
        pomodoroState.remainingTime,
        stopwatchState.isRunning,
        stopwatchState.elapsedTime,
        recordingState.isRecording,
        recordingState.durationMillis,
        recordingState.isPaused,
        stepsState.steps,
        stepsState.goal,
        todoState.tasks,
        stats,
        offlineState,
        manualOffline,
        updateVersion,
        newsUnread,
        dueTasksCount,
        privilegedMaster,
        shizukuInstalled,
        shizukuRunning,
        shizukuAuthorized,
        privIsSui,
        rootSuAvailable,
    ) {
        // Fresh clock per recomputation (stats refresh every minute keys
        // this remember); a remembered Calendar went stale across midnight.
        val nowCal = java.util.Calendar.getInstance()
        // Overdue subset of dueTasksCount (due before today, still open):
        // partitions it exactly, since dueTasksCount = dueDate <= now or
        // due today, and due-today is startOfToday..endOfToday.
        val startOfTodayMs = (nowCal.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val overdueTasksCount = todoState.tasks.count { task ->
            !task.isCompleted && task.dueDate != null && task.dueDate < startOfTodayMs
        }
        com.frerox.toolz.data.dashboard.StatusEvidenceContext(
            userName = userName,
            hourOfDay = nowCal.get(java.util.Calendar.HOUR_OF_DAY),
            dayOfWeek = nowCal.get(java.util.Calendar.DAY_OF_WEEK),
            activeHomeTitle = activeHomeTitle,
            isMusicPlaying = musicState.isPlaying,
            musicTitle = musicState.currentTrack?.title,
            musicArtist = musicState.currentTrack?.artist,
            isTimerRunning = timerState.isRunning,
            isTimerRinging = timerState.isRinging,
            timerRemainingMs = timerState.remainingTime,
            isPomodoroRunning = pomodoroState.isRunning,
            pomodoroPhase = pomodoroPhaseLabel,
            pomodoroRemainingMs = pomodoroState.remainingTime,
            isStopwatchRunning = stopwatchState.isRunning,
            stopwatchElapsedMs = stopwatchState.elapsedTime,
            isRecording = recordingState.isRecording,
            recordingDurationMs = recordingState.durationMillis,
            isRecordingPaused = recordingState.isPaused,
            stepsToday = stepsState.steps,
            stepsGoal = stepsState.goal,
            batteryLevel = stats.batteryLevel,
            batteryTemperatureC = stats.batteryTemperatureC,
            isBatteryCharging = stats.isBatteryCharging,
            storageUsedPct = stats.storageUsedPercentage,
            storageAvailableGb = stats.storageAvailableGb,
            isOffline = offlineState == OfflineState.OFFLINE,
            manualOffline = manualOffline,
            updateAvailable = updateVersion != null,
            unreadNewsCount = newsUnread,
            dueTasksCount = dueTasksCount,
            overdueTasksCount = overdueTasksCount,
            privilegedMasterEnabled = privilegedMaster,
            shizukuInstalled = shizukuInstalled,
            shizukuRunning = shizukuRunning,
            shizukuAuthorized = shizukuAuthorized,
            isSui = privIsSui,
            rootSuAvailable = rootSuAvailable,
        )
    }

    val executeAction: (com.frerox.toolz.data.dashboard.CustomActionEntity) -> Unit =
        remember(viewModel, navigate) {
            { action ->
                viewModel.executeCustomAction(
                    action = action,
                    timerViewModel = timerViewModel,
                    stopwatchViewModel = stopwatchViewModel,
                    pomodoroViewModel = pomodoroViewModel,
                    musicViewModel = musicViewModel,
                    recorderViewModel = recorderViewModel,
                    caffeinateViewModel = caffeinateViewModel,
                    onNavigate = navigate,
                )
            }
        }

    val onCreateActionFromToolLambda: (String) -> Unit = { route ->
        editingActionId = null
        pendingInitialToolRoute = route
        showActionsStudio = true
    }
    val onPinActionToHomeLambda: (String) -> Unit = viewModel::pinCustomActionToHome

    LaunchedEffect(Unit) {
        newsViewModel.refreshUnread()
        newsViewModel.evaluatePopup()
        // Arrival check: news + notifications surface as soon as they reach
        // the user (stale-gated + once-per-id, so this never spams).
        newsViewModel.checkNotifications()
    }

    val pagerPositionState = remember { mutableFloatStateOf(0f) }

    // Sandbox badges: red star on every dashboard tile whose tool runs on
    // Developer Mode fixtures. One shared flow at the root, consumed as a
    // set by grid, recent, spotlight, search, sheet, and pill surfaces —
    // the same SpoofQuickFixViewModel state the default/list cards read,
    // so every surface agrees on which tools are sandboxed.
    val spoofQuickFixViewModel: SpoofQuickFixViewModel = hiltViewModel()
    val sandboxedTools by spoofQuickFixViewModel.activeSandboxes.collectAsStateWithLifecycle()

    CompositionLocalProvider(LocalSandboxedTools provides sandboxedTools) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .toolzBackground()
        ) {
            DashboardContent(
                onNavigate          = navigate,
                onTogglePin         = { vibrationManager?.vibrateTick(); viewModel.togglePinnedTool(it) },
                userName            = userName,
                pinnedTools         = pinnedTools,
                recentTools         = recentTools,
                recentToolsRows     = recentToolsRows,
                showRecentTools     = showRecent,
                showQuickNotes      = showNotes,
                showDashboardStats  = showStats,
                savedView           = savedView,
                musicState          = musicState,
                musicViewModel      = musicViewModel,
                timerState          = timerState,
                timerViewModel      = timerViewModel,
                stopwatchState      = stopwatchState,
                stopwatchViewModel  = stopwatchViewModel,
                pomodoroState       = pomodoroState,
                pomodoroViewModel   = pomodoroViewModel,
                stepsState          = stepsState,
                stepsViewModel      = stepsViewModel,
                recordingState      = recordingState,
                recorderViewModel   = recorderViewModel,
                todoViewModel       = todoViewModel,
                caffeinateViewModel = caffeinateViewModel,
                pdfViewModel        = pdfViewModel,
                focusViewModel      = focusViewModel,
                catalogState        = catalogState,
                showPill            = showPill,
                fillThePill         = fillThePill,
                searchQuery         = searchQuery,
                isAiSearching       = isAiSearching,
                isAiThinking        = isAiThinking,
                aiResponse          = aiResponse,
                aiSuggestedRoutes   = aiRoutes,
                isAiChatEnabled     = aiSearchChatEnabled,
                onSearchChange      = viewModel::updateSearchQuery,
                onTransferToAi      = { viewModel.transferToAiAssistant { onNavigate(Screen.AiAssistant.createRoute(chatId = it)) } },
                updateVersion       = updateVersion,
                onDismissUpdate     = viewModel::dismissUpdate,
                notes               = notes,
                categories          = categories,
                tabCategories       = tabCategories,
                selectedTab         = selectedTab,
                homes               = homes,
                selectedHomeId      = selectedHomeId,
                onSelectHome        = viewModel::selectHome,
                allGridItems        = allGridItems,
                customActions       = customActions,
                featuredSuggestions = if (featuredEngineEnabled) featuredSuggestions else emptyList(),
                showFeaturedReasons = featuredShowReasons,
                isEditMode          = isEditMode,
                gridColumns         = gridColumns,
                dashboardDensity    = dashboardDensity,
                showToolLabels      = showToolLabels,
                onSetEditMode       = viewModel::setEditMode,
                onExecuteAction     = executeAction,
                onResizeItem        = { id, sx, sy -> viewModel.resizeGridItem(id, sx, sy, gridColumns) },
                onMoveItemStep      = { id, delta -> viewModel.moveItemStep(selectedHomeId, id, delta) },
                onSwapItems         = { a, b -> viewModel.swapGridItems(selectedHomeId, a, b) },
                onReorderItems      = viewModel::reorderGridItems,
                onMoveItemToHome    = viewModel::moveItemToHome,
                onMoveItemToSection = viewModel::moveItemToSection,
                onCommitDragDrop    = viewModel::commitDragDrop,
                onRemoveItem        = viewModel::removeGridItem,
                onInspectItem       = { inspectedGridItem = it },
                onOpenAddToHome     = { secId -> addToHomeSectionId = secId; showAddToHome = true },
                onOpenHomeManager   = { showHomeManager = true },
                onOpenActionsStudio = { editingActionId = null; pendingInitialToolRoute = null; showActionsStudio = true },
                onCreateActionFromTool = onCreateActionFromToolLambda,
                onPinActionToHome = onPinActionToHomeLambda,
                executingActionIds = executingActionIds,
                offlineState        = offlineState,
                onToggleOffline     = viewModel::toggleOfflineMode,
                onTogglePerformance = viewModel::togglePerformanceMode,
                stats               = stats,
                spotlightTool       = spotlightTool,
                newsUnread          = newsUnread,
                onNewsClick         = { navigate(Screen.ToolzNews.route) },
                statusVisible       = statusVisible,
                statusEvidence      = statusEvidenceContext,
                controlBarIds       = controlBarIds,
                updateAvailable     = updateVersion != null,
                developerModeActive = developerModeActive,
                onHideStatus        = { viewModel.setStatusBarVisible(false) },
                onShowStatus        = { viewModel.setStatusBarVisible(true) },
                onOpenPrivilegedAccess = { onNavigate(Screen.PrivilegedAccess.route) },
                onRemoveControlItem = { id -> viewModel.setControlBarItems(controlBarIds.filterNot { it == id }) },
                onOpenControlEditor = { showControlBarEditor = true },
                onOpenDeveloper     = { navigate(Screen.DeveloperMode.route) },
                onOpenUpdater       = { navigate(Screen.Update.route) },
                onOpenBackup        = { navigate(Screen.BackupRestore.createRoute()) },
                onOpenShortcuts     = { navigate(Screen.ToolShortcuts.route) },
                sections            = sections,
                onToggleSectionEnabled = viewModel::setSectionEnabled,
                onToggleSectionCollapsed = viewModel::setSectionCollapsed,
                onRenameSection     = viewModel::renameSection,
                onDeleteSection     = { sec, _ ->
                    viewModel.deleteSectionWithUndo(sec.id) { title, count ->
                        coroutineScope.launch {
                            val res = snackbarHostState.showSnackbar(
                                message = dashboardContext.getString(R.string.st_Dashboard_SnackbarDeleted, title, count),
                                actionLabel = dashboardContext.getString(R.string.st_TodoScreen_undo),
                                duration = SnackbarDuration.Long,
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                viewModel.undoDeleteSection()
                            }
                        }
                    }
                },
                onCreateSection     = { homeId, title -> viewModel.createSection(homeId, title) },
                onReorderSections   = viewModel::reorderSections,
                onPagerPositionChanged = { pagerPositionState.floatValue = it },
            )
        }

        AnimatedVisibility(
            visible = showPill && !isEditMode,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 220f),
            ) + fadeOut(tween(160)),
        ) {
            ToolzFloatingToolbar(
                homes = homes,
                selectedHomeId = selectedHomeId,
                onHomeSelected = { viewModel.selectHome(it) },
                onOpenHomeManager = { showHomeManager = true },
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
                focusViewModel = focusViewModel,
                pillCustomActions = pillCustomActions,
                onExecuteAction = executeAction,
                executingActionIds = executingActionIds,
                onEditCustomAction = {
                    editingActionId = it.id
                    pendingInitialToolRoute = null
                    showActionsStudio = true
                },
                featuredSuggestions = if (featuredEngineEnabled) featuredSuggestions else emptyList(),
                batteryLevel = stats.batteryLevel,
                isBatteryCharging = stats.isBatteryCharging,
                fillThePill = fillThePill,
                onNavigate = navigate,
                offlineState = offlineState,
                settingsRepository = settingsRepository,
                showToolzPill = showPill,
                pagerPositionProvider = { pagerPositionState.floatValue },
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = DashSpace.Section * 2, start = DashSpace.Xl, end = DashSpace.Xl),
        )

        // News popup hosts LAST (topmost z-order) so its scrim blocks the
        // floating toolbar while an announcement is open.
        AnimatedVisibility(
            visible = newsPopupVisible && newsPopup != null,
            enter = fadeIn(tween(200)) + scaleIn(
                initialScale = 0.92f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.96f, animationSpec = tween(150))
        ) {
            val popupItem = newsPopup ?: return@AnimatedVisibility
            ToolzNewsPopup(
                item = popupItem,
                masterNewsEnabled = newsMasterOn,
                onAction = { newsViewModel.onPopupAction() },
                onLater = { newsViewModel.onPopupLater() },
                onDismiss = { newsViewModel.onPopupDismiss() },
                onViewAll = {
                    newsViewModel.onPopupAction()
                    navigate(Screen.ToolzNews.route)
                }
            )
        }
    }
    }

    // ── Dashboard customization & actions sheets ─────────────────────────────
    val activeHome = homes.find { it.id == selectedHomeId } ?: homes.firstOrNull()
    val allToolsList = remember(categories) { categories.flatMap { it.items } }

    if (showHomeManager) {
        val itemCountByHome = remember(allGridItems) {
            allGridItems.groupingBy { it.homeId }.eachCount()
        }
        HomeManagerSheet(
            homes = homes,
            selectedHomeId = selectedHomeId,
            itemCountByHome = itemCountByHome,
            onDismiss = { showHomeManager = false },
            onSelectHome = viewModel::selectHome,
            onCreateHome = viewModel::createHome,
            onUpdateHome = viewModel::updateHome,
            onReorderHomes = viewModel::reorderHomes,
            onDeleteHome = { viewModel.deleteHome(it) },
            onDeleteHomeWithMove = viewModel::deleteHome,
            onDuplicateHome = viewModel::duplicateHome,
            onSetDefaultHome = viewModel::setDefaultHome,
            onResetHome = viewModel::resetHome,
            onResetDefaults = viewModel::resetDashboardLayout,
        )
    }

    if (showActionsStudio) {
        ActionsStudioSheet(
            homes = homes,
            activeHomeId = selectedHomeId,
            existingActions = customActions,
            pillActionsEnabled = pillActionsEnabledRoot,
            onDismiss = {
                showActionsStudio = false
                editingActionId = null
                pendingInitialToolRoute = null
            },
            onSaveAction = { action, homeId, asWidget, sectionId ->
                viewModel.saveCustomAction(action, homeId, asWidget, sectionId)
            },
            sections = sections,
            density = dashboardDensity,
            onExecuteAction = executeAction,
            onDeleteAction = viewModel::deleteCustomAction,
            onTogglePin = { action, pinned -> viewModel.setCustomActionPinned(action.id, pinned) },
            onDeleteActionWithUndo = viewModel::deleteCustomActionWithUndo,
            onUndoDeleteAction = viewModel::undoDeleteCustomAction,
            initialAction = editingAction,
            executingIds = executingActionIds,
            onPinActionToHomeClick = viewModel::pinCustomActionToHome,
            onReorderActions = viewModel::reorderCustomActions,
            allTools = allToolsList,
            initialToolRoute = pendingInitialToolRoute,
        )
    }

    if (showAddToHome && activeHome != null) {
        val activeSections = remember(sections, activeHome.id) {
            sections.filter { it.homeId == activeHome.id }.sortedBy { it.sortOrder }
        }
        val activeItems = remember(allGridItems, activeHome.id) {
            allGridItems.filter { it.homeId == activeHome.id }
        }
        // This sheet hosts outside the root CompositionLocalProvider above;
        // re-provide the sandbox set so picker tiles can badge sandboxed tools.
        CompositionLocalProvider(LocalSandboxedTools provides sandboxedTools) {
            AddToHomeSheet(
                home = activeHome,
                sections = activeSections,
                existingItems = activeItems,
                initialSectionId = addToHomeSectionId,
                allTools = allToolsList,
                customActions = customActions,
                onDismiss = { showAddToHome = false },
                onAddItem = { itemType, refId, sx, sy, label, sectionId ->
                    viewModel.addItemToHome(activeHome.id, itemType, refId, sx, sy, label, sectionId)
                },
                onOpenActionsStudio = { editingActionId = null; pendingInitialToolRoute = null; showActionsStudio = true },
                density = dashboardDensity,
            )
        }
    }

    ControlBarEditorSheet(
        visible = showControlBarEditor,
        currentIds = controlBarIds,
        onUpdateIds = viewModel::setControlBarItems,
        onResetDefaults = viewModel::resetControlBarItems,
        onDismiss = { showControlBarEditor = false },
    )

    inspectedGridItem?.let { item ->
        val liveItem = allGridItems.find { it.id == item.id } ?: item
        val matchedTool = remember(liveItem.refId, allToolsList) {
            if (liveItem.itemType == com.frerox.toolz.data.dashboard.GridItemType.TOOL) {
                allToolsList.firstOrNull { it.route == liveItem.refId }
            } else null
        }
        val toolTitle = matchedTool?.let { stringResource(it.titleRes) }
        val matchedAction = remember(liveItem.refId, customActions) {
            if (liveItem.itemType == com.frerox.toolz.data.dashboard.GridItemType.ACTION_BUTTON ||
                liveItem.itemType == com.frerox.toolz.data.dashboard.GridItemType.ACTION_WIDGET
            ) {
                customActions.firstOrNull { it.id == liveItem.refId }
            } else null
        }
        GridItemOptionsSheet(
            item = liveItem,
            homes = homes,
            sections = sections,
            maxCols = gridColumns,
            recentToolsRows = recentToolsRows,
            onRecentToolsRowsChange = { rows ->
                coroutineScope.launch { settingsRepository.setRecentToolsRows(rows) }
            },
            toolTitle = toolTitle,
            toolItem = matchedTool,
            actionTitle = matchedAction?.title,
            matchedAction = matchedAction,
            stats = stats,
            featuredShowReasons = featuredShowReasons,
            onToggleFeaturedReasons = {
                coroutineScope.launch { settingsRepository.setFeaturedShowReasons(!featuredShowReasons) }
            },
            onDismiss = { inspectedGridItem = null },
            onResize = { sx, sy -> viewModel.resizeGridItem(liveItem.id, sx, sy, gridColumns) },
            onMoveStep = { delta -> viewModel.moveItemStep(liveItem.homeId, liveItem.id, delta) },
            onMoveToHome = { targetHomeId -> viewModel.moveItemToHome(liveItem.id, targetHomeId) },
            onMoveToSection = { targetSectionId -> viewModel.moveItemToSection(liveItem.id, targetSectionId) },
            onRemove = {
                viewModel.removeGridItem(liveItem.id)
                if (liveItem.itemType == com.frerox.toolz.data.dashboard.GridItemType.WIDGET &&
                    liveItem.refId == com.frerox.toolz.data.dashboard.DashboardWidgetRef.QUICK_NOTES
                ) {
                    coroutineScope.launch { settingsRepository.setShowQuickNotes(false) }
                }
            },
            onEnterEditMode = { viewModel.setEditMode(true) },
            onOpenToolOrNotes = {
                if (matchedTool != null) navigate(matchedTool.route) else navigate(Screen.Notepad.route)
            },
            onOpenBattery = { navigate(Screen.BatteryInfo.route) },
            onOpenDeviceInfo = { navigate(Screen.DeviceInfo.route) },
            onExecuteAction = { matchedAction?.let(executeAction) },
            onEditAction = {
                matchedAction?.let { editingActionId = it.id; pendingInitialToolRoute = null; showActionsStudio = true }
            },
            onCreateActionFromTool = onCreateActionFromToolLambda,
            onPinActionToHome = onPinActionToHomeLambda,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// PRIMARY CONTENT
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class,
    ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DashboardContent(
    onNavigate: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    userName: String,
    pinnedTools: Set<String>,
    recentTools: List<String>,
    recentToolsRows: Int = 1,
    showRecentTools: Boolean,
    showQuickNotes: Boolean,
    showDashboardStats: Boolean,
    savedView: String,
    musicState: MusicUiState,
    musicViewModel: MusicPlayerViewModel,
    timerState: TimerState,
    timerViewModel: TimerViewModel,
    stopwatchState: StopwatchState,
    stopwatchViewModel: StopwatchViewModel,
    pomodoroState: PomodoroState,
    pomodoroViewModel: PomodoroViewModel,
    stepsState: StepState,
    stepsViewModel: StepCounterViewModel,
    recordingState: RecordingState,
    recorderViewModel: VoiceRecorderViewModel,
    todoViewModel: TodoViewModel,
    caffeinateViewModel: CaffeinateViewModel,
    pdfViewModel: PdfViewModel,
    focusViewModel: FocusFlowViewModel,
    catalogState: CatalogUiState,
    showPill: Boolean,
    fillThePill: Boolean,
    searchQuery: String,
    isAiSearching: Boolean,
    isAiThinking: Boolean,
    aiResponse: String?,
    aiSuggestedRoutes: List<String>,
    onSearchChange: (String) -> Unit,
    onTransferToAi: () -> Unit,
    updateVersion: String?,
    onDismissUpdate: () -> Unit,
    notes: List<Note>,
    categories: List<ToolCategory>,
    tabCategories: List<ToolCategory>,
    selectedTab: DashboardTab,
    homes: List<com.frerox.toolz.data.dashboard.DashboardHomeEntity> = emptyList(),
    selectedHomeId: String = "",
    onSelectHome: (String) -> Unit = {},
    allGridItems: List<com.frerox.toolz.data.dashboard.DashboardGridItemEntity> = emptyList(),
    customActions: List<com.frerox.toolz.data.dashboard.CustomActionEntity> = emptyList(),
    featuredSuggestions: List<com.frerox.toolz.data.dashboard.FeaturedSuggestion> = emptyList(),
    showFeaturedReasons: Boolean = true,
    isEditMode: Boolean = false,
    gridColumns: Int = 4,
    dashboardDensity: String = DashboardDensity.MIXED,
    showToolLabels: Boolean = false,
    onSetEditMode: (Boolean) -> Unit = {},
    onExecuteAction: (com.frerox.toolz.data.dashboard.CustomActionEntity) -> Unit = {},
    executingActionIds: Set<String> = emptySet(),
    onResizeItem: (String, Int, Int) -> Unit = { _, _, _ -> },
    onMoveItemStep: (String, Int) -> Unit = { _, _ -> },
    onSwapItems: (String, String) -> Unit = { _, _ -> },
    onReorderItems: (String, List<String>) -> Unit = { _, _ -> },
    onMoveItemToHome: (itemId: String, targetHomeId: String) -> Unit = { _, _ -> },
    onMoveItemToSection: (itemId: String, targetSectionId: String) -> Unit = { _, _ -> },
    onCommitDragDrop: ((itemId: String, targetHomeId: String, targetSectionId: String?, targetIndex: Int?, originHomeId: String, originOrderedItemIds: List<String>?) -> Unit)? = null,
    onRemoveItem: (String) -> Unit = {},
    onInspectItem: (com.frerox.toolz.data.dashboard.DashboardGridItemEntity) -> Unit = {},
    onOpenAddToHome: (String?) -> Unit = {},
    onOpenHomeManager: () -> Unit = {},
    onOpenActionsStudio: () -> Unit = {},
    onCreateActionFromTool: ((String) -> Unit)? = null,
    onPinActionToHome: ((String) -> Unit)? = null,
    offlineState: OfflineState,
    onToggleOffline: (Boolean) -> Unit,
    onTogglePerformance: (Boolean) -> Unit,
    stats: DashboardStats,
    spotlightTool: ToolItem?,
    newsUnread: Int = 0,
    onNewsClick: (() -> Unit)? = null,
    statusVisible: Boolean = true,
    statusEvidence: com.frerox.toolz.data.dashboard.StatusEvidenceContext = com.frerox.toolz.data.dashboard.StatusEvidenceContext(),
    controlBarIds: List<String> = com.frerox.toolz.data.settings.SettingsRepository.DEFAULT_CONTROL_BAR_IDS,
    updateAvailable: Boolean = false,
    developerModeActive: Boolean = false,
    isAiChatEnabled: Boolean = true,
    onHideStatus: () -> Unit = {},
    onShowStatus: () -> Unit = {},
    onOpenPrivilegedAccess: () -> Unit = {},
    onRemoveControlItem: (String) -> Unit = {},
    onOpenControlEditor: () -> Unit = {},
    onOpenDeveloper: () -> Unit = {},
    onOpenUpdater: () -> Unit = {},
    onOpenBackup: () -> Unit = {},
    onOpenShortcuts: () -> Unit = {},
    sections: List<com.frerox.toolz.data.dashboard.DashboardSectionEntity> = emptyList(),
    onToggleSectionEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onToggleSectionCollapsed: (String, Boolean) -> Unit = { _, _ -> },
    onRenameSection: (String, String) -> Unit = { _, _ -> },
    onDeleteSection: (com.frerox.toolz.data.dashboard.DashboardSectionEntity, Int) -> Unit = { _, _ -> },
    onCreateSection: (String, String) -> Unit = { _, _ -> },
    onReorderSections: (String, List<String>) -> Unit = { _, _ -> },
    onPagerPositionChanged: (Float) -> Unit = {},
) {
    val performanceMode = LocalPerformanceMode.current
    val dashboardContentWidth = rememberDashboardContentWidth()

    var toolForDetail    by remember { mutableStateOf<ToolItem?>(null) }

    // Homes stream in async (stateIn starts empty); until the first
    // non-empty emission the empty-homes fallback must not flash in.
    var homesResolved by remember { mutableStateOf(homes.isNotEmpty()) }
    LaunchedEffect(homes) {
        if (homes.isNotEmpty()) homesResolved = true
    }

    // Loaded-content fade-in: the homes spinner shows at full alpha while
    // the stream resolves; once content branches in it fades up over
    // 200ms instead of popping. Remembered here (above the branch) so the
    // animation state survives the spinner -> content composition switch.
    val homesLoading = homes.isEmpty() && !homesResolved
    val contentAlpha by animateFloatAsState(
        targetValue = if (homesLoading) 0f else 1f,
        animationSpec = tween(durationMillis = if (performanceMode) 0 else 200),
        label = "dashboardContentAlpha",
    )

    val pagerPositionState = remember { mutableFloatStateOf(0f) }

    // Stable identity for HomeGridPage: the lambda only forwards to the
    // (stable) onSetEditMode callback, so keying on it keeps the page's
    // param from changing on every DashboardContent recomposition.
    val stableEnterEditMode: () -> Unit = remember(onSetEditMode) { { onSetEditMode(true) } }

    // Latest onCreateSection without its identity: the call site passes an
    // inline lambda recreated on every DashboardScreen recomposition, so
    // keying a per-page remember on it would defeat the stabilization.
    // Reading through rememberUpdatedState lets the per-page forward below
    // key only on home.id.
    val latestCreateSection by rememberUpdatedState(onCreateSection)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {

            DashboardTopBar(
                searchQuery    = searchQuery,
                onSearchChange = onSearchChange,
                isAiSearching  = isAiSearching,
                isAiThinking   = isAiThinking,
                aiResponse     = aiResponse,
                aiRoutes       = aiSuggestedRoutes,
                onNavigate     = onNavigate,
                onTransferToAi = onTransferToAi,
                categories     = categories,
                offlineState   = offlineState,
                isAiChatEnabled = isAiChatEnabled,
                onSettingsClick = { onNavigate(Screen.Settings.route) },
                onToolLongClick = { toolForDetail = it },
                customActions = customActions,
                onActionClick = onExecuteAction,
                executingActionIds = executingActionIds,
            )

            // ── Swipeable homes pager (phone home-screen paradigm) ──────────
            if (homes.isNotEmpty()) {
                val pagerState = rememberPagerState(
                    initialPage = homes.indexOfFirst { it.id == selectedHomeId }.coerceAtLeast(0),
                    pageCount = { homes.size },
                )
                // External selection (toolbar tap) → scroll pager cleanly in lockstep.
                LaunchedEffect(selectedHomeId, homes) {
                    val idx = homes.indexOfFirst { it.id == selectedHomeId }
                    if (idx != -1 && !pagerState.isScrollInProgress && pagerState.currentPage != idx) {
                        pagerState.animateScrollToPage(
                            page = idx,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 420f,
                            ),
                        )
                    }
                }
                // Continuous 120fps pager position stream → pill sliding capsule tracks finger 1:1.
                LaunchedEffect(pagerState, homes) {
                    snapshotFlow {
                        (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                            .coerceIn(0f, (homes.size - 1).coerceAtLeast(0).toFloat())
                    }.collect { pos: Float ->
                        onPagerPositionChanged(pos)
                    }
                }
                // Settled page sync → updates selectedHomeId only once settled so swipe never fights tap.
                LaunchedEffect(pagerState, homes) {
                    snapshotFlow { pagerState.settledPage }
                        .collect { page: Int ->
                            val current = homes.getOrNull(page)
                            if (current != null && current.id != selectedHomeId) {
                                onSelectHome(current.id)
                            }
                        }
                }

                val allTools = remember(categories) { categories.flatMap { it.items } }
                val visibleRoutes = remember(allTools) { allTools.map { it.route }.toSet() }
                val scope = rememberCoroutineScope()

                var switchJob by remember { mutableStateOf<Job?>(null) }
                // The switch lambda sets homeSwitchInFlight on the coordinator
                // that rememberHomeDragCoordinator is still constructing, so
                // it reaches it through this holder instead of capturing the
                // val being initialized. The coordinator instance is stable
                // (remembered inside rememberHomeDragCoordinator).
                val dragCoordinatorRef = remember { mutableStateOf<HomeDragCoordinator?>(null) }

                val dragCoordinator = rememberHomeDragCoordinator(
                    canSwitchHome = { delta -> pagerState.currentPage + delta in homes.indices },
                    onSwitchHome = { delta ->
                        if (homes.isNotEmpty()) {
                            switchJob?.cancel()
                            dragCoordinatorRef.value?.homeSwitchInFlight = true
                            val targetPage = (pagerState.currentPage + delta).coerceIn(homes.indices)
                            var launchedJob: Job? = null
                            launchedJob = scope.launch {
                                try {
                                    pagerState.animateScrollToPage(
                                        page = targetPage,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = 420f,
                                        ),
                                    )
                                } finally {
                                    if (switchJob === launchedJob) {
                                        dragCoordinatorRef.value?.homeSwitchInFlight = false
                                    }
                                }
                            }
                            switchJob = launchedJob
                        }
                    },
                    onDropOnHome = { itemId, homeId -> onMoveItemToHome(itemId, homeId) },
                    onDropOnSection = { itemId, secId -> onMoveItemToSection(itemId, secId) },
                    onCommitDragDrop = onCommitDragDrop,
                    onCancelPageSwitch = { switchJob?.cancel() },
                    homeTitle = { id -> homes.firstOrNull { it.id == id }?.title },
                    targetHomeTitle = { delta -> homes.getOrNull(pagerState.currentPage + delta)?.title },
                    targetHomeId = { delta -> homes.getOrNull(pagerState.currentPage + delta)?.id },
                    sectionHome = { secId -> sections.firstOrNull { it.id == secId }?.homeId },
                    sectionTitle = { secId -> sections.firstOrNull { it.id == secId }?.title },
                    firstSectionOf = { homeId ->
                        sections.filter { it.homeId == homeId }.minByOrNull { it.sortOrder }?.id
                    },
                )
                SideEffect {
                    dragCoordinatorRef.value = dragCoordinator
                }
                LaunchedEffect(pagerState.settledPage, homes) {
                    // While a drag-driven switch is in flight the coordinator
                    // already holds the optimistic destination hover; the
                    // settled page must not overwrite it mid-animation.
                    // homeSwitchInFlight itself is cleared by the switch job's
                    // finally (and by coordinator.cancel()), not here.
                    val switchInFlight = dragCoordinator.item != null && dragCoordinator.homeSwitchInFlight
                    if (!switchInFlight) {
                        dragCoordinator.hoverHomeId = homes.getOrNull(pagerState.settledPage)?.id
                    }
                }

                // Animated top inset for the floating edit top bar: the bar
                // overlays the pager instead of taking layout space, so this
                // padding slides pager content down just enough (~80dp clears
                // the bar's bottom) to keep the hero edit row reachable.
                // Spring (1f, 240f) matches HomeEditTopBar's morph curve so
                // bar and inset move in lockstep; performance mode snaps.
                val topBarInset by animateDpAsState(
                    targetValue = if (isEditMode) 80.dp else 0.dp,
                    animationSpec = if (performanceMode) snap()
                    else spring(dampingRatio = 1f, stiffness = 240f),
                    label = "pagerTopBarInset",
                )

                // Delayed edit-mode warm-up: widening beyondViewport the
                // frame edit mode flips would hitch edit entry, so compose
                // every home a beat later (450ms) and narrow again a beat
                // after exit (600ms). Drag/drop below still widen instantly.
                var warmedPages by remember { mutableStateOf(false) }
                LaunchedEffect(isEditMode) {
                    if (isEditMode) {
                        delay(450)
                        warmedPages = true
                    } else {
                        delay(600)
                        warmedPages = false
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .graphicsLayer { alpha = contentAlpha },
                ) {
                    HorizontalPager(
                        state = pagerState,
                        // Keep origin pages composed during cross-home drags so
                        // the held cell is not disposed mid-traverse.
                        // Idle keeps a single neighbor page. Warmed-up edit
                        // mode (warmedPages, delayed above so the compose
                        // cost misses the edit-entry frame) composes every
                        // home instead of the first drag frame, and
                        // `dropping` keeps pages alive through the
                        // post-release settle instead of disposing them
                        // mid-animation.
                        beyondViewportPageCount = if (warmedPages || dragCoordinator.item != null || dragCoordinator.dropping) {
                            (homes.size - 1).coerceAtLeast(1)
                        } else {
                            1
                        },
                        userScrollEnabled = dragCoordinator.item == null,
                        modifier = Modifier.fillMaxSize().padding(top = topBarInset),
                    ) { pageIdx ->
                        val home = homes[pageIdx]
                        val homeItems = remember(allGridItems, home.id, visibleRoutes) {
                            allGridItems
                                .filter { it.homeId == home.id }
                                .filter { item ->
                                    item.itemType != com.frerox.toolz.data.dashboard.GridItemType.TOOL ||
                                            item.refId in visibleRoutes
                                }
                                .sortedBy { it.sortOrder }
                        }
                        val homeSections = remember(sections, home.id) {
                            sections.filter { it.homeId == home.id }.sortedBy { it.sortOrder }
                        }
                        // Stable per-home forwards: remembered by home id so a
                        // pager slot reused for another home rebinds instead of
                        // capturing the previous page's id.
                        val onCreateSectionForHome: (String) -> Unit =
                            remember(home.id) {
                                { title -> latestCreateSection(home.id, title) }
                            }
                        val onReorderSectionsForHome: (List<String>) -> Unit =
                            remember(onReorderSections, home.id) {
                                { orderedIds -> onReorderSections(home.id, orderedIds) }
                            }
                        // Cap + centre the page on tablet/foldable widths (and keep it on
                        // the first pane across a separating vertical hinge) without
                        // changing the pager page itself, so page swipes are unaffected.
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = if (dashboardContentWidth.hasVerticalSeparatingHinge) {
                                Alignment.TopStart
                            } else {
                                Alignment.TopCenter
                            },
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = dashboardContentWidth.maxWidthDp)
                                    .fillMaxHeight(),
                            ) {
                        HomeGridPage(
                            home = home,
                            items = homeItems,
                            allTools = allTools,
                            customActions = customActions,
                            featuredSuggestions = featuredSuggestions,
                            showFeaturedReasons = showFeaturedReasons,
                            stats = stats,
                            recentTools = recentTools,
                            recentToolsRows = recentToolsRows,
                            notes = notes,
                            categories = categories,
                            userName = userName,
                            offlineState = offlineState,
                            newsUnread = newsUnread,
                            timerState = timerState,
                            stopwatchState = stopwatchState,
                            pomodoroState = pomodoroState,
                            recordingState = recordingState,
                            musicState = musicState,
                            musicViewModel = musicViewModel,
                            pdfViewModel = pdfViewModel,
                            isEditMode = isEditMode,
                            gridColumns = gridColumns,
                            showToolLabels = showToolLabels,
                            onEnterEditMode = stableEnterEditMode,
                            onNavigate = onNavigate,
                            onExecuteAction = onExecuteAction,
                            onCreateActionFromTool = onCreateActionFromTool,
                            onPinActionToHome = onPinActionToHome,
                            onResizeItem = onResizeItem,
                            onSwapItems = onSwapItems,
                            onReorderItems = onReorderItems,
                            onMoveItemToSection = onMoveItemToSection,
                            onAddItem = onOpenAddToHome,
                            onRemoveItem = onRemoveItem,
                            onInspectItem = onInspectItem,
                            pinnedTools = pinnedTools,
                            onTogglePin = onTogglePin,
                            dragCoordinator = dragCoordinator,
                            onToggleOffline = onToggleOffline,
                            onTogglePerformance = onTogglePerformance,
                            onNewsClick = onNewsClick,
                            sections = homeSections,
                            onToggleSectionEnabled = onToggleSectionEnabled,
                            onToggleSectionCollapsed = onToggleSectionCollapsed,
                            onRenameSection = onRenameSection,
                            onDeleteSection = onDeleteSection,
                            onCreateSection = onCreateSectionForHome,
                            onReorderSections = onReorderSectionsForHome,
                            topChrome = if (home.id == com.frerox.toolz.data.dashboard.DashboardLayoutRepository.HOME_ID_MAIN) {
                                {
                                    // animateContentSize so hero show/hide
                                    // (early-return in DashboardStatusHero)
                                    // glides height instead of snapping.
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateContentSize(DashMotion.settled()),
                                    ) {
                                        DashboardStatusHero(
                                            visible = statusVisible,
                                            evidenceContext = statusEvidence,
                                            isEditMode = isEditMode,
                                            onHideStatus = onHideStatus,
                                            onShowStatus = onShowStatus,
                                            onOpenCustomize = { onSetEditMode(true) },
                                            onOpenPrivilegedAccess = onOpenPrivilegedAccess,
                                        )
                                        DashboardControlBar(
                                            itemIds = controlBarIds,
                                            isEditMode = isEditMode,
                                            offlineState = offlineState,
                                            performanceMode = performanceMode,
                                            newsUnread = newsUnread,
                                            updateAvailable = updateAvailable,
                                            developerModeActive = developerModeActive,
                                            savedActionsCount = customActions.size,
                                            onActionClick = { action ->
                                                when (action) {
                                                    ControlBarAction.OFFLINE -> onToggleOffline(offlineState != OfflineState.OFFLINE)
                                                    ControlBarAction.PERFORMANCE -> onTogglePerformance(!performanceMode)
                                                    ControlBarAction.ACTIONS -> onOpenActionsStudio()
                                                    ControlBarAction.NEWS -> onNewsClick?.invoke()
                                                    ControlBarAction.EDIT -> onSetEditMode(!isEditMode)
                                                    ControlBarAction.UPDATER -> onOpenUpdater()
                                                    ControlBarAction.BACKUP_RESTORE -> onOpenBackup()
                                                    ControlBarAction.TOOL_SHORTCUTS -> onOpenShortcuts()
                                                    ControlBarAction.DEVELOPER -> onOpenDeveloper()
                                                    ControlBarAction.SETTINGS -> onNavigate(Screen.Settings.route)
                                                }
                                            },
                                            onRemoveItem = onRemoveControlItem,
                                            onOpenEditor = onOpenControlEditor,
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                        )
                            }
                        }
                    }
                    // Edit chrome floats over the pager instead of taking
                    // layout space above it, so entering/exiting edit mode
                    // never resizes the pager viewport. HomeEditTopBar runs
                    // its own morph from `visible`; keeping it composed here
                    // gives the reverse morph on exit. It sits above the
                    // pager (clickable) but below HomeDragOverlay, whose
                    // ghost never intercepts touches.
                    HomeEditTopBar(
                        homeTitle = homes.find { it.id == selectedHomeId }?.title ?: stringResource(R.string.st_Dashboard_Tab_Home),
                        onAddClick = { onOpenAddToHome(null) },
                        onManageHomesClick = onOpenHomeManager,
                        onActionsClick = onOpenControlEditor,
                        onDoneClick = { onSetEditMode(false) },
                        visible = isEditMode,
                    )
                    HomeDragOverlay(dragCoordinator)
                }
            } else if (!homesResolved) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(DashSpace.M),
                    ) {
                        ExpressiveCircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.st_Dashboard_Loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = contentAlpha },
                ) {
                    HomeTabContent(
                        onNavigate = onNavigate,
                        onTogglePin = onTogglePin,
                        userName = userName,
                        pinnedTools = pinnedTools,
                        recentTools = recentTools,
                        recentToolsRows = recentToolsRows,
                        showRecentTools = showRecentTools,
                        showQuickNotes = showQuickNotes,
                        showDashboardStats = showDashboardStats,
                        showToolLabels = showToolLabels,
                        statusEvidence = statusEvidence,
                        onOpenPrivilegedAccess = onOpenPrivilegedAccess,
                        stats = stats,
                        spotlightTool = spotlightTool,
                        featuredSuggestions = featuredSuggestions,
                        showFeaturedReasons = showFeaturedReasons,
                        notes = notes,
                        categories = categories,
                        tabCategories = tabCategories,
                        updateVersion = updateVersion,
                        onDismissUpdate = onDismissUpdate,
                        onToggleOffline = onToggleOffline,
                        onTogglePerformance = onTogglePerformance,
                        offlineState = offlineState,
                        searchQuery = searchQuery,
                        musicViewModel = musicViewModel,
                        pdfViewModel = pdfViewModel,
                        newsUnread = newsUnread,
                        onNewsClick = onNewsClick,
                    )
                }
            }
        }
    }

    toolForDetail?.let { tool ->
        ToolDetailSheet(
            tool        = tool,
            isPinned    = pinnedTools.contains(tool.route),
            onDismiss   = { toolForDetail = null },
            onNavigate  = { toolForDetail = null; onNavigate(it) },
            onTogglePin = { onTogglePin(tool.route) },
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// TAB CONTENTS
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeTabContent(
    onNavigate: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    userName: String,
    pinnedTools: Set<String>,
    recentTools: List<String>,
    recentToolsRows: Int = 1,
    showRecentTools: Boolean,
    showQuickNotes: Boolean,
    showDashboardStats: Boolean,
    showToolLabels: Boolean = false,
    statusEvidence: com.frerox.toolz.data.dashboard.StatusEvidenceContext =
        com.frerox.toolz.data.dashboard.StatusEvidenceContext(),
    onOpenPrivilegedAccess: () -> Unit = {},
    stats: DashboardStats,
    spotlightTool: ToolItem?,
    featuredSuggestions: List<com.frerox.toolz.data.dashboard.FeaturedSuggestion> = emptyList(),
    showFeaturedReasons: Boolean = true,
    notes: List<Note>,
    categories: List<ToolCategory>,
    tabCategories: List<ToolCategory>,
    updateVersion: String?,
    onDismissUpdate: () -> Unit,
    onToggleOffline: (Boolean) -> Unit,
    onTogglePerformance: (Boolean) -> Unit,
    offlineState: OfflineState,
    searchQuery: String,
    musicViewModel: MusicPlayerViewModel,
    pdfViewModel: PdfViewModel,
    newsUnread: Int = 0,
    onNewsClick: (() -> Unit)? = null
) {
    val performanceMode = LocalPerformanceMode.current
    var toolForDetail by remember { mutableStateOf<ToolItem?>(null) }
    val listState = rememberLazyListState()
    val dashboardContentWidth = rememberDashboardContentWidth()
    val centeredInset = DashSpace.Xl +
        ((dashboardContentWidth.windowWidthDp - dashboardContentWidth.maxWidthDp) / 2)
            .coerceAtLeast(0.dp)
    val contentStartInset = if (dashboardContentWidth.hasVerticalSeparatingHinge) {
        DashSpace.Xl
    } else {
        centeredInset
    }
    val contentEndInset = if (dashboardContentWidth.hasVerticalSeparatingHinge) {
        (dashboardContentWidth.windowWidthDp - dashboardContentWidth.maxWidthDp - DashSpace.Xl)
            .coerceAtLeast(DashSpace.Xl)
    } else {
        centeredInset
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            // Scroll-aware edges: the always-on variant faded the header at
            // rest and dissolved 120dp of content above the pill even at
            // the end of the list (the 160dp bottom spacer already clears
            // the floating pill).
            .let {
                if (performanceMode) it
                else it.fadingEdges(listState, top = DashSpace.M, bottom = DashSpace.Section)
            },
        contentPadding = PaddingValues(
            start = contentStartInset,
            top = DashSpace.S,
            end = contentEndInset,
            bottom = DashSpace.S,
        ),
    ) {
        if (updateVersion != null) {
            item(key = "update_banner") {
                Box(Modifier.animateItem()) {
                    UpdateBanner(updateVersion, { onNavigate(Screen.Update.route) }, onDismissUpdate)
                }
            }
        }

        item(key = "dashboard_header") {
            Box(Modifier.dashEntrance(0)) {
                DashboardHeader(
                    userName = userName,
                    offlineState = offlineState,
                    onToggleOffline = onToggleOffline,
                    onTogglePerformance = onTogglePerformance,
                    newsUnread = newsUnread,
                    onNewsClick = onNewsClick,
                )
            }
        }

        item(key = "privileged_setup_warning") {
            Box(Modifier.animateItem()) {
                PrivilegedSetupWarningRow(
                    evidenceContext = statusEvidence,
                    onOpenPrivilegedAccess = onOpenPrivilegedAccess,
                )
            }
        }

        if (showDashboardStats) {
            item(key = "stats_row") {
                // animateItem placement so real stats landing async glide in
                // instead of jumping the sections below.
                Box(Modifier.animateItem().dashEntrance(1)) { StatsRow(stats, onNavigate) }
            }
        }

        // For You (remade): one primary pick + quiet rows, no pager.
        // Hidden while searching (recommendations would be noise there)
        // and whenever the engine is off / has nothing (empty list).
        if (featuredSuggestions.isNotEmpty() && searchQuery.isBlank()) {
            item(key = "for_you_section") {
                Box(Modifier.animateItem().dashEntrance(2)) {
                    FeaturedForYouSection(
                        suggestions = featuredSuggestions,
                        showReasons = showFeaturedReasons,
                        onNavigate = onNavigate,
                    )
                }
            }
        }

        if (recentTools.isNotEmpty() && showRecentTools) {
            item(key = "recent_section") {
                Box(Modifier.dashEntrance(2)) {
                    RecentSection(
                        recentTools, categories, onNavigate, recentToolsRows,
                        showToolLabels = showToolLabels,
                        onLongClick = { toolForDetail = it },
                    )
                }
            }
        }

        if (showQuickNotes && notes.isNotEmpty()) {
            item(key = "notes_section") {
                Box(Modifier.dashEntrance(3)) {
                    NotesSection(notes, onNavigate, musicViewModel, pdfViewModel)
                }
            }
        }

        // Smart Flow tools — long-press opens ToolDetailSheet
        if (tabCategories.isEmpty()) {
            item(key = "tools_empty_state") {
                Column(
                    modifier = Modifier.padding(top = DashSpace.Section, bottom = DashSpace.M),
                    verticalArrangement = Arrangement.spacedBy(DashSpace.Xs),
                ) {
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            stringResource(R.string.st_Dashboard_NoToolsMatch, searchQuery.trim())
                        } else {
                            stringResource(R.string.st_Dashboard_NoToolsAvailable)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            stringResource(R.string.st_Dashboard_NoToolsTryOther)
                        } else {
                            stringResource(R.string.st_Dashboard_NoToolsOfflineHint)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        tabCategories.forEach { cat ->
            item(key = "cat_header_${cat.titleRes}_home") { SectionHeader(stringResource(cat.titleRes)) }
            item(key = "cat_body_${cat.titleRes}_home") {
                ToolGridSection(cat.items, onNavigate, { toolForDetail = it })
            }
        }

        item(key = "dashboard_bottom_spacer") { Spacer(Modifier.height(160.dp)) }
    }

    toolForDetail?.let { tool ->
        ToolDetailSheet(
            tool        = tool,
            isPinned    = pinnedTools.contains(tool.route),
            onDismiss   = { toolForDetail = null },
            onNavigate  = { toolForDetail = null; onNavigate(it) },
            onTogglePin = { onTogglePin(tool.route) },
        )
    }
}

@Composable
fun TabGridContent(
    tab: DashboardTab,
    categories: List<ToolCategory>,
    currentView: String,
    onNavigate: (String) -> Unit,
    onLongClick: (ToolItem) -> Unit,
    onViewToggle: () -> Unit,
) {
    val performanceMode = LocalPerformanceMode.current
    val listState = rememberLazyListState()
    val dashboardContentWidth = rememberDashboardContentWidth()
    val centeredInset = DashSpace.Xl +
        ((dashboardContentWidth.windowWidthDp - dashboardContentWidth.maxWidthDp) / 2)
            .coerceAtLeast(0.dp)
    val contentStartInset = if (dashboardContentWidth.hasVerticalSeparatingHinge) {
        DashSpace.Xl
    } else {
        centeredInset
    }
    val contentEndInset = if (dashboardContentWidth.hasVerticalSeparatingHinge) {
        (dashboardContentWidth.windowWidthDp - dashboardContentWidth.maxWidthDp - DashSpace.Xl)
            .coerceAtLeast(DashSpace.Xl)
    } else {
        centeredInset
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                // Scroll-aware edges only (see HomeTabContent): no fade at rest.
                .let {
                    if (performanceMode) it
                    else it.fadingEdges(listState, top = DashSpace.M, bottom = DashSpace.Section)
                },
            contentPadding = PaddingValues(
                start = contentStartInset,
                top = DashSpace.M,
                end = contentEndInset,
                bottom = DashSpace.M,
            ),
        ) {
            categories.forEach { cat ->
                item(key = "cat_header_${cat.titleRes}") { SectionHeader(stringResource(cat.titleRes)) }
                item(key = "cat_body_${cat.titleRes}") {
                    if (currentView == "LIST") ToolListSection(cat.items, onNavigate, onLongClick)
                    else ToolGridSection(cat.items, onNavigate, onLongClick)
                }
            }
            item(key = "tab_bottom_spacer") { Spacer(Modifier.height(160.dp)) }
        }
    }
}

@Composable
fun PinnedCarouselItem(
    tool: ToolItem,
    onNavigate: (String) -> Unit,
    onTogglePin: (String) -> Unit
) {
    val vibrationManager = LocalVibrationManager.current
    ExpressiveCard(
        onClick = {
            vibrationManager?.vibrateClick()
            onNavigate(tool.route)
        },
        onLongClick = {
            vibrationManager?.vibrateLongClick()
            onTogglePin(tool.route)
        },
        modifier = Modifier.fillMaxSize(),
        shape = DashShape.Card,
        containerColor = tool.color.copy(alpha = 0.12f),
        border = null,
        elevation = 0.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(DashSpace.L),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                ToolIconTile(tool, size = 48.dp, iconSize = toolIconSizeForWell(48.dp))
                Text(
                    stringResource(tool.titleRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isRouteSandboxed(tool.route)) {
                SpoofSandboxStar(Modifier.align(Alignment.TopEnd).padding(DashSpace.M))
            }
        }
    }
}

/** Shared tool icon tile. Bare glyph on the card surface — no secondary fill. */
@Composable
private fun ToolIconTile(tool: ToolItem, size: Dp, iconSize: Dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(tool.icon, null, tint = tool.color, modifier = Modifier.size(iconSize))
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// TOP BAR
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DashboardTopBar(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    isAiSearching: Boolean,
    isAiThinking: Boolean,
    aiResponse: String?,
    aiRoutes: List<String>,
    onNavigate: (String) -> Unit,
    onTransferToAi: () -> Unit,
    categories: List<ToolCategory>,
    offlineState: OfflineState,
    onSettingsClick: () -> Unit,
    isAiChatEnabled: Boolean = true,
    onToolLongClick: (ToolItem) -> Unit = {},
    customActions: List<com.frerox.toolz.data.dashboard.CustomActionEntity> = emptyList(),
    onActionClick: (com.frerox.toolz.data.dashboard.CustomActionEntity) -> Unit = {},
    executingActionIds: Set<String> = emptySet(),
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = DashSpace.Xl, vertical = DashSpace.S),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SmartSearchBar(
                modifier = Modifier.weight(1f),
                query = searchQuery,
                onQueryChange = onSearchChange,
                isAiSearching = isAiSearching,
                isAiThinking = isAiThinking,
                aiResponse = aiResponse,
                aiRoutes = aiRoutes,
                onNavigate = onNavigate,
                onTransferToAi = onTransferToAi,
                categories = categories,
                offlineState = offlineState,
                isAiChatEnabled = isAiChatEnabled,
                onToolLongClick = onToolLongClick,
                customActions = customActions,
                onActionClick = onActionClick,
                executingActionIds = executingActionIds,
            )
            Spacer(Modifier.width(DashSpace.S))
            TopBarButton(Icons.Rounded.Settings, stringResource(R.string.st_SettingsScreen_q7r8), onSettingsClick)
        }
    }
}

@Composable
private fun TopBarButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val glass = LocalLiquidGlassEnabled.current
    if (glass) {
        LiquidGlassIconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
            Icon(icon, description, modifier = Modifier.size(20.dp))
        }
    } else {
        ExpressiveIconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
        ) {
            Icon(icon, description, modifier = Modifier.size(20.dp))
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// SMART SEARCH BAR
// ─────────────────────────────────────────────────────────────────────────────

private enum class SearchSuggestionKind { None, Local, Url, AiRoutes, Response }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SmartSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    isAiSearching: Boolean,
    isAiThinking: Boolean,
    aiResponse: String?,
    aiRoutes: List<String>,
    onNavigate: (String) -> Unit,
    onTransferToAi: () -> Unit,
    categories: List<ToolCategory>,
    offlineState: OfflineState,
    isAiChatEnabled: Boolean = true,
    onToolLongClick: (ToolItem) -> Unit = {},
    modifier: Modifier = Modifier,
    customActions: List<com.frerox.toolz.data.dashboard.CustomActionEntity> = emptyList(),
    onActionClick: (com.frerox.toolz.data.dashboard.CustomActionEntity) -> Unit = {},
    executingActionIds: Set<String> = emptySet(),
) {
    val performanceMode = LocalPerformanceMode.current
    val context = LocalContext.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val allTools = remember(categories) { categories.flatMap { it.items } }
    val localHits = remember(query, allTools) {
        if (query.isBlank()) emptyList()
        else allTools.filter {
            context.getString(it.titleRes).contains(query, ignoreCase = true) ||
                    context.getString(it.descriptionRes).contains(query, ignoreCase = true)
        }.take(5)
    }
    val actionHits = remember(query, customActions, allTools) {
        if (query.isBlank()) emptyList()
        else customActions.filter { action ->
            val toolTitle = allTools.firstOrNull { tool ->
                tool.route == action.toolRoute ||
                    action.toolRoute.startsWith(tool.route.substringBefore('?') + "?")
            }?.let { context.getString(it.titleRes) } ?: ""
            action.title.contains(query, ignoreCase = true) ||
                action.subtitle?.contains(query, ignoreCase = true) == true ||
                toolTitle.contains(query, ignoreCase = true)
        }.take(3)
    }

    val isUrl = remember(query) {
        query.trim().let {
            it.startsWith("http://") || it.startsWith("https://") ||
                    (it.contains(".") && !it.contains(" ") && it.length > 3 &&
                            it.substringAfterLast(".").all { c -> c.isLetter() })
        }
    }

    val isAiActive = isAiSearching || isAiThinking || aiResponse != null || aiRoutes.isNotEmpty()
    val busy = isAiSearching || isAiThinking

    val suggestionKind = when {
        aiResponse != null -> SearchSuggestionKind.Response
        aiRoutes.isNotEmpty() -> SearchSuggestionKind.AiRoutes
        isUrl -> SearchSuggestionKind.Url
        localHits.isNotEmpty() || actionHits.isNotEmpty() -> SearchSuggestionKind.Local
        else -> SearchSuggestionKind.None
    }

    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val cs = MaterialTheme.colorScheme
    val surfaceColor by animateColorAsState(
        targetValue = lerp(
            cs.surfaceContainerHigh,
            cs.primary,
            if (focused || busy) 0.09f else 0.02f,
        ).copy(alpha = 0.96f),
        animationSpec = tween(durationMillis = if (performanceMode) 0 else 350, easing = FastOutSlowInEasing),
        label = "smartSearchSurface",
    )
    val leadingTint by animateColorAsState(
        targetValue = if (isAiActive) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.4f),
        animationSpec = DashMotion.effects(),
        label = "smartSearchLeadTint",
    )

    Column(modifier = modifier) {
        Box(modifier = Modifier.fillMaxWidth()) {
            ExpressiveSearchField(
                query = query,
                onQueryChange = onQueryChange,
                interactionSource = interactionSource,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(DashShape.Pill)
                    .background(surfaceColor)
                    .expressivePillBorder(
                        shape = DashShape.Pill,
                        accentColors = listOf(
                            cs.primary,
                            cs.secondary,
                            cs.tertiary,
                            lerp(cs.primary, cs.tertiary, 0.5f),
                        ),
                        isActive = focused || busy,
                        isPaused = false,
                        performanceMode = performanceMode,
                        activeWidth = 2.6.dp,
                        idleWidth = 1.2.dp,
                    ),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    errorContainerColor = Color.Transparent,
                ),
                onSearch = {
                    if (isUrl) {
                        val trimmedQuery = query.trim()
                        val url = if (trimmedQuery.startsWith("http", ignoreCase = true)) {
                            trimmedQuery
                        } else {
                            "https://$trimmedQuery"
                        }
                        onNavigate(Screen.Browser.createRoute(url))
                    }
                },
                placeholder = {
                    Text(
                        text = if (offlineState == OfflineState.OFFLINE || !isAiChatEnabled) stringResource(R.string.st_DashboardScreen_a1b2)
                        else stringResource(R.string.st_DashboardScreen_c3d4),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        fontWeight = FontWeight.Medium,
                    )
                },
                leadingIcon = {
                    Crossfade(targetState = busy, label = "searchLead") { isBusy ->
                        if (isBusy) {
                            ExpressiveCircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = Color.Transparent,
                            )
                        } else {
                            Icon(
                                Icons.Rounded.Search, null,
                                tint = leadingTint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                },
                trailingIcon = {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        PopVisibility(visible = query.isNotEmpty()) {
                            ExpressiveIconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.cd_Whisper_ClearSearch), modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            )
        }

        // Suggestions: exactly one kind at a time (priority in
        // suggestionKind above), in-flow below the field.
        AnimatedVisibility(
            visible = suggestionKind != SearchSuggestionKind.None,
            enter = expandVertically(DashMotion.spatial()) + fadeIn(tween(220)),
            exit = shrinkVertically(DashMotion.spatial()) + fadeOut(tween(160)),
        ) {
            when (suggestionKind) {
                SearchSuggestionKind.Response -> {
                    aiResponse?.let { response ->
                        AiSearchResponseDropdown(
                            response = response,
                            isThinking = isAiThinking,
                            onTransfer = onTransferToAi,
                            onNavigate = onNavigate
                        )
                    }
                }
                SearchSuggestionKind.AiRoutes -> {
                    val aiTools = remember(aiRoutes, allTools) {
                        aiRoutes.mapNotNull { r -> allTools.find { it.route == r } }
                    }
                    SearchDropdown(tools = aiTools, onNavigate = onNavigate, isAi = true, onLongClick = onToolLongClick)
                }
                SearchSuggestionKind.Url -> {
                    UrlSuggestionRow(query = query, onNavigate = onNavigate)
                }
                SearchSuggestionKind.Local -> {
                    SearchDropdown(
                        tools = localHits,
                        onNavigate = onNavigate,
                        onLongClick = onToolLongClick,
                        actions = actionHits,
                        executingActionIds = executingActionIds,
                        onActionClick = { action ->
                            if (!executingActionIds.contains(action.id)) {
                                focusManager.clearFocus()
                                onActionClick(action)
                                onQueryChange("")
                            }
                        },
                    )
                }
                SearchSuggestionKind.None -> {}
            }
        }
    }
}

/** Shared dropdown surface: glass-aware, same radius + border logic everywhere. */
@Composable
private fun DropdownSurface(
    modifier: Modifier = Modifier,
    borderAlpha: Float,
    onClick: (() -> Unit)? = null,
    tint: Color? = null,
    content: @Composable () -> Unit,
) {
    val glass = LocalLiquidGlassEnabled.current
    val base = Modifier.fillMaxWidth().padding(top = DashSpace.S)
    val mod = (if (glass) base.liquidGlassEffect(shape = DashShape.Card) else base).then(modifier)
    val color = when {
        glass -> Color.Transparent
        tint != null -> tint
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val border = BorderStroke(
        1.dp,
        MaterialTheme.colorScheme.primary.copy(alpha = if (glass) 0.35f else borderAlpha)
    )
    if (onClick != null) {
        ExpressiveSurface(modifier = mod, shape = DashShape.Card, color = color, border = border, onClick = onClick, content = content)
    } else {
        ExpressiveSurface(
            modifier = mod, shape = DashShape.Card, color = color,
            tonalElevation = if (glass) 0.dp else 4.dp, border = border, content = content
        )
    }
}

@Composable
private fun UrlSuggestionRow(query: String, onNavigate: (String) -> Unit) {
    val vibrationManager = LocalVibrationManager.current
    val trimmedQuery = query.trim()
    val url = if (trimmedQuery.startsWith("http", ignoreCase = true)) trimmedQuery else "https://$trimmedQuery"
    val glass = LocalLiquidGlassEnabled.current

    DropdownSurface(
        borderAlpha = 0.2f,
        tint = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
        onClick = {
            vibrationManager?.vibrateClick()
            onNavigate(Screen.Browser.createRoute(url))
        }
    ) {
        Row(
            modifier = Modifier.padding(DashSpace.L),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DashSpace.M)
        ) {
            ExpressiveSurface(
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                color = if (glass) Color.White.copy(alpha = 0.12f)
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Language, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.st_DashboardScreen_e5f6),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(url, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ArrowOutward, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun AiSearchResponseDropdown(
    response: String,
    isThinking: Boolean,
    onTransfer: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val vibrationManager = LocalVibrationManager.current

    // Typewriter: only types the newly-streamed suffix; resets on a new answer.
    // Step size grows with the gap so a long answer arriving at once does not
    // replay hundreds of 8 ms frames (and take()-copying the prefix each time).
    var displayedText by remember { mutableStateOf("") }
    LaunchedEffect(response) {
        val start = displayedText.length
        if (response.length > start && response.startsWith(displayedText)) {
            val step = maxOf(1, (response.length - start) / 24)
            var i = start
            while (i < response.length) {
                i = minOf(response.length, i + step)
                displayedText = response.take(i)
                delay(8)
            }
        } else {
            displayedText = response
        }
    }

    DropdownSurface(borderAlpha = 0.2f) {
        Column(modifier = Modifier.padding(DashSpace.L)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(bottom = DashSpace.S)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DashSpace.S)
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome, null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        stringResource(R.string.st_DashboardScreen_g7h8),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.sp,
                    )
                }
                PopVisibility(visible = !isThinking) {
                    ExpressiveIconButton(onClick = onTransfer, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.st_Dashboard_ContinueInAi),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            val linkColor = MaterialTheme.colorScheme.primary
            val segments = remember(displayedText, linkColor) { parseMarkdownToSegments(displayedText, linkColor) }
            Column(verticalArrangement = Arrangement.spacedBy(DashSpace.Xs)) {
                segments.forEach { seg ->
                    MarkdownSegment(
                        seg = seg,
                        baseFontSize = 14.sp,
                        onLinkClick = { url -> onNavigate(Screen.Browser.createRoute(url)) }
                    )
                }
            }

            if (isThinking) ExpressiveTypingDots(color = MaterialTheme.colorScheme.primary)

            Spacer(Modifier.height(DashSpace.M))

            ToolzExpressiveButton(
                onClick = {
                    vibrationManager?.vibrateClick()
                    onTransfer()
                },
                // Transferring mid-stream saved a partial answer as final.
                enabled = !isThinking,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = DashShape.Tile,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text(
                    stringResource(R.string.st_DashboardScreen_i9j0),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(DashSpace.S))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun SearchDropdown(
    tools: List<ToolItem>,
    onNavigate: (String) -> Unit,
    isAi: Boolean = false,
    onLongClick: (ToolItem) -> Unit = {},
    actions: List<com.frerox.toolz.data.dashboard.CustomActionEntity> = emptyList(),
    onActionClick: (com.frerox.toolz.data.dashboard.CustomActionEntity) -> Unit = {},
    executingActionIds: Set<String> = emptySet(),
) {
    DropdownSurface(borderAlpha = if (isAi) 0.2f else 0.18f) {
        Column(modifier = Modifier.padding(vertical = DashSpace.S)) {
            if (isAi) {
                Row(
                    modifier = Modifier.padding(horizontal = DashSpace.L, vertical = DashSpace.S),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DashSpace.S),
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome, null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        stringResource(R.string.st_DashboardScreen_k1l2),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.sp,
                    )
                }
            }
            tools.forEachIndexed { i, tool ->
                SearchRow(
                    tool = tool,
                    onClick = { onNavigate(tool.route) },
                    onLongClick = { onLongClick(tool) },
                )
                if (i < tools.lastIndex || actions.isNotEmpty()) ExpressiveDivider(
                    modifier = Modifier.padding(horizontal = DashSpace.L),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.1f),
                )
            }
            actions.forEachIndexed { i, action ->
                ActionSearchRow(
                    action = action,
                    onClick = { onActionClick(action) },
                    isExecuting = executingActionIds.contains(action.id),
                )
                if (i < actions.lastIndex) ExpressiveDivider(
                    modifier = Modifier.padding(horizontal = DashSpace.L),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.1f),
                )
            }
        }
    }
}

@Composable
private fun ActionSearchRow(
    action: com.frerox.toolz.data.dashboard.CustomActionEntity,
    onClick: () -> Unit,
    isExecuting: Boolean = false,
) {
    val vibrationManager = LocalVibrationManager.current
    val accent = resolvedAccent(action.colorHex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .bouncyClick(enabled = !isExecuting, haptic = false) { vibrationManager?.vibrateTick(); onClick() }
            .padding(horizontal = DashSpace.L, vertical = DashSpace.M),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolIconWell(
            icon = com.frerox.toolz.data.dashboard.DashboardIconCatalog.resolve(
                action.iconName, Icons.Rounded.Bolt,
            ),
            wellSize = 40.dp,
            tint = accent,
        )
        Spacer(Modifier.width(DashSpace.M))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                action.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                action.subtitle?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.st_Dashboard_TapToRun),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (isExecuting) {
            ToolzWavyCircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
        } else {
            Icon(
                Icons.Rounded.PlayArrow, null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
            )
        }
    }
}

@Composable
private fun SearchRow(
    tool: ToolItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val vibrationManager = LocalVibrationManager.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // One merged TalkBack node: title + description + click action.
            .semantics(mergeDescendants = true) {}
            .bouncyClick(
                haptic = false,
                onLongClick = onLongClick?.let { longClick ->
                    { vibrationManager?.vibrateLongClick(); longClick() }
                },
            ) { vibrationManager?.vibrateTick(); onClick() }
            .padding(horizontal = DashSpace.L, vertical = DashSpace.M),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(tool.icon, null, tint = tool.color, modifier = Modifier.size(toolIconSizeForWell(40.dp)))
        }
        Spacer(Modifier.width(DashSpace.M))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(tool.titleRes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(tool.descriptionRes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (isRouteSandboxed(tool.route)) {
            SpoofSandboxStar()
            Spacer(Modifier.width(DashSpace.S))
        }
        Icon(
            Icons.Rounded.ArrowOutward, null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// GREETING HEADER
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Brief privileged-access warning for Default dashboard mode, which has no
 * status hero. Same candidate and copy as the Grid status hero; tap opens
 * Privileged Access setup. Renders nothing when setup is complete.
 */
@Composable
private fun PrivilegedSetupWarningRow(
    evidenceContext: com.frerox.toolz.data.dashboard.StatusEvidenceContext,
    onOpenPrivilegedAccess: () -> Unit,
) {
    val candidate = remember(evidenceContext) {
        com.frerox.toolz.data.dashboard.DashboardStatusEngine.privilegedSetupCandidate(evidenceContext)
    }
    // Retained for the exit transition: AnimatedVisibility re-runs its
    // content with visible=false, when candidate is already null, so
    // gating the content on candidate itself would vanish it instantly
    // instead of shrinking it out.
    var lastCandidate by remember { mutableStateOf(candidate) }
    SideEffect {
        if (candidate != null) lastCandidate = candidate
    }
    val shownCandidate = candidate ?: lastCandidate
    val cs = MaterialTheme.colorScheme
    val vibrationManager = LocalVibrationManager.current
    AnimatedVisibility(
        visible = candidate != null,
        enter = DashMotion.expandIn,
        exit = DashMotion.shrinkOut,
    ) {
        shownCandidate?.let { shown ->
            ExpressiveSurface(
                onClick = {
                    vibrationManager?.vibrateTick()
                    onOpenPrivilegedAccess()
                },
                shape = DashShape.Tile,
                color = cs.tertiaryContainer,
                contentColor = cs.onTertiaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = DashSpace.L),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = DashSpace.L, vertical = DashSpace.M),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(DashSpace.M))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = resolveStatusText(shown.eyebrow),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = resolveStatusText(shown.headline),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = stringResource(R.string.st_Privileged_Action_Setup),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
fun DashboardHeader(
    userName: String,
    offlineState: OfflineState,
    onToggleOffline: (Boolean) -> Unit,
    onTogglePerformance: (Boolean) -> Unit,
    onCustomize: (() -> Unit)? = null,
    newsUnread: Int = 0,
    onNewsClick: (() -> Unit)? = null
) {
    val performanceMode = LocalPerformanceMode.current
    val vibrationManager = LocalVibrationManager.current
    val cs = MaterialTheme.colorScheme
    val isOffline = offlineState == OfflineState.OFFLINE

    // Not remembered: recomputed on recomposition so the greeting rolls
    // over at midnight instead of keeping the first-seen hour all session.
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val greeting = when (hour) {
        in 0..5   -> stringResource(R.string.st_DashboardScreen_m3n4)
        in 6..11  -> stringResource(R.string.st_DashboardScreen_o5p6)
        in 12..16 -> stringResource(R.string.st_DashboardScreen_q7r8)
        else      -> stringResource(R.string.st_DashboardScreen_s9t0)
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = DashSpace.L),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = DashSpace.M)) {
            Text(
                text = greeting,
                style = MaterialTheme.typography.labelLarge,
                color = cs.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (userName.isBlank()) stringResource(R.string.st_Settings_Profile_NameFallback) else userName,
                style = MaterialTheme.typography.headlineLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // One grouped capsule instead of three loose circles.
        ExpressiveSurface(
            shape = CircleShape,
            color = cs.surfaceContainerHigh.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.1f)),
        ) {
            Row(
                modifier = Modifier.padding(DashSpace.Xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DashSpace.Xs)
            ) {
                HeaderChip(
                    icon = if (isOffline) Icons.Rounded.CloudOff else Icons.Rounded.Cloud,
                    description = stringResource(R.string.st_Onboarding_OfflineMode_Title),
                    active = isOffline,
                    onClick = {
                        vibrationManager?.vibrateTick()
                        onToggleOffline(!isOffline)
                    },
                )
                HeaderChip(
                    icon = if (performanceMode) Icons.Rounded.Bolt else Icons.Rounded.AutoAwesome,
                    description = stringResource(R.string.st_SettingsScreen_k7l8),
                    active = performanceMode,
                    onClick = {
                        vibrationManager?.vibrateTick()
                        onTogglePerformance(!performanceMode)
                    },
                )
                if (onNewsClick != null) {
                    val label = if (newsUnread > 0) stringResource(R.string.st_News_settings_history_with_new, newsUnread)
                    else stringResource(R.string.st_News_title)
                    HeaderChip(
                        icon = Icons.Rounded.Newspaper,
                        description = label,
                        active = newsUnread > 0,
                        badge = newsUnread > 0,
                        onClick = {
                            vibrationManager?.vibrateTick()
                            onNewsClick()
                        },
                    )
                }
                if (onCustomize != null) {
                    HeaderChip(
                        icon = Icons.Rounded.Tune,
                        description = stringResource(R.string.st_Dashboard_CustomizeDashboard),
                        active = false,
                        onClick = {
                            vibrationManager?.vibrateTick()
                            onCustomize()
                        },
                    )
                }
            }
        }
    }
}

/** Capsule-internal toggle: transparent when idle, tonal when active; animated, with press feedback. */
@Composable
private fun HeaderChip(
    icon: ImageVector,
    description: String,
    active: Boolean,
    onClick: () -> Unit,
    badge: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (active) cs.primaryContainer else Color.Transparent,
        DashMotion.effects(), label = "chipBg"
    )
    val tint by animateColorAsState(
        if (active) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.55f),
        DashMotion.effects(), label = "chipTint"
    )
    ExpressiveSurface(onClick = onClick, shape = CircleShape, color = container) {
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Crossfade(targetState = icon, animationSpec = DashMotion.effects(180), label = "chipIcon") { ic ->
                Icon(ic, contentDescription = description, tint = tint, modifier = Modifier.size(20.dp))
            }
            PopVisibility(
                visible = badge,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = DashSpace.S, end = DashSpace.S),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(cs.error))
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// STATS ROW
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun StatsRow(
    stats: DashboardStats,
    onNavigate: (String) -> Unit,
    isEditMode: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val isLow = !stats.isBatteryCharging && stats.batteryLevel in 1..15
    val battAccent = when {
        isLow -> cs.error
        stats.isBatteryCharging -> cs.primary
        else -> cs.secondary
    }
    val battSub = when {
        stats.isBatteryCharging -> stringResource(R.string.st_DashboardScreen_a7b8)
        else -> stringResource(R.string.st_DashboardScreen_c9d0)
    }
    // DashboardStats starts at all-zero sentinels and battery capacity can
    // be unsupported (level stuck at 0): collapse an absent stat instead
    // of showing a fake "0%" / "0 GB". Storage counts as loaded when any
    // of its fields is non-zero (older callers may not set the total).
    val hasBattery = stats.batteryLevel in 1..100
    val hasStorage = stats.storageTotalGb > 0 ||
        stats.storageAvailableGb > 0 || stats.storageUsedPercentage > 0f
    if (!hasBattery && !hasStorage) return
    val storageValue = if (stats.storageAvailableGb % 1.0 == 0.0) {
        stringResource(R.string.st_Dashboard_StorageGbInt, stats.storageAvailableGb.toInt())
    } else {
        stringResource(R.string.st_Dashboard_StorageGbDecimal, stats.storageAvailableGb)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = DashSpace.S),
        horizontalArrangement = Arrangement.spacedBy(DashSpace.M),
    ) {
        if (hasBattery) {
            ExpressiveStatCard(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.st_DashboardScreen_u1v2),
                value = stringResource(R.string.st_Dashboard_PercentValue, stats.batteryLevel),
                sub = battSub,
                icon = if (stats.isBatteryCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                accentColor = battAccent,
                containerTint = if (isLow) cs.errorContainer else if (stats.isBatteryCharging) cs.primaryContainer else null,
                progress = stats.batteryLevel / 100f,
                isEditMode = isEditMode,
                onClick = { onNavigate(Screen.BatteryInfo.route) },
            )
        }
        if (hasStorage) {
            ExpressiveStatCard(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.st_DashboardScreen_w3x4),
                value = storageValue,
                sub = stringResource(R.string.st_DashboardScreen_y5z6),
                icon = Icons.Rounded.Storage,
                accentColor = cs.tertiary,
                containerTint = null,
                progress = (1f - stats.storageUsedPercentage).coerceIn(0f, 1f),
                isEditMode = isEditMode,
                onClick = { onNavigate(Screen.DeviceInfo.route) },
            )
        }
    }
}

@Composable
private fun ExpressiveStatCard(
    modifier: Modifier,
    label: String,
    value: String,
    sub: String,
    icon: ImageVector,
    accentColor: Color,
    containerTint: Color?,
    progress: Float,
    isEditMode: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val perf = LocalPerformanceMode.current
    val glass = LocalLiquidGlassEnabled.current
    val vibrationManager = LocalVibrationManager.current

    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (perf) snap() else spring(Spring.DampingRatioNoBouncy, Spring.StiffnessLow),
        label = "statFill",
    )

    val cardContent: @Composable ColumnScope.() -> Unit = {
        Box(modifier = Modifier.fillMaxSize()) {
            // Living full-height horizontal gauge fill
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress)
                    .background(accentColor.copy(alpha = 0.09f)),
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = DashSpace.L, vertical = DashSpace.M),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = label.uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                        color = cs.onSurface,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.width(DashSpace.S))

                ExpressiveSurface(
                    modifier = Modifier.size(44.dp),
                    shape = SquircleShape,
                    color = accentColor.copy(alpha = 0.13f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    val solidContainer = containerTint?.copy(alpha = 0.45f) ?: cs.surfaceContainerLow.copy(alpha = 0.82f)
    if (glass) {
        com.frerox.toolz.ui.liquidglass.GlassCard(
            modifier = modifier
                .height(104.dp)
                .then(
                    if (!isEditMode) Modifier.bouncyClick {
                        vibrationManager?.vibrateClick()
                        onClick()
                    } else Modifier
                ),
            shape = DashShape.Card,
            tint = containerTint?.copy(alpha = 0.24f) ?: Color.Unspecified,
            content = cardContent,
        )
    } else {
        ExpressiveCard(
            onClick = {
                if (!isEditMode) {
                    vibrationManager?.vibrateClick()
                    onClick()
                }
            },
            modifier = modifier.height(104.dp),
            shape = DashShape.Card,
            containerColor = solidContainer,
            elevation = 0.dp,
            content = cardContent,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// RECENT TOOLS
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun RecentSection(
    recentTools: List<String>,
    categories: List<ToolCategory>,
    onNavigate: (String) -> Unit,
    rows: Int = 1,
    showHeader: Boolean = true,
    showToolLabels: Boolean = false,
    onLongClick: ((ToolItem) -> Unit)? = null,
) {
    val all = remember(categories) { categories.flatMap { it.items } }
    val maxItems = (rows * 4).coerceIn(4, 16)
    val tools = remember(recentTools, all, maxItems) {
        // Resolve first, then take: stale routes (removed/filtered tools)
        // must not eat slots that live recent tools could fill.
        recentTools.mapNotNull { route -> all.find { it.route == route } }.take(maxItems)
    }
    if (tools.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = DashMotion.settled()),
    ) {
        if (showHeader) {
            SectionHeader(stringResource(R.string.st_DashboardScreen_e1f2))
        }
        androidx.compose.animation.AnimatedContent(
            targetState = tools,
            transitionSpec = {
                (fadeIn(tween(240)) + scaleIn(initialScale = 0.96f, animationSpec = DashMotion.spatial()))
                    .togetherWith(fadeOut(tween(160)))
                    .using(SizeTransform(clip = false))
            },
            label = "recentToolsMotion",
        ) { animatedTools ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DashSpace.M),
            ) {
                animatedTools.chunked(4).forEach { rowTools ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DashSpace.M),
                    ) {
                        rowTools.forEach { tool ->
                            key(tool.route) {
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    RecentCard(
                                        tool = tool,
                                        onNavigate = onNavigate,
                                        showToolLabels = showToolLabels,
                                        onLongClick = onLongClick?.let { longClick -> { longClick(tool) } },
                                    )
                                }
                            }
                        }
                        repeat(4 - rowTools.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentCard(
    tool: ToolItem,
    onNavigate: (String) -> Unit,
    showToolLabels: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val vibrationManager = LocalVibrationManager.current
    val title = stringResource(tool.titleRes)
    // Same tile as the compact grid tiles: neutral surface, a bare
    // full-colour glyph sized from the tile width. Label shows only
    // when tool labels are enabled.
    com.frerox.toolz.ui.components.ExpressiveCard(
        onClick = { vibrationManager?.vibrateClick(); onNavigate(tool.route) },
        onLongClick = onLongClick?.let { longClick ->
            { vibrationManager?.vibrateLongClick(); longClick() }
        },
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            // Icon-only tiles (labels off) need one merged, labelled node:
            // the icon description alone leaves the click target anonymous.
            .semantics(mergeDescendants = true) {
                if (!showToolLabels) contentDescription = title
            },
        shape = DashShape.Card,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        compactGlass = true,
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val wellSize = minOf(
              minOf(maxWidth, maxHeight) * if (showToolLabels) TOOL_COMPACT_LABELLED_WELL_FRACTION else TOOL_COMPACT_WELL_FRACTION,
              ToolIconWellMaxSize,
          )
          Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = DashSpace.S, vertical = DashSpace.Xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            ToolIconWell(
                icon = tool.icon,
                wellSize = wellSize,
                tint = tool.color,
                contentDescription = if (showToolLabels) null else title,
            )
            if (showToolLabels) {
                Spacer(Modifier.height(6.dp))
                // Same compact-label policy as grid tiles: marquee with
                // fading edges when long (AutoMarqueeText falls back to
                // ellipsis in performance mode).
                AutoMarqueeText(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    marqueeThreshold = 10,
                    fadingEdge = 8.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
          }
        }
        if (isRouteSandboxed(tool.route)) {
            SpoofSandboxStar(Modifier.align(Alignment.TopEnd).padding(4.dp))
        }
      }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// PINNED TOOLS
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun PinnedSection(
    pinnedTools: Set<String>,
    categories: List<ToolCategory>,
    onTogglePin: (String) -> Unit,
    onNavigate: (String) -> Unit,
) {
    val all = remember(categories) { categories.flatMap { it.items } }
    val tools = remember(pinnedTools, all) {
        pinnedTools.mapNotNull { route -> all.find { it.route == route } }
    }
    // No header over an empty row when every pinned route is stale/filtered.
    if (tools.isEmpty()) return
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(stringResource(R.string.st_DashboardScreen_g3h4))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(DashSpace.M),
            contentPadding = PaddingValues(horizontal = DashSpace.Xs),
        ) {
            items(tools, key = { it.route }) { tool ->
                PinnedItem(tool, onTogglePin, onNavigate)
            }
        }
    }
}

@Composable
private fun PinnedItem(
    tool: ToolItem,
    onTogglePin: (String) -> Unit,
    onNavigate: (String) -> Unit,
) {
    val vibrationManager = LocalVibrationManager.current
    ExpressiveCard(
        onClick = { vibrationManager?.vibrateClick(); onNavigate(tool.route) },
        onLongClick = { vibrationManager?.vibrateLongClick(); onTogglePin(tool.route) },
        modifier = Modifier.size(width = 144.dp, height = 104.dp),
        shape = DashShape.Card,
        containerColor = tool.color.copy(alpha = 0.1f),
        border = null,
        elevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(DashSpace.M),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolIconWell(
                    icon = tool.icon,
                    wellSize = 40.dp,
                    tint = tool.color,
                )
                if (isRouteSandboxed(tool.route)) {
                    SpoofSandboxStar()
                }
                Icon(
                    Icons.Rounded.PushPin, null,
                    modifier = Modifier.size(12.dp),
                    tint = tool.color.copy(alpha = 0.5f)
                )
            }
            Text(
                stringResource(tool.titleRes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// NOTES SECTION
// ─────────────────────────────────────────────────────────────────────────────

// Uniform YOUR NOTES card sizing: every card is the largest variant so audio,
// image and plain notes all fit identically. Same radius as every other card.
private val NoteCardWidth = 280.dp
private val NoteCardHeight = 248.dp
private val NoteCardShape = DashShape.Card

// Max blur applied to fully-unfocused carousel cards (0 ↔ 18px while swiping).
private const val NoteFocusMaxBlur = 18f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotesCarouselRow(
    notes: List<Note>,
    onNavigate: (String) -> Unit,
    musicViewModel: MusicPlayerViewModel,
    pdfViewModel: PdfViewModel,
) {
    val performanceMode = LocalPerformanceMode.current
    val carouselState = rememberCarouselState { notes.size }
    HorizontalMultiBrowseCarousel(
        state              = carouselState,
        preferredItemWidth = NoteCardWidth,
        itemSpacing        = DashSpace.M,
        contentPadding     = PaddingValues(horizontal = DashSpace.Xs),
        modifier           = Modifier.fillMaxWidth().height(NoteCardHeight),
    ) { index ->
        // maskClip + focus blur are both driven by the carousel's own scroll
        // position (carouselItemDrawInfo), read inside graphicsLayer so it
        // updates at draw time without recomposing on every scroll frame.
        val itemInfo = carouselItemDrawInfo
        Box(
            Modifier
                .fillMaxSize()
                .maskClip(NoteCardShape)
                .graphicsLayer {
                    val focusFraction = if (itemInfo.maxSize > itemInfo.minSize) {
                        ((itemInfo.size - itemInfo.minSize) /
                                (itemInfo.maxSize - itemInfo.minSize)).coerceIn(0f, 1f)
                    } else 1f
                    val blurPx = (NoteFocusMaxBlur * (1f - focusFraction)).coerceIn(0f, NoteFocusMaxBlur)
                    renderEffect =
                        if (!performanceMode && blurPx > 0.1f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            android.graphics.RenderEffect
                                .createBlurEffect(blurPx, blurPx, android.graphics.Shader.TileMode.CLAMP)
                                .asComposeRenderEffect()
                        } else null
                }
        ) {
            QuickNoteCard(notes[index], onNavigate, musicViewModel, pdfViewModel)
        }
    }
}

@Composable
fun NotesSection(
    notes: List<Note>,
    onNavigate: (String) -> Unit,
    musicViewModel: MusicPlayerViewModel,
    pdfViewModel: PdfViewModel
) {
    val vibrationManager = LocalVibrationManager.current
    // Header badge must describe what the carousel actually shows.
    val displayedNotes = notes.take(12)
    // Hide-when-empty: no notes, no section (header included, zero height).
    if (displayedNotes.isEmpty()) return
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = DashSpace.S)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = DashSpace.Section, bottom = DashSpace.M),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            DashboardSectionHeader(
                title = stringResource(R.string.st_DashboardScreen_k7l8),
                count = displayedNotes.size,
                modifier = Modifier.weight(1f),
            )
            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                onClick = {
                    vibrationManager?.vibrateClick()
                    onNavigate(Screen.Notepad.route)
                },
            ) {
                Text(
                    text = stringResource(R.string.st_Dashboard_OpenNotepad),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        NotesCarouselRow(displayedNotes, onNavigate, musicViewModel, pdfViewModel)
    }
}

@Composable
private fun QuickNoteCard(
    note: Note,
    onNavigate: (String) -> Unit,
    musicViewModel: MusicPlayerViewModel,
    pdfViewModel: PdfViewModel
) {
    val vibrationManager = LocalVibrationManager.current
    val noteColor = Color(note.color)
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val cardAlpha = if (isDark) 0.22f else 0.1f

    val datePattern = stringResource(R.string.st_Dashboard_NoteDatePattern)
    val dateFormatter = remember(datePattern) { SimpleDateFormat(datePattern, Locale.getDefault()) }

    val hasImage = note.attachedImageUri != null
    val hasAudio = note.attachedAudioUri != null
    val hasPdf = note.attachedPdfUri != null

    fun openNote() {
        vibrationManager?.vibrateClick()
        onNavigate("${Screen.Notepad.route}?initialNoteId=${note.id}")
    }

    // Plain container: tap zones are explicit siblings below, so attachment
    // pills can never trigger navigation.
    ExpressiveSurface(
        modifier = Modifier.fillMaxSize(),
        shape = NoteCardShape,
        color = noteColor.copy(alpha = cardAlpha),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, noteColor.copy(alpha = 0.18f)),
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(DashSpace.L)) {
            // Main zone: opens the note.
            Box(Modifier.weight(1f).bouncyClick(onClick = ::openNote)) {
                Column(verticalArrangement = Arrangement.spacedBy(DashSpace.S)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            note.title.ifBlank { stringResource(R.string.st_Dashboard_NotepadUntitled) },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                            letterSpacing = (-0.5).sp,
                        )
                        if (note.isPinned) {
                            Icon(Icons.Rounded.PushPin, stringResource(R.string.st_Shortcut_Pinned), modifier = Modifier.size(14.dp), tint = noteColor)
                        }
                    }
                    if (hasImage) {
                        AsyncImage(
                            model = note.attachedImageUri,
                            contentDescription = stringResource(R.string.st_NotepadScreen_cdnimg65),
                            modifier = Modifier.fillMaxWidth().height(84.dp).clip(DashShape.Tile),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    val previewColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    val previewStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = noteFontFamily(note.fontStyle),
                        fontWeight = if (note.isBold) FontWeight.Bold else FontWeight.Medium,
                        fontStyle = if (note.isItalic) FontStyle.Italic else FontStyle.Normal,
                        lineHeight = 18.sp,
                        letterSpacing = 0.1.sp,
                    )
                    when {
                        note.content.isBlank() -> Text(
                            stringResource(R.string.st_Dashboard_NotepadNoText),
                            style = previewStyle,
                            color = previewColor,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        containsMarkdown(note.content) -> Box(
                            Modifier
                                .weight(1f, fill = false)
                                .clipToBounds()
                                .fadingEdges(bottom = 8.dp)
                        ) {
                            NoteMarkdownBody(
                                content = note.content,
                                baseStyle = previewStyle,
                                baseColor = previewColor,
                                strongColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                            )
                        }
                        else -> Text(
                            note.content,
                            style = previewStyle,
                            color = previewColor,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
            }

            // Attachment pills: independent tap targets, never navigate.
            if (hasAudio || hasPdf) {
                Spacer(Modifier.height(DashSpace.S))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DashSpace.S),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasAudio) {
                        AudioAttachmentPill(
                            name = note.attachedAudioName ?: stringResource(R.string.st_Dashboard_AudioNote),
                            uri = note.attachedAudioUri!!,
                            color = noteColor,
                            musicViewModel = musicViewModel,
                            modifier = if (hasPdf) Modifier.weight(1f) else Modifier.fillMaxWidth(),
                        )
                    }
                    if (hasPdf) {
                        PdfAttachmentPill(
                            uri = note.attachedPdfUri!!,
                            title = note.title.ifBlank { stringResource(R.string.st_MainActivity_2b8a) },
                            color = noteColor,
                            onNavigate = onNavigate,
                            pdfViewModel = pdfViewModel,
                        )
                    }
                }
            }

            Spacer(Modifier.height(DashSpace.S))

            // Footer zone: opens the note.
            Box(Modifier.bouncyClick(onClick = ::openNote)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(DashSpace.Xs + 2.dp)) {
                        if (hasAudio) Icon(Icons.Rounded.Mic, stringResource(R.string.st_NotepadScreen_cdhaud66), modifier = Modifier.size(12.dp), tint = noteColor)
                        if (hasPdf) Icon(Icons.Rounded.PictureAsPdf, stringResource(R.string.st_Dashboard_HasPdf), modifier = Modifier.size(12.dp), tint = noteColor)
                        if (hasImage) Icon(Icons.Rounded.Image, stringResource(R.string.st_Dashboard_HasImage), modifier = Modifier.size(12.dp), tint = noteColor)
                    }
                    Text(
                        dateFormatter.format(Date(note.timestamp)).uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelSmall,
                        color = noteColor.copy(alpha = 0.6f),
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.7.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioAttachmentPill(
    name: String,
    uri: String,
    color: Color,
    musicViewModel: MusicPlayerViewModel,
    modifier: Modifier = Modifier,
) {
    val vibrationManager = LocalVibrationManager.current
    val musicState by musicViewModel.uiState.collectAsStateWithLifecycle()
    // Live transport position — uiState.playbackPosition only moves on
    // seek/stop. When paused the flow stops emitting so the fill freezes where
    // it stopped; it resets only when another track becomes current.
    val livePosition by musicViewModel.playbackPosition.collectAsStateWithLifecycle(initialValue = 0L)
    val isCurrent = isCurrentNoteTrack(musicState.currentTrack, uri)
    val isPlaying = isCurrent && musicState.isPlaying
    val progress = if (isCurrent && musicState.duration > 0L) {
        (livePosition.toFloat() / musicState.duration.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(progress, tween(250, easing = LinearEasing), label = "audioFill")

    // The pill itself is the progress indicator: a darker twin of the note
    // color fills it left → right behind the icon + title.
    ExpressiveSurface(
        onClick = {
            vibrationManager?.vibrateClick()
            if (isCurrent) {
                musicViewModel.togglePlayPause()
            } else {
                val track = musicState.tracks.find { it.uri == uri }
                if (track != null) musicViewModel.playTrack(track)
                else musicViewModel.playUri(uri.toUri())
                // Dashboard previews loop the single track too.
                musicViewModel.setRepeatMode(androidx.media3.common.Player.REPEAT_MODE_ONE)
            }
        },
        shape = CircleShape,
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.5.dp, color.copy(alpha = 0.25f)),
        modifier = modifier.height(40.dp).fillMaxWidth()
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
            if (animatedProgress > 0.005f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress)
                        .clip(CircleShape)
                        .background(color.copy(alpha = 0.32f))
                )
            }
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = DashSpace.M, vertical = DashSpace.S),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DashSpace.S)
            ) {
                Crossfade(targetState = isPlaying, animationSpec = tween(150), label = "audioIcon") { playing ->
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        stringResource(if (playing) R.string.st_MusicPlayerScreen_pause68 else R.string.st_MusicPlayerScreen_play69),
                        tint = color, modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Black,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
    }
}

@Composable
private fun PdfAttachmentPill(
    uri: String,
    title: String,
    color: Color,
    onNavigate: (String) -> Unit,
    pdfViewModel: PdfViewModel
) {
    val vibrationManager = LocalVibrationManager.current
    ExpressiveSurface(
        onClick = {
            vibrationManager?.vibrateClick()
            pdfViewModel.openPdf(uri.toUri(), title)
            onNavigate(Screen.PdfReader.route)
        },
        shape = CircleShape,
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.5.dp, color.copy(alpha = 0.25f)),
        modifier = Modifier.height(40.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = DashSpace.L),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DashSpace.S)
        ) {
            Icon(Icons.Rounded.PictureAsPdf, null, tint = color, modifier = Modifier.size(20.dp))
            Text(
                text = stringResource(R.string.st_DashboardScreen_m9n0),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Black,
                color = color
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ALL TOOLS HEADER
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun AllToolsHeader(
    totalTools: Int,
    currentView: String,
    onViewToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = DashSpace.Xxl, bottom = DashSpace.L),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                stringResource(R.string.st_DashboardScreen_o1p2),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp
            )
            Text(
                pluralStringResource(R.plurals.st_Dashboard_UtilitiesCount, totalTools, totalTools),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                fontWeight = FontWeight.Bold
            )
        }
        ToolzTonalExpressiveIconButton(
            onClick = onViewToggle,
            modifier = Modifier.size(48.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
        ) {
            AnimatedContent(
                targetState = currentView == "LIST",
                transitionSpec = {
                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.8f, animationSpec = tween(150)))
                        .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 0.8f, animationSpec = tween(120)))
                },
                label = "viewIcon",
            ) { isList ->
                Icon(
                    if (isList) Icons.Rounded.GridView else Icons.Rounded.ViewList,
                    contentDescription = stringResource(if (isList) R.string.st_Dashboard_SwitchToGrid else R.string.st_Dashboard_SwitchToList),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// SECTION HEADERS  (32 above / 12 below — every section on the screen)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun SectionHeader(title: String) {
    DashboardSectionHeader(
        title = title,
        modifier = Modifier.padding(top = DashSpace.Section, bottom = DashSpace.M),
    )
}

@Composable
fun CollapsibleSectionHeader(title: String, expanded: Boolean, onToggle: () -> Unit) {
    DashboardSectionHeader(
        title = title,
        isCollapsed = !expanded,
        onToggleCollapse = onToggle,
        modifier = Modifier.padding(top = DashSpace.Section, bottom = DashSpace.M),
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// DEV-SPOOF GATE (shared by grid + list cards)
//
// Sandboxed tool → accent star + long-press quick-fix ("this data is fake")
// instead of the default long-press action. Hosts its own dialog.
// ─────────────────────────────────────────────────────────────────────────────

private class SpoofGate(val spoofed: Boolean, val openQuickFix: () -> Unit)

@Composable
private fun rememberSpoofGate(route: String, onNavigate: (String) -> Unit): SpoofGate {
    val spoofVm: SpoofQuickFixViewModel = hiltViewModel()
    val sandboxes by spoofVm.activeSandboxes.collectAsStateWithLifecycle()
    val quickFix by spoofVm.quickFixState.collectAsStateWithLifecycle()
    val devTool = remember(route) { routeToDevTool(route) }
    val spoofed = devTool != null && devTool in sandboxes
    var showSpoofFix by remember { mutableStateOf(false) }

    LaunchedEffect(spoofed) {
        // Only clear when THIS card's dialog was open. The quick-fix state
        // lives in the shared ViewModel, so every unspoofed card entering
        // composition used to wipe another card's in-flight dialog state.
        if (!spoofed && showSpoofFix) {
            showSpoofFix = false
            spoofVm.clearQuickFixState()
        }
    }
    if (showSpoofFix && devTool != null && spoofed) {
        SpoofQuickFixDialog(
            tool = devTool,
            busy = quickFix.busy,
            error = quickFix.error,
            onDismiss = {
                showSpoofFix = false
                spoofVm.clearQuickFixState()
            },
            onDisable = { spoofVm.disableSandbox(devTool) },
            onOpenDeveloperOptions = { onNavigate("developer_mode") },
        )
    }
    return SpoofGate(spoofed) {
        spoofVm.clearQuickFixState()
        showSpoofFix = true
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// TOOL GRID — 2/3-col responsive, staggered once-only entrance
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ToolGridSection(
    items: List<ToolItem>,
    onNavigate: (String) -> Unit,
    onLongClick: (ToolItem) -> Unit = {},
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cols = DashboardAdaptive.toolGridColumns(maxWidth)
        val rows = remember(items, cols) { items.chunked(cols) }
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DashSpace.M)) {
            rows.forEachIndexed { ri, row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DashSpace.M),
                ) {
                    row.forEachIndexed { ci, item ->
                        // Keyed by route: entrance/deferred state must follow
                        // the tool when the list filters or reorders, not
                        // stick to the slot (replay storms / skipped tiles).
                        key(item.route) {
                            ToolGridCard(
                                item,
                                Modifier.weight(1f).dashEntrance(ri * cols + ci),
                                onNavigate
                            ) { onLongClick(item) }
                        }
                    }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
fun ToolGridCard(
    item: ToolItem,
    modifier: Modifier = Modifier,
    onNavigate: (String) -> Unit,
    onLongClick: () -> Unit = {},
) {
    val vibrationManager = LocalVibrationManager.current
    val gate = rememberSpoofGate(item.route, onNavigate)

    ExpressiveCard(
        onClick = { vibrationManager?.vibrateClick(); onNavigate(item.route) },
        onLongClick = {
            vibrationManager?.vibrateLongClick()
            if (gate.spoofed) gate.openQuickFix() else onLongClick()
        },
        modifier = modifier.height(112.dp),
        shape = DashShape.Card,
        containerColor = item.color.copy(alpha = 0.08f),
        elevation = 0.dp,
        border = null,
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(DashSpace.L),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(item.icon, null, tint = item.color, modifier = Modifier.size(toolIconSizeForWell(40.dp)))
                }
                Text(
                    stringResource(item.titleRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (gate.spoofed) {
                SpoofSandboxStar(Modifier.align(Alignment.TopEnd).padding(DashSpace.M))
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// TOOL LIST — full-width rows
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ToolListSection(
    items: List<ToolItem>,
    onNavigate: (String) -> Unit,
    onLongClick: (ToolItem) -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DashSpace.M)) {
        items.forEachIndexed { i, item ->
            key(item.route) {
                Box(Modifier.dashEntrance(i)) { ToolListCard(item, onNavigate) { onLongClick(item) } }
            }
        }
    }
}

@Composable
fun ToolListCard(
    item: ToolItem,
    onNavigate: (String) -> Unit,
    onLongClick: () -> Unit = {},
) {
    val vibrationManager = LocalVibrationManager.current
    val gate = rememberSpoofGate(item.route, onNavigate)

    ExpressiveCard(
        onClick = { vibrationManager?.vibrateClick(); onNavigate(item.route) },
        onLongClick = {
            vibrationManager?.vibrateLongClick()
            if (gate.spoofed) gate.openQuickFix() else onLongClick()
        },
        modifier = Modifier.fillMaxWidth().height(80.dp),
        shape = DashShape.Card,
        containerColor = item.color.copy(alpha = 0.08f),
        elevation = 0.dp,
        border = null,
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = DashSpace.L),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(item.icon, null, tint = item.color, modifier = Modifier.size(toolIconSizeForWell(48.dp)))
            }
            Spacer(Modifier.width(DashSpace.L))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(item.titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(item.descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold
                )
            }
            if (gate.spoofed) {
                SpoofSandboxStar()
                Spacer(Modifier.width(DashSpace.S))
            }
            Icon(
                Icons.AutoMirrored.Rounded.ArrowForwardIos, null,
                modifier = Modifier.size(14.dp).alpha(0.26f)
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// UPDATE BANNER
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun UpdateBanner(version: String, onUpdate: () -> Unit, onDismiss: () -> Unit) {
    UpdateBannerRich(version = version, isCritical = false, downloadProgress = null, onUpdate = onUpdate, onDismiss = onDismiss)
}

@Composable
fun UpdateBannerRich(
    version: String,
    isCritical: Boolean,
    downloadProgress: Float?,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    val vibrationManager = LocalVibrationManager.current
    val cs = MaterialTheme.colorScheme
    val onColor = if (isCritical) cs.onErrorContainer else cs.onPrimaryContainer

    ExpressiveCard(
        onClick = { vibrationManager?.vibrateClick(); onUpdate() },
        modifier = Modifier.fillMaxWidth().padding(bottom = DashSpace.L),
        shape = DashShape.Card,
        containerColor = if (isCritical) cs.errorContainer.copy(alpha = 0.95f) else cs.primaryContainer.copy(alpha = 0.9f),
        elevation = 0.dp,
        border = null,
    ) {
        Column(Modifier.padding(DashSpace.L).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DashSpace.M)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(DashSpace.L),
                ) {
                    ExpressiveSurface(Modifier.size(48.dp), DashShape.Tile, color = if (isCritical) cs.error else cs.primary) {
                        Box(contentAlignment = Alignment.Center) {
                            CurrentToolzMark(modifier = Modifier.size(48.dp).clip(DashShape.Tile))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                if (isCritical) R.string.st_Update_CriticalUpdate
                                else R.string.st_Update_DashboardAvailable
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = onColor,
                        )
                        Text(
                            text = stringResource(R.string.st_Update_DashboardReady, version),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = onColor.copy(alpha = 0.9f)
                        )
                        Text(
                            text = if (downloadProgress != null) {
                                stringResource(R.string.st_Update_OverlayDownloading, downloadProgress.toInt())
                            } else {
                                stringResource(R.string.st_Update_DashboardTap)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = onColor.copy(alpha = 0.7f)
                        )
                    }
                }
                ExpressiveIconButton(
                    onClick = { vibrationManager?.vibrateClick(); onDismiss() },
                    modifier = Modifier.clip(CircleShape).background(onColor.copy(alpha = 0.08f)),
                ) {
                    Icon(Icons.Rounded.Close, null, tint = onColor, modifier = Modifier.size(20.dp))
                }
            }
            if (downloadProgress != null) {
                val animated by animateFloatAsState((downloadProgress / 100f).coerceIn(0f, 1f), label = "updateDl")
                com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(
                    progress = { animated },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// UNIVERSAL PILL
// ─────────────────────────────────────────────────────────────────────────────

/**
 * True while the pill pager is scrolling. Provided per page in the pager so
 * [PillRow]'s bouncyClick can gate its press scale/click during a swipe
 * without threading pager state through every page content.
 */
private val LocalPillPagerScrolling = staticCompositionLocalOf { false }

/**
 * Standalone-only accent/pulse/surface animations, composed solely from the
 * non-embedded branch of [UniversalPill] so the production embedded pill
 * (whose toolbar owns surface + border) never pays for an infinite pulse
 * transition or two color tweens nobody reads.
 */
@Composable
private fun rememberStandalonePillVisuals(
    targetAccent: Color,
    isActive: Boolean,
    performanceMode: Boolean,
): Triple<Color, Float, Color> {
    val primary by animateColorAsState(
        targetAccent, tween(350, easing = FastOutSlowInEasing), label = "pillAccent",
    )
    val pulseTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f, targetValue = 1.015f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseScale",
    )
    val surfaceBase = MaterialTheme.colorScheme.surface
    val pillSurface by animateColorAsState(
        targetValue = lerp(surfaceBase, primary, if (isActive) 0.09f else 0.03f).copy(alpha = 0.97f),
        animationSpec = tween(durationMillis = if (performanceMode) 0 else 350, easing = FastOutSlowInEasing),
        label = "pillSurfaceColor",
    )
    return Triple(primary, pulseScale, pillSurface)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UniversalPill(
    modifier: Modifier = Modifier,
    musicState: MusicUiState,
    musicViewModel: MusicPlayerViewModel,
    timerState: TimerState,
    timerViewModel: TimerViewModel,
    stopwatchState: StopwatchState,
    stopwatchViewModel: StopwatchViewModel,
    pomodoroState: PomodoroState,
    pomodoroViewModel: PomodoroViewModel,
    stepsState: StepState,
    stepsViewModel: StepCounterViewModel,
    recordingState: RecordingState,
    recorderViewModel: VoiceRecorderViewModel,
    catalogState: CatalogUiState,
    todoViewModel: TodoViewModel,
    caffeinateViewModel: CaffeinateViewModel,
    focusViewModel: FocusFlowViewModel,
    pillCustomActions: List<com.frerox.toolz.data.dashboard.CustomActionEntity> = emptyList(),
    onExecuteAction: (com.frerox.toolz.data.dashboard.CustomActionEntity) -> Unit = {},
    executingActionIds: Set<String> = emptySet(),
    onEditCustomAction: (com.frerox.toolz.data.dashboard.CustomActionEntity) -> Unit = {},
    featuredSuggestions: List<com.frerox.toolz.data.dashboard.FeaturedSuggestion> = emptyList(),
    batteryLevel: Int = 100,
    isBatteryCharging: Boolean = false,
    fillThePill: Boolean,
    onNavigate: (String) -> Unit,
    offlineState: OfflineState,
    settingsRepository: SettingsRepository,
    isEmbedded: Boolean = false,
    onPillVisualStateChanged: (colors: List<Color>, isActive: Boolean, isPaused: Boolean) -> Unit = { _, _, _ -> },
    // Hoisted artwork colors from ToolzFloatingToolbar (the only embedded
    // caller; it always passes non-null, standalone callers always null, so
    // the conditional extraction below is stable per instance).
    externalArtworkColors: List<Color>? = null,
) {
    val performanceMode  = LocalPerformanceMode.current
    val vibrationManager = LocalVibrationManager.current
    val todoState        by todoViewModel.uiState.collectAsStateWithLifecycle()
    val isCaffeinated    by caffeinateViewModel.isServiceRunning.collectAsStateWithLifecycle()
    val caffeinateMs     by caffeinateViewModel.elapsedTime.collectAsStateWithLifecycle()

    val focusScore by focusViewModel.productivityScore.collectAsStateWithLifecycle()
    val isFocusAuthorized by focusViewModel.isFullyAuthorized.collectAsStateWithLifecycle()

    // Dashboard owns a separate FocusFlowViewModel instance from FocusFlowScreen
    // (per-destination ViewModelStore), so its cached isFullyAuthorized goes stale
    // after the user grants permissions inside FocusFlowScreen. Re-check on every
    // resume so the Focus pill appears immediately once permissions are granted —
    // and disappears again if they are revoked.
    val pillLifecycleEvent = rememberLifecycleEvent()
    LaunchedEffect(pillLifecycleEvent) {
        if (pillLifecycleEvent == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
            focusViewModel.refreshStats()
        }
    }

    val flashlightRepository = com.frerox.toolz.MainActivity.LocalFlashlightRepository.current
    val isFlashlightOn by flashlightRepository?.isOn?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val flashlightMode by flashlightRepository?.mode?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(com.frerox.toolz.ui.screens.light.FlashlightMode.STEADY) }
    val flashlightBrightness by flashlightRepository?.brightness?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(1.0f) }

    val pillFocusEnabled by settingsRepository.pillFocusEnabled.collectAsState(initial = true)
    val pillTodoEnabled by settingsRepository.pillTodoEnabled.collectAsState(initial = true)
    val pillMusicEnabled by settingsRepository.pillMusicEnabled.collectAsState(initial = true)
    val pillTimerEnabled by settingsRepository.pillTimerEnabled.collectAsState(initial = true)
    val pillStopwatchEnabled by settingsRepository.pillStopwatchEnabled.collectAsState(initial = true)
    val pillPomodoroEnabled by settingsRepository.pillPomodoroEnabled.collectAsState(initial = true)
    val pillStepsEnabled by settingsRepository.pillStepsEnabled.collectAsState(initial = true)
    val pillRecorderEnabled by settingsRepository.pillRecorderEnabled.collectAsState(initial = true)
    val pillCaffeinateEnabled by settingsRepository.pillCaffeinateEnabled.collectAsState(initial = true)
    val pillFlashlightEnabled by settingsRepository.pillFlashlightEnabled.collectAsState(initial = true)
    val pillCatalogDownloadEnabled by settingsRepository.pillCatalogDownloadEnabled.collectAsState(initial = true)
    val pillBatteryEnabled by settingsRepository.pillBatteryEnabled.collectAsState(initial = true)
    val pillActionsEnabled by settingsRepository.pillActionsEnabled.collectAsState(initial = true)
    val pillOrder by settingsRepository.pillPageOrder.collectAsState(initial = PillPageId.DEFAULT_ORDER)

    val appTips = remember(offlineState) {
        listOfNotNull(
            if (offlineState == OfflineState.ONLINE)
                AppTip(R.string.st_Pill_Tip_Ai_Title, R.string.st_Pill_Tip_Ai_Desc, Icons.Rounded.AutoAwesome,
                    Screen.AiAssistant.route, Color(0xFF9C27B0))
            else null,
            AppTip(R.string.st_Pill_Tip_Notepad_Title, R.string.st_Pill_Tip_Notepad_Desc, Icons.Rounded.EditNote, Screen.Notepad.route, Color(0xFFFF9800)),
            AppTip(R.string.st_Pill_Tip_Converter_Title, R.string.st_Pill_Tip_Converter_Desc, Icons.Rounded.Transform, Screen.FileConverter.route, Color(0xFF2196F3)),
            AppTip(R.string.st_Pill_Tip_Focus_Title, R.string.st_Pill_Tip_Focus_Desc, Icons.Rounded.CenterFocusStrong, Screen.FocusFlow.route, Color(0xFF4CAF50)),
            AppTip(R.string.st_Pill_Tip_Todo_Title, R.string.st_Pill_Tip_Todo_Desc, Icons.AutoMirrored.Rounded.PlaylistAddCheck, Screen.Todo.route, Color(0xFF673AB7)),
            AppTip(R.string.st_Pill_Tip_Pomodoro_Title, R.string.st_Pill_Tip_Pomodoro_Desc, Icons.Rounded.AvTimer, Screen.Pomodoro.route, Color(0xFFF44336)),
            AppTip(R.string.st_Pill_Tip_Cleaner_Title, R.string.st_Pill_Tip_Cleaner_Desc, Icons.Rounded.CleaningServices, Screen.FileCleaner.route, Color(0xFF00BCD4)),
            AppTip(R.string.st_Pill_Tip_Caffeinate_Title, R.string.st_Pill_Tip_Caffeinate_Desc, Icons.Rounded.Coffee, Screen.Caffeinate.route, Color(0xFF795548)),
        )
    }

    // Bucketed/primitive keys for the pages list: exactly the decision values
    // the builder reads (presence booleans, track uri, catalog count and a
    // 5%-bucketed progress), never whole ticking state objects — a stopwatch
    // or timer tick must not rebuild the page list (and re-key the pager).
    val catalogIsDownloading = catalogState.downloadingTracks.isNotEmpty()
    val catalogDownloadCount = catalogState.downloadingTracks.size
    val catalogAvgProgress = if (catalogIsDownloading)
        catalogState.downloadingTracks.values.average().toFloat() else 0f
    val catalogProgressBucket = (catalogAvgProgress * 20f).toInt()
    val musicTrackPresent = musicState.currentTrack != null
    val musicTrackUri = musicState.currentTrack?.uri
    val timerPillVisibleNow = timerState.isPillVisible
    val stopwatchHasElapsed = stopwatchState.elapsedTime > 0L
    val pomodoroPillVisibleNow = pomodoroState.isPomodoroPillVisible
    val todoHasTasks = todoState.tasks.isNotEmpty()
    val stepsSensorPresent = stepsState.isSensorPresent
    val stepsEnabledNow = stepsState.isEnabledInSettings

    val pages = remember(
        musicState.isPlaying, musicTrackPresent, musicTrackUri,
        timerPillVisibleNow,
        stopwatchState.isRunning, stopwatchHasElapsed,
        pomodoroPillVisibleNow,
        recordingState.isRecording, recordingState.isPaused,
        todoHasTasks, isCaffeinated,
        catalogIsDownloading, catalogDownloadCount, catalogProgressBucket, fillThePill,
        isFlashlightOn, isFocusAuthorized, pillFocusEnabled, pillTodoEnabled,
        pillMusicEnabled, pillTimerEnabled, pillStopwatchEnabled, pillPomodoroEnabled,
        pillStepsEnabled, pillRecorderEnabled, pillCaffeinateEnabled, pillFlashlightEnabled,
        pillCatalogDownloadEnabled, pillBatteryEnabled, pillActionsEnabled,
        pillCustomActions, featuredSuggestions, batteryLevel, isBatteryCharging,
        offlineState, appTips, pillOrder
    ) {
        val built = buildList {
            if (pillCatalogDownloadEnabled && catalogIsDownloading)
                add(PillPage.CatalogDownload(catalogAvgProgress, catalogDownloadCount))
            if (pillMusicEnabled && (musicState.isPlaying || musicTrackPresent)) add(PillPage.Music)
            if (pillTimerEnabled && timerPillVisibleNow) add(PillPage.Timer)
            if (pillStopwatchEnabled && (stopwatchState.isRunning || stopwatchHasElapsed)) add(PillPage.Stopwatch)
            if (pillPomodoroEnabled && pomodoroPillVisibleNow) add(PillPage.Pomodoro)
            if (pillRecorderEnabled && (recordingState.isRecording || recordingState.isPaused)) add(PillPage.Recorder)
            if (pillTodoEnabled && todoHasTasks) add(PillPage.Todo)
            if (pillCaffeinateEnabled && isCaffeinated) add(PillPage.Caffeinate)
            if (pillFlashlightEnabled && isFlashlightOn) add(PillPage.Flashlight)
            if (pillFocusEnabled && isFocusAuthorized) add(PillPage.Focus)
            if (pillStepsEnabled && stepsSensorPresent && stepsEnabledNow) add(PillPage.Steps)
            if (pillBatteryEnabled && (isBatteryCharging || batteryLevel in 1..15)) add(PillPage.BatteryAlert(batteryLevel.coerceIn(0, 100), isBatteryCharging))
            if (pillActionsEnabled && pillCustomActions.isNotEmpty()) {
                // distinctBy guards duplicate pager pages if a backup restore
                // ever yields two rows for one id.
                pillCustomActions.distinctBy { it.id }.forEach { add(PillPage.CustomAction(it)) }
            }
            if (isEmpty() && fillThePill) {
                // Opt-in "fill the pill": at most one calm suggestion, never a
                // carousel. Featured suggestions win over static tips.
                if (featuredSuggestions.isNotEmpty()) {
                    add(PillPage.FeaturedTip(featuredSuggestions.first()))
                } else {
                    appTips.firstOrNull()?.let { add(PillPage.Tip(it)) }
                }
            }
        }
        val rank = pillOrder.withIndex().associate { (index, id) -> id to index }
        built.sortedBy { rank[it.orderKey()] ?: Int.MAX_VALUE }
    }

    if (pages.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { pages.size })

    // Selected-by-id tracking: remember WHICH page is settled (stableId),
    // not just its numeric index, so inserting/removing a page ahead of it
    // re-seeks to the same page instead of silently landing on a neighbour.
    val currentPages by rememberUpdatedState(pages)
    var selectedPageId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { settled ->
            selectedPageId = currentPages.getOrNull(settled)?.stableId()
        }
    }
    LaunchedEffect(pages, pagerState) {
        val targetId = selectedPageId ?: return@LaunchedEffect
        val targetIndex = pages.indexOfFirst { it.stableId() == targetId }
        if (targetIndex >= 0) {
            if (targetIndex != pagerState.currentPage && !pagerState.isScrollInProgress) {
                pagerState.scrollToPage(targetIndex)
            }
        } else {
            // Selected page is gone; the clamp below settles on the last
            // page and the settled-flow above adopts it as the new selection.
            selectedPageId = null
        }
    }

    // Pages can shrink beneath the current index (e.g. the visible tool
    // finishes); clamp so the pager never rests on a blank out-of-range page.
    LaunchedEffect(pages.size, pagerState) {
        if (pages.isNotEmpty() && pagerState.currentPage >= pages.size) {
            pagerState.scrollToPage(pages.lastIndex)
        }
    }

    // Soft tick whenever the pill settles on a new page.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.drop(1).collect {
            vibrationManager?.vibrateTick()
        }
    }

    // Auto-scroll to an active/urgent tool only when its page NEWLY appears
    // (tracked via stableId set diff) and never while the user is swiping —
    // the old version re-scrolled on every pages rebuild (battery/download
    // ticks included), fighting the user's own page choice.
    var previousPageIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(pages) {
        val currentIds = pages.map { it.stableId() }.toSet()
        val appearedIds = currentIds - previousPageIds
        previousPageIds = currentIds
        if (appearedIds.isEmpty() || pagerState.isScrollInProgress) return@LaunchedEffect
        val importantIndex = pages.indexOfFirst { page ->
            page.stableId() in appearedIds && when (page) {
                is PillPage.Timer -> timerState.isRunning || timerState.isRinging
                is PillPage.Recorder -> recordingState.isRecording
                is PillPage.Pomodoro -> pomodoroState.isRunning
                is PillPage.Music -> musicState.isPlaying
                is PillPage.Stopwatch -> stopwatchState.isRunning
                is PillPage.Flashlight -> true
                is PillPage.CatalogDownload -> true
                is PillPage.BatteryAlert -> !isBatteryCharging && batteryLevel in 1..15
                else -> false
            }
        }
        if (importantIndex != -1 && pagerState.currentPage != importantIndex) {
            pagerState.animateScrollToPage(
                importantIndex,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
            )
        }
    }

    val isActive = (pillMusicEnabled && musicState.isPlaying) ||
            (pillTimerEnabled && (timerState.isRunning || timerState.isRinging)) ||
            (pillStopwatchEnabled && stopwatchState.isRunning) ||
            (pillPomodoroEnabled && pomodoroState.isRunning) ||
            (pillRecorderEnabled && recordingState.isRecording) ||
            (pillCaffeinateEnabled && isCaffeinated) ||
            (pillFlashlightEnabled && isFlashlightOn) ||
            (pillCatalogDownloadEnabled && catalogState.downloadingTracks.isNotEmpty()) ||
            (pillBatteryEnabled && !isBatteryCharging && batteryLevel in 1..15) ||
            (pillStepsEnabled && stepsState.isEnabledInSettings && stepsState.motionStatus != "IDLE")

    val scheme = MaterialTheme.colorScheme
    // Embedded production pill uses the toolbar's single hoisted extraction;
    // only standalone callers (externalArtworkColors == null) extract here.
    val artworkColors = externalArtworkColors ?: rememberTrackArtworkColors(
        trackKey = musicState.currentTrack?.uri,
        artworkUri = musicState.currentTrack?.thumbnailUri,
        fallbackPrimary = scheme.primary,
        fallbackSecondary = scheme.secondary,
        fallbackTertiary = scheme.tertiary,
    )
    // Border colors follow the SETTLED page, so they glide once per page
    // change instead of retargeting mid-swipe.
    val settledPage = pages.getOrNull(pagerState.settledPage)
    val settledPageId = settledPage?.stableId()
    // Bucketed keys for pageVisualState: the exact branch-relevant buckets
    // the `when` below reads (15s/10s/30s time buckets + boundary flags,
    // 100-step bucket, custom-action color) instead of raw ticking values.
    val timerRemainingBucket = timerState.remainingTime / 15_000L
    val timerLowTime = timerState.remainingTime in 1L..10_000L
    val timerHasRemaining = timerState.remainingTime > 0L
    val stopwatchElapsedBucket = stopwatchState.elapsedTime / 10_000L
    val pomodoroRemainingBucket = pomodoroState.remainingTime / 30_000L
    val pomodoroHasRemaining = pomodoroState.remainingTime > 0L
    val stepsBucket = stepsState.steps / 100
    val caffeinateBucket = caffeinateMs / 60_000L
    val customActionColorHex = (settledPage as? PillPage.CustomAction)?.action?.colorHex
    val pageVisualState = remember(
        settledPageId,
        scheme,
        artworkColors,
        musicTrackUri,
        musicState.isPlaying,
        timerState.isRunning,
        timerState.isRinging,
        timerRemainingBucket,
        timerLowTime,
        timerHasRemaining,
        stopwatchState.isRunning,
        stopwatchElapsedBucket,
        stopwatchHasElapsed,
        pomodoroState.isRunning,
        pomodoroRemainingBucket,
        pomodoroHasRemaining,
        recordingState.isRecording,
        recordingState.isPaused,
        isCaffeinated,
        caffeinateBucket,
        isFlashlightOn,
        flashlightMode,
        flashlightBrightness,
        focusScore,
        stepsBucket,
        stepsState.goal,
        stepsState.motionStatus,
        todoState.tasks.size,
        batteryLevel,
        isBatteryCharging,
        catalogProgressBucket,
        customActionColorHex,
    ) {
        // Deterministic organic mix factor from integration state so colors evolve
        // across sessions/values instead of repeating an identical static loop.
        fun mixAngle(seed: Int, a: Color, b: Color, base: Float): Color {
            val hash = ((seed * 1103515245 + 12345) ushr 16) and 0xFF
            val t = (base + ((hash / 255f) - 0.5f) * 0.24f).coerceIn(0.10f, 0.90f)
            return lerp(a, b, t)
        }

        val lowRed = Color(0xFFFF453A)
        val warmAmber = Color(0xFFFF9F0A)
        val emerald = Color(0xFF30D158)
        val electricCyan = Color(0xFF32ADE6)
        val indigo = Color(0xFF5E5CE6)
        val espressoGold = Color(0xFFFFB300)

        when (settledPage) {
            is PillPage.BatteryAlert -> {
                val lvl = settledPage.level
                val charging = settledPage.isCharging
                val colors = when {
                    charging && lvl >= 90 -> listOf(emerald, scheme.primary, electricCyan, scheme.tertiary)
                    charging && lvl >= 40 -> listOf(electricCyan, emerald, scheme.primary, mixAngle(lvl, scheme.tertiary, emerald, 0.45f))
                    charging -> listOf(warmAmber, emerald, scheme.primary, scheme.secondary)
                    lvl <= 15 -> listOf(lowRed, scheme.error, warmAmber, mixAngle(lvl, scheme.error, scheme.primary, 0.3f))
                    lvl <= 55 -> listOf(warmAmber, scheme.secondary, scheme.primary, mixAngle(lvl, warmAmber, scheme.tertiary, 0.5f))
                    else -> listOf(emerald, scheme.primary, scheme.tertiary, electricCyan)
                }
                Triple(colors, charging || lvl <= 15, !charging && lvl > 15)
            }
            is PillPage.Focus -> {
                val s = focusScore
                val colors = when {
                    s >= 75 -> listOf(emerald, scheme.primary, scheme.tertiary, mixAngle(s, electricCyan, scheme.primary, 0.4f))
                    s >= 40 -> listOf(indigo, scheme.secondary, scheme.primary, mixAngle(s, warmAmber, scheme.tertiary, 0.35f))
                    else -> listOf(warmAmber, scheme.error, scheme.primary, mixAngle(s, lowRed, scheme.secondary, 0.45f))
                }
                Triple(colors, true, false)
            }
            is PillPage.Caffeinate -> {
                val bucket = (caffeinateMs / 60_000L).toInt()
                val colors = listOf(
                    espressoGold,
                    mixAngle(bucket, Color(0xFFD84315), scheme.primary, 0.42f),
                    scheme.tertiary,
                    mixAngle(bucket + 7, scheme.secondary, espressoGold, 0.5f),
                )
                Triple(colors, isCaffeinated, !isCaffeinated)
            }
            is PillPage.Flashlight -> {
                val beam = Color(0xFFFFE082)
                val bright = flashlightBrightness.coerceIn(0.2f, 1f)
                val colors = when (flashlightMode) {
                    com.frerox.toolz.ui.screens.light.FlashlightMode.SOS,
                    com.frerox.toolz.ui.screens.light.FlashlightMode.STROBE -> listOf(
                        warmAmber, lowRed, beam, scheme.tertiary
                    )
                    else -> listOf(
                        lerp(scheme.tertiary, beam, bright),
                        scheme.primary,
                        beam,
                        scheme.secondary,
                    )
                }
                Triple(colors, isFlashlightOn, !isFlashlightOn)
            }
            is PillPage.Music -> {
                val c0 = artworkColors.getOrElse(0) { scheme.primary }
                val c1 = artworkColors.getOrElse(1) { scheme.secondary }
                val c2 = artworkColors.getOrElse(2) { scheme.tertiary }
                val c3 = mixAngle(musicState.currentTrack?.title?.hashCode() ?: 1, c0, scheme.primary, 0.35f)
                Triple(listOf(c0, c1, c2, c3), musicState.isPlaying, !musicState.isPlaying)
            }
            is PillPage.Timer -> {
                val bucket = (timerState.remainingTime / 15_000L).toInt()
                val colors = when {
                    timerState.isRinging -> listOf(scheme.error, lowRed, warmAmber, scheme.tertiary)
                    timerState.remainingTime in 1L..10_000L -> listOf(warmAmber, scheme.error, scheme.primary, scheme.tertiary)
                    else -> listOf(
                        electricCyan,
                        scheme.primary,
                        mixAngle(bucket, scheme.tertiary, electricCyan, 0.5f),
                        scheme.secondary,
                    )
                }
                Triple(colors, timerState.isRunning || timerState.isRinging, !timerState.isRunning && !timerState.isRinging && timerState.remainingTime > 0L)
            }
            is PillPage.Stopwatch -> {
                val bucket = (stopwatchState.elapsedTime / 10_000L).toInt()
                val colors = listOf(
                    scheme.secondary,
                    mixAngle(bucket, scheme.primary, electricCyan, 0.45f),
                    scheme.tertiary,
                    mixAngle(bucket + 3, scheme.secondary, scheme.primary, 0.5f),
                )
                Triple(colors, stopwatchState.isRunning, !stopwatchState.isRunning && stopwatchState.elapsedTime > 0L)
            }
            is PillPage.Pomodoro -> {
                val bucket = (pomodoroState.remainingTime / 30_000L).toInt()
                val colors = listOf(
                    Color(0xFF9C27B0),
                    scheme.tertiary,
                    mixAngle(bucket, scheme.primary, lowRed, 0.4f),
                    scheme.secondary,
                )
                Triple(colors, pomodoroState.isRunning, !pomodoroState.isRunning && pomodoroState.remainingTime > 0L)
            }
            is PillPage.Recorder -> {
                val colors = listOf(lowRed, scheme.error, warmAmber, scheme.primary)
                Triple(colors, recordingState.isRecording, recordingState.isPaused)
            }
            is PillPage.Steps -> {
                val ratio = (stepsState.steps.toFloat() / stepsState.goal.coerceAtLeast(1)).coerceIn(0f, 1.5f)
                val colors = when {
                    ratio >= 1f -> listOf(emerald, espressoGold, scheme.primary, scheme.tertiary)
                    stepsState.motionStatus != "IDLE" -> listOf(emerald, electricCyan, scheme.primary, scheme.secondary)
                    else -> listOf(scheme.tertiary, scheme.primary, mixAngle(stepsState.steps, scheme.secondary, emerald, 0.4f), scheme.secondary)
                }
                Triple(colors, stepsState.motionStatus != "IDLE" || ratio >= 1f, stepsState.motionStatus == "IDLE" && ratio < 1f)
            }
            is PillPage.Todo -> {
                val count = todoState.tasks.size
                val colors = listOf(
                    scheme.primary,
                    mixAngle(count, scheme.secondary, indigo, 0.45f),
                    scheme.tertiary,
                    mixAngle(count + 5, scheme.primary, scheme.tertiary, 0.5f),
                )
                Triple(colors, false, count > 0)
            }
            is PillPage.CatalogDownload -> {
                val pct = (settledPage.progress * 100).toInt()
                val colors = listOf(
                    electricCyan,
                    lerp(electricCyan, emerald, settledPage.progress.coerceIn(0f, 1f)),
                    scheme.primary,
                    mixAngle(pct, scheme.tertiary, electricCyan, 0.5f),
                )
                Triple(colors, true, false)
            }
            is PillPage.CustomAction -> {
                val base = resolvedAccent(settledPage.action.colorHex)
                val colors = listOf(base, scheme.primary, lerp(base, scheme.tertiary, 0.45f), scheme.secondary)
                Triple(colors, true, false)
            }
            is PillPage.FeaturedTip -> {
                val base = settledPage.suggestion.tool.color
                Triple(listOf(base, scheme.primary, scheme.secondary, scheme.tertiary), false, true)
            }
            is PillPage.Tip -> {
                val base = settledPage.tip.color
                Triple(listOf(base, scheme.primary, scheme.secondary, scheme.tertiary), false, true)
            }
            null -> Triple(listOf(scheme.primary, scheme.secondary, scheme.tertiary, scheme.primary), isActive, false)
        }
    }
    val pillBorderColors = pageVisualState.first
    val pageIsActive = pageVisualState.second
    val pageIsPaused = pageVisualState.third

    LaunchedEffect(pillBorderColors, pageIsActive, pageIsPaused) {
        onPillVisualStateChanged(pillBorderColors, pageIsActive, pageIsPaused)
    }

    val targetAccent = pillBorderColors.firstOrNull() ?: scheme.primary
    // Standalone-only accent/pulse/surface animations live in
    // rememberStandalonePillVisuals, composed only in the non-embedded
    // branch below — the embedded pill must not pay for them.

    val renderPage: @Composable (PillPage) -> Unit = { page ->
        when (page) {
            is PillPage.Music           -> MusicPillContent(musicState, musicViewModel, onNavigate)
            is PillPage.Timer           -> TimerPillContent(timerState, timerViewModel, onNavigate)
            is PillPage.Stopwatch       -> StopwatchPillContent(stopwatchState, stopwatchViewModel, onNavigate)
            is PillPage.Pomodoro        -> PomodoroPillContent(pomodoroState, pomodoroViewModel, onNavigate)
            is PillPage.Steps           -> StepsPillContent(stepsState, stepsViewModel, onNavigate)
            is PillPage.Recorder        -> RecorderPillContent(recordingState, recorderViewModel, onNavigate)
            is PillPage.Todo            -> TodoPillContent(todoState.tasks, onNavigate)
            is PillPage.CatalogDownload -> CatalogDownloadPillContent(page.progress, page.count, onNavigate)
            is PillPage.Caffeinate      -> CaffeinatePillContent(caffeinateMs, onNavigate)
            is PillPage.Tip             -> TipPillContent(page.tip, onNavigate)
            is PillPage.Flashlight      -> FlashlightPillContent(flashlightMode, flashlightBrightness, onNavigate)
            is PillPage.Focus           -> FocusPillContent(focusScore, onNavigate)
            is PillPage.CustomAction -> CustomActionPillContent(
                action = page.action,
                onExecute = onExecuteAction,
                isExecuting = executingActionIds.contains(page.action.id),
                onEdit = onEditCustomAction,
            )
            is PillPage.BatteryAlert    -> BatteryPillContent(page.level, page.isCharging, onNavigate)
            is PillPage.FeaturedTip     -> FeaturedTipPillContent(page.suggestion, onNavigate)
        }
    }

    // Pages fade + shrink slightly as they swipe away: reads as one surface
    // morphing, not a strip sliding.
    val pagerContent: @Composable (Modifier) -> Unit = { pagerModifier ->
        HorizontalPager(
            state = pagerState,
            modifier = pagerModifier,
            beyondViewportPageCount = 1,
        ) { pi ->
            val page = pages.getOrNull(pi)
            // Keyed by stableId so inserting/removing a sibling page keeps
            // this page's composition (and its child animations) intact.
            key(page?.stableId() ?: "page$pi") {
                CompositionLocalProvider(
                    LocalPillPagerScrolling provides pagerState.isScrollInProgress,
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                // Signed offset is continuous across the settle
                                // boundary (currentPage increments exactly when
                                // the fraction wraps to 0), so deriving the
                                // outward drift from it removes the 24.dp snap
                                // the old currentPage-sign flip caused on the
                                // outgoing page. Same 12.dp drift, no pop.
                                val signedOffset = (pagerState.currentPage - pi) +
                                    pagerState.currentPageOffsetFraction
                                val offset = signedOffset.absoluteValue.coerceIn(0f, 1f)
                                alpha = 1f - offset * 0.7f
                                val s = 1f - offset * 0.08f
                                scaleX = s
                                scaleY = s
                                translationX = -signedOffset.coerceIn(-1f, 1f) * 12.dp.toPx()
                            }
                    ) {
                        page?.let { renderPage(it) }
                        if (page != null && isRouteSandboxed(page.toolRoute())) {
                            SpoofSandboxStar(
                                Modifier.align(Alignment.TopEnd).padding(end = DashSpace.M, top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (isEmbedded) {
        Box(modifier = modifier) { pagerContent(Modifier.fillMaxSize()) }
    } else {
        val (standalonePrimary, standalonePulseScale, standaloneSurface) =
            rememberStandalonePillVisuals(targetAccent, isActive, performanceMode)
        ExpressiveSurface(
            modifier = modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(76.dp)
                .graphicsLayer {
                    if ((pageIsActive || isActive) && !performanceMode) {
                        scaleX = standalonePulseScale
                        scaleY = standalonePulseScale
                    }
                }
                .expressivePillBorder(
                    shape = DashShape.Pill,
                    accentColors = pillBorderColors,
                    isActive = pageIsActive || isActive,
                    isPaused = pageIsPaused && !(pageIsActive || isActive),
                    performanceMode = performanceMode,
                    activeWidth = 2.6.dp,
                    idleWidth = 1.2.dp,
                ),
            shape = DashShape.Pill,
            color = standaloneSurface,
            tonalElevation = 6.dp,
            shadowElevation = if (performanceMode) 0.dp else 12.dp,
        ) {
            val pagerPositionState = remember { mutableFloatStateOf(0f) }

    Box(modifier = Modifier.fillMaxSize()) {
                // 8dp reserved for the dots whenever there is more than one
                // page — animated (settled spring), never flipped, so the
                // pager height doesn't jump when the 2nd page arrives/leaves.
                val dotsBottomPadding by animateDpAsState(
                    targetValue = if (pages.size > 1) DashSpace.S else 0.dp,
                    animationSpec = spring(dampingRatio = 1f, stiffness = 240f),
                    label = "pillDotsPadding",
                )
                pagerContent(
                    Modifier
                        .fillMaxSize()
                        .padding(bottom = dotsBottomPadding)
                )

                // Capsule indicator: active page stretches, springs between pages.
                AnimatedVisibility(
                    visible = pages.size > 1,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = fadeIn(tween(220, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(160, easing = FastOutSlowInEasing)),
                ) {
                    Row(
                        modifier = Modifier.padding(bottom = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(DashSpace.Xs),
                    ) {
                        // Window of ≤6 dots that always contains the current
                        // page (centered-ish, clamped at both ends).
                        val dotWindowStart = (pagerState.currentPage - 2)
                            .coerceIn(0, maxOf(0, pages.size - 6))
                        repeat(minOf(pages.size, 6)) { windowIndex ->
                            val i = dotWindowStart + windowIndex
                            val active = pagerState.currentPage == i
                            val dotWidth by animateDpAsState(
                                targetValue = if (active) 16.dp else 5.dp,
                                animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow),
                                label = "dotW$i",
                            )
                            val dotColor by animateColorAsState(
                                targetValue = if (active) standalonePrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                                animationSpec = tween(260),
                                label = "dotC$i",
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(dotColor)
                                    .size(width = dotWidth, height = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// PILL PAGE BUILDING BLOCKS
//
// Every page shares one skeleton: 48dp leading tile · 12dp gap · text column ·
// 12dp gap · 44dp trailing action. 16dp gutter (concentric with the 32dp pill).
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun PillRow(
    onClick: (() -> Unit)?,
    leading: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (onClick != null || onLongClick != null) {
                    // No press scale (or click) while the pager is scrolling:
                    // a swipe starting on the row must not shrink it first.
                    Modifier.bouncyClick(
                        enabled = !LocalPillPagerScrolling.current,
                        onLongClick = onLongClick,
                    ) { onClick?.invoke() }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = DashSpace.M),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(DashSpace.M))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center, content = content)
        if (trailing != null) {
            Spacer(Modifier.width(DashSpace.S))
            trailing()
        }
    }
}

/** 44dp icon tile with proper contrast (container behind, [tint] on top). */
@Composable
private fun PillIcon(
    container: Color,
    tint: Color,
    icon: ImageVector,
    pulse: Boolean = false,
) {
    ExpressiveSurface(
        modifier = Modifier.size(44.dp).breathing(pulse),
        shape = DashShape.Tile,
        color = container.copy(alpha = 0.6f),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(21.dp))
        }
    }
}

/** 40dp round tonal action on the trailing edge. */
@Composable
private fun PillAction(
    icon: ImageVector,
    container: Color,
    tint: Color,
    onClick: () -> Unit,
    contentDescription: String? = null,
) {
    ToolzTonalExpressiveIconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp),
        shape = CircleShape,
        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = container),
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(20.dp))
    }
}

/** Play/pause whose glyph crossfades. */
@Composable
private fun PillPlayPause(
    isRunning: Boolean,
    container: Color,
    tint: Color,
    size: Dp = 48.dp,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    ToolzTonalExpressiveIconButton(
        onClick = onClick,
        modifier = modifier.size(size),
        enabled = enabled,
        shape = CircleShape,
        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = container, contentColor = tint),
    ) {
        Crossfade(targetState = isRunning, animationSpec = tween(150), label = "playPause") { running ->
            Icon(
                if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (running) R.string.st_MusicPlayerScreen_pause68 else R.string.st_MusicPlayerScreen_play69), tint = tint, modifier = Modifier.size(22.dp)
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// PILL PAGE CONTENT
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun FlashlightPillContent(
    mode: com.frerox.toolz.ui.screens.light.FlashlightMode,
    brightness: Float,
    onNavigate: (String) -> Unit
) {
    val vibrationManager = LocalVibrationManager.current
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val modeLabelRes = when (mode) {
        com.frerox.toolz.ui.screens.light.FlashlightMode.STEADY -> R.string.fl_mode_steady
        com.frerox.toolz.ui.screens.light.FlashlightMode.STROBE -> R.string.fl_mode_strobe
        com.frerox.toolz.ui.screens.light.FlashlightMode.SOS -> R.string.fl_mode_sos
        com.frerox.toolz.ui.screens.light.FlashlightMode.DISCO -> R.string.fl_mode_disco
    }

    PillRow(
        onClick = { onNavigate(Screen.Flashlight.route) },
        leading = {
            PillIcon(cs.primaryContainer, cs.primary, Icons.Rounded.FlashlightOn, pulse = true)
        },
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(DashSpace.Xs)) {
                PillAction(Icons.Rounded.Refresh, cs.primaryContainer, cs.onPrimaryContainer, {
                    vibrationManager?.vibrateTick()
                    val intent = Intent(context, com.frerox.toolz.service.FlashlightService::class.java).apply {
                        action = "com.frerox.toolz.FLASHLIGHT_CYCLE_MODE"
                    }
                    context.startService(intent)
                }, contentDescription = stringResource(R.string.st_Dashboard_CycleFlashlight))
                PillAction(Icons.Rounded.PowerSettingsNew, cs.errorContainer, cs.onErrorContainer, {
                    vibrationManager?.vibrateClick()
                    val intent = Intent(context, com.frerox.toolz.service.FlashlightService::class.java).apply {
                        action = com.frerox.toolz.service.FlashlightService.ACTION_STOP
                    }
                    context.startService(intent)
                }, contentDescription = stringResource(R.string.st_Dashboard_TurnOffFlashlight))
            }
        }
    ) {
        Text(
            stringResource(R.string.st_DashboardScreen_s5t6),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            if (mode == com.frerox.toolz.ui.screens.light.FlashlightMode.STEADY) {
                stringResource(R.string.st_Dashboard_FlashlightBrightness, stringResource(modeLabelRes), (brightness * 100).toInt())
            } else {
                stringResource(modeLabelRes)
            },
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
fun FocusPillContent(score: Int, onNavigate: (String) -> Unit) {
    val vibrationManager = LocalVibrationManager.current
    val cs = MaterialTheme.colorScheme
    val animatedScore by animateFloatAsState(
        score / 100f,
        spring(Spring.DampingRatioNoBouncy, Spring.StiffnessLow),
        label = "focusScore"
    )
    PillRow(
        onClick = { vibrationManager?.vibrateTick(); onNavigate(Screen.FocusFlow.route) },
        leading = {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                com.frerox.toolz.ui.components.ToolzWavyCircularProgressIndicator(
                    progress = { animatedScore },
                    modifier = Modifier.fillMaxSize(),
                    color = cs.primary,
                    trackColor = cs.primary.copy(alpha = 0.16f),
                    strokeCap = StrokeCap.Round
                )
                Icon(Icons.Rounded.Toll, null, tint = cs.primary, modifier = Modifier.size(20.dp))
            }
        }
    ) {
        Text(
            stringResource(R.string.st_DashboardScreen_u7v8),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Text(
            stringResource(R.string.st_Dashboard_PercentValue, score),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
    }
}

/**
 * Glyph ink on an accent@16% well: light accents go dark-ink via [onAccent];
 * dark accents are blended toward white so they stay legible on the tinted
 * well instead of sitting near-black on near-black.
 */
private fun pillGlyphTint(accent: Color): Color =
    if (accent.luminance() > 0.20f) onAccent(accent) else lerp(accent, Color.White, 0.45f)

@Composable
fun CustomActionPillContent(
    action: com.frerox.toolz.data.dashboard.CustomActionEntity,
    onExecute: (com.frerox.toolz.data.dashboard.CustomActionEntity) -> Unit,
    isExecuting: Boolean = false,
    onEdit: (com.frerox.toolz.data.dashboard.CustomActionEntity) -> Unit = {},
) {
    val vibrationManager = LocalVibrationManager.current
    val accent = resolvedAccent(action.colorHex)
    val glyphTint = pillGlyphTint(accent)
    // Row tap: PillRow's bouncyClick already fires the click haptic — an
    // explicit vibrateClick here double-buzzed. Trailing button keeps its own.
    // Long-press opens the studio editor for this action (minimal path while
    // the GridComponents options sheet remains the D-owned surface).
    PillRow(
        onClick = if (isExecuting) null else ({ onExecute(action) }),
        // bouncyClick already fires the long-press haptic.
        onLongClick = if (isExecuting) null else ({
            onEdit(action)
        }),
        leading = {
            ExpressiveSurface(Modifier.size(44.dp), DashShape.Tile, color = accent.copy(alpha = 0.16f)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        com.frerox.toolz.data.dashboard.DashboardIconCatalog.resolve(action.iconName, Icons.Rounded.Bolt),
                        null, tint = glyphTint, modifier = Modifier.size(21.dp),
                    )
                }
            }
        },
        trailing = {
            Crossfade(
                targetState = isExecuting,
                animationSpec = tween(200, easing = FastOutSlowInEasing),
                label = "customActionTrailing",
            ) { executing ->
                if (executing) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        ToolzWavyCircularProgressIndicator(modifier = Modifier.size(20.dp), color = glyphTint)
                    }
                } else {
                    PillAction(Icons.Rounded.PlayArrow, accent.copy(alpha = 0.16f), glyphTint, {
                        vibrationManager?.vibrateClick()
                        onExecute(action)
                    }, contentDescription = stringResource(R.string.st_Dashboard_RunAction, action.title))
                }
            }
        }
    ) {
        Text(
            action.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            action.subtitle?.takeIf { it.isNotBlank() } ?: stringResource(R.string.st_Dashboard_TapToRun),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun BatteryPillContent(level: Int, isCharging: Boolean, onNavigate: (String) -> Unit) {
    val vibrationManager = LocalVibrationManager.current
    val accent by animateColorAsState(
        targetValue = if (isCharging) Color(0xFF43A047) else Color(0xFFE53935),
        animationSpec = DashMotion.effects(),
        label = "batteryAccent",
    )
    PillRow(
        onClick = { vibrationManager?.vibrateTick(); onNavigate(Screen.BatteryInfo.route) },
        leading = {
            ExpressiveSurface(
                Modifier.size(44.dp).breathing(isCharging || level <= 5, 0.06f),
                DashShape.Tile, color = accent.copy(alpha = 0.16f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Crossfade(
                        targetState = isCharging,
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        label = "batteryIcon",
                    ) { charging ->
                        Icon(
                            if (charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryAlert,
                            null, tint = accent, modifier = Modifier.size(21.dp),
                        )
                    }
                }
            }
        }
    ) {
        Text(
            stringResource(if (isCharging) R.string.st_Dashboard_BatteryCharging else R.string.st_Dashboard_BatteryLow, level),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
fun FeaturedTipPillContent(
    suggestion: com.frerox.toolz.data.dashboard.FeaturedSuggestion,
    onNavigate: (String) -> Unit,
) {
    val vibrationManager = LocalVibrationManager.current
    val tool = suggestion.tool
    PillRow(
        onClick = { vibrationManager?.vibrateTick(); onNavigate(tool.route) },
        leading = {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                Icon(tool.icon, null, tint = tool.color, modifier = Modifier.size(toolIconSizeForWell(44.dp)))
            }
        }
    ) {
        Text(
            stringResource(tool.titleRes),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            suggestion.reason.resolve(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun TipPillContent(tip: AppTip, onNavigate: (String) -> Unit) {
    val vibrationManager = LocalVibrationManager.current
    PillRow(
        onClick = { vibrationManager?.vibrateTick(); onNavigate(tip.route) },
        leading = {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                Icon(tip.icon, null, tint = tip.color, modifier = Modifier.size(toolIconSizeForWell(44.dp)))
            }
        }
    ) {
        Text(
            stringResource(tip.titleRes),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            stringResource(tip.descriptionRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MusicPillContent(state: MusicUiState, vm: MusicPlayerViewModel, onNavigate: (String) -> Unit) {
    val performanceMode = LocalPerformanceMode.current
    val shouldRotate = state.isPlaying && state.rotationEnabled && !performanceMode
    // One Animatable remembered across pause AND track changes (never
    // disposed/reset): while playing it loops 0->360; when playback pauses
    // the effect glides to the NEXT multiple of 360 (nearest upright) instead
    // of snapping to 0 the way the conditionally-mounted infinite
    // transition did.
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(shouldRotate) {
        if (shouldRotate) {
            while (true) {
                val startAngle = rotation.value % 360f
                if (startAngle != rotation.value) rotation.snapTo(startAngle)
                rotation.animateTo(
                    startAngle + 360f,
                    tween(12000, easing = LinearEasing),
                )
            }
        } else {
            val current = rotation.value
            val remainder = current % 360f
            if (remainder != 0f) {
                rotation.animateTo(
                    current - remainder + 360f,
                    tween(400, easing = FastOutSlowInEasing),
                )
            }
        }
    }
    val c = MaterialTheme.colorScheme
    val artShape = if (state.artShape == "CIRCLE") CircleShape else DashShape.Tile
    val title = state.currentTrack?.title ?: stringResource(R.string.st_Music_NotPlaying)
    val artist = state.currentTrack?.artist ?: stringResource(R.string.st_Music_UnknownArtist)
    val scrimAlpha by animateFloatAsState(if (state.isPlaying) 0.34f else 0f, DashMotion.effects(), label = "artScrim")

    PillRow(
        onClick = { onNavigate(Screen.MusicPlayer.route) },
        leading = {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                Crossfade(
                    targetState = state.currentTrack?.thumbnailUri,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "musicArtwork",
                ) { uri ->
                    AsyncImage(
                        model = uri,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            // Read the Animatable in the layer phase so the
                            // 12s rotation loop invalidates only the layer,
                            // never recomposes this content per frame.
                            .graphicsLayer { rotationZ = rotation.value }
                            .clip(artShape),
                        contentScale = ContentScale.Crop,
                    )
                }
                Box(Modifier.fillMaxSize().clip(artShape).background(Color.Black.copy(alpha = scrimAlpha)))
                AnimatedVisibility(
                    visible = state.isPlaying,
                    enter = fadeIn(tween(220, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(160, easing = FastOutSlowInEasing)),
                ) {
                    MiniEqualizer(color = Color.White)
                }
            }
        },
        trailing = {
            PillPlayPause(state.isPlaying, c.primaryContainer, c.onPrimaryContainer) { vm.togglePlayPause() }
        }
    ) {
        Crossfade(targetState = title, animationSpec = DashMotion.effects(), label = "musicTitle") { t ->
            Text(
                t,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Crossfade(targetState = artist, animationSpec = DashMotion.effects(), label = "musicArtist") { a ->
            Text(
                a,
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun TimerPillContent(state: TimerState, vm: TimerViewModel, onNavigate: (String) -> Unit) {
    val timerFinishedCd = stringResource(R.string.st_Dashboard_TimerFinishedCd)
    val c = MaterialTheme.colorScheme
    val isRinging = state.isRinging
    val pillAccent = if (isRinging) c.error else c.primary
    val pillContainer = if (isRinging) c.errorContainer else c.primaryContainer

    val longPressProgress = remember { Animatable(0f) }
    var isLongPressing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Keyed on isRinging so a *new* ringing timer can never inherit the
    // previous timer's local dismissal and render blank.
    var isDismissed by remember(state.isRinging) { mutableStateOf(false) }

    val animatedAlpha by animateFloatAsState(
        targetValue = if (isDismissed) 0f else 1f,
        animationSpec = tween(600),
        label = "pillAlpha"
    )
    // Ring depletes smoothly (linear, matches 1s ticks) instead of stepping.
    val fraction = if (state.initialTime > 0) (state.remainingTime.toFloat() / state.initialTime).coerceIn(0f, 1f) else 0f
    val ringFraction by animateFloatAsState(fraction, tween(1000, easing = LinearEasing), label = "timerRing")

    if (animatedAlpha <= 0f && isDismissed) return

    val scale = 1f - (longPressProgress.value * 0.04f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(animatedAlpha)
            .then(
                if (isRinging) {
                    Modifier.semantics(mergeDescendants = true) {
                        contentDescription = timerFinishedCd
                        onLongClick {
                            vm.stopRingtone()
                            isDismissed = true
                            true
                        }
                    }
                } else Modifier,
            )
            .pointerInput(isRinging) {
                if (isRinging) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitFirstDown()
                            isLongPressing = true
                            val job = scope.launch {
                                longPressProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(800, easing = LinearEasing)
                                )
                                if (longPressProgress.value >= 1f) {
                                    vm.stopRingtone()
                                    isDismissed = true
                                    isLongPressing = false
                                }
                            }

                            var pointerUp = false
                            while (!pointerUp) {
                                val event = awaitPointerEvent()
                                if (event.changes.all { !it.pressed }) pointerUp = true
                            }

                            isLongPressing = false
                            job.cancel()
                            if (!isDismissed) {
                                scope.launch { longPressProgress.animateTo(0f, tween(300)) }
                            }
                        }
                    }
                } else {
                    detectTapGestures(onTap = { onNavigate(Screen.Timer.route) })
                }
            }
    ) {
        if (longPressProgress.value > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(pillAccent.copy(alpha = 0.15f * longPressProgress.value))
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(longPressProgress.value)
                    .background(
                        Brush.horizontalGradient(
                            listOf(pillAccent.copy(alpha = 0.4f), pillAccent.copy(alpha = 0.0f))
                        )
                    )
            )
        }

        AnimatedContent(
            targetState = isRinging,
            transitionSpec = {
                (fadeIn(tween(160, easing = FastOutSlowInEasing)) +
                    scaleIn(
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                        initialScale = 0.96f,
                    )).togetherWith(fadeOut(tween(120, easing = FastOutSlowInEasing)))
            },
            label = "timerRinging",
        ) { ringing ->
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = DashSpace.M),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(44.dp).breathing(ringing, 0.08f),
                contentAlignment = Alignment.Center
            ) {
                if (ringing) {
                    ExpressiveSurface(Modifier.fillMaxSize(), DashShape.Tile, color = c.error) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.NotificationsActive, null, tint = c.onError, modifier = Modifier.size(22.dp))
                        }
                    }
                } else {
                    com.frerox.toolz.ui.components.ToolzWavyCircularProgressIndicator(
                        progress = { ringFraction },
                        modifier = Modifier.fillMaxSize(),
                        color = pillAccent,
                        trackColor = pillAccent.copy(alpha = 0.14f),
                        strokeCap = StrokeCap.Round
                    )
                    Icon(Icons.Rounded.Timer, null, tint = pillAccent, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(DashSpace.M))

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                if (ringing) {
                    Text(
                        stringResource(R.string.st_Dashboard_TimerTimesUp),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.error,
                    )
                    Text(
                        stringResource(if (isLongPressing) R.string.st_Dashboard_TimerDismissing else R.string.st_Dashboard_TimerHoldToDismiss),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.error.copy(alpha = 0.85f),
                    )
                } else {
                    val s = state.remainingTime / 1000
                    RollingText(
                        text = stringResource(R.string.st_Dashboard_ClockMs, s / 60, s % 60),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = c.onSurface,
                        countsUp = false,
                    )
                }
            }

            // Trailing slot is reserved in both states (48dp either way) so
            // the text column never reflows when ringing starts/stops; the
            // button stays composed but invisible + disabled while ringing.
            Spacer(Modifier.width(DashSpace.S))
            Box(Modifier.alpha(if (ringing) 0f else 1f)) {
                PillPlayPause(
                    state.isRunning, pillContainer, pillAccent,
                    enabled = !ringing,
                ) { vm.toggleStartStop() }
            }
        }
        }
    }
}

@Composable
fun StopwatchPillContent(state: StopwatchState, vm: StopwatchViewModel, onNavigate: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    PillRow(
        onClick = { onNavigate(Screen.Stopwatch.route) },
        leading = { PillIcon(c.tertiaryContainer, c.tertiary, Icons.Rounded.Timer, pulse = state.isRunning) },
        trailing = { PillPlayPause(state.isRunning, c.tertiaryContainer, c.onTertiaryContainer) { vm.toggleStartStop() } }
    ) {
        RollingText(
            text = stringResource(
                R.string.st_Dashboard_StopwatchTime,
                state.elapsedTime / 60000, (state.elapsedTime % 60000) / 1000, (state.elapsedTime % 1000) / 100
            ),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
    }
}

@Composable
fun PomodoroPillContent(state: PomodoroState, vm: PomodoroViewModel, onNavigate: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    PillRow(
        onClick = { onNavigate(Screen.Pomodoro.route) },
        leading = { PillIcon(c.errorContainer, c.error, Icons.Rounded.AvTimer, pulse = state.isRunning) },
        trailing = { PillPlayPause(state.isRunning, c.errorContainer, c.onErrorContainer) { vm.toggleStartStop() } }
    ) {
        val s = state.remainingTime / 1000
        RollingText(
            text = stringResource(R.string.st_Dashboard_ClockMs, s / 60, s % 60),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            countsUp = false,
        )
        Crossfade(targetState = state.mode, animationSpec = DashMotion.effects(), label = "pomodoroMode") { mode ->
            Text(
                stringResource(if (mode != PomodoroMode.WORK) R.string.st_Dashboard_PomodoroBreak else R.string.st_PomodoroScreen_g3h4),
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun StepsPillContent(state: StepState, vm: StepCounterViewModel, onNavigate: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val progress = if (state.goal > 0) (state.steps.toFloat() / state.goal.toFloat()) else 0f
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), DashMotion.spatial(), label = "stepsProgress")
    PillRow(
        onClick = { onNavigate(Screen.StepCounter.route) },
        leading = { PillIcon(c.primaryContainer, c.primary, Icons.AutoMirrored.Rounded.DirectionsRun) },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DashSpace.S)) {
            RollingText(
                text = NumberFormat.getIntegerInstance(LocalConfiguration.current.locales[0]).format(state.steps),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                countsUp = true,
            )
            Crossfade(
                targetState = stringResource(R.string.st_Dashboard_StepsDistance, state.distanceDisplay, stringResource(state.distanceUnitRes)),
                animationSpec = DashMotion.effects(),
                label = "stepsDistance",
            ) { distance ->
                Text(
                    distance,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(DashSpace.Xs))
        ExpressiveLinearProgressIndicator(
            { animated },
            Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
            color = c.primary, trackColor = c.primary.copy(alpha = 0.14f)
        )
    }
}

@Composable
fun RecorderPillContent(state: RecordingState, vm: VoiceRecorderViewModel, onNavigate: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val performanceMode = LocalPerformanceMode.current
    // Blip alpha lives in one Animatable that is never disposed on pause:
    // recording pulses it, pausing glides it back to 1 instead of the
    // conditionally-mounted infinite transition snapping the dot opaque.
    val blipAlpha = remember { Animatable(1f) }
    val blipActive = state.isRecording && !performanceMode
    LaunchedEffect(blipActive) {
        if (blipActive) {
            while (true) {
                blipAlpha.animateTo(0.25f, tween(900, easing = LinearEasing))
                blipAlpha.animateTo(1f, tween(900, easing = LinearEasing))
            }
        } else {
            blipAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
        }
    }
    PillRow(
        onClick = { onNavigate(Screen.VoiceRecorder.route) },
        leading = {
            Box(
                Modifier.size(44.dp).background(c.errorContainer.copy(alpha = 0.6f), DashShape.Tile),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(14.dp)
                        // Layer-phase read: the blip loop must not recompose
                        // the pill content every frame while recording.
                        .graphicsLayer { alpha = blipAlpha.value }
                        .background(c.error, CircleShape)
                )
            }
        },
        trailing = { PillAction(Icons.Rounded.Stop, c.errorContainer, c.onErrorContainer, { vm.stopRecording() }, contentDescription = stringResource(R.string.st_Dashboard_StopRecording)) }
    ) {
        Crossfade(targetState = state.isRecording, animationSpec = DashMotion.effects(), label = "recorderState") { recording ->
            Text(
                stringResource(if (recording) R.string.st_VoiceRecorderScreen_r1e3 else R.string.st_VoiceRecorderScreen_p9a0),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun TodoPillContent(tasks: List<com.frerox.toolz.data.todo.TaskEntry>, onNavigate: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val now = System.currentTimeMillis()
    val best = tasks.filter { !it.isCompleted }.minWithOrNull(
        compareBy(
            { if (it.dueDate == null) 1 else 0 },
            { it.dueDate ?: Long.MAX_VALUE },
            { it.priority }
        )
    )
    val overdueN = tasks.count {
        !it.isCompleted && it.dueDate != null &&
                it.dueDate < now && !com.frerox.toolz.util.CalendarUtils.isSameDay(it.dueDate, now)
    }
    val dueTodayN = tasks.count {
        !it.isCompleted && it.dueDate != null &&
                com.frerox.toolz.util.CalendarUtils.isSameDay(it.dueDate, now)
    }
    val label = when {
        overdueN > 0 -> pluralStringResource(R.plurals.st_Dashboard_TodoOverdueCount, overdueN, overdueN)
        dueTodayN > 0 -> pluralStringResource(R.plurals.st_Dashboard_TodoDueTodayCount, dueTodayN, dueTodayN)
        else -> stringResource(R.string.st_MusicPlayerScreen_un97)
    }
    val labelColor by animateColorAsState(if (overdueN > 0) c.error else c.onSurfaceVariant, DashMotion.effects(), label = "todoLabel")
    val title = best?.title ?: stringResource(R.string.st_Todo_NothingPlanned)
    PillRow(
        onClick = { onNavigate(Screen.Todo.route) },
        leading = { PillIcon(c.primaryContainer, c.primary, Icons.Rounded.TaskAlt) },
    ) {
        Crossfade(targetState = title, animationSpec = DashMotion.effects(), label = "todoTitle") { t ->
            Text(
                t,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Crossfade(targetState = label, animationSpec = DashMotion.effects(), label = "todoLabel") { l ->
            Text(l, style = MaterialTheme.typography.bodySmall, color = labelColor)
        }
    }
}

@Composable
fun CatalogDownloadPillContent(progress: Float, count: Int, onNavigate: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    // Progress retargets every download tick: a settled spring absorbs the
    // churn smoothly instead of restarting a fixed 300ms tween per tick.
    val animated by animateFloatAsState(
        progress.coerceIn(0f, 1f),
        spring(dampingRatio = 1f, stiffness = Spring.StiffnessLow),
        label = "dlProgress",
    )
    PillRow(
        onClick = { onNavigate(Screen.MusicPlayer.route) },
        leading = {
            PillIcon(c.primaryContainer, c.primary, Icons.Rounded.FileDownload, pulse = true)
        },
        trailing = {
            ExpressiveSurface(Modifier.size(28.dp), CircleShape, color = c.primary) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.st_Dashboard_DownloadCount, count),
                        color = c.onPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    ) {
        Crossfade(
            targetState = (progress * 100).toInt(),
            animationSpec = tween(200, easing = FastOutSlowInEasing),
            label = "dlPercent",
        ) { pct ->
            Text(
                stringResource(R.string.st_Dashboard_Downloading, pct),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(DashSpace.Xs))
        ExpressiveLinearProgressIndicator(
            { animated },
            Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
            color = c.primary, trackColor = c.primary.copy(alpha = 0.14f)
        )
    }
}

@Composable
fun CaffeinatePillContent(ms: Long, onNavigate: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    PillRow(
        onClick = { onNavigate(Screen.Caffeinate.route) },
        leading = { PillIcon(c.secondaryContainer, c.secondary, Icons.Rounded.Coffee, pulse = true) },
    ) {
        val h = ms / 3600000; val m = (ms % 3600000) / 60000; val s = (ms % 60000) / 1000
        RollingText(
            text = if (h > 0) stringResource(R.string.st_Dashboard_ClockHms, h, m, s) else stringResource(R.string.st_Dashboard_ClockMs, m, s),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            countsUp = true,
        )
        Text(stringResource(R.string.st_Dashboard_CaffeinateAwake), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// SHEETS
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun SheetHandle(bottom: Dp = DashSpace.Xs) {
    Box(
        Modifier
            .padding(top = DashSpace.M, bottom = bottom)
            .size(36.dp, 4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f))
    )
}

/** Full-width 64dp tappable row used for sheet actions. */
@Composable
private fun SheetActionRow(
    onClick: () -> Unit,
    color: Color,
    borderColor: Color,
    content: @Composable RowScope.() -> Unit,
) {
    ExpressiveSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(64.dp),
        shape = DashShape.Card,
        color = color,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = DashSpace.Xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolDetailSheet(
    tool: ToolItem,
    isPinned: Boolean,
    onDismiss: () -> Unit,
    onNavigate: (String) -> Unit,
    onTogglePin: () -> Unit,
) {
    val vibrationManager = LocalVibrationManager.current
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val shortcutDef = remember(tool.route) {
        com.frerox.toolz.shortcuts.ToolShortcutDefinitions.findByRoute(tool.route)
    }
    val spoofGate = rememberSpoofGate(tool.route, onNavigate)

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = DashShape.Sheet,
        containerColor = cs.surface,
        dragHandle = { SheetHandle() },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DashSpace.Xxl).padding(bottom = 48.dp),
        ) {
            Spacer(Modifier.height(DashSpace.S))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DashSpace.L),
                modifier = Modifier.padding(bottom = DashSpace.Xxl),
            ) {
                Box {
                    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                        Icon(tool.icon, null, tint = tool.color, modifier = Modifier.size(toolIconSizeForWell(64.dp)))
                    }
                    if (isRouteSandboxed(tool.route)) {
                        SpoofSandboxStar(Modifier.align(Alignment.TopEnd).padding(2.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(tool.titleRes),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(tool.descriptionRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant.copy(alpha = 0.72f),
                        fontWeight = FontWeight.Medium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Sandbox quick-fix: the header star alone was decorative; this
            // row reaches the same dialog long-press opens on grid/list cards.
            if (spoofGate.spoofed) {
                SheetActionRow(
                    onClick = {
                        vibrationManager?.vibrateTick()
                        spoofGate.openQuickFix()
                    },
                    color = cs.errorContainer.copy(alpha = 0.45f),
                    borderColor = cs.error.copy(alpha = 0.18f),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DashSpace.L)) {
                        ExpressiveSurface(Modifier.size(40.dp), CircleShape, color = cs.error.copy(alpha = 0.15f)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Science, null, tint = cs.error, modifier = Modifier.size(20.dp))
                            }
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.st_Dashboard_SandboxActive),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Black,
                                color = cs.onErrorContainer,
                            )
                            Text(
                                text = stringResource(R.string.st_Dashboard_SandboxDesc),
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onErrorContainer.copy(alpha = 0.62f),
                            )
                        }
                    }
                    Icon(Icons.Rounded.OpenInNew, null, tint = cs.error, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.height(DashSpace.M))
            }

            // Pin / unpin (previously plumbed into this sheet but never shown).
            SheetActionRow(
                onClick = {
                    vibrationManager?.vibrateTick()
                    onTogglePin()
                },
                color = cs.surfaceContainerHigh.copy(alpha = 0.6f),
                borderColor = cs.outlineVariant.copy(alpha = 0.18f),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DashSpace.L)) {
                    ExpressiveSurface(Modifier.size(40.dp), CircleShape, color = cs.primary.copy(alpha = 0.15f)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.PushPin, null,
                                tint = if (isPinned) cs.primary else cs.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(if (isPinned) R.string.st_Dashboard_UnpinTool else R.string.st_Dashboard_PinTool),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                            color = cs.onSurface,
                        )
                        Text(
                            text = stringResource(if (isPinned) R.string.st_Dashboard_PinnedQuickAccess else R.string.st_Dashboard_AddQuickAccess),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant.copy(alpha = 0.62f),
                        )
                    }
                }
                if (isPinned) {
                    Icon(Icons.Rounded.Check, null, tint = cs.primary, modifier = Modifier.size(20.dp))
                }
            }

            Spacer(Modifier.height(DashSpace.M))

            // Add to Home Screen (pinned shortcut). Hidden when the tool has
            // no shortcut definition — the row was previously a dead tap.
            if (shortcutDef != null) {
            SheetActionRow(
                onClick = {
                    vibrationManager?.vibrateTick()
                    shortcutDef?.let { def ->
                        com.frerox.toolz.shortcuts.ToolShortcutManager.requestPinShortcut(context, def)
                    }
                },
                color = cs.tertiaryContainer.copy(alpha = 0.45f),
                borderColor = cs.tertiary.copy(alpha = 0.18f),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DashSpace.L)) {
                    ExpressiveSurface(Modifier.size(40.dp), CircleShape, color = cs.tertiary.copy(alpha = 0.15f)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.AddToHomeScreen, null, tint = cs.tertiary, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column {
                        Text(
                            stringResource(R.string.st_Shortcut_AddToHome),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                            color = cs.onTertiaryContainer,
                        )
                        Text(
                            stringResource(R.string.st_Shortcut_AddToHome_Desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onTertiaryContainer.copy(alpha = 0.62f),
                        )
                    }
                }
                Icon(Icons.Rounded.OpenInNew, null, tint = cs.tertiary, modifier = Modifier.size(20.dp))
            }
            }

            Spacer(Modifier.height(DashSpace.M))

            ToolzExpressiveButton(
                onClick = { vibrationManager?.vibrateClick(); onNavigate(tool.route) },
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape = DashShape.Card,
            ) {
                Text(stringResource(R.string.st_Dashboard_OpenUtility), fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Spacer(Modifier.width(DashSpace.S))
                Icon(Icons.Rounded.ArrowOutward, null, modifier = Modifier.size(20.dp))
            }

            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(top = DashSpace.Xs)) {
                Text(stringResource(R.string.st_SearchScreen_ws_dl_dismiss), fontWeight = FontWeight.Black, color = cs.onSurfaceVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineSheet(onDismiss: () -> Unit, onGoOnline: () -> Unit) {
    val vibrationManager = LocalVibrationManager.current
    val cs = MaterialTheme.colorScheme
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = DashShape.Sheet,
        containerColor = cs.surface,
        dragHandle = { SheetHandle(bottom = DashSpace.S) },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DashSpace.Xxl).padding(bottom = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(DashSpace.L))
            ExpressiveSurface(Modifier.size(80.dp), DashShape.Card, color = cs.surfaceContainerHigh) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.CloudOff, null, modifier = Modifier.size(40.dp), tint = cs.primary)
                }
            }
            Spacer(Modifier.height(DashSpace.Xxl))
            Text(
                stringResource(R.string.st_DashboardScreen_w9x0),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(DashSpace.M))
            Text(
                stringResource(R.string.st_DashboardScreen_a7b9),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = cs.onSurfaceVariant,
                lineHeight = 24.sp,
            )
            Spacer(Modifier.height(DashSpace.Section))
            ToolzExpressiveButton(
                onClick = { vibrationManager?.vibrateClick(); onGoOnline() },
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape = DashShape.Card,
            ) {
                Icon(Icons.Rounded.Cloud, null)
                Spacer(Modifier.width(DashSpace.M))
                Text(stringResource(R.string.st_DashboardScreen_y1z2), fontWeight = FontWeight.Black, letterSpacing = 1.sp)
            }
            Spacer(Modifier.height(DashSpace.S))
            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(
                    stringResource(R.string.st_DashboardScreen_a3b4),
                    fontWeight = FontWeight.Black,
                    color = cs.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// PREVIEWS
// ─────────────────────────────────────────────────────────────────────────────

@Preview(name = "Dashboard — Light", showBackground = true, backgroundColor = 0xFFF8F9FA)
@Composable private fun DashboardPreviewLight() { ToolzTheme(darkTheme = false) { PreviewScaffold() } }

@Preview(
    name = "Dashboard — Dark", showBackground = true,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES or android.content.res.Configuration.UI_MODE_NIGHT_MASK,
)
@Composable private fun DashboardPreviewDark() { ToolzTheme(darkTheme = true) { PreviewScaffold() } }

@Composable
private fun PreviewScaffold() {
    val cats = listOf(
        ToolCategory(R.string.st_Dashboard_Cat_SmartFlow, listOf(
            ToolItem(R.string.st_Tool_AiAssistant, Icons.Rounded.AutoAwesome, "ai", R.string.st_Tool_AiAssistant_Desc, Color(0xFF8E24AA)),
            ToolItem(R.string.st_Tool_FocusFlow, Icons.Rounded.Toll, "focus", R.string.st_Tool_FocusFlow_Desc, Color(0xFF1976D2)),
            ToolItem(R.string.st_Tool_TodoList, Icons.Rounded.TaskAlt, "todo", R.string.st_Tool_TodoList_Desc, Color(0xFF43A047)),
            ToolItem(R.string.st_Tool_Notepad, Icons.Rounded.Description, "note", R.string.st_Tool_Notepad_Desc, Color(0xFFFDD835)),
        )),
        ToolCategory(R.string.st_Dashboard_Cat_Sensors, listOf(
            ToolItem(R.string.st_Tool_Compass, Icons.Rounded.Explore, "compass", R.string.st_Tool_Compass_Desc, Color(0xFF00897B)),
            ToolItem(R.string.st_Tool_Speedometer, Icons.Rounded.Speed, "speed", R.string.st_Tool_Speedometer_Desc, Color(0xFF1976D2)),
            ToolItem(R.string.st_Tool_BubbleLevel, Icons.Rounded.Architecture, "level", R.string.st_Tool_BubbleLevel_Desc, Color(0xFF7CB342)),
            ToolItem(R.string.st_Tool_Altimeter, Icons.Rounded.Terrain, "alt", R.string.st_Tool_Altimeter_Desc, Color(0xFF795548)),
        )),
    )
    // Preview-only view toggle state so AllToolsHeader's button is wired
    // (it was a no-op lambda with a fixed "DEFAULT" label).
    var previewView by rememberSaveable { mutableStateOf("DEFAULT") }
    val previewListState = rememberLazyListState()
    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxSize()) {
            DashboardTopBar(
                searchQuery = "",
                onSearchChange = {},
                isAiSearching = false,
                isAiThinking = false,
                aiResponse = null,
                aiRoutes = emptyList(),
                onNavigate = {},
                onTransferToAi = {},
                categories = cats,
                offlineState = OfflineState.ONLINE,
                onSettingsClick = {},
            )
            LazyColumn(
                state = previewListState,
                modifier = Modifier
                    .weight(1f)
                    .fadingEdges(previewListState, top = 0.dp, bottom = DashSpace.Section),
                contentPadding = PaddingValues(horizontal = DashSpace.Xl, vertical = DashSpace.S),
            ) {
                item { DashboardHeader("Explorer", OfflineState.ONLINE, {}, {}) }
                item {
                    StatsRow(
                        DashboardStats(
                            batteryLevel = 72,
                            isBatteryCharging = true,
                            storageUsedPercentage = 0.6f,
                            storageAvailableGb = 28.4,
                        ), {}
                    )
                }
                item {
                    AllToolsHeader(
                        totalTools = cats.sumOf { it.items.size },
                        currentView = previewView,
                        onViewToggle = {
                            previewView = if (previewView == "LIST") "DEFAULT" else "LIST"
                        },
                    )
                }
                cats.forEach { cat ->
                    item { SectionHeader(stringResource(cat.titleRes)) }
                    item {
                        if (previewView == "LIST") {
                            ToolListSection(cat.items, {})
                        } else {
                            ToolGridSection(cat.items, {})
                        }
                    }
                }
                item { Spacer(Modifier.height(120.dp)) }
            }
        }
        // Static pill preview
        ExpressiveSurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = DashSpace.Xl)
                .fillMaxWidth()
                .height(88.dp),
            shape = DashShape.Pill,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
            tonalElevation = 12.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = DashSpace.L),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExpressiveSurface(Modifier.size(48.dp), DashShape.Tile, color = MaterialTheme.colorScheme.primaryContainer) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.AutoAwesome, null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(Modifier.width(DashSpace.M))
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.st_Dashboard_TalkToAi), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Black)
                    Text(
                        stringResource(R.string.st_Dashboard_AiAssistant),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Icon(
                    Icons.Rounded.ArrowOutward, null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
            }
        }
    }
}