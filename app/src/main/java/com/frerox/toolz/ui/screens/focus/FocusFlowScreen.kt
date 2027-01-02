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

package com.frerox.toolz.ui.screens.focus

import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import coil3.compose.rememberAsyncImagePainter
import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R
import com.frerox.toolz.data.focus.AppCategory
import com.frerox.toolz.data.focus.AppUsageInfo
import com.frerox.toolz.data.focus.FocusEnforcementState
import com.frerox.toolz.data.focus.FocusPermissionChecks
import com.frerox.toolz.data.focus.suggestLimitMinutes
import com.frerox.toolz.ui.components.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.toolzBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * FocusFlowScreen — Refined iteration focusing on stabilization and performance.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FocusFlowScreen(
    onNavigateBack: () -> Unit,
    viewModel: FocusFlowViewModel = hiltViewModel(),
) {
    val usageStats        by viewModel.combinedUsageStats.collectAsState(initial = emptyList())
    val productivityScore by viewModel.productivityScore.collectAsState()
    val isWeekly          by viewModel.isWeekly.collectAsState()
    val isAiClassifying   by viewModel.isAiClassifying.collectAsState()
    val aiClassifiedPkgs  by viewModel.aiClassifiedPackages.collectAsState()
    val hasUsagePermission by viewModel.hasUsagePermission.collectAsState()
    val top5Apps          by viewModel.top5Apps.collectAsState()
    val blockedApps       by viewModel.blockedApps.collectAsState()
    val offlineModeEnabled by viewModel.offlineModeEnabled.collectAsState(initial = false)
    val focusSession       by viewModel.focusSession.collectAsState()
    val sessionError       by viewModel.sessionError.collectAsState()

    val performanceMode   = LocalPerformanceMode.current
    val haptic            = rememberToolzHapticFeedback()
    val context           = LocalContext.current
    val scope             = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val a11yLiveConnected by FocusEnforcementState.accessibilityConnected.collectAsState()
    var canDrawOverlays         by remember { mutableStateOf(FocusPermissionChecks.canDrawOverlaysSafe(context)) }
    var isAccessibilityEnabled  by remember { mutableStateOf(FocusPermissionChecks.isFocusAccessibilityEnabled(context)) }
    val showA11yBanner = !isAccessibilityEnabled && !a11yLiveConnected
    var selectedAppForSettings  by remember { mutableStateOf<AppUsageInfo?>(null) }
    var appToRename             by remember { mutableStateOf<AppUsageInfo?>(null) }
    var showWeeklySheet         by remember { mutableStateOf(false) }
    var showTipsSheet           by remember { mutableStateOf(false) }
    var showSessionPicker       by remember { mutableStateOf(false) }
    var showResetAllConfirm     by remember { mutableStateOf(false) }
    var showOverflow            by remember { mutableStateOf(false) }

    // Weekly bars are warmed in the ViewModel on init: collect (instant) instead of
    // computing IPC + JSON per composition.
    val weeklyLocalStats by viewModel.weeklyBars.collectAsState()
    val weeklyBarsLoading by viewModel.weeklyBarsLoading.collectAsState()
    val weekSummary by viewModel.weekSummary.collectAsState()
    val focusStreakDays by viewModel.focusStreakDays.collectAsState()
    val selectedWeeklyDayIndex by viewModel.selectedWeeklyDayIndex.collectAsState()
    val filteredUsageStats by viewModel.filteredUsageStats.collectAsState()
    val categoryFilter by viewModel.categoryFilter.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    var showSearchBar by remember { mutableStateOf(false) }

    val overlayRequiredMsg = stringResource(R.string.focus_flow_err_overlay_required)
    val a11yRequiredMsg = stringResource(R.string.focus_flow_err_a11y_required)
    val invalidDurationMsg = stringResource(R.string.focus_flow_err_invalid_duration)

    val lifecycleEvent = rememberLifecycleEvent()
    LaunchedEffect(lifecycleEvent) {
        if (lifecycleEvent == Lifecycle.Event.ON_RESUME) {
            isAccessibilityEnabled = FocusPermissionChecks.isFocusAccessibilityEnabled(context)
            canDrawOverlays = FocusPermissionChecks.canDrawOverlaysSafe(context)
            viewModel.refreshStats()
        }
    }
    LaunchedEffect(a11yLiveConnected) {
        if (a11yLiveConnected) {
            isAccessibilityEnabled = true
        }
    }

    LaunchedEffect(focusSession.state) {
        if (focusSession.state == FocusSessionState.COMPLETED) {
            haptic.success()
        }
    }

    LaunchedEffect(sessionError, overlayRequiredMsg, a11yRequiredMsg, invalidDurationMsg) {
        when (sessionError) {
            "usage_required" -> {
                snackbarHostState.showSnackbar(context.getString(R.string.snackbar_usage_access_required))
                viewModel.consumeSessionError()
            }
            "service_not_ready" -> {
                snackbarHostState.showSnackbar(context.getString(R.string.snackbar_timer_not_ready))
                viewModel.consumeSessionError()
            }
            "overlay_required" -> {
                snackbarHostState.showSnackbar(overlayRequiredMsg)
                viewModel.consumeSessionError()
            }
            "a11y_required" -> {
                snackbarHostState.showSnackbar(a11yRequiredMsg)
                viewModel.consumeSessionError()
            }
            "invalid_duration" -> {
                snackbarHostState.showSnackbar(invalidDurationMsg)
                viewModel.consumeSessionError()
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ExpressiveTopAppBar(
                title = stringResource(R.string.st_FocusFlowScreen_8f1a),
                subtitle = if (isWeekly) stringResource(R.string.st_FocusFlowScreen_3d5b) else stringResource(R.string.st_FocusFlowScreen_9e2c),
                navigationIcon = {
                    ToolzTonalExpressiveIconButton(
                        onClick  = { onNavigateBack() },
                        modifier = Modifier.padding(8.dp),
                        shape    = SquircleShape
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (!offlineModeEnabled) {
                        AnimatedVisibility(
                            visible = isAiClassifying,
                            enter = fadeIn() + scaleIn(),
                            exit = fadeOut() + scaleOut(),
                        ) {
                            ExpressiveStatePill(
                                text = "AI",
                                icon = Icons.Rounded.AutoAwesome,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = !isAiClassifying,
                            enter = fadeIn() + scaleIn(spring(Spring.DampingRatioMediumBouncy)),
                            exit = fadeOut() + scaleOut(),
                        ) {
                            ToolzTonalExpressiveIconButton(
                                onClick = { viewModel.refreshAiCategories() },
                                shape = SquircleShape,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(0.55f)
                                )
                            ) {
                                Icon(
                                    Icons.Rounded.AutoAwesome, stringResource(R.string.st_FocusFlowScreen_1a2b),
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .padding(8.dp)
                            .size(40.dp)
                            .clip(SquircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .combinedClickable(
                                onClick = {
                                    scope.launch {
                                        viewModel.refreshStats()
                                        delay(500)
                                        haptic.success()
                                    }
                                },
                                // Kept for backward compat; discoverable path is the overflow menu.
                                onLongClick = {
                                    haptic.longClick()
                                    showResetAllConfirm = true
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Refresh, stringResource(R.string.st_FocusFlowScreen_7c4d), modifier = Modifier.size(20.dp))
                    }

                    Box(modifier = Modifier.padding(end = 8.dp)) {
                        ToolzTonalExpressiveIconButton(
                            onClick = { showOverflow = true },
                            shape = SquircleShape
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                        }
                        ExpressiveDropdownMenu(
                            expanded = showOverflow,
                            onDismissRequest = { showOverflow = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.st_FocusFlowScreen_5d6e)) },
                                leadingIcon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null) },
                                onClick = {
                                    showOverflow = false
                                    haptic.longClick()
                                    showResetAllConfirm = true
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                largeFlexible = false,
                modifier = Modifier.statusBarsPadding()
            )
        },
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) { padding ->
        Box(Modifier.fillMaxSize().toolzBackground().padding(top = padding.calculateTopPadding())) {
            val mainListState = rememberLazyListState()
            LazyColumn(
                state = mainListState,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (performanceMode) Modifier
                        else Modifier.fadingEdges(listState = mainListState, top = 20.dp, bottom = 28.dp)
                    ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!hasUsagePermission) {
                    item {
                        UsagePermissionBanner(
                            onGrantClick = {
                                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                            }
                        )
                    }
                }

                if (!canDrawOverlays) {
                    item(key = "overlay_perm_banner") {
                        PermissionBanner(
                            canDrawOverlays = false,
                            onResolveClick = {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}"),
                                    )
                                )
                            },
                        )
                    }
                }

                if (showA11yBanner) {
                    item(key = "a11y_perm_banner") {
                        PermissionBanner(
                            canDrawOverlays = true,
                            onResolveClick = {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            },
                        )
                    }
                }

                item {
                    FocusSessionHeader(
                        score = productivityScore,
                        session = focusSession,
                        blockedApps = blockedApps,
                        performanceMode = performanceMode,
                        offlineModeEnabled = offlineModeEnabled,
                        onStartClick = { showSessionPicker = true },
                        onPauseResumeClick = { viewModel.togglePauseFocusSession() },
                        onCancelClick = { viewModel.cancelFocusSession() },
                        onCompletedDismiss = { viewModel.dismissCompletedSession() },
                        onTipsLongClick = { showTipsSheet = true },
                        onDetailsClick = {
                            val intent = Intent(context, com.frerox.toolz.MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra("navigate_to", "pomodoro")
                            }
                            context.startActivity(intent)
                        }
                    )
                }

                item {
                    // Weekly counter == weekly chart source (trailing-7-day bars).
                    // "…" while the prewarmed load is still in flight; never a wrong number.
                    val weeklyTotal = weeklyLocalStats.sumOf { it.totalMillis }
                    val weeklyReady = weeklyLocalStats.isNotEmpty() || !weeklyBarsLoading
                    val totalTime = if (isWeekly) {
                        if (weeklyReady) weeklyTotal else -1L
                    } else {
                        usageStats.sumOf { it.usageTimeMillis }
                    }
                    val timeText = when {
                        totalTime < 0L -> "…"
                        totalTime / 3_600_000 > 0 -> "${totalTime / 3_600_000}h ${(totalTime % 3_600_000) / 60_000}m"
                        else -> "${(totalTime % 3_600_000) / 60_000}m"
                    }
                    
                    val appsCount = if (isWeekly) {
                        // Sum of unique packages across all days in weekly stats or just usageStats.size
                        usageStats.size 
                    } else {
                        usageStats.size
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MetricCard(
                            label    = stringResource(R.string.st_FocusFlowScreen_i9j0),
                            value    = timeText,
                            icon     = Icons.Rounded.PhoneAndroid,
                            color    = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCard(
                            label    = stringResource(R.string.st_FocusFlowScreen_k1l2),
                            value    = "$appsCount",
                            icon     = Icons.Rounded.Apps,
                            color    = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (!isWeekly && top5Apps.isNotEmpty()) {
                    item {
                        val totalTime = usageStats.sumOf { it.usageTimeMillis }
                        Top5AppsSection(topApps = top5Apps, totalTime = totalTime)
                    }
                }

                val uncategorized = usageStats.filter { it.category == AppCategory.OTHER }
                if (uncategorized.isNotEmpty()) {
                    item {
                        UncategorizedAppsSection(
                            apps = uncategorized,
                            onClassify = { pkg, isProductive ->
                                viewModel.updateAppCategory(pkg, isProductive)
                            }
                        )
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        ExpressiveDivider(modifier = Modifier.alpha(0.06f), color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.st_FocusFlowScreen_o5p6),
                                modifier = Modifier.padding(horizontal = 4.dp),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            AnimatedSegmentedToggle(
                                options = listOf(
                                    stringResource(R.string.st_FocusFlowScreen_q7r8),
                                    stringResource(R.string.st_FocusFlowScreen_s9t0),
                                ),
                                selectedIndex = if (isWeekly) 1 else 0,
                                onSelect = { index ->
                                    haptic.tick()
                                    viewModel.toggleWeekly(index == 1)
                                },
                                modifier = Modifier.width(176.dp),
                            )
                        }
                    }
                }

                item {
                    AnimatedContent(
                        targetState = isWeekly,
                        transitionSpec = {
                            val dir = if (targetState) 1 else -1
                            (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                                slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it / 12 * dir })
                                .togetherWith(
                                    fadeOut(tween(150)) +
                                        slideOutHorizontally(tween(180)) { -it / 16 * dir }
                                ) using SizeTransform(clip = false)
                        },
                        label = "analytics_switch"
                    ) { weekly ->
                        if (weekly) {
                            WeeklySummaryCard(
                                stats = usageStats,
                                weeklyLocalStats = weeklyLocalStats,
                                summary = weekSummary,
                                streakDays = focusStreakDays,
                                selectedDayIndex = selectedWeeklyDayIndex,
                                onSelectDay = {
                                    haptic.tick()
                                    viewModel.selectWeeklyDay(it)
                                },
                                onOpenAppSettings = { pkg ->
                                    usageStats.find { it.packageName == pkg }?.let {
                                        selectedAppForSettings = it
                                    }
                                },
                                onClick = {
                                    haptic.click()
                                    showWeeklySheet = true
                                },
                            )
                        } else {
                            DailyBreakdownCard(
                                stats = usageStats,
                                score = productivityScore
                            )
                        }
                    }
                }

                val limitedApps = usageStats.filter { it.limitMillis != null && it.limitMillis > 0L }
                if (limitedApps.isNotEmpty()) {
                    item(key = "active_limits_section") {
                        ActiveLimitsSection(
                            apps = limitedApps,
                            onToggleEnabled = { pkg, enabled ->
                                haptic.tick()
                                viewModel.toggleAppLimitEnabled(pkg, enabled)
                            },
                            onAppClick = { selectedAppForSettings = it },
                        )
                    }
                }

                if (usageStats.isNotEmpty()) {
                    item(key = "filter_sort_bar") {
                        UsageFilterAndSortBar(
                            categoryFilter = categoryFilter,
                            sortOrder = sortOrder,
                            searchQuery = searchQuery,
                            showSearchBar = showSearchBar,
                            onToggleSearch = {
                                showSearchBar = !showSearchBar
                                if (!showSearchBar) viewModel.setSearchQuery("")
                            },
                            onSearchChange = { viewModel.setSearchQuery(it) },
                            onFilterSelect = {
                                haptic.tick()
                                viewModel.setCategoryFilter(it)
                            },
                            onSortSelect = {
                                haptic.tick()
                                viewModel.setSortOrder(it)
                            },
                        )
                    }
                }

                if (usageStats.isEmpty()) {
                    item {
                        Box(
                            Modifier.fillMaxWidth().padding(top = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 32.dp)) {
                                ExpressiveSurface(
                                    shape  = SquircleShape,
                                    color  = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.size(100.dp),
                                ) {
                                    Icon(
                                        if (!hasUsagePermission) Icons.Rounded.Lock else Icons.Rounded.TimerOff, null,
                                        modifier = Modifier.padding(24.dp),
                                        tint     = MaterialTheme.colorScheme.outline,
                                    )
                                }
                                Spacer(Modifier.height(24.dp))
                                Text(
                                    if (!hasUsagePermission) stringResource(R.string.st_FocusFlowScreen_u1v2) else stringResource(R.string.st_FocusFlowScreen_w3x4),
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    if (!hasUsagePermission)
                                        stringResource(R.string.st_FocusFlowScreen_y5z6)
                                    else
                                        stringResource(R.string.st_FocusFlowScreen_a7b8),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 20.sp
                                )

                                // Grant action only makes sense when permission is missing.
                                // When granted but empty (fresh device), show guidance text only.
                                if (!hasUsagePermission) {
                                    Spacer(Modifier.height(24.dp))
                                    ToolzExpressiveButton(
                                        onClick = {
                                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                        },
                                        shape = SquircleShape
                                    ) {
                                        Text(stringResource(R.string.st_FocusFlowScreen_c9d0), fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }

                if (usageStats.isNotEmpty() && filteredUsageStats.isEmpty()) {
                    item(key = "filter_empty_state") {
                        ExpressiveSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = SquircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    stringResource(R.string.focus_no_filter_matches),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    stringResource(R.string.focus_no_filter_matches_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(14.dp))
                                ToolzExpressiveTextButton(
                                    onClick = {
                                        viewModel.setCategoryFilter(FocusCategoryFilter.ALL)
                                        viewModel.setSearchQuery("")
                                        showSearchBar = false
                                    }
                                ) {
                                    Text(stringResource(R.string.focus_clear_filter))
                                }
                            }
                        }
                    }
                }

                items(filteredUsageStats, key = { it.packageName }) { info ->
                    EnhancedUsageItem(
                        info            = info,
                        isAiClassified  = info.packageName in aiClassifiedPkgs,
                        onClick         = { selectedAppForSettings = info },
                        onLongClick     = { appToRename = info },
                        onQuickLimit    = { viewModel.setAppLimit(info.packageName, it) },
                        modifier        = Modifier.animateItem(
                            fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            fadeOutSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            placementSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ),
                    )
                }

                item { Spacer(Modifier.height(80.dp)) }
            }
        }

        selectedAppForSettings?.let { app ->
            FocusAppSettingsSheet(
                app             = app,
                isSessionRunning = focusSession.state == FocusSessionState.RUNNING,
                onDismiss       = { selectedAppForSettings = null },
                onSaveLimit     = { minutes ->
                    if (minutes > 0) viewModel.setAppLimit(app.packageName, minutes)
                    else viewModel.removeAppLimit(app.packageName)
                },
                onToggleLimitEnabled = { enabled ->
                    viewModel.toggleAppLimitEnabled(app.packageName, enabled)
                },
                onToggleManualBlock = { blocked ->
                    haptic.click()
                    viewModel.toggleManualBlock(app.packageName, blocked)
                },
                onSnooze5m      = {
                    viewModel.snoozeApp(app.packageName, 5)
                    selectedAppForSettings = null
                },
                onUpdateCategory = { isProductive ->
                    viewModel.updateAppCategory(app.packageName, isProductive)
                },
                onResetApp = {
                    haptic.tick()
                    viewModel.resetAppSettings(app.packageName)
                },
            )
        }

        if (showWeeklySheet) {
            WeeklyDetailedSheet(
                viewModel = viewModel,
                initialDayIndex = selectedWeeklyDayIndex,
                onOpenAppSettings = { pkg ->
                    usageStats.find { it.packageName == pkg }?.let {
                        showWeeklySheet = false
                        selectedAppForSettings = it
                    }
                },
                onDismiss = { showWeeklySheet = false }
            )
        }

        if (showTipsSheet) {
            ScreenTipsSheet(
                viewModel = viewModel,
                onDismiss = { showTipsSheet = false }
            )
        }

        if (showSessionPicker) {
            FocusSessionPickerSheet(
                onDismiss = { showSessionPicker = false },
                onStart = { minutes ->
                    haptic.success()
                    viewModel.startFocusSession(minutes)
                    showSessionPicker = false
                },
            )
        }

        appToRename?.let { app ->
            var nameInput by remember(app.packageName) { mutableStateOf(app.appName) }
            com.frerox.toolz.ui.components.ExpressiveAlertDialog(
                onDismissRequest = { appToRename = null },
                containerColor   = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape            = SquircleShape,
                icon             = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                title            = { Text(stringResource(R.string.st_FocusFlowScreen_5f6e)) },
                text             = {
                    ExpressiveOutlinedTextField(
                        value         = nameInput,
                        onValueChange = { nameInput = it },
                        label         = { Text(stringResource(R.string.st_FocusFlowScreen_2b8a)) },
                        modifier      = Modifier.fillMaxWidth(),
                        singleLine    = true,
                        shape         = SmallExpressiveShape,
                    )
                },
                confirmButton = {
                    ToolzExpressiveButton(
                        onClick = {
                            if (nameInput.isNotBlank()) viewModel.renameApp(app.packageName, nameInput.trim())
                            appToRename = null
                        },
                        shape = SquircleShape,
                    ) { Text(stringResource(R.string.st_FocusFlowScreen_4d9c)) }
                },
                dismissButton = {
                    ToolzExpressiveTextButton(onClick = { appToRename = null }) {
                        Text(stringResource(R.string.st_FocusFlowScreen_6a1b))
                    }
                },
            )
        }

        if (showResetAllConfirm) {
            com.frerox.toolz.ui.components.ExpressiveAlertDialog(
                onDismissRequest = { showResetAllConfirm = false },
                icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                title = { Text(stringResource(R.string.st_FocusFlowScreen_1b2c)) },
                text = { Text(stringResource(R.string.st_FocusFlowScreen_3c4d)) },
                confirmButton = {
                    ToolzExpressiveButton(
                        onClick = {
                            viewModel.resetAllFocusData()
                            showResetAllConfirm = false
                        },
                        shape = SquircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text(stringResource(R.string.st_FocusFlowScreen_5d6e)) }
                },
                dismissButton = {
                    ToolzExpressiveTextButton(onClick = { showResetAllConfirm = false }) {
                        Text(stringResource(R.string.st_FocusFlowScreen_6a1b))
                    }
                },
                shape = SquircleShape,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Permission banners
// ─────────────────────────────────────────────────────────────

@Composable
private fun PermissionBanner(canDrawOverlays: Boolean, onResolveClick: () -> Unit) {
    com.frerox.toolz.ui.components.ExpressiveCard(
        onClick = onResolveClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.errorContainer,
        compactGlass = true,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ExpressiveSurface(
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.error,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (!canDrawOverlays) Icons.Rounded.Layers else Icons.Rounded.AccessibilityNew,
                        null,
                        tint = MaterialTheme.colorScheme.onError,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (!canDrawOverlays) stringResource(R.string.st_FocusFlowScreen_7e8f) else stringResource(R.string.st_FocusFlowScreen_9f0a),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    if (!canDrawOverlays) stringResource(R.string.st_FocusFlowScreen_a1b2)
                    else stringResource(R.string.st_FocusFlowScreen_c3d4),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun UsagePermissionBanner(onGrantClick: () -> Unit) {
    com.frerox.toolz.ui.components.ExpressiveCard(
        onClick = onGrantClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        compactGlass = true,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ExpressiveSurface(
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Visibility, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.st_FocusFlowScreen_e5f6),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    stringResource(R.string.st_FocusFlowScreen_g7h8),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Metric card
// ─────────────────────────────────────────────────────────────

@Composable
fun MetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
) {
    com.frerox.toolz.ui.components.ExpressiveCard(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        compactGlass = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Focus session header
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FocusSessionHeader(
    score: Int,
    session: FocusSessionUiState,
    blockedApps: List<AppUsageInfo>,
    performanceMode: Boolean,
    offlineModeEnabled: Boolean,
    onStartClick: () -> Unit,
    onPauseResumeClick: () -> Unit,
    onCancelClick: () -> Unit,
    onCompletedDismiss: () -> Unit,
    onTipsLongClick: () -> Unit,
    onDetailsClick: () -> Unit,
) {
    val successColor = Color(0xFF2E7D32)
    val warningColor = Color(0xFFB07A00)
    val errorColor = MaterialTheme.colorScheme.error
    val scoreAccentColor = when {
        score >= 70 -> successColor
        score >= 40 -> MaterialTheme.colorScheme.primary
        score >= 20 -> warningColor
        else -> errorColor
    }

    val isSessionActive = session.state == FocusSessionState.RUNNING || session.state == FocusSessionState.PAUSED
    val sessionAccentColor = MaterialTheme.colorScheme.primary

    val statusLabel = when {
        score >= 85 -> stringResource(R.string.st_FocusFlowScreen_q3r4)
        score >= 70 -> stringResource(R.string.st_FocusFlowScreen_s5t6)
        score >= 40 -> stringResource(R.string.st_FocusFlowScreen_u7v8)
        score >= 20 -> stringResource(R.string.st_FocusFlowScreen_w9x0)
        else -> stringResource(R.string.st_FocusFlowScreen_a1b3)
    }
    val supportLabel = when {
        score >= 70 -> stringResource(R.string.st_FocusFlowScreen_c3d5)
        score >= 40 -> stringResource(R.string.st_FocusFlowScreen_e5f7)
        else -> stringResource(R.string.st_FocusFlowScreen_g7h9)
    }

    val animatedScore by animateIntAsState(
        targetValue = score,
        animationSpec = if (performanceMode) snap() else tween(700, easing = FastOutSlowInEasing),
        label = "score",
    )
    val animatedScoreProgress by animateFloatAsState(
        targetValue = (score / 100f).coerceIn(0f, 1f),
        animationSpec = if (performanceMode) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "score_progress",
    )

    val sessionProgress = if (session.totalMillis > 0) {
        (1f - session.remainingMillis.toFloat() / session.totalMillis).coerceIn(0f, 1f)
    } else 0f

    val interactionSource = remember { MutableInteractionSource() }

    com.frerox.toolz.ui.components.ExpressiveCard(
        modifier = Modifier
            .fillMaxWidth()
            .expressiveMorphing(interactionSource)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { if (!isSessionActive) onStartClick() },
                onLongClick = onTipsLongClick,
            ),
        shape = RoundedCornerShape(28.dp),
        containerColor = if (isSessionActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.68f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(84.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val ringColor = if (isSessionActive) sessionAccentColor else scoreAccentColor
                    val ringProgress = if (isSessionActive) sessionProgress else animatedScoreProgress

                    com.frerox.toolz.ui.components.ExpressiveThickWavyCircularProgressIndicator(
                        progress = { ringProgress },
                        color = ringColor,
                        trackColor = ringColor.copy(alpha = 0.14f),
                        strokeWidth = 7.dp,
                        modifier = Modifier.fillMaxSize(),
                    )

                    if (isSessionActive) {
                        val remainingMin = (session.remainingMillis / 60_000L).toInt()
                        val remainingSec = ((session.remainingMillis % 60_000L) / 1000L).toInt()
                        Text(
                            String.format("%d:%02d", remainingMin, remainingSec),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    } else {
                        Text(
                            "$animatedScore%",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = scoreAccentColor,
                        )
                    }
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (session.state) {
                        FocusSessionState.RUNNING, FocusSessionState.PAUSED -> {
                            Text(
                                text = if (session.state == FocusSessionState.PAUSED) "Session paused" else "Focus session active",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${session.totalMillis / 60_000L} min block",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FocusSessionState.COMPLETED -> {
                            Text(
                                text = "Session complete",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Nice work staying on track.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FocusSessionState.IDLE -> {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = supportLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (isSessionActive && blockedApps.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Paused apps (${blockedApps.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (performanceMode) Modifier
                                else Modifier.horizontalFadingEdges(left = 10.dp, right = 18.dp)
                            ),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(blockedApps.take(10)) { app ->
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(MaterialTheme.colorScheme.surfaceContainer, SquircleShape)
                                    .padding(6.dp)
                            ) {
                                AppIcon(packageName = app.packageName, modifier = Modifier.fillMaxSize())
                            }
                        }
                        if (blockedApps.size > 10) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(MaterialTheme.colorScheme.surfaceContainer, SquircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("+${blockedApps.size - 10}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when (session.state) {
                    FocusSessionState.IDLE -> {
                        com.frerox.toolz.ui.components.ToolzExpressiveButton(
                            onClick = onStartClick,
                            shape = CapsuleShape,
                            modifier = Modifier.weight(1f).height(50.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.st_FocusFlowScreen_a1b3_v2), fontWeight = FontWeight.SemiBold)
                        }
                        if (!performanceMode && !offlineModeEnabled) {
                            ToolzTonalExpressiveIconButton(
                                onClick = onTipsLongClick,
                                shape = CircleShape,
                                modifier = Modifier.size(50.dp),
                            ) {
                                Icon(Icons.Rounded.Lightbulb, contentDescription = "Focus tips", modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    FocusSessionState.RUNNING, FocusSessionState.PAUSED -> {
                        com.frerox.toolz.ui.components.ToolzExpressiveButton(
                            onClick = onPauseResumeClick,
                            shape = CapsuleShape,
                            modifier = Modifier.weight(1f).height(50.dp),
                        ) {
                            Icon(
                                if (session.state == FocusSessionState.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (session.state == FocusSessionState.PAUSED) "Resume" else "Pause", fontWeight = FontWeight.SemiBold)
                        }
                        ToolzTonalExpressiveIconButton(
                            onClick = onDetailsClick,
                            shape = CircleShape,
                            modifier = Modifier.size(50.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open timer", modifier = Modifier.size(20.dp))
                        }
                        ToolzTonalExpressiveIconButton(
                            onClick = onCancelClick,
                            shape = CircleShape,
                            modifier = Modifier.size(50.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Stop session", modifier = Modifier.size(20.dp))
                        }
                    }
                    FocusSessionState.COMPLETED -> {
                        com.frerox.toolz.ui.components.ToolzExpressiveButton(
                            onClick = onCompletedDismiss,
                            shape = CapsuleShape,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) {
                            Icon(Icons.Rounded.Check, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.st_FocusFlowScreen_c3d5_v2), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Focus session picker
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusSessionPickerSheet(
    onDismiss: () -> Unit,
    onStart: (minutes: Int) -> Unit,
) {
    var selectedMinutes by remember { mutableIntStateOf(25) }
    val presets = listOf(15, 25, 45, 60)

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor   = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape            = ExtraLargeExpressiveShape,
        dragHandle = {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(32.dp, 3.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(0.18f), CircleShape))
            }
        },
    ) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 40.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ExpressiveSurface(
                    modifier = Modifier.size(48.dp),
                    shape = SquircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Bolt, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    }
                }
                Column {
                    Text(stringResource(R.string.st_FocusFlowScreen_e5f7_v2), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.st_FocusFlowScreen_g7h9_v2), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(24.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                presets.forEach { mins ->
                    val isSelected = selectedMinutes == mins
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainer,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "preset_bg_$mins",
                    )
                    val fg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                        animationSpec = tween(160),
                        label = "preset_fg_$mins",
                    )
                    ExpressiveSurface(
                        onClick = { selectedMinutes = mins },
                        modifier = Modifier
                            .weight(1f)
                            .height(68.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = bg,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = "$mins",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = fg,
                            )
                            Text(
                                text = stringResource(R.string.st_FocusFlowScreen_i9j1),
                                style = MaterialTheme.typography.labelSmall,
                                color = fg.copy(alpha = if (isSelected) 0.9f else 0.7f),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            ToolzExpressiveButton(
                onClick = { onStart(selectedMinutes) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = SquircleShape,
            ) {
                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Start session", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Uncategorized apps
// ─────────────────────────────────────────────────────────────

@Composable
private fun UncategorizedAppsSection(
    apps: List<AppUsageInfo>,
    onClassify: (packageName: String, isProductive: Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.st_FocusFlowScreen_m3n4),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ExpressiveStatePill(
                text = "${apps.size}",
                icon = Icons.Rounded.Apps,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
        ExpressiveCarousel(
            items = apps,
            preferredItemWidth = 188.dp,
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) { app ->
            ExpressiveSurface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.width(188.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppIcon(packageName = app.packageName, modifier = Modifier.size(28.dp))
                        Text(
                            app.appName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                            onClick = { onClassify(app.packageName, true) },
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = CapsuleShape,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text("Focus", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                        com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                            onClick = { onClassify(app.packageName, false) },
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = CapsuleShape,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                        ) {
                            Text("Distract", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Usage list item
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EnhancedUsageItem(
    info: AppUsageInfo,
    isAiClassified: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onQuickLimit: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hours = info.usageTimeMillis / 3_600_000
    val minutes = (info.usageTimeMillis % 3_600_000) / 60_000
    val timeStr = if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"

    val limitProgress = info.limitMillis
        ?.takeIf { it > 0L }
        ?.let { info.usageTimeMillis.toFloat() / it }
        ?.coerceIn(0f, 1.2f)
    val barColor = when {
        limitProgress == null -> MaterialTheme.colorScheme.surfaceVariant
        limitProgress >= 1f -> MaterialTheme.colorScheme.error
        limitProgress >= 0.8f -> Color(0xFFB07A00)
        else -> MaterialTheme.colorScheme.primary
    }

    val suggestedLimitMinutes = remember(info.usageTimeMillis) {
        suggestLimitMinutes(info.usageTimeMillis)
    }

    ExpressiveSurface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        shape = RoundedCornerShape(20.dp),
        color = if (info.isBlocked) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.38f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Column {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier.size(44.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(packageName = info.packageName, modifier = Modifier.size(40.dp))
                }

                val context = LocalContext.current
                val isToolzApp = info.packageName == context.packageName
                val subtitleText = when {
                    info.isSnoozed -> stringResource(R.string.focus_snoozed_label)
                    info.isBlocked -> stringResource(R.string.focus_blocked_label)
                    info.limitMillis != null && !info.isLimitEnabled -> stringResource(R.string.focus_paused_label)
                    info.limitMillis != null -> "Limit ${formatFocusDuration(info.limitMillis)}"
                    isToolzApp -> "System"
                    info.category == AppCategory.TOOLZ -> "Focus"
                    info.category == AppCategory.DISTRACTION -> "Distraction"
                    else -> "Other"
                }
                val subtitleColor = when {
                    info.isBlocked -> MaterialTheme.colorScheme.error
                    info.isSnoozed -> MaterialTheme.colorScheme.tertiary
                    info.category == AppCategory.TOOLZ -> MaterialTheme.colorScheme.primary
                    info.category == AppCategory.DISTRACTION -> MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        info.appName,
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        maxLines = 1,
                    )
                }

                Text(
                    timeStr,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (info.isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }

            if (info.limitMillis != null && limitProgress != null) {
                val limitMinutes = info.limitMillis / 60_000
                Column(
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Daily limit ${limitMinutes}m",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = barColor,
                        )
                        Text(
                            text = "${(limitProgress * 100).toInt().coerceAtMost(120)}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (info.isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ToolzWavyLinearProgressIndicator(
                        progress = { limitProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(12.dp).clip(CircleShape),
                        color = barColor,
                        trackColor = barColor.copy(alpha = 0.1f),
                        strokeCap = StrokeCap.Round
                    )
                }
            } else if (info.category == AppCategory.DISTRACTION) {
                ExpressiveSurface(
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.04f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Timer, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
                            Text(
                                "Distraction",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        ToolzTonalExpressiveButton(
                            onClick = { onQuickLimit(suggestedLimitMinutes) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = CapsuleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.1f), contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text(
                                "Limit ${suggestedLimitMinutes}m",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DailyBreakdownCard(
    stats: List<AppUsageInfo>,
    score: Int
) {
    val totalTime = stats.sumOf { it.usageTimeMillis }
    val toolzTime = stats.filter { it.category == AppCategory.TOOLZ }.sumOf { it.usageTimeMillis }
    val distractionTime = stats.filter { it.category == AppCategory.DISTRACTION }.sumOf { it.usageTimeMillis }
    val otherTime = (totalTime - toolzTime - distractionTime).coerceAtLeast(0)

    val toolzFraction = if (totalTime > 0) toolzTime.toFloat() / totalTime else 0f
    val distractionFraction = if (totalTime > 0) distractionTime.toFloat() / totalTime else 0f
    val otherFraction = if (totalTime > 0) otherTime.toFloat() / totalTime else 0f

    com.frerox.toolz.ui.components.ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        compactGlass = true,
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                "Daily balance",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(CapsuleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                if (toolzFraction > 0f) {
                    Box(Modifier.fillMaxHeight().weight(toolzFraction).background(MaterialTheme.colorScheme.primary))
                }
                if (distractionFraction > 0f) {
                    Box(Modifier.fillMaxHeight().weight(distractionFraction).background(MaterialTheme.colorScheme.error))
                }
                if (otherFraction > 0f) {
                    Box(Modifier.fillMaxHeight().weight(otherFraction).background(MaterialTheme.colorScheme.outlineVariant))
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                LegendItem("Focus ${formatFocusDuration(toolzTime)}", MaterialTheme.colorScheme.primary)
                LegendItem("Distract ${formatFocusDuration(distractionTime)}", MaterialTheme.colorScheme.error)
                LegendItem("Other ${formatFocusDuration(otherTime)}", MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Active limits section
// ─────────────────────────────────────────────────────────────

@Composable
private fun ActiveLimitsSection(
    apps: List<AppUsageInfo>,
    onToggleEnabled: (String, Boolean) -> Unit,
    onAppClick: (AppUsageInfo) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.focus_limits_section_title),
            modifier = Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        apps.forEach { app ->
            val limitMs = app.limitMillis ?: 0L
            val usedMs = app.todayUsageTimeMillis
            val progress = if (limitMs > 0L) (usedMs.toFloat() / limitMs.toFloat()).coerceIn(0f, 1f) else 0f
            val isOver = app.isLimitEnabled && limitMs > 0L && usedMs >= limitMs

            com.frerox.toolz.ui.components.ExpressiveCard(
                onClick = { onAppClick(app) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                containerColor = if (isOver && !app.isSnoozed) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                compactGlass = true,
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ExpressiveSurface(
                            modifier = Modifier.size(40.dp),
                            shape = SmallExpressiveShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            AppIcon(packageName = app.packageName, modifier = Modifier.padding(6.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                val statusLabel = when {
                                    app.isSnoozed -> stringResource(R.string.focus_snoozed_label)
                                    !app.isLimitEnabled -> stringResource(R.string.focus_paused_label)
                                    isOver -> stringResource(R.string.focus_blocked_label)
                                    else -> null
                                }
                                if (statusLabel != null) {
                                    val statusColor = when {
                                        app.isSnoozed -> MaterialTheme.colorScheme.tertiary
                                        !app.isLimitEnabled -> MaterialTheme.colorScheme.outline
                                        else -> MaterialTheme.colorScheme.error
                                    }
                                    ExpressiveSurface(
                                        shape = CapsuleShape,
                                        color = statusColor.copy(alpha = 0.12f),
                                    ) {
                                        Text(
                                            text = statusLabel,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = statusColor,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${formatFocusDuration(usedMs)} / ${formatFocusDuration(limitMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isOver && !app.isSnoozed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        com.frerox.toolz.ui.components.ExpressiveSwitch(
                            checked = app.isLimitEnabled,
                            onCheckedChange = { onToggleEnabled(app.packageName, it) },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    ToolzWavyLinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CapsuleShape),
                        color = when {
                            !app.isLimitEnabled -> MaterialTheme.colorScheme.outline
                            app.isSnoozed -> MaterialTheme.colorScheme.tertiary
                            isOver -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Animated segmented toggle (no chips)
// ─────────────────────────────────────────────────────────────

@Composable
private fun AnimatedSegmentedToggle(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 42.dp,
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    val containerColor = if (liquidGlass) {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    com.frerox.toolz.ui.components.ExpressiveCard(
        modifier = modifier.height(height),
        shape = CapsuleShape,
        containerColor = containerColor,
        compactGlass = true,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            val count = options.size.coerceAtLeast(1)
            val segmentWidth = maxWidth / count
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * selectedIndex.coerceIn(0, count - 1),
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "segment_thumb",
            )
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(CapsuleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Row(modifier = Modifier.fillMaxSize()) {
                options.forEachIndexed { index, label ->
                    val isSelected = index == selectedIndex
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(180),
                        label = "segment_text_$index",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CapsuleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelect(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Filter & morphing search pill bar (no chips)
// ─────────────────────────────────────────────────────────────

@Composable
private fun UsageFilterAndSortBar(
    categoryFilter: FocusCategoryFilter,
    sortOrder: FocusSortOrder,
    searchQuery: String,
    showSearchBar: Boolean,
    onToggleSearch: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (FocusCategoryFilter) -> Unit,
    onSortSelect: (FocusSortOrder) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    var menuExpanded by remember { mutableStateOf(false) }
    val hasActiveFilter = categoryFilter != FocusCategoryFilter.ALL || sortOrder != FocusSortOrder.USAGE_DESC
    val liquidGlass = LocalLiquidGlassEnabled.current

    LaunchedEffect(showSearchBar) {
        if (showSearchBar) {
            delay(140)
            runCatching { focusRequester.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                )
            )
    ) {
        AnimatedContent(
            targetState = showSearchBar,
            transitionSpec = {
                (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                    scaleIn(initialScale = 0.94f, animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)))
                    .togetherWith(
                        fadeOut(tween(130)) + scaleOut(targetScale = 0.96f, animationSpec = tween(130))
                    ) using SizeTransform(clip = false)
            },
            label = "search_filter_morph",
        ) { expanded ->
            if (expanded) {
                ExpressiveSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = CapsuleShape,
                    color = if (liquidGlass) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        androidx.compose.foundation.text.BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester),
                            decorationBox = { innerTextField ->
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.focus_search_hint),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                innerTextField()
                            },
                        )
                        if (searchQuery.isNotEmpty()) {
                            ExpressiveIconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        ToolzTonalExpressiveIconButton(
                            onClick = onToggleSearch,
                            modifier = Modifier.size(36.dp),
                            shape = CircleShape,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close search",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExpressiveSurface(
                        onClick = onToggleSearch,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp),
                        shape = CapsuleShape,
                        color = if (liquidGlass) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.focus_search_hint),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        val filterBg by animateColorAsState(
                            targetValue = if (hasActiveFilter) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else if (liquidGlass) {
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            animationSpec = tween(220),
                            label = "filter_pill_bg",
                        )
                        val filterContent by animateColorAsState(
                            targetValue = if (hasActiveFilter) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                            animationSpec = tween(220),
                            label = "filter_pill_fg",
                        )
                        ExpressiveSurface(
                            onClick = { menuExpanded = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp),
                            shape = CapsuleShape,
                            color = filterBg,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = filterContent,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.focus_filter_btn),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = filterContent,
                                    maxLines = 1,
                                )
                                if (hasActiveFilter) {
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                        }

                        ExpressiveDropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            shape = RoundedCornerShape(20.dp),
                        ) {
                            Text(
                                text = "Show",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                            listOf(
                                FocusCategoryFilter.ALL to R.string.focus_filter_all,
                                FocusCategoryFilter.FOCUS to R.string.focus_filter_focus,
                                FocusCategoryFilter.DISTRACTION to R.string.focus_filter_distraction,
                                FocusCategoryFilter.LIMITED to R.string.focus_filter_limited,
                                FocusCategoryFilter.BLOCKED to R.string.focus_filter_blocked,
                            ).forEach { (filter, labelRes) ->
                                val selected = categoryFilter == filter
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(labelRes),
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    leadingIcon = if (selected) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
                                    } else null,
                                    onClick = {
                                        onFilterSelect(filter)
                                        menuExpanded = false
                                    },
                                )
                            }
                            ExpressiveDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                text = "Sort by",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                            listOf(
                                FocusSortOrder.USAGE_DESC to R.string.focus_sort_usage,
                                FocusSortOrder.NAME_ASC to R.string.focus_sort_name,
                                FocusSortOrder.LIMIT_FIRST to R.string.focus_sort_limit,
                            ).forEach { (order, labelRes) ->
                                val selected = sortOrder == order
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(labelRes),
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    leadingIcon = if (selected) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
                                    } else null,
                                    onClick = {
                                        onSortSelect(order)
                                        menuExpanded = false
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

private fun formatFocusDuration(ms: Long): String {
    val totalMin = (ms / 60_000L).coerceAtLeast(0L)
    val h = totalMin / 60L
    val m = totalMin % 60L
    return when {
        h > 0L && m > 0L -> "${h}h ${m}m"
        h > 0L -> "${h}h"
        else -> "${m}m"
    }
}

// ─────────────────────────────────────────────────────────────
//  Weekly summary card (liquid glass + M3 Expressive motion)
// ─────────────────────────────────────────────────────────────

@Composable
fun WeeklySummaryCard(
    stats: List<AppUsageInfo>,
    weeklyLocalStats: List<FocusFlowViewModel.DailyLocalStat>,
    summary: com.frerox.toolz.data.focus.WeekSummaryMetrics,
    streakDays: Int,
    selectedDayIndex: Int,
    onSelectDay: (Int) -> Unit,
    onOpenAppSettings: (String) -> Unit,
    onClick: () -> Unit,
) {
    val barsTotal = weeklyLocalStats.sumOf { it.totalMillis }
    val totalTime = barsTotal.takeIf { it > 0L } ?: stats.sumOf { it.usageTimeMillis }
    val clampedIndex = selectedDayIndex.coerceIn(0, (weeklyLocalStats.size - 1).coerceAtLeast(0))
    val selectedDay = weeklyLocalStats.getOrNull(clampedIndex)

    val weekFocusMs = weeklyLocalStats.sumOf { it.focusMillis }
    val weekDistrMs = weeklyLocalStats.sumOf { it.distractionMillis }
    val weekOtherMs = (totalTime - weekFocusMs - weekDistrMs).coerceAtLeast(0L)

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Header + headline total + optional real delta
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "7-day attention trend",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    summary.deltaPercent?.let { delta ->
                        val isDown = delta <= 0
                        val absDelta = kotlin.math.abs(delta)
                        val bg = if (isDown) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.errorContainer
                        val fg = if (isDown) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onErrorContainer
                        ExpressiveSurface(color = bg, shape = CapsuleShape) {
                            Text(
                                text = stringResource(
                                    R.string.focus_weekly_vs_last_week,
                                    absDelta,
                                    if (isDown) "less" else "more",
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = fg,
                            )
                        }
                    }
                }
                Text(
                    text = formatFocusDuration(totalTime),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            // Key summary metrics (open spaced row)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WeeklyStatPill(
                    label = stringResource(R.string.focus_weekly_daily_avg),
                    value = formatFocusDuration(summary.dailyAvgMs),
                    modifier = Modifier.weight(1f),
                )
                val peakLabel = weeklyLocalStats.getOrNull(summary.peakDayIndex)?.dayLabel ?: "-"
                WeeklyStatPill(
                    label = stringResource(R.string.focus_weekly_peak_day),
                    value = peakLabel,
                    modifier = Modifier.weight(1f),
                )
                if (streakDays > 0) {
                    WeeklyStatPill(
                        label = stringResource(R.string.focus_weekly_streak),
                        value = "${streakDays}d",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Interactive 7-day stacked bar chart
            if (weeklyLocalStats.isNotEmpty()) {
                val maxDayMillis = weeklyLocalStats.maxOf { it.totalMillis }.coerceAtLeast(1L)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(136.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        weeklyLocalStats.forEachIndexed { idx, day ->
                            val isSelected = idx == clampedIndex
                            val targetFraction = (day.totalMillis.toFloat() / maxDayMillis).coerceIn(0.08f, 1f)
                            val animatedFraction by animateFloatAsState(
                                targetValue = targetFraction,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                                label = "weekly_bar_$idx",
                            )
                            val barAlpha by animateFloatAsState(
                                targetValue = if (isSelected) 1f else 0.45f,
                                animationSpec = tween(200),
                                label = "weekly_bar_alpha_$idx",
                            )
                            val dTotal = day.totalMillis.coerceAtLeast(1L)
                            val fWeight = (day.focusMillis.toFloat() / dTotal).coerceAtLeast(0f)
                            val xWeight = (day.distractionMillis.toFloat() / dTotal).coerceAtLeast(0f)
                            val oWeight = (1f - fWeight - xWeight).coerceAtLeast(0f)

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.4f))
                                    .clickable { onSelectDay(idx) },
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(animatedFraction)
                                        .clip(RoundedCornerShape(14.dp))
                                        .alpha(barAlpha),
                                    verticalArrangement = Arrangement.Bottom,
                                ) {
                                    if (oWeight > 0f) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .weight(oWeight)
                                                .background(MaterialTheme.colorScheme.outlineVariant)
                                        )
                                    }
                                    if (xWeight > 0f) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .weight(xWeight)
                                                .background(MaterialTheme.colorScheme.error)
                                        )
                                    }
                                    if (fWeight > 0f) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .weight(fWeight)
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                    if (fWeight == 0f && xWeight == 0f && oWeight == 0f) {
                                        Box(
                                            Modifier
                                                .fillMaxSize()
                                                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        weeklyLocalStats.forEachIndexed { idx, day ->
                            val isSelected = idx == clampedIndex
                            val pillColor by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                animationSpec = tween(200),
                                label = "day_pill_$idx",
                            )
                            val textColor by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                animationSpec = tween(200),
                                label = "day_pill_txt_$idx",
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CapsuleShape)
                                    .background(pillColor)
                                    .clickable { onSelectDay(idx) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = day.dayLabel.ifBlank { day.date.take(3) },
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = textColor,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Animated selected-day breakdown
            if (selectedDay != null) {
                AnimatedContent(
                    targetState = selectedDay,
                    transitionSpec = {
                        (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                            slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it / 10 })
                            .togetherWith(fadeOut(tween(120))) using SizeTransform(clip = false)
                    },
                    label = "selected_day_card",
                ) { day ->
                    ExpressiveSurface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = day.date,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = formatFocusDuration(day.totalMillis),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (day.topAppsDetailed.isNotEmpty()) {
                                day.topAppsDetailed.take(3).forEach { (pkg, name, durationMs) ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = pkg.isNotBlank()) { onOpenAppSettings(pkg) }
                                            .padding(vertical = 4.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        if (pkg.isNotBlank()) {
                                            AppIcon(packageName = pkg, modifier = Modifier.size(26.dp))
                                        }
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = formatFocusDuration(durationMs),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "No app breakdown recorded for this day.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                LegendItem("Focus ${formatFocusDuration(weekFocusMs)}", MaterialTheme.colorScheme.primary)
                LegendItem("Distract ${formatFocusDuration(weekDistrMs)}", MaterialTheme.colorScheme.error)
                LegendItem("Other ${formatFocusDuration(weekOtherMs)}", MaterialTheme.colorScheme.outlineVariant)
            }

            com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = CapsuleShape,
            ) {
                Text(
                    stringResource(R.string.focus_weekly_view_full),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun WeeklyStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    com.frerox.toolz.ui.components.ExpressiveCard(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
        compactGlass = true,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun LegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.8f))
    }
}

// ─────────────────────────────────────────────────────────────
//  App icon loader
// ─────────────────────────────────────────────────────────────

@Composable
fun AppIcon(packageName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val iconState = produceState<Drawable?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            try { context.packageManager.getApplicationIcon(packageName) }
            catch (_: Exception) { null }
        }
    }
    if (iconState.value != null) {
        Image(
            painter          = rememberAsyncImagePainter(iconState.value),
            contentDescription = null,
            modifier         = modifier,
            contentScale     = ContentScale.Fit,
        )
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            Icon(
                Icons.Rounded.Android, null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Focus app settings bottom sheet
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusAppSettingsSheet(
    app: AppUsageInfo,
    isSessionRunning: Boolean = false,
    onDismiss: () -> Unit,
    onSaveLimit: (Long) -> Unit,
    onToggleLimitEnabled: (Boolean) -> Unit,
    onToggleManualBlock: (Boolean) -> Unit,
    onSnooze5m: () -> Unit,
    onUpdateCategory: (Boolean) -> Unit,
    onResetApp: () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialMinutes   = app.limitMillis?.div(60_000) ?: 0L
    var selectedHours    by remember(app.packageName, initialMinutes) { mutableStateOf((initialMinutes / 60).toInt()) }
    var selectedMins     by remember(app.packageName, initialMinutes) { mutableStateOf((initialMinutes % 60).toInt()) }
    var selectedCategory by remember(app.packageName, app.category) { mutableStateOf(app.category) }
    var isManuallyBlocked by remember(app.packageName, app.isManuallyBlocked) { mutableStateOf(app.isManuallyBlocked) }
    var showResetConfirm by remember { mutableStateOf(false) }
    val isCurrentlyProductive = selectedCategory == AppCategory.TOOLZ

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState       = sheetState,
        containerColor   = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape            = ExtraLargeExpressiveShape,
        dragHandle = {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(32.dp, 4.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(0.24f), CircleShape))
            }
        },
    ) {
        val appSheetScrollState = rememberScrollState()
        val performanceMode = LocalPerformanceMode.current
        Column(
            Modifier
                .fillMaxWidth()
                .then(
                    if (performanceMode) Modifier
                    else Modifier.fadingEdges(scrollState = appSheetScrollState, top = 16.dp, bottom = 28.dp)
                )
                .verticalScroll(appSheetScrollState)
                .padding(horizontal = 24.dp)
                .padding(bottom = 40.dp)
                .navigationBarsPadding()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ExpressiveSurface(
                    modifier = Modifier.size(56.dp),
                    shape    = SmallExpressiveShape,
                    color    = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    AppIcon(packageName = app.packageName, modifier = Modifier.padding(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(app.appName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                }
                ToolzTonalExpressiveIconButton(onClick = { showResetConfirm = true }, shape = SquircleShape) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = stringResource(R.string.st_FocusFlowScreen_7c4d), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(24.dp))

            Text(stringResource(R.string.st_FocusFlowScreen_m3n5), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(true to stringResource(R.string.st_FocusFlowScreen_e1f2), false to stringResource(R.string.st_FocusFlowScreen_g3h4)).forEach { (isProd, label) ->
                    val isSelected  = isCurrentlyProductive == isProd
                    val activeColor = if (isProd) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    
                    ToolzExpressiveButton(
                        onClick = {
                            selectedCategory = if (isProd) AppCategory.TOOLZ else AppCategory.DISTRACTION
                            onUpdateCategory(isProd)
                        },
                        modifier = Modifier.weight(1f).height(54.dp),
                        shape = SquircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) activeColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = if (isSelected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(if (isProd) Icons.Rounded.AddModerator else Icons.Rounded.Block, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            val context = LocalContext.current
            val isToolzApp = app.packageName == context.packageName

            if (!isToolzApp) {
                Spacer(Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AnimatedContent(
                        targetState = isManuallyBlocked,
                        transitionSpec = {
                            (fadeIn(tween(180)) + scaleIn(initialScale = 0.96f))
                                .togetherWith(fadeOut(tween(120)))
                        },
                        label = "manual_block_btn",
                    ) { blocked ->
                        val btnContainer = if (blocked) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.errorContainer
                        val btnContent = if (blocked) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onErrorContainer
                        com.frerox.toolz.ui.components.ToolzExpressiveButton(
                            onClick = {
                                val next = !blocked
                                isManuallyBlocked = next
                                onToggleManualBlock(next)
                            },
                            enabled = !isSessionRunning,
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                            shape = CapsuleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = btnContainer,
                                contentColor = btnContent,
                                disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                            ),
                        ) {
                            Icon(
                                imageVector = if (blocked) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(if (blocked) R.string.focus_unblock_app else R.string.focus_block_app),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    if (isSessionRunning) {
                        Text(
                            text = "Pause or end the focus session to block or unblock apps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            if (!isToolzApp) {
                if (app.limitMillis != null && app.limitMillis > 0L) {
                    com.frerox.toolz.ui.components.ExpressiveCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = SquircleShape,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        compactGlass = true,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.focus_enable_limit),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                            )
                            com.frerox.toolz.ui.components.ExpressiveSwitch(
                                checked = app.isLimitEnabled,
                                onCheckedChange = onToggleLimitEnabled,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                if (app.isBlocked) {
                    com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton(
                        onClick = onSnooze5m,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = SquircleShape,
                    ) {
                        Icon(Icons.Rounded.Snooze, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.focus_allow_5m_now), fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(16.dp))
                }
                Text(stringResource(R.string.st_FocusFlowScreen_k7l8), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                val suggestedMins = suggestLimitMinutes(app.todayUsageTimeMillis).toInt()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60, 120).forEach { mins ->
                        val isSelected  = (selectedHours * 60 + selectedMins) == mins
                        ToolzExpressiveButton(
                            onClick = { selectedHours = mins / 60; selectedMins = mins % 60 },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(0.12f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(if (mins < 60) "${mins}m" else "${mins / 60}h", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                    ToolzExpressiveButton(
                        onClick = {
                            selectedHours = 0
                            selectedMins = 0
                            onSaveLimit(0)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1.1f).height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(stringResource(R.string.st_FocusFlowScreen_i5j6), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(20.dp))

                ExpressiveSurface(
                    modifier = Modifier.fillMaxWidth().height(140.dp),
                    shape    = SquircleShape,
                    color    = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        ExpressiveSurface(
                            modifier = Modifier.fillMaxWidth(0.5f).height(48.dp),
                            color    = MaterialTheme.colorScheme.primary.copy(0.06f),
                            shape    = RoundedCornerShape(12.dp),
                        ) {}
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment     = Alignment.CenterVertically,
                        ) {
                            ScrollableNumberPicker(0..23, selectedHours, { selectedHours = it }, "h")
                            Text(":", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 16.dp).alpha(0.3f))
                            ScrollableNumberPicker(0..59, selectedMins, { selectedMins = it }, "m", formatTwoDigits = true)
                        }
                    }
                }

                Spacer(Modifier.height(28.dp))

                ToolzExpressiveButton(
                    onClick  = {
                        val totalMins = selectedHours * 60L + selectedMins
                        onSaveLimit(totalMins)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape    = SquircleShape,
                ) {
                    Text(stringResource(R.string.st_FocusFlowScreen_o1p2_v2), fontWeight = FontWeight.SemiBold)
                }
            } else {
                ExpressiveSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = SquircleShape,
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.tertiary)
                        Text(
                            "System application. Tracking and limits are restricted for core productivity tools.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                ToolzExpressiveButton(
                    onClick  = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape    = SquircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                ) {
                    Text(stringResource(R.string.st_FocusFlowScreen_q7r9), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showResetConfirm) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showResetConfirm = false },
            icon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null) },
            title = { Text(stringResource(R.string.st_FocusFlowScreen_s9t1)) },
            text = { Text("Clear all custom settings for ${app.appName}?") },
            confirmButton = {
                ToolzExpressiveTextButton(onClick = {
                    onResetApp()
                    showResetConfirm = false
                    onDismiss()
                }) { Text(stringResource(R.string.st_FocusFlowScreen_w3x5), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                ToolzExpressiveTextButton(onClick = { showResetConfirm = false }) { Text(stringResource(R.string.st_FocusFlowScreen_y5z7)) }
            },
            shape = SquircleShape
        )
    }
}

// ─────────────────────────────────────────────────────────────
//  Scrollable number picker
// ─────────────────────────────────────────────────────────────

@Composable
fun ScrollableNumberPicker(
    range: IntRange,
    selectedItem: Int,
    onItemSelected: (Int) -> Unit,
    label: String,
    formatTwoDigits: Boolean = false,
    visibleItemsCount: Int = 3,
) {
    val haptic = rememberToolzHapticFeedback()
    val items     = remember(range) { range.toList() }
    val itemHeight = 44.dp
    val listState  = rememberLazyListState(
        initialFirstVisibleItemIndex = items.indexOf(selectedItem).coerceAtLeast(0)
    )

    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress && listState.layoutInfo.visibleItemsInfo.isNotEmpty()) {
            val center   = listState.layoutInfo.viewportEndOffset / 2
            val closest  = listState.layoutInfo.visibleItemsInfo.minByOrNull {
                kotlin.math.abs((it.offset + it.size / 2) - center)
            } ?: return@LaunchedEffect
            val index = closest.index
            if (index in items.indices && items[index] != selectedItem) {
                onItemSelected(items[index])
                listState.animateScrollToItem(index)
                haptic.tick()
            }
        }
    }

    LaunchedEffect(selectedItem) {
        val index = items.indexOf(selectedItem)
        if (index >= 0 && !listState.isScrollInProgress) {
            listState.animateScrollToItem(index)
        }
    }

    Box(Modifier.height(itemHeight * visibleItemsCount).width(64.dp)) {
        LazyColumn(
            state          = listState,
            modifier       = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = itemHeight * (visibleItemsCount / 2)),
        ) {
            items(items) { item ->
                val isSelected = item == selectedItem
                val itemScale  by animateFloatAsState(
                    if (isSelected) 1.1f else 0.8f,
                    spring(Spring.DampingRatioMediumBouncy),
                    label = "scale",
                )
                val itemAlpha  by animateFloatAsState(
                    if (isSelected) 1f else 0.3f,
                    tween(150),
                    label = "alpha",
                )
                Box(
                    Modifier.height(itemHeight).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text       = if (formatTwoDigits) String.format("%02d", item) else item.toString(),
                            style      = MaterialTheme.typography.headlineSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color      = MaterialTheme.colorScheme.onSurface,
                            modifier   = Modifier.scale(itemScale).alpha(itemAlpha),
                        )
                        if (isSelected) {
                            Text(
                                text       = label,
                                style      = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color      = MaterialTheme.colorScheme.primary,
                                modifier   = Modifier.padding(start = 2.dp, bottom = 4.dp).alpha(itemAlpha),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun checkAccessibilityEnabled(context: android.content.Context): Boolean =
    FocusPermissionChecks.isFocusAccessibilityEnabled(context)

// ─────────────────────────────────────────────────────────────
//  Weekly detailed bottom sheet
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyDetailedSheet(
    viewModel: FocusFlowViewModel,
    initialDayIndex: Int,
    onOpenAppSettings: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val stats by viewModel.weeklyBars.collectAsState()
    val haptic = rememberToolzHapticFeedback()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedIdx by remember(stats.size, initialDayIndex) {
        mutableStateOf(initialDayIndex.coerceIn(0, (stats.size - 1).coerceAtLeast(0)))
    }
    var sheetFilterIndex by remember { mutableStateOf(0) }
    val sheetFilter = when (sheetFilterIndex) {
        1 -> FocusCategoryFilter.FOCUS
        2 -> FocusCategoryFilter.DISTRACTION
        else -> FocusCategoryFilter.ALL
    }
    val day = stats.getOrNull(selectedIdx)
    val liquidGlass = LocalLiquidGlassEnabled.current

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (liquidGlass) {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shape = ExtraLargeExpressiveShape,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp)
                .navigationBarsPadding()
        ) {
            Text(
                "Full week breakdown",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(18.dp))

            // Pill day selector (no chips)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stats.forEachIndexed { idx, item ->
                    val isSelected = idx == selectedIdx
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainer,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "sheet_day_bg_$idx",
                    )
                    val fg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(180),
                        label = "sheet_day_fg_$idx",
                    )
                    ExpressiveSurface(
                        onClick = {
                            haptic.tick()
                            selectedIdx = idx
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = bg,
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = item.dayLabel.ifBlank { item.date.take(3) }.take(2),
                                style = MaterialTheme.typography.labelSmall,
                                color = fg.copy(alpha = if (isSelected) 0.9f else 0.75f),
                                maxLines = 1,
                            )
                            Text(
                                text = item.dayNumber.ifBlank { item.date.takeLast(2).trim() },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = fg,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (day != null) {
                Spacer(Modifier.height(20.dp))
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    AnimatedContent(
                        targetState = day,
                        transitionSpec = {
                            (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                                slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it / 16 })
                                .togetherWith(fadeOut(tween(120)))
                        },
                        label = "sheet_day_header",
                    ) { activeDay ->
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Column {
                                    Text(
                                        text = activeDay.date,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = formatFocusDuration(activeDay.totalMillis),
                                        style = MaterialTheme.typography.displaySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }

                            val dTotal = activeDay.totalMillis.coerceAtLeast(1L)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(12.dp)
                                    .clip(CapsuleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            ) {
                                if (activeDay.focusMillis > 0L) {
                                    Box(Modifier.fillMaxHeight().weight(activeDay.focusMillis.toFloat() / dTotal).background(MaterialTheme.colorScheme.primary))
                                }
                                if (activeDay.distractionMillis > 0L) {
                                    Box(Modifier.fillMaxHeight().weight(activeDay.distractionMillis.toFloat() / dTotal).background(MaterialTheme.colorScheme.error))
                                }
                                if (activeDay.otherMillis > 0L) {
                                    Box(Modifier.fillMaxHeight().weight(activeDay.otherMillis.toFloat() / dTotal).background(MaterialTheme.colorScheme.outlineVariant))
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                LegendItem("Focus ${formatFocusDuration(activeDay.focusMillis)}", MaterialTheme.colorScheme.primary)
                                LegendItem("Distract ${formatFocusDuration(activeDay.distractionMillis)}", MaterialTheme.colorScheme.error)
                                LegendItem("Other ${formatFocusDuration(activeDay.otherMillis)}", MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }

                    // Connected pill segmented control (replaces chips)
                    AnimatedSegmentedToggle(
                        options = listOf(
                            stringResource(R.string.focus_filter_all),
                            stringResource(R.string.focus_filter_focus),
                            stringResource(R.string.focus_filter_distraction),
                        ),
                        selectedIndex = sheetFilterIndex,
                        onSelect = {
                            haptic.tick()
                            sheetFilterIndex = it
                        },
                        modifier = Modifier.fillMaxWidth(),
                        height = 46.dp,
                    )

                    val filteredApps = day.topAppsDetailed.filter { (pkg, _, _) ->
                        when (sheetFilter) {
                            FocusCategoryFilter.ALL -> true
                            FocusCategoryFilter.FOCUS -> pkg.isNotBlank() && viewModel.categoryForPackage(pkg) == AppCategory.TOOLZ
                            FocusCategoryFilter.DISTRACTION -> pkg.isNotBlank() && viewModel.categoryForPackage(pkg) == AppCategory.DISTRACTION
                            else -> true
                        }
                    }

                    val dTotal = day.totalMillis.coerceAtLeast(1L)
                    AnimatedContent(
                        targetState = filteredApps,
                        transitionSpec = {
                            fadeIn(spring(stiffness = Spring.StiffnessMediumLow))
                                .togetherWith(fadeOut(tween(120)))
                        },
                        label = "sheet_app_list",
                    ) { list ->
                        val weekListScrollState = rememberScrollState()
                        val performanceMode = LocalPerformanceMode.current
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp)
                                .then(
                                    if (performanceMode) Modifier
                                    else Modifier.fadingEdges(scrollState = weekListScrollState, top = 16.dp, bottom = 28.dp)
                                )
                                .verticalScroll(weekListScrollState),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (list.isEmpty()) {
                                ExpressiveSurface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                ) {
                                    Text(
                                        text = "No apps recorded for this filter.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(24.dp),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            } else {
                                list.forEach { (pkg, name, durationMs) ->
                                    val targetShare = (durationMs.toFloat() / dTotal).coerceIn(0f, 1f)
                                    val animShare by animateFloatAsState(
                                        targetValue = targetShare,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        label = "share_$pkg",
                                    )
                                    val isDistr = pkg.isNotBlank() && viewModel.categoryForPackage(pkg) == AppCategory.DISTRACTION
                                    ExpressiveSurface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable(enabled = pkg.isNotBlank()) { onOpenAppSettings(pkg) },
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        shape = RoundedCornerShape(18.dp),
                                    ) {
                                        Column(Modifier.padding(14.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                if (pkg.isNotBlank()) {
                                                    AppIcon(packageName = pkg, modifier = Modifier.size(32.dp))
                                                }
                                                Text(
                                                    text = name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Text(
                                                    text = formatFocusDuration(durationMs),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isDistr) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                                )
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            ToolzWavyLinearProgressIndicator(
                                                progress = { animShare },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(CapsuleShape),
                                                color = if (isDistr) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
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
    }
}

// ─────────────────────────────────────────────────────────────
//  Top 5 apps section
// ─────────────────────────────────────────────────────────────

@Composable
private fun Top5AppsSection(topApps: List<AppUsageInfo>, totalTime: Long) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Top usage",
            modifier = Modifier.padding(horizontal = 12.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ExpressiveSurface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                topApps.forEach { app ->
                    val h = app.usageTimeMillis / 3_600_000
                    val m = (app.usageTimeMillis % 3_600_000) / 60_000
                    val timeStr = if (h > 0) "${h}h ${m}m" else "${m}m"
                    val progress = if (totalTime > 0) app.usageTimeMillis.toFloat() / totalTime else 0f

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(Modifier.size(32.dp)) {
                            AppIcon(packageName = app.packageName, modifier = Modifier.fillMaxSize())
                        }
                        Column(Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    app.appName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    timeStr,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            ToolzWavyLinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Screen tips bottom sheet
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenTipsSheet(viewModel: FocusFlowViewModel, onDismiss: () -> Unit) {
    val insightsState by viewModel.insightsState.collectAsState()
    val isLoading by viewModel.isLoadingTips.collectAsState()
    val customInstructions by viewModel.customInstructions.collectAsState()
    val usageStats by viewModel.combinedUsageStats.collectAsState(initial = emptyList())
    val haptic = rememberToolzHapticFeedback()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val liquidGlass = LocalLiquidGlassEnabled.current

    var showInstructionsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.generateScreenTips()
    }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (liquidGlass) {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shape = ExtraLargeExpressiveShape,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Focus insights",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = (insightsState as? AiInsightsUiState.Ready)?.report?.timeframeLabel
                            ?: "Personalized from your real usage",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToolzTonalExpressiveIconButton(
                        onClick = {
                            haptic.tick()
                            showInstructionsDialog = true
                        },
                        shape = CircleShape,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Focus goals",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    ToolzTonalExpressiveIconButton(
                        onClick = {
                            haptic.click()
                            viewModel.generateScreenTips(forceRefresh = true)
                        },
                        enabled = !isLoading,
                        shape = CircleShape,
                        modifier = Modifier.size(44.dp),
                    ) {
                        if (isLoading) {
                            com.frerox.toolz.ui.components.ToolzWavyCircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh insights",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (customInstructions.isNotBlank()) {
                ExpressiveSurface(
                    onClick = { showInstructionsDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Flag,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = customInstructions,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = insightsState,
                transitionSpec = {
                    fadeIn(tween(220)).togetherWith(fadeOut(tween(150))) using SizeTransform(clip = false)
                },
                label = "insights_state",
            ) { state ->
                when (state) {
                    AiInsightsUiState.Idle, AiInsightsUiState.Loading -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            repeat(3) {
                                ExpressiveSurface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.55f)
                                                .height(14.dp)
                                                .clip(CapsuleShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(12.dp)
                                                .clip(CapsuleShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.8f)
                                                .height(12.dp)
                                                .clip(CapsuleShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f))
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Analyzing your app usage and limits…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            )
                        }
                    }

                    AiInsightsUiState.Offline -> {
                        InsightsStatusCard(
                            icon = Icons.Rounded.CloudOff,
                            title = "Offline mode is active",
                            body = "Turn off offline mode in settings to generate AI focus insights.",
                        )
                    }

                    AiInsightsUiState.MissingKey -> {
                        InsightsStatusCard(
                            icon = Icons.Rounded.Key,
                            title = "AI key not configured",
                            body = "Add a Groq API key in AI settings to enable personalized focus recommendations.",
                        )
                    }

                    is AiInsightsUiState.Error -> {
                        InsightsStatusCard(
                            icon = Icons.Rounded.ErrorOutline,
                            title = "Could not load insights",
                            body = state.message,
                            actionLabel = "Try again",
                            onAction = { viewModel.generateScreenTips(forceRefresh = true) },
                        )
                    }

                    is AiInsightsUiState.Ready -> {
                        val report = state.report
                        val insightsScrollState = rememberScrollState()
                        val performanceMode = LocalPerformanceMode.current
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 460.dp)
                                .then(
                                    if (performanceMode) Modifier
                                    else Modifier.fadingEdges(scrollState = insightsScrollState, top = 18.dp, bottom = 28.dp)
                                )
                                .verticalScroll(insightsScrollState),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ExpressiveSurface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = report.summary,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(18.dp),
                                )
                            }

                            report.tips.forEach { tip ->
                                val linkedApp = tip.packageName?.let { pkg ->
                                    usageStats.find { it.packageName == pkg }
                                }
                                ExpressiveSurface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            if (linkedApp != null) {
                                                AppIcon(
                                                    packageName = linkedApp.packageName,
                                                    modifier = Modifier.size(28.dp),
                                                )
                                            }
                                            Text(
                                                text = tip.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        Text(
                                            text = tip.action,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        if (tip.impact.isNotBlank()) {
                                            Text(
                                                text = tip.impact,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (linkedApp != null && tip.suggestedLimitMinutes != null) {
                                            val mins = tip.suggestedLimitMinutes
                                            val alreadyApplied = linkedApp.limitMillis == mins * 60_000L && linkedApp.isLimitEnabled
                                            com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                                                onClick = {
                                                    if (!alreadyApplied) {
                                                        haptic.success()
                                                        viewModel.setAppLimit(linkedApp.packageName, mins.toLong())
                                                    }
                                                },
                                                enabled = !alreadyApplied,
                                                shape = CapsuleShape,
                                                modifier = Modifier.padding(top = 4.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (alreadyApplied) Icons.Rounded.Check else Icons.Rounded.Timer,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    if (alreadyApplied) "Limit set (${mins}m)"
                                                    else "Set ${mins}m limit on ${linkedApp.appName}"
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
        }
    }

    if (showInstructionsDialog) {
        var textInput by remember(customInstructions) { mutableStateOf(customInstructions) }
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showInstructionsDialog = false },
            icon = { Icon(Icons.Rounded.Flag, contentDescription = null) },
            title = { Text("Focus goals") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.st_FocusFlowScreen_e1f3),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ExpressiveOutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        placeholder = { Text(stringResource(R.string.st_FocusFlowScreen_g3h5)) },
                        shape = RoundedCornerShape(16.dp),
                    )
                }
            },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveButton(
                    onClick = {
                        viewModel.setCustomInstructions(textInput.trim())
                        showInstructionsDialog = false
                        viewModel.generateScreenTips(forceRefresh = true)
                    },
                    shape = CapsuleShape,
                ) {
                    Text(stringResource(R.string.st_FocusFlowScreen_i5j7))
                }
            },
            dismissButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showInstructionsDialog = false }) {
                    Text(stringResource(R.string.st_FocusFlowScreen_k7l9))
                }
            },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}

@Composable
private fun InsightsStatusCard(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    ExpressiveSurface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ExpressiveSurface(
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                    onClick = onAction,
                    shape = CapsuleShape,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

val CapsuleShape = CircleShape
