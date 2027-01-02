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

@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class,
)

package com.frerox.toolz.ui.screens.notifications

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Launch
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.NotificationsPaused
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.frerox.toolz.R
import com.frerox.toolz.data.notifications.NotificationEntry
import com.frerox.toolz.data.notifications.NotificationGate
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ExpressivePulseIndicator
import com.frerox.toolz.ui.components.ExpressiveRefreshIndicator
import com.frerox.toolz.ui.components.ExpressiveSearchField
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.theme.toolzBackground
import com.frerox.toolz.util.shizuku.ShizukuHelper
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveDropdownMenu
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface

// ── Design tokens (shared with Clipboard) ───────────────────────────────────

private val ScreenGutter = 16.dp
private val OuterRadius = 20.dp
private val InnerRadius = 6.dp
private val SelectedRadius = 28.dp
private val SegmentGap = 2.dp
private val ControlHeight = 40.dp
private val CardPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 8.dp, bottom = 12.dp)

private fun <T> spatialSpring(): SpringSpec<T> = spring(dampingRatio = 0.82f, stiffness = 380f)
private fun <T> effectsSpring(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)
private fun <T> playfulSpring(): SpringSpec<T> = spring(dampingRatio = 0.55f, stiffness = 520f)

private fun segmentShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) OuterRadius else InnerRadius
    val bottom = if (index == count - 1) OuterRadius else InnerRadius
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

private data class TransientNotifMessage(
    val text: String,
    val undoable: Boolean = false,
)

private val RetentionPresets = listOf(1, 3, 7, 14, 30, 60, 90, 180, 365, 0)

private fun stepRetention(current: Int, up: Boolean): Int {
    fun rank(days: Int) = if (days == 0) Int.MAX_VALUE else days
    val sorted = RetentionPresets.sortedBy(::rank)
    return if (up) {
        sorted.firstOrNull { rank(it) > rank(current) } ?: current
    } else {
        sorted.lastOrNull { rank(it) < rank(current) } ?: current
    }
}

@Composable
private fun rememberNow(intervalMs: Long = 30_000L): Long {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(intervalMs)
            now = System.currentTimeMillis()
        }
    }
    return now
}

private fun formatRelativeTime(timestamp: Long, now: Long): String {
    val diff = (now - timestamp).coerceAtLeast(0L)
    return when {
        diff < 60_000L -> "Just now"
        diff < 3_600_000L -> "${diff / 60_000L}m ago"
        diff < 86_400_000L -> "${diff / 3_600_000L}h ago"
        else -> DateUtils.getRelativeTimeSpanString(
            timestamp,
            now,
            DateUtils.DAY_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE,
        ).toString()
    }
}

private fun formatFullDateTime(timestamp: Long): String =
    SimpleDateFormat("EEEE, MMM d 'at' HH:mm", Locale.getDefault()).format(Date(timestamp))

@Composable
fun NotificationVaultScreen(
    onNavigateBack: () -> Unit,
    viewModel: NotificationVaultViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val now = rememberNow()
    var refreshing by remember { mutableStateOf(false) }
    val pullState = rememberPullToRefreshState()
    val listState = rememberLazyListState()
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onScreenResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarQueue = remember { Channel<TransientNotifMessage>(Channel.UNLIMITED) }
    val haptic = rememberToolzHapticFeedback()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showStatus by rememberSaveable { mutableStateOf(false) }
    var showHiddenApps by rememberSaveable { mutableStateOf(false) }
    var showCategories by rememberSaveable { mutableStateOf(false) }
    var detailId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var showEmptyTrashDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteForeverDialog by rememberSaveable { mutableStateOf(false) }
    var pendingDeleteForeverId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showOverflow by rememberSaveable { mutableStateOf(false) }

    var copyFlashEntryId by remember { mutableStateOf<Long?>(null) }
    var copyFlashToken by remember { mutableIntStateOf(0) }
    LaunchedEffect(copyFlashEntryId, copyFlashToken) {
        if (copyFlashEntryId != null) {
            delay(1_400)
            copyFlashEntryId = null
        }
    }

    val detailEntry = remember(detailId, state.entries, state.spamEntries, state.trashed) {
        detailId?.let { id ->
            state.entries.firstOrNull { it.id == id }
                ?: state.spamEntries.firstOrNull { it.id == id }
                ?: state.trashed.firstOrNull { it.id == id }
        }
    }

    val undoLabel = stringResource(R.string.st_ClipboardScreen_action_undo)
    val undoLabelState by rememberUpdatedState(undoLabel)

    LaunchedEffect(refreshing) {
        if (!refreshing) return@LaunchedEffect
        viewModel.syncActiveNotifications(notify = false)
        delay(450)
        refreshing = false
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is NotificationEvent.Message) {
                if (event.type == NotificationMessage.COPIED && event.entryId != null) {
                    copyFlashEntryId = event.entryId
                    copyFlashToken += 1
                }
                val text = resolveNotificationMessage(event)
                if (text.isNotBlank()) {
                    snackbarQueue.trySend(
                        TransientNotifMessage(
                            text = text,
                            undoable = event.type == NotificationMessage.DELETED,
                        ),
                    )
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        for (item in snackbarQueue) {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = item.text,
                actionLabel = if (item.undoable) undoLabelState else null,
                duration = if (item.undoable) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (item.undoable && result == SnackbarResult.ActionPerformed) {
                viewModel.undoLastDelete()
            }
        }
    }

    BackHandler(enabled = state.isSelectionMode || state.showTrash || state.query.isNotEmpty()) {
        when {
            state.isSelectionMode -> viewModel.clearSelection()
            state.showTrash -> viewModel.setShowTrash(false)
            state.query.isNotEmpty() -> viewModel.onSearchQueryChanged("")
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .toolzBackground()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = {
            com.frerox.toolz.ui.components.ExpressiveTopAppBar(
                titleHorizontalAlignment = Alignment.Start,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    ExpressiveIconButton(
                        onClick = {
                            haptic.tick()
                            when {
                                state.isSelectionMode -> viewModel.clearSelection()
                                state.showTrash -> viewModel.setShowTrash(false)
                                else -> onNavigateBack()
                            }
                        },
                    ) {
                        Icon(
                            if (state.isSelectionMode) Icons.Rounded.Clear
                            else Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = when {
                                state.isSelectionMode -> "${state.selection.size} selected"
                                state.showTrash -> "Trash"
                                else -> stringResource(R.string.st_NotificationVaultScreen_v1)
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!state.isSelectionMode) {
                            val sub = when {
                                state.sandboxActive -> "Demo sandbox active"
                                state.showTrash -> "${state.trashed.size} trashed"
                                !state.settings.vaultEnabled -> "Capture paused"
                                state.gate.status == NotificationGate.Status.ACTIVE_PRIVILEGED -> "Live · Privileged"
                                state.gate.status == NotificationGate.Status.ACTIVE_STANDARD -> "Live · Standard"
                                else -> "Notification access needed"
                            }
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    if (state.isSelectionMode) {
                        val allSelected = state.visibleEntries.isNotEmpty() &&
                            state.selection.size == state.visibleEntries.size
                        ExpressiveIconButton(
                            onClick = {
                                haptic.click()
                                if (allSelected) viewModel.clearSelection() else viewModel.selectAllVisible()
                            },
                        ) {
                            Icon(
                                if (allSelected) Icons.Rounded.Close else Icons.Rounded.CheckCircle,
                                contentDescription = if (allSelected) "Clear selection" else "Select all",
                            )
                        }
                    } else {
                        if (!state.showTrash) {
                            BadgedBox(
                                badge = {
                                    if (state.trashed.isNotEmpty()) {
                                        Badge {
                                            Text(
                                                if (state.trashed.size > 99) "99+"
                                                else state.trashed.size.toString(),
                                            )
                                        }
                                    }
                                },
                            ) {
                                ExpressiveIconButton(
                                    onClick = {
                                        haptic.click()
                                        viewModel.setShowTrash(true)
                                    },
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Open trash",
                                    )
                                }
                            }
                        }
                        Box {
                            ExpressiveIconButton(onClick = { haptic.click(); showOverflow = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                            }
                            ExpressiveDropdownMenu(
                                expanded = showOverflow,
                                onDismissRequest = { showOverflow = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Select all") },
                                    leadingIcon = { Icon(Icons.Rounded.CheckCircle, null) },
                                    onClick = {
                                        showOverflow = false
                                        viewModel.selectAllVisible()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Settings") },
                                    leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                                    onClick = {
                                        showOverflow = false
                                        showSettings = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Status") },
                                    leadingIcon = { Icon(Icons.Rounded.Shield, null) },
                                    onClick = {
                                        showOverflow = false
                                        showStatus = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (state.settings.vaultEnabled) "Pause capture"
                                            else "Resume capture",
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (state.settings.vaultEnabled) Icons.Rounded.Pause
                                            else Icons.Rounded.PlayArrow,
                                            null,
                                        )
                                    },
                                    onClick = {
                                        showOverflow = false
                                        viewModel.setVaultEnabled(!state.settings.vaultEnabled)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Sync active notifications") },
                                    leadingIcon = { Icon(Icons.Rounded.Sync, null) },
                                    onClick = {
                                        showOverflow = false
                                        viewModel.syncActiveNotifications(notify = true)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Categories") },
                                    leadingIcon = { Icon(Icons.Rounded.Category, null) },
                                    onClick = {
                                        showOverflow = false
                                        showCategories = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Hidden apps (${state.hiddenApps.size})") },
                                    leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) },
                                    onClick = {
                                        showOverflow = false
                                        showHiddenApps = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Export JSON") },
                                    leadingIcon = { Icon(Icons.Rounded.Download, null) },
                                    onClick = {
                                        showOverflow = false
                                        viewModel.exportHistory {}
                                    },
                                )
                                ExpressiveDivider()
                                if (state.showTrash) {
                                    DropdownMenuItem(
                                        text = { Text("Empty trash") },
                                        leadingIcon = { Icon(Icons.Rounded.DeleteForever, null) },
                                        onClick = {
                                            showOverflow = false
                                            showEmptyTrashDialog = true
                                        },
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text("Clear unpinned") },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                        onClick = {
                                            showOverflow = false
                                            showClearDialog = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            AnimatedVisibility(
                visible = state.isSelectionMode,
                enter = slideInVertically(animationSpec = spatialSpring()) { it } +
                    fadeIn(animationSpec = effectsSpring()),
                exit = slideOutVertically(animationSpec = spatialSpring()) { it } +
                    fadeOut(animationSpec = effectsSpring()),
            ) {
                SelectionActionBar(
                    state = state,
                    viewModel = viewModel,
                    onDeleteForever = { showDeleteForeverDialog = true },
                )
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = !state.isSelectionMode && !state.showTrash,
                enter = fadeIn(effectsSpring()) + scaleIn(playfulSpring(), initialScale = 0.6f),
                exit = fadeOut(effectsSpring()) + scaleOut(effectsSpring(), targetScale = 0.6f),
            ) {
                com.frerox.toolz.ui.components.ToolzExpressiveExtendedFab(
                    onClick = {
                        if (!state.busy) {
                            haptic.click()
                            viewModel.syncActiveNotifications(notify = true)
                        }
                    },
                    expanded = fabExpanded,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    icon = {
                        if (state.busy) {
                            ExpressivePulseIndicator(modifier = Modifier.size(20.dp))
                        } else {
                            Icon(Icons.Rounded.Sync, null)
                        }
                    },
                    text = { Text("Sync active") },
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            NoticeHost(
                state = state,
                onGrantPrivileged = viewModel::grantListenerViaPrivileged,
                onOpenSystemSettings = {
                    runCatching { context.startActivity(viewModel.listenerSettingsIntent()) }.onFailure { android.widget.Toast.makeText(context, context.getString(R.string.st_NotificationVaultScreen_open_failed), android.widget.Toast.LENGTH_SHORT).show() }
                },
                onResumeVault = { viewModel.setVaultEnabled(true) },
                onOpenStatus = { showStatus = true },
            )

            AnimatedContent(
                targetState = state.showTrash,
                transitionSpec = {
                    (fadeIn(effectsSpring()) + slideInVertically(spatialSpring()) { -it / 4 }) togetherWith
                        (fadeOut(effectsSpring()) + slideOutVertically(spatialSpring()) { -it / 4 })
                },
                label = "notifSearchBarTransition",
            ) { inTrash ->
                if (!inTrash) {
                    SearchAndFilters(
                        query = state.query,
                        quickFilter = state.quickFilter,
                        selectedCategory = state.selectedCategory,
                        categories = state.categories,
                        quickCounts = state.quickFilterCounts,
                        categoryCounts = state.categoryCounts,
                        onQueryChange = viewModel::onSearchQueryChanged,
                        onQuickFilterChange = viewModel::setQuickFilter,
                        onCategoryChange = viewModel::setCategory,
                    )
                } else {
                    SearchOnlyBar(
                        query = state.query,
                        onQueryChange = viewModel::onSearchQueryChanged,
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = {
                    haptic.tick()
                    refreshing = true
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                state = pullState,
                indicator = {
                    ExpressiveRefreshIndicator(
                        state = pullState,
                        isRefreshing = refreshing,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                },
            ) {
                val bodyState = when {
                    !state.loaded -> "loading"
                    state.visibleEntries.isEmpty() && state.query.isNotBlank() -> "empty_search"
                    state.visibleEntries.isEmpty() && state.showTrash -> "empty_trash"
                    state.visibleEntries.isEmpty() &&
                        (state.quickFilter != NotificationQuickFilter.ALL || state.selectedCategory != "All") -> "empty_filter"
                    state.visibleEntries.isEmpty() -> "empty_all"
                    else -> "list"
                }
                AnimatedContent(
                    targetState = bodyState,
                    transitionSpec = {
                        (fadeIn(effectsSpring()) + scaleIn(spatialSpring(), initialScale = 0.98f)) togetherWith
                            fadeOut(effectsSpring())
                    },
                    label = "notifBodyTransition",
                ) { target ->
                    when (target) {
                        "loading" -> LoadingState()
                        "empty_search" -> EmptyState(
                            icon = Icons.Rounded.Search,
                            title = "No matching notifications",
                            body = "Nothing matched \"${state.query}\".",
                            actionLabel = "Clear search",
                            onAction = { viewModel.onSearchQueryChanged("") },
                        )
                        "empty_trash" -> EmptyState(
                            icon = Icons.Rounded.Delete,
                            title = "Trash is empty",
                            body = "Deleted notifications stay here for 7 days before permanent removal.",
                            actionLabel = "Back to vault",
                            onAction = { viewModel.setShowTrash(false) },
                        )
                        "empty_filter" -> EmptyState(
                            icon = Icons.Rounded.FilterList,
                            title = "No notifications in this filter",
                            body = "Try switching back to All to see your full notification history.",
                            actionLabel = "Show all",
                            onAction = {
                                viewModel.setQuickFilter(NotificationQuickFilter.ALL)
                                viewModel.setCategory("All")
                            },
                        )
                        "empty_all" -> EmptyState(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Notification Vault is empty",
                            body = if (state.gate.capabilities.listenerEnabled) {
                                "Incoming notifications will appear here automatically."
                            } else {
                                "Grant Notification Access so Toolz can archive incoming notifications."
                            },
                            actionLabel = if (state.gate.capabilities.listenerEnabled) {
                                "Sync active"
                            } else {
                                "Set up access"
                            },
                            onAction = {
                                if (state.gate.capabilities.listenerEnabled) {
                                    viewModel.syncActiveNotifications(notify = true)
                                } else {
                                    showStatus = true
                                }
                            },
                            secondaryLabel = "Settings",
                            onSecondaryAction = { showSettings = true },
                        )
                        else -> NotificationHistoryList(
                            state = state,
                            viewModel = viewModel,
                            listState = listState,
                            now = now,
                            copyFlashEntryId = copyFlashEntryId,
                            copyFlashToken = copyFlashToken,
                            onOpen = { entry ->
                                if (state.isSelectionMode) {
                                    viewModel.toggleSelection(entry.id)
                                } else {
                                    detailId = entry.id
                                }
                            },
                            onLongPress = { entry ->
                                haptic.longClick()
                                viewModel.toggleSelection(entry.id)
                            },
                            onCopy = viewModel::copyEntry,
                            onPin = viewModel::togglePin,
                            onDelete = viewModel::deleteEntry,
                            onRestore = viewModel::restoreEntry,
                            onDeleteForever = { entry -> pendingDeleteForeverId = entry.id },
                        )
                    }
                }
            }
        }
    }

    detailEntry?.let { entry ->
        NotificationDetailSheet(
            entry = entry,
            categories = state.categories.filter { it != "All" },
            now = now,
            onDismiss = { detailId = null },
            onCopy = { viewModel.copyEntry(entry) },
            onPin = { viewModel.togglePin(entry) },
            onHideApp = {
                viewModel.hideApp(entry.packageName)
                detailId = null
            },
            onDismissFromShade = { viewModel.dismissFromShade(entry) },
            onCategoryChange = { cat -> viewModel.updateAppCategory(entry.packageName, cat) },
            onOpenApp = {
                val launch = context.packageManager.getLaunchIntentForPackage(entry.packageName)
                if (launch != null) {
                    runCatching { context.startActivity(launch) }.onFailure { android.widget.Toast.makeText(context, context.getString(R.string.st_NotificationVaultScreen_open_failed), android.widget.Toast.LENGTH_SHORT).show() }
                } else {
                    val settingsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", entry.packageName, null)
                    }
                    runCatching { context.startActivity(settingsIntent) }.onFailure { android.widget.Toast.makeText(context, context.getString(R.string.st_NotificationVaultScreen_open_failed), android.widget.Toast.LENGTH_SHORT).show() }
                }
            },
            onShare = {
                val shareBody = buildString {
                    append(entry.appName)
                    if (!entry.title.isNullOrBlank()) append(": ").append(entry.title)
                    val body = entry.displayBody
                    if (body.isNotBlank()) append("\n").append(body)
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareBody)
                }
                runCatching { context.startActivity(Intent.createChooser(intent, "Share notification")) }.onFailure { android.widget.Toast.makeText(context, context.getString(R.string.st_NotificationVaultScreen_open_failed), android.widget.Toast.LENGTH_SHORT).show() }
            },
            onDelete = {
                viewModel.deleteEntry(entry)
                detailId = null
            },
            onRestore = {
                viewModel.restoreEntry(entry)
                detailId = null
            },
            onDeleteForever = {
                pendingDeleteForeverId = entry.id
                detailId = null
            },
        )
    }

    if (showStatus) {
        NotificationStatusSheet(
            state = state,
            onDismiss = { showStatus = false },
            onGrantPrivileged = viewModel::grantListenerViaPrivileged,
            onRequestShizuku = viewModel::requestShizukuAuthorization,
            onOpenSystemSettings = {
                runCatching { context.startActivity(viewModel.listenerSettingsIntent()) }.onFailure { android.widget.Toast.makeText(context, context.getString(R.string.st_NotificationVaultScreen_open_failed), android.widget.Toast.LENGTH_SHORT).show() }
            },
            onInstallShizuku = {
                runCatching { context.startActivity(viewModel.shizukuInstallIntent()) }.onFailure { android.widget.Toast.makeText(context, context.getString(R.string.st_NotificationVaultScreen_open_failed), android.widget.Toast.LENGTH_SHORT).show() }
            },
            onSyncNow = { viewModel.syncActiveNotifications(notify = true) },
        )
    }

    if (showSettings) {
        NotificationSettingsSheet(
            state = state,
            onDismiss = { showSettings = false },
            onToggleVault = viewModel::setVaultEnabled,
            onTogglePrivileged = viewModel::setPrivilegedEnabled,
            onRetentionChange = viewModel::setRetentionDays,
            onOpenCategories = {
                showSettings = false
                showCategories = true
            },
            onOpenHiddenApps = {
                showSettings = false
                showHiddenApps = true
            },
            onExport = { viewModel.exportHistory {} },
            onClearAll = {
                showSettings = false
                showClearDialog = true
            },
        )
    }

    if (showHiddenApps) {
        HiddenAppsSheet(
            hiddenApps = state.hiddenApps,
            distinctPackages = state.distinctPackages,
            onUnhide = viewModel::unhideApp,
            onHide = viewModel::hideApp,
            onDismiss = { showHiddenApps = false },
        )
    }

    if (showCategories) {
        CategoryManagerSheet(
            categories = state.categories.filter { it != "All" },
            onAddCategory = viewModel::addCustomCategory,
            onRemoveCategory = viewModel::removeCustomCategory,
            onDismiss = { showCategories = false },
        )
    }

    if (showClearDialog) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear unpinned notifications?") },
            text = { Text("Unpinned notifications will move to Trash. Pinned items stay untouched.") },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                    onClick = {
                        showClearDialog = false
                        viewModel.clearAll()
                    },
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showEmptyTrashDialog) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showEmptyTrashDialog = false },
            title = { Text("Empty trash?") },
            text = { Text("All trashed notifications will be permanently deleted.") },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                    onClick = {
                        showEmptyTrashDialog = false
                        viewModel.emptyTrash()
                    },
                ) {
                    Text("Delete forever", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showEmptyTrashDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showDeleteForeverDialog) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showDeleteForeverDialog = false },
            title = { Text("Delete ${state.selection.size} permanently?") },
            text = { Text("This cannot be undone.") },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                    onClick = {
                        showDeleteForeverDialog = false
                        viewModel.deleteSelectedForever()
                    },
                ) {
                    Text("Delete forever", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showDeleteForeverDialog = false }) { Text("Cancel") }
            },
        )
    }

    pendingDeleteForeverId?.let { id ->
        val entry = state.trashed.firstOrNull { it.id == id }
            ?: state.entries.firstOrNull { it.id == id }
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { pendingDeleteForeverId = null },
            title = { Text("Delete notification permanently?") },
            text = { Text("This notification will be removed forever.") },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                    onClick = {
                        pendingDeleteForeverId = null
                        if (entry != null) viewModel.deleteForever(entry)
                    },
                ) {
                    Text("Delete forever", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { pendingDeleteForeverId = null }) { Text("Cancel") }
            },
        )
    }
}

private fun resolveNotificationMessage(event: NotificationEvent.Message): String = when (event.type) {
    NotificationMessage.COPIED -> "Copied to clipboard"
    NotificationMessage.SELECTION_COPIED -> "Copied ${event.count} notification(s)"
    NotificationMessage.PINNED -> "Pinned"
    NotificationMessage.UNPINNED -> "Unpinned"
    NotificationMessage.DELETED -> "Moved to Trash"
    NotificationMessage.DELETED_FOREVER -> "Deleted permanently"
    NotificationMessage.RESTORED -> "Restored"
    NotificationMessage.TRASH_EMPTY -> "Trash emptied"
    NotificationMessage.CLEARED -> "Unpinned notifications moved to Trash"
    NotificationMessage.SYNCED -> "Synced ${event.count} active notification(s)"
    NotificationMessage.SYNC_EMPTY -> "No new active notifications"
    NotificationMessage.LISTENER_GRANTED -> "Notification Access enabled"
    NotificationMessage.LISTENER_FAILED -> event.detail ?: "Could not grant Notification Access"
    NotificationMessage.SHIZUKU_GRANTED -> "Shizuku authorized"
    NotificationMessage.SHIZUKU_DENIED -> "Shizuku permission denied"
    NotificationMessage.SHIZUKU_NOT_RUNNING -> "Shizuku is not running"
    NotificationMessage.ALREADY_AUTHORIZED -> "Privileged access already authorized"
    NotificationMessage.APP_HIDDEN -> "App hidden from vault"
    NotificationMessage.APP_UNHIDDEN -> "App restored to vault"
    NotificationMessage.CATEGORY_UPDATED -> "App category updated"
    NotificationMessage.DISMISSED_ACTIVE -> "Dismissed from status bar"
    NotificationMessage.EXPORTED -> "Exported to ${event.detail ?: "Exports"}"
    NotificationMessage.EXPORT_FAILED -> "Export failed"
    NotificationMessage.SANDBOX -> "Demo sandbox active"
}

@Composable
private fun NoticeHost(
    state: NotificationUiState,
    onGrantPrivileged: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onResumeVault: () -> Unit,
    onOpenStatus: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    when {
        !state.loaded -> Unit
        !state.settings.vaultEnabled -> {
            NoticeCard(
                icon = Icons.Rounded.NotificationsPaused,
                title = "Notification Vault is paused",
                body = "Incoming notifications are not being archived.",
                containerColor = scheme.surfaceContainerHigh,
                contentColor = scheme.onSurface,
                primaryLabel = "Resume",
                onPrimary = onResumeVault,
            )
        }
        state.showSetupBanner -> {
            val hasPriv = state.gate.capabilities.hasPrivilegedBackend
            NoticeCard(
                icon = Icons.Rounded.AdminPanelSettings,
                title = "Notification Access needed",
                body = if (hasPriv) {
                    "Privileged access is ready. Enable Notification Access with one tap or open system settings."
                } else {
                    "Grant Notification Access in Android settings so Toolz can archive incoming notifications."
                },
                containerColor = scheme.errorContainer.copy(alpha = 0.72f),
                contentColor = scheme.onErrorContainer,
                primaryLabel = if (hasPriv) "Grant 1-tap" else "Open settings",
                onPrimary = if (hasPriv) onGrantPrivileged else onOpenSystemSettings,
                secondaryLabel = if (hasPriv) "System settings" else "Details",
                onSecondary = if (hasPriv) onOpenSystemSettings else onOpenStatus,
            )
        }
    }
}

@Composable
private fun NoticeCard(
    icon: ImageVector,
    title: String,
    body: String,
    containerColor: Color,
    contentColor: Color,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    val haptic = rememberToolzHapticFeedback()
    ExpressiveSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenGutter, vertical = 6.dp),
        shape = RoundedCornerShape(OuterRadius),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        body,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.85f),
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ToolzExpressiveButton(
                    onClick = { haptic.click(); onPrimary() },
                    modifier = Modifier.weight(1f).heightIn(min = ControlHeight),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(primaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (secondaryLabel != null && onSecondary != null) {
                    ToolzOutlinedExpressiveButton(
                        onClick = { haptic.tick(); onSecondary() },
                        modifier = Modifier.weight(1f).heightIn(min = ControlHeight),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchOnlyBar(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenGutter, vertical = 6.dp),
    ) {
        ExpressiveSearchField(
            query = query,
            onQueryChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search trashed notifications") },
            leadingIcon = {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = {
                AnimatedVisibility(
                    visible = query.isNotEmpty(),
                    enter = fadeIn(effectsSpring()) + scaleIn(playfulSpring(), initialScale = 0.6f),
                    exit = fadeOut(effectsSpring()) + scaleOut(effectsSpring(), targetScale = 0.6f),
                ) {
                    ExpressiveIconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
        )
    }
}

@Composable
private fun SearchAndFilters(
    query: String,
    quickFilter: NotificationQuickFilter,
    selectedCategory: String,
    categories: List<String>,
    quickCounts: Map<NotificationQuickFilter, Int>,
    categoryCounts: Map<String, Int>,
    onQueryChange: (String) -> Unit,
    onQuickFilterChange: (NotificationQuickFilter) -> Unit,
    onCategoryChange: (String) -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val filterListState = rememberLazyListState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ExpressiveSearchField(
            query = query,
            onQueryChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ScreenGutter),
            placeholder = { Text("Search apps, titles, messages") },
            leadingIcon = {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = {
                AnimatedVisibility(
                    visible = query.isNotEmpty(),
                    enter = fadeIn(effectsSpring()) + scaleIn(playfulSpring(), initialScale = 0.6f),
                    exit = fadeOut(effectsSpring()) + scaleOut(effectsSpring(), targetScale = 0.6f),
                ) {
                    ExpressiveIconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
        )

        LazyRow(
            state = filterListState,
            modifier = Modifier.horizontalFadingEdges(filterListState, left = 16.dp, right = 16.dp),
            contentPadding = PaddingValues(horizontal = ScreenGutter),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(NotificationQuickFilter.entries, key = { it.name }) { filter ->
                val count = quickCounts[filter] ?: 0
                val label = when (filter) {
                    NotificationQuickFilter.ALL -> "All ($count)"
                    NotificationQuickFilter.TODAY -> "Today ($count)"
                    NotificationQuickFilter.YESTERDAY -> "Yesterday ($count)"
                    NotificationQuickFilter.WEEK -> "7 Days ($count)"
                    NotificationQuickFilter.SPAM -> "Spam ($count)"
                }
                val isSelected = quickFilter == filter
                ExpressiveFilterChip(
                    selected = isSelected,
                    onClick = {
                        haptic.tick()
                        onQuickFilterChange(filter)
                    },
                    label = { Text(label) },
                    leadingIcon = if (isSelected) {
                        { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) }
                    } else {
                        null
                    },
                )
            }
            items(categories.filter { it != "All" }, key = { "cat_$it" }) { cat ->
                val count = categoryCounts[cat] ?: 0
                val isSelected = selectedCategory.equals(cat, ignoreCase = true)
                if (count > 0 || isSelected) {
                    ExpressiveFilterChip(
                        selected = isSelected,
                        onClick = {
                            haptic.tick()
                            val next = if (isSelected) "All" else cat
                            onCategoryChange(next)
                        },
                        label = { Text("$cat ($count)") },
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionActionBar(
    state: NotificationUiState,
    viewModel: NotificationVaultViewModel,
    onDeleteForever: () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    ExpressiveSurface(
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.showTrash) {
                SelectionAction(
                    icon = Icons.Rounded.RestoreFromTrash,
                    label = "Restore",
                    onClick = { haptic.tick(); viewModel.restoreSelected() },
                )
                SelectionAction(
                    icon = Icons.Rounded.DeleteForever,
                    label = "Delete forever",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { haptic.tick(); onDeleteForever() },
                )
            } else {
                SelectionAction(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Copy",
                    onClick = { haptic.click(); viewModel.copySelected() },
                )
                SelectionAction(
                    icon = Icons.Rounded.PushPin,
                    label = "Pin",
                    onClick = { haptic.tick(); viewModel.pinSelected() },
                )
                SelectionAction(
                    icon = Icons.Rounded.Delete,
                    label = "Trash",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { haptic.tick(); viewModel.deleteSelected() },
                )
            }
        }
    }
}

@Composable
private fun RowScope.SelectionAction(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
        onClick = onClick,
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NotificationHistoryList(
    state: NotificationUiState,
    viewModel: NotificationVaultViewModel,
    listState: LazyListState,
    now: Long,
    copyFlashEntryId: Long?,
    copyFlashToken: Int,
    onOpen: (NotificationEntry) -> Unit,
    onLongPress: (NotificationEntry) -> Unit,
    onCopy: (NotificationEntry) -> Unit,
    onPin: (NotificationEntry) -> Unit,
    onDelete: (NotificationEntry) -> Unit,
    onRestore: (NotificationEntry) -> Unit,
    onDeleteForever: (NotificationEntry) -> Unit,
) {
    val groups = remember(state.visibleEntries) {
        viewModel.groupedEntries(state.visibleEntries)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .fadingEdges(listState, top = 12.dp, bottom = 28.dp),
        contentPadding = PaddingValues(
            start = ScreenGutter,
            end = ScreenGutter,
            top = 4.dp,
            bottom = 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(SegmentGap),
    ) {
        item(key = "history_summary") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .animateItem(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${state.visibleEntries.size} results",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!state.isSelectionMode) {
                    Text(
                        text = "Long-press to select",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        groups.forEach { group ->
            item(key = "header_${group.group.name}") {
                val groupTitle = when (group.group) {
                    NotificationDateGroup.PINNED -> "Pinned"
                    NotificationDateGroup.TODAY -> "Today"
                    NotificationDateGroup.YESTERDAY -> "Yesterday"
                    NotificationDateGroup.OLDER -> "Older"
                }
                Text(
                    text = "$groupTitle (${group.entries.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 4.dp, top = 14.dp, bottom = 6.dp)
                        .animateItem(),
                )
            }
            itemsIndexed(
                items = group.entries,
                key = { _, entry -> entry.id },
            ) { index, entry ->
                NotificationCard(
                    entry = entry,
                    index = index,
                    count = group.entries.size,
                    now = now,
                    selected = entry.id in state.selection,
                    selectionMode = state.isSelectionMode,
                    showTrash = state.showTrash,
                    copiedFlashToken = if (copyFlashEntryId == entry.id) copyFlashToken else 0,
                    onOpen = { onOpen(entry) },
                    onLongPress = { onLongPress(entry) },
                    onCopy = { onCopy(entry) },
                    onPin = { onPin(entry) },
                    onDelete = { onDelete(entry) },
                    onRestore = { onRestore(entry) },
                    onDeleteForever = { onDeleteForever(entry) },
                    modifier = Modifier.animateItem(
                        fadeInSpec = effectsSpring(),
                        placementSpec = spatialSpring(),
                        fadeOutSpec = effectsSpring(),
                    ),
                )
            }
        }
    }
}

@Composable
private fun NotificationCard(
    entry: NotificationEntry,
    index: Int,
    count: Int,
    now: Long,
    selected: Boolean,
    selectionMode: Boolean,
    showTrash: Boolean,
    copiedFlashToken: Int,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onCopy: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = rememberToolzHapticFeedback()
    val scheme = MaterialTheme.colorScheme
    val canSwipe = !selectionMode && !showTrash
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { it != SwipeToDismissBoxValue.Settled },
        positionalThreshold = { it * 0.4f },
    )

    var crossedThreshold by remember { mutableStateOf(false) }
    LaunchedEffect(dismissState.targetValue) {
        val active = dismissState.targetValue != SwipeToDismissBoxValue.Settled
        if (active && !crossedThreshold) {
            crossedThreshold = true
            haptic.tick()
        } else if (!active) {
            crossedThreshold = false
        }
    }
    LaunchedEffect(dismissState.currentValue) {
        when (dismissState.currentValue) {
            SwipeToDismissBoxValue.EndToStart -> {
                haptic.tick()
                onDelete()
                dismissState.reset()
            }
            SwipeToDismissBoxValue.StartToEnd -> {
                haptic.tick()
                onPin()
                dismissState.reset()
            }
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }

    val topRadius by animateDpAsState(
        targetValue = when {
            selected -> SelectedRadius
            index == 0 -> OuterRadius
            else -> InnerRadius
        },
        animationSpec = spatialSpring(),
        label = "notifTopRadius",
    )
    val bottomRadius by animateDpAsState(
        targetValue = when {
            selected -> SelectedRadius
            index == count - 1 -> OuterRadius
            else -> InnerRadius
        },
        animationSpec = spatialSpring(),
        label = "notifBottomRadius",
    )
    val cardShape = RoundedCornerShape(
        topStart = topRadius.coerceAtLeast(0.dp),
        topEnd = topRadius.coerceAtLeast(0.dp),
        bottomStart = bottomRadius.coerceAtLeast(0.dp),
        bottomEnd = bottomRadius.coerceAtLeast(0.dp),
    )

    val copiedFlash = copiedFlashToken > 0
    val containerColor by animateColorAsState(
        when {
            copiedFlash -> scheme.primaryContainer
            selected -> scheme.secondaryContainer
            else -> scheme.surfaceContainerHigh
        },
        animationSpec = effectsSpring(),
        label = "notifCardColor",
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        enableDismissFromStartToEnd = canSwipe,
        enableDismissFromEndToStart = canSwipe,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val pinning = direction == SwipeToDismissBoxValue.StartToEnd
            val active = dismissState.targetValue != SwipeToDismissBoxValue.Settled
            val background by animateColorAsState(
                when {
                    direction == SwipeToDismissBoxValue.Settled -> Color.Transparent
                    !active -> scheme.surfaceContainerHighest
                    pinning -> scheme.primaryContainer
                    else -> scheme.errorContainer
                },
                animationSpec = effectsSpring(),
                label = "notifSwipeBg",
            )
            val iconScale by animateFloatAsState(
                targetValue = if (active) 1.2f else 0.9f,
                animationSpec = playfulSpring(),
                label = "notifSwipeIcon",
            )
            val contentColor = if (pinning) scheme.onPrimaryContainer else scheme.onErrorContainer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(cardShape)
                    .background(background)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (pinning) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                if (direction != SwipeToDismissBoxValue.Settled) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (pinning) Icons.Rounded.PushPin else Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                        )
                        Text(
                            if (pinning) (if (entry.isPinned) "Unpin" else "Pin") else "Trash",
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
    ) {
        ExpressiveSurface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = onLongPress,
                ),
            shape = cardShape,
            color = containerColor,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(CardPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppLeadingBadge(
                    packageName = entry.packageName,
                    appName = entry.appName,
                    selected = selected,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = entry.appName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = formatRelativeTime(entry.timestamp, now),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        if (entry.isPinned) {
                            Icon(
                                Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                modifier = Modifier.size(13.dp),
                                tint = scheme.primary,
                            )
                        }
                    }

                    if (!entry.title.isNullOrBlank()) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val body = entry.displayBody
                    if (body.isNotBlank()) {
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ExpressiveSurface(
                            shape = RoundedCornerShape(8.dp),
                            color = scheme.surfaceContainerHighest,
                        ) {
                            Text(
                                text = entry.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        if (entry.isSpam) {
                            ExpressiveSurface(
                                shape = RoundedCornerShape(8.dp),
                                color = scheme.errorContainer,
                            ) {
                                Text(
                                    text = "Spam",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (!entry.channelName.isNullOrBlank()) {
                            Text(
                                text = entry.channelName,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (showTrash) {
                    Row {
                        ExpressiveIconButton(onClick = { haptic.tick(); onRestore() }) {
                            Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "Restore")
                        }
                        ExpressiveIconButton(onClick = { haptic.tick(); onDeleteForever() }) {
                            Icon(
                                Icons.Rounded.DeleteForever,
                                contentDescription = "Delete forever",
                                tint = scheme.error,
                            )
                        }
                    }
                } else if (!selectionMode) {
                    ExpressiveIconButton(onClick = { haptic.click(); onCopy() }) {
                        Icon(
                            if (copiedFlash) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = "Copy notification",
                            tint = if (copiedFlash) scheme.primary else scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppLeadingBadge(
    packageName: String,
    appName: String,
    selected: Boolean,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val appIcon by produceState<android.graphics.drawable.Drawable?>(initialValue = null, packageName) {
        value = runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
    }

    ExpressiveSurface(
        modifier = Modifier.size(42.dp),
        shape = CircleShape,
        color = if (selected) scheme.primary else scheme.surfaceContainerHighest,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (selected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
            } else if (appIcon != null) {
                Image(
                    painter = rememberAsyncImagePainter(
                        ImageRequest.Builder(context)
                            .data(appIcon)
                            .crossfade(true)
                            .build(),
                    ),
                    contentDescription = appName,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape),
                )
            } else {
                Text(
                    text = appName.firstOrNull()?.uppercase() ?: "?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.primary,
                )
            }
        }
    }
}

@Composable
private fun LoadingState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        ExpressivePulseIndicator(modifier = Modifier.size(36.dp))
    }
}

@Composable
private fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    secondaryLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = rememberToolzHapticFeedback()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExpressiveSurface(
                modifier = Modifier.size(64.dp),
                shape = CircleShape,
                color = scheme.surfaceContainerHigh,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(30.dp))
                }
            }
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolzExpressiveButton(
                    onClick = { haptic.click(); onAction() },
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(actionLabel)
                }
                if (secondaryLabel != null && onSecondaryAction != null) {
                    ToolzOutlinedExpressiveButton(
                        onClick = { haptic.tick(); onSecondaryAction() },
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(secondaryLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolzSheet(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        content()
    }
}

@Composable
private fun NotificationDetailSheet(
    entry: NotificationEntry,
    categories: List<String>,
    now: Long,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onPin: () -> Unit,
    onHideApp: () -> Unit,
    onDismissFromShade: () -> Unit,
    onCategoryChange: (String) -> Unit,
    onOpenApp: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = rememberToolzHapticFeedback()
    ToolzSheet(onDismiss = onDismiss) {
        val sheetScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fadingEdges(sheetScrollState, top = 10.dp, bottom = 24.dp)
                .verticalScroll(sheetScrollState)
                .padding(horizontal = ScreenGutter)
                .padding(bottom = 28.dp)
                .animateContentSize(spatialSpring()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppLeadingBadge(
                    packageName = entry.packageName,
                    appName = entry.appName,
                    selected = false,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        entry.appName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "${formatRelativeTime(entry.timestamp, now)} · ${formatFullDateTime(entry.timestamp)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                ExpressiveIconButton(onClick = { haptic.tick(); onPin() }) {
                    Icon(
                        Icons.Rounded.PushPin,
                        contentDescription = if (entry.isPinned) "Unpin" else "Pin",
                        tint = if (entry.isPinned) scheme.primary else scheme.onSurfaceVariant,
                    )
                }
            }

            ExpressiveSurface(
                shape = RoundedCornerShape(OuterRadius),
                color = scheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(spatialSpring()),
            ) {
                val bodyScrollState = rememberScrollState()
                Box(
                    modifier = Modifier
                        .heightIn(max = 260.dp)
                        .fadingEdges(bodyScrollState, top = 8.dp, bottom = 14.dp)
                        .verticalScroll(bodyScrollState),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!entry.title.isNullOrBlank()) {
                            Text(
                                entry.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        val body = entry.displayBody
                        if (body.isNotBlank()) {
                            Text(
                                body,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                        if (!entry.subText.isNullOrBlank()) {
                            Text(
                                entry.subText,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Primary action bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolzExpressiveButton(
                    onClick = { haptic.click(); onCopy() },
                    modifier = Modifier.weight(1f).heightIn(min = ControlHeight),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy")
                }
                ToolzTonalExpressiveButton(
                    onClick = { haptic.click(); onOpenApp() },
                    modifier = Modifier.weight(1f).heightIn(min = ControlHeight),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Launch, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open app")
                }
            }

            // Category picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Category",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.primary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    categories.forEach { cat ->
                        val isSelected = entry.category.equals(cat, ignoreCase = true)
                        ExpressiveFilterChip(
                            selected = isSelected,
                            onClick = { haptic.tick(); onCategoryChange(cat) },
                            label = { Text(cat) },
                            leadingIcon = if (isSelected) {
                                { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }

            // Metadata
            ExpressiveSurface(
                shape = RoundedCornerShape(OuterRadius),
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DetailMetaRow("Package", entry.packageName)
                    if (!entry.channelName.isNullOrBlank()) {
                        DetailMetaRow("Channel", entry.channelName)
                    }
                    DetailMetaRow("Shade status", if (entry.isRemoved) "Dismissed" else "Delivered")
                }
            }

            // Secondary actions
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ToolzOutlinedExpressiveButton(
                    onClick = { haptic.tick(); onShare() },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
                if (!entry.isRemoved && !entry.notificationKey.isNullOrBlank()) {
                    ToolzOutlinedExpressiveButton(
                        onClick = { haptic.tick(); onDismissFromShade() },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.NotificationsOff, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Dismiss from shade")
                    }
                }
                ToolzOutlinedExpressiveButton(
                    onClick = { haptic.tick(); onHideApp() },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.VisibilityOff, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Hide app")
                }
                if (entry.isTrashed) {
                    ToolzTonalExpressiveButton(
                        onClick = { haptic.tick(); onRestore() },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.RestoreFromTrash, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore")
                    }
                    ToolzOutlinedExpressiveButton(
                        onClick = { haptic.tick(); onDeleteForever() },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteForever, null, modifier = Modifier.size(16.dp), tint = scheme.error)
                        Spacer(Modifier.width(6.dp))
                        Text("Delete forever", color = scheme.error)
                    }
                } else {
                    ToolzOutlinedExpressiveButton(
                        onClick = { haptic.tick(); onDelete() },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(16.dp), tint = scheme.error)
                        Spacer(Modifier.width(6.dp))
                        Text("Move to trash", color = scheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NotificationStatusSheet(
    state: NotificationUiState,
    onDismiss: () -> Unit,
    onGrantPrivileged: () -> Unit,
    onRequestShizuku: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onInstallShizuku: () -> Unit,
    onSyncNow: () -> Unit,
) {
    val caps = state.gate.capabilities
    val haptic = rememberToolzHapticFeedback()
    val scheme = MaterialTheme.colorScheme

    ToolzSheet(onDismiss = onDismiss) {
        val statusScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fadingEdges(statusScrollState, top = 8.dp, bottom = 20.dp)
                .verticalScroll(statusScrollState)
                .padding(horizontal = ScreenGutter)
                .padding(bottom = 28.dp)
                .animateContentSize(spatialSpring()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Capture & Privileged Access",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Notification Vault works in standard Android mode with Notification Access. " +
                    "Shizuku, Sui, or Root is optional and enables 1-tap listener grant.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            ExpressiveSurface(
                shape = RoundedCornerShape(OuterRadius),
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusRow("Notification Access", caps.listenerEnabled)
                    StatusRow("Listener bound", caps.serviceConnected)
                    StatusRow("Vault enabled", state.settings.vaultEnabled)
                    StatusRow("Privileged access enabled", caps.privilegedMasterEnabled && caps.privilegedNotificationsEnabled)
                    DetailMetaRow(
                        "Backend",
                        when (caps.backendMode) {
                            ShizukuHelper.BackendMode.SUI -> "Sui (Root)"
                            ShizukuHelper.BackendMode.SHIZUKU_ROOT -> "Shizuku (Root)"
                            ShizukuHelper.BackendMode.SHIZUKU_ADB -> "Shizuku (ADB)"
                            ShizukuHelper.BackendMode.ROOT_SU -> "Root (su)"
                            ShizukuHelper.BackendMode.NONE -> "Standard (Unprivileged)"
                        },
                    )
                    DetailMetaRow("Archived", "${state.entries.size} active · ${state.spamEntries.size} spam · ${state.trashed.size} trash")
                }
            }

            if (!caps.listenerEnabled) {
                if (caps.hasPrivilegedBackend) {
                    ToolzExpressiveButton(
                        onClick = { haptic.click(); onGrantPrivileged() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = ControlHeight),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Grant Notification Access (1-tap)")
                    }
                } else if (caps.shizukuRunning && !caps.shizukuAuthorized) {
                    ToolzTonalExpressiveButton(
                        onClick = { haptic.click(); onRequestShizuku() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = ControlHeight),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Authorize Shizuku")
                    }
                }
                ToolzOutlinedExpressiveButton(
                    onClick = { haptic.click(); onOpenSystemSettings() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = ControlHeight),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Open Android Notification Access")
                }
                if (!caps.shizukuInstalled && !caps.rootSuAvailable) {
                    ToolzOutlinedExpressiveButton(
                        onClick = { haptic.tick(); onInstallShizuku() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = ControlHeight),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Get Shizuku (optional)")
                    }
                }
            } else {
                ToolzExpressiveButton(
                    onClick = { haptic.click(); onSyncNow() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = ControlHeight),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sync active notifications now")
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, ok: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        ExpressiveSurface(
            shape = RoundedCornerShape(8.dp),
            color = if (ok) scheme.primaryContainer else scheme.errorContainer,
        ) {
            Text(
                if (ok) "Ready" else "Off",
                style = MaterialTheme.typography.labelSmall,
                color = if (ok) scheme.onPrimaryContainer else scheme.onErrorContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun NotificationSettingsSheet(
    state: NotificationUiState,
    onDismiss: () -> Unit,
    onToggleVault: (Boolean) -> Unit,
    onTogglePrivileged: (Boolean) -> Unit,
    onRetentionChange: (Int) -> Unit,
    onOpenCategories: () -> Unit,
    onOpenHiddenApps: () -> Unit,
    onExport: () -> Unit,
    onClearAll: () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val scheme = MaterialTheme.colorScheme
    ToolzSheet(onDismiss = onDismiss) {
        val settingsScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fadingEdges(settingsScrollState, top = 8.dp, bottom = 20.dp)
                .verticalScroll(settingsScrollState)
                .padding(horizontal = ScreenGutter)
                .padding(bottom = 28.dp)
                .animateContentSize(spatialSpring()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Notification Vault Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            ExpressiveSurface(
                shape = RoundedCornerShape(OuterRadius),
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Capture notifications", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Archive incoming notifications into your private vault",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        com.frerox.toolz.ui.components.ExpressiveSwitch(
                            checked = state.settings.vaultEnabled,
                            onCheckedChange = { haptic.tick(); onToggleVault(it) },
                        )
                    }

                    ExpressiveDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Privileged access (Shizuku / Sui / Root)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Optional: auto-grant Notification Access when available",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        com.frerox.toolz.ui.components.ExpressiveSwitch(
                            checked = state.settings.privilegedEnabled,
                            onCheckedChange = { haptic.tick(); onTogglePrivileged(it) },
                        )
                    }

                    ExpressiveDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Auto-retention", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (state.settings.retentionDays == 0) "Keep forever"
                                else "Keep for ${state.settings.retentionDays} days",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ToolzOutlinedExpressiveButton(
                                onClick = {
                                    haptic.tick()
                                    onRetentionChange(stepRetention(state.settings.retentionDays, up = false))
                                },
                                shape = RoundedCornerShape(10.dp),
                            ) { Text("-") }
                            ToolzOutlinedExpressiveButton(
                                onClick = {
                                    haptic.tick()
                                    onRetentionChange(stepRetention(state.settings.retentionDays, up = true))
                                },
                                shape = RoundedCornerShape(10.dp),
                            ) { Text("+") }
                        }
                    }
                }
            }

            ToolzTonalExpressiveButton(
                onClick = { haptic.tick(); onOpenCategories() },
                modifier = Modifier.fillMaxWidth().heightIn(min = ControlHeight),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.Category, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Manage categories")
            }

            ToolzTonalExpressiveButton(
                onClick = { haptic.tick(); onOpenHiddenApps() },
                modifier = Modifier.fillMaxWidth().heightIn(min = ControlHeight),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.Apps, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Manage hidden apps (${state.hiddenApps.size})")
            }

            ToolzOutlinedExpressiveButton(
                onClick = { haptic.tick(); onExport() },
                modifier = Modifier.fillMaxWidth().heightIn(min = ControlHeight),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Export history as JSON")
            }

            ToolzOutlinedExpressiveButton(
                onClick = { haptic.tick(); onClearAll() },
                modifier = Modifier.fillMaxWidth().heightIn(min = ControlHeight),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(18.dp), tint = scheme.error)
                Spacer(Modifier.width(8.dp))
                Text("Clear unpinned history", color = scheme.error)
            }
        }
    }
}

@Composable
private fun HiddenAppsSheet(
    hiddenApps: Set<String>,
    distinctPackages: List<String>,
    onUnhide: (String) -> Unit,
    onHide: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = rememberToolzHapticFeedback()
    val scheme = MaterialTheme.colorScheme
    val allPkgs = remember(hiddenApps, distinctPackages) {
        (hiddenApps + distinctPackages).distinct().sorted()
    }

    ToolzSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ScreenGutter)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Hidden & Tracked Apps", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (allPkgs.isEmpty()) {
                Text(
                    "No apps tracked yet. Notifications from apps will list their packages here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            } else {
                val hiddenListState = rememberLazyListState()
                LazyColumn(
                    state = hiddenListState,
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .fadingEdges(hiddenListState, top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(allPkgs, key = { it }) { pkg ->
                        val isHidden = pkg in hiddenApps
                        val label = remember(pkg) {
                            runCatching {
                                val ai = context.packageManager.getApplicationInfo(pkg, 0)
                                context.packageManager.getApplicationLabel(ai).toString()
                            }.getOrDefault(pkg)
                        }
                        ExpressiveSurface(
                            shape = RoundedCornerShape(14.dp),
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AppLeadingBadge(packageName = pkg, appName = label, selected = false)
                                Column(Modifier.weight(1f)) {
                                    Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(pkg, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                ExpressiveIconButton(
                                    onClick = {
                                        haptic.tick()
                                        if (isHidden) onUnhide(pkg) else onHide(pkg)
                                    },
                                ) {
                                    Icon(
                                        if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (isHidden) "Unhide" else "Hide",
                                        tint = if (isHidden) scheme.error else scheme.primary,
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

@Composable
private fun CategoryManagerSheet(
    categories: List<String>,
    onAddCategory: (String) -> Unit,
    onRemoveCategory: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var newCategory by remember { mutableStateOf("") }
    val haptic = rememberToolzHapticFeedback()
    val scheme = MaterialTheme.colorScheme
    val builtIn = remember { setOf("Social", "Finance", "Work", "General") }

    ToolzSheet(onDismiss = onDismiss) {
        val catScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fadingEdges(catScrollState, top = 8.dp, bottom = 20.dp)
                .verticalScroll(catScrollState)
                .padding(horizontal = ScreenGutter)
                .padding(bottom = 28.dp)
                .animateContentSize(spatialSpring()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Categories", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExpressiveOutlinedTextField(
                    value = newCategory,
                    onValueChange = { newCategory = it },
                    placeholder = { Text("New category name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                )
                ToolzExpressiveButton(
                    onClick = {
                        if (newCategory.isNotBlank()) {
                            haptic.click()
                            onAddCategory(newCategory)
                            newCategory = ""
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Add")
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                categories.forEach { cat ->
                    val removable = cat !in builtIn
                    ExpressiveSurface(
                        shape = RoundedCornerShape(12.dp),
                        color = scheme.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(cat, style = MaterialTheme.typography.labelLarge)
                            if (removable) {
                                ExpressiveIconButton(
                                    onClick = { haptic.tick(); onRemoveCategory(cat) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Remove $cat", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
