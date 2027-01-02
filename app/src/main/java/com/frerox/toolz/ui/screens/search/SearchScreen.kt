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

package com.frerox.toolz.ui.screens.search

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.work.WorkManager
import androidx.work.WorkInfo
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import com.frerox.toolz.R
import com.frerox.toolz.data.search.BookmarkEntry
import com.frerox.toolz.data.search.QuickLinkEntry
import com.frerox.toolz.data.search.SearchCategory
import com.frerox.toolz.data.search.SearchHistoryEntry
import com.frerox.toolz.data.search.SearchResult
import com.frerox.toolz.data.browser.BrowserAddressResolver
import com.frerox.toolz.data.browser.AddressDestination
import com.frerox.toolz.ui.screens.search.components.*
import com.frerox.toolz.ui.theme.LocalVibrationManager
import java.util.Calendar
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveDropdownMenu
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface

// ══════════════════════════════════════════════════════════
//  ROOT SCREEN
// ══════════════════════════════════════════════════════════

@Composable
fun SearchScreen(
    initialQuery: String? = null,
    onBackClick: () -> Unit,
    onResultClick: (url: String) -> Unit,
    onManageTabs: () -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    LaunchedEffect(initialQuery) {
        if (!initialQuery.isNullOrBlank()) {
            viewModel.onQueryChange(initialQuery)
            viewModel.onSearch(initialQuery)
        }
    }
    val uiState          by viewModel.uiState.collectAsState()
    val history          by viewModel.history.collectAsState(initial = emptyList())
    val bookmarks        by viewModel.bookmarks.collectAsState(initial = emptyList())
    val quickLinks       by viewModel.quickLinks.collectAsState(initial = emptyList())
    val browserHistory   by viewModel.browserHistory.collectAsState()
    val isFirstTime      by viewModel.isFirstTime.collectAsState(initial = false)
    val context          = LocalContext.current
    val vibrationManager = LocalVibrationManager.current

    // Sheet / dialog flags — merged into single Search options
    var showSearchOptions      by remember { mutableStateOf(false) }
    var showDnsSheet           by remember { mutableStateOf(false) }
    var showAddQuickLink       by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showBookmarksAll       by remember { mutableStateOf(false) }
    var showHistory            by remember { mutableStateOf(false) }
    var fullscreenVideo        by remember { mutableStateOf<SearchResult?>(null) }
    var longPressedResult      by remember { mutableStateOf<SearchResult?>(null) }
    var editingBookmark        by remember { mutableStateOf<BookmarkEntry?>(null) }
    var editingQuickLink       by remember { mutableStateOf<QuickLinkEntry?>(null) }
    var showNextDnsWarning     by remember { mutableStateOf(false) }

    // Whether the suggestion/history dropdown is visible
    val showDropdown = uiState.isActive &&
            (uiState.suggestions.isNotEmpty() || history.isNotEmpty())

    // ── Sheets & dialogs ──────────────────────────────────

    if (showSearchOptions) {
        val engineHealth by viewModel.engineHealth.collectAsState()
        com.frerox.toolz.ui.screens.search.components.SearchOptionsSheet(
            onDismiss = { showSearchOptions = false },
            currentEngine = uiState.searchEngine,
            engineHealth = engineHealth,
            onEngineSelect = { viewModel.setSearchEngine(it) },
            adBlockEnabled = uiState.adBlockEnabled,
            onAdBlockToggle = viewModel::toggleAdBlock,
            currentDns = uiState.dnsProvider,
            onDnsClick = { showDnsSheet = true },
            safeSearch = uiState.safeSearch,
            onSafeSearchToggle = viewModel::setSafeSearch,
            isIncognito = uiState.isIncognito,
            onIncognitoToggle = viewModel::toggleIncognito,
            autofillEnabled = uiState.searchAutofillEnabled,
            onAutofillToggle = viewModel::toggleAutofill,
            showGreetingCard = uiState.showGreetingCard,
            onGreetingCardToggle = viewModel::setShowGreetingCard,
            onPresetSelect = viewModel::setSecurityPreset,
            onCustomizeAdBlock = {
                showSearchOptions = false
                onResultClick(com.frerox.toolz.ui.navigation.Screen.AdBlockConfig.route)
            },
            onSitePermissionsClick = {
                showSearchOptions = false
                onResultClick(com.frerox.toolz.ui.navigation.Screen.SitePermissions.route)
            }
        )
    }

    if (showDnsSheet) {
        DnsSheet(
            onDismiss           = { showDnsSheet = false },
            currentProvider     = uiState.dnsProvider,
            customDns           = uiState.customDns,
            onProviderSelect    = { provider ->
                if (provider == "NEXTDNS" && uiState.nextDnsId.isBlank()) {
                    showNextDnsWarning = true
                } else {
                    viewModel.setDnsProvider(provider)
                }
            },
            onCustomDnsChange   = viewModel::setCustomDns,
            benchmarks          = uiState.dnsBenchmarks,
            isBenchmarking      = uiState.isBenchmarkingDns,
            onRunBenchmark      = { viewModel.runDnsBenchmark() },
            onApplyFastest      = { viewModel.applyFastestDns() }
        )
    }

    if (showAddQuickLink) {
        QuickLinkDialog(
            onDismiss = { showAddQuickLink = false },
            onConfirm = { t, u -> viewModel.addQuickLink(t, u); showAddQuickLink = false },
        )
    }

    editingQuickLink?.let { ql ->
        QuickLinkDialog(
            titleInitial = ql.title,
            urlInitial   = ql.url,
            dialogTitle  = stringResource(R.string.st_SearchScreen_e1q2),
            onDismiss    = { editingQuickLink = null },
            onConfirm    = { t, u -> viewModel.updateQuickLink(ql.id, t, u); editingQuickLink = null },
        )
    }

    editingBookmark?.let { bm ->
        QuickLinkDialog(
            titleInitial = bm.title,
            urlInitial   = bm.url,
            dialogTitle  = stringResource(R.string.st_SearchScreen_e3b4),
            onDismiss    = { editingBookmark = null },
            onConfirm    = { t, u -> viewModel.updateBookmark(bm.id, t, u); editingBookmark = null },
        )
    }

    if (showClearHistoryDialog) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            icon   = { Icon(Icons.Rounded.DeleteSweep, null, tint = MaterialTheme.colorScheme.error) },
            title  = { Text(stringResource(R.string.st_SearchScreen_c5h6)) },
            text   = { Text(stringResource(R.string.st_SearchScreen_a7s8), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveButton(
                    onClick = { viewModel.clearHistory(); showClearHistoryDialog = false },
                    colors  = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor   = MaterialTheme.colorScheme.onError,
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) { Text(stringResource(R.string.st_SearchScreen_c9a0)) }
            },
            dismissButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showClearHistoryDialog = false }) { Text(stringResource(R.string.st_SearchScreen_c1a2)) }
            },
            shape = RoundedCornerShape(24.dp),
        )
    }

    if (showBookmarksAll) {
        AllBookmarksSheet(
            bookmarks       = bookmarks,
            onDismiss       = { showBookmarksAll = false },
            onBookmarkClick = { url -> viewModel.openTab(url); onResultClick(url) },
            onEdit          = { editingBookmark = it; showBookmarksAll = false },
            onDelete        = { viewModel.removeBookmark(it) },
        )
    }

    longPressedResult?.let { result ->
        ResultActionsSheet(
            result           = result,
            onDismiss        = { longPressedResult = null },
            onBookmarkToggle = { viewModel.toggleBookmark(result); longPressedResult = null },
            onFilterSite = {
                viewModel.applySiteFilter(result.displayUrl)
                longPressedResult = null
            },
            onShare          = {
                context.startActivity(
                    android.content.Intent.createChooser(
                        android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, result.url)
                        }, "Share"
                    )
                )
                longPressedResult = null
            },
            onCopy = {
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("URL", result.url))
                longPressedResult = null
            },
        )
    }

    if (showNextDnsWarning) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showNextDnsWarning = false },
            icon = { Icon(Icons.Rounded.NotificationImportant, null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.st_SearchScreen_n5d6)) },
            text = { Text(stringResource(R.string.st_SearchScreen_t7p8)) },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveButton(
                    onClick = {
                        showNextDnsWarning = false
                        showDnsSheet = false
                        showSearchOptions = false
                        onResultClick(com.frerox.toolz.ui.navigation.Screen.AdBlockConfig.route)
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text(stringResource(R.string.st_SearchScreen_g9s0)) }
            },
            dismissButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showNextDnsWarning = false }) { Text(stringResource(R.string.st_SearchScreen_c1a2)) }
            },
            shape = RoundedCornerShape(28.dp)
        )
    }

    if (isFirstTime) {
        OnboardingDialog(onDismiss = { viewModel.dismissFirstTime() })
    }

    // ── YouTube inline player & download sheet + notification permission gate ────────────
    val activeVideoId = viewModel.activeVideoId.value
    val videoDownloadTarget = viewModel.videoDownloadTarget.value

    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            Toast.makeText(context, context.getString(com.frerox.toolz.R.string.st_SearchScreen_ws_notif_needed), Toast.LENGTH_LONG).show()
        }
    }
    // Observe video+mp3 download WorkManager for global progress banners.
    // Only downloads enqueued from THIS screen (tracked ids) are shown, so
    // stale finished work from other sessions never leaks in as phantom rows.
    val videoWorkInfos by WorkManager.getInstance(context.applicationContext).getWorkInfosByTagFlow(com.frerox.toolz.worker.VideoDownloadWorker.TAG_VIDEO_DOWNLOAD).collectAsState(initial = emptyList())
    val mp3WorkInfos by WorkManager.getInstance(context.applicationContext).getWorkInfosByTagFlow(com.frerox.toolz.worker.YouTubeMp3DownloadWorker.TAG_MP3_DOWNLOAD).collectAsState(initial = emptyList())
    val trackedMeta = viewModel.trackedDownloads.value
    val trackedIds = trackedMeta.keys
    val trackedInfos = remember(videoWorkInfos, mp3WorkInfos, trackedIds) {
        (videoWorkInfos + mp3WorkInfos).filter { trackedIds.contains(it.id.toString()) }
    }
    val activeDownloads = remember(trackedInfos) {
        trackedInfos.filter { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }.take(3)
    }
    val finishedDownloads = remember(trackedInfos) {
        trackedInfos.filter { it.state.isFinished }.take(3)
    }

    val coroutineScope = rememberCoroutineScope()

    // Scrolling away or leaving the videos tab kills play-mode: any category change
    // or query change dismisses the inline player and restores the thumbnail.
    LaunchedEffect(uiState.category, uiState.query) {
        viewModel.stopVideoPlayback()
    }

    videoDownloadTarget?.let { target ->
        YouTubeDownloadSheet(
            title = target.title,
            availableHeights = viewModel.videoDownloadHeights.value,
            onDismiss = { viewModel.dismissVideoDownloadSheet() },
            onDownload = { quality ->
                // Permission gate: Android 13+ needs POST_NOTIFICATIONS
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    val perm = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS)
                    val enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
                    if (perm != android.content.pm.PackageManager.PERMISSION_GRANTED || !enabled) {
                        try { notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) } catch (_: Exception) {
                            Toast.makeText(context, context.getString(com.frerox.toolz.R.string.st_SearchScreen_ws_notif_needed_short), Toast.LENGTH_LONG).show()
                        }
                    }
                }
                if (quality == "MP3") {
                    viewModel.downloadYouTubeMp3(
                        videoUrl = target.url,
                        title = target.title,
                        thumbnailUrl = target.imageUrl,
                        context = context,
                    )
                } else {
                    viewModel.downloadYouTubeVideo(
                        videoUrl = target.url,
                        title = target.title,
                        thumbnailUrl = target.imageUrl,
                        quality = quality,
                        context = context,
                    )
                }
                // Brief delay so the user sees the tapped option acknowledge before sheet slides away
                coroutineScope.launch {
                    kotlinx.coroutines.delay(350)
                    viewModel.dismissVideoDownloadSheet()
                }
            },
        )
    }

    androidx.activity.compose.BackHandler(enabled = fullscreenVideo != null) { fullscreenVideo = null }
    androidx.activity.compose.BackHandler(enabled = showHistory && fullscreenVideo == null) { showHistory = false }

    // ── Main layout ───────────────────────────────────────

    // Dim overlay while dropdown is open
    val dimAlpha by animateFloatAsState(
        targetValue   = if (showDropdown) 0.35f else 0f,
        animationSpec = tween(200),
        label         = "dimAlpha",
    )

    Box(modifier = Modifier.fillMaxSize()) {

        // ── Page content (start / results / loading / error)
        Column(modifier = Modifier.fillMaxSize()) {

            // Top chrome: status bar padding + search pill + security row
            ExpressiveSurface(
                modifier       = Modifier.fillMaxWidth(),
                shape          = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp),
                color          = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp)
                        .padding(top = 10.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Back + search pill row
                    Row(
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Back button when in results
                        AnimatedVisibility(
                            visible = (uiState.query.isNotBlank() || uiState.results.isNotEmpty() || uiState.phase != SearchPhase.Idle) && !uiState.isActive,
                            enter   = scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn(),
                            exit    = scaleOut() + fadeOut(),
                        ) {
                            FilledIconButton(
                                onClick = { viewModel.clearSearch() },
                                modifier = Modifier.size(40.dp),
                                colors   = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor   = MaterialTheme.colorScheme.onSurface,
                                ),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack, null,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        SearchPill(
                            query         = uiState.query,
                            onQueryChange = viewModel::onQueryChange,
                            onSearch      = { raw ->
                                val q = raw.trim()
                                if (q.isEmpty()) return@SearchPill
                                when (val dest = BrowserAddressResolver.resolveDestination(q)) {
                                    is AddressDestination.DirectUrl -> {
                                        viewModel.openTab(dest.url)
                                        onResultClick(dest.url)
                                    }
                                    is AddressDestination.SearchQuery -> {
                                        viewModel.onSearch(dest.query)
                                    }
                                }
                                viewModel.onActiveChange(false)
                            },
                            active        = uiState.isActive,
                            onActiveChange = viewModel::onActiveChange,
                            onBackClick   = onBackClick,
                            onSettingsClick = { showSearchOptions = true },
                            isIncognito   = uiState.isIncognito,
                            modifier      = Modifier.weight(1f),
                        )
                    }

                    // Security row (hidden while focused)
                    AnimatedVisibility(
                        visible = !uiState.isActive,
                        enter   = expandVertically() + fadeIn(),
                        exit    = shrinkVertically() + fadeOut(),
                    ) {
                        SecurityStatusRow(
                            adBlockEnabled = uiState.adBlockEnabled,
                            dnsProvider    = uiState.dnsProvider,
                            isIncognito    = uiState.isIncognito,
                            latency        = uiState.dnsBenchmarks[uiState.dnsProvider.lowercase()],
                            onClick        = { showSearchOptions = true },
                        )
                    }
                    // Active YouTube downloads — one honest row per download (its own
                    // title + progress), never the first-arbitrary-work's progress.
                    val mp3IdSet = remember(mp3WorkInfos) { mp3WorkInfos.map { it.id.toString() }.toSet() }
                    activeDownloads.forEach { info ->
                        val meta = trackedMeta[info.id.toString()]
                        val isMp3 = meta?.isMp3 ?: mp3IdSet.contains(info.id.toString())
                        val dlTitle = info.ytTitle(meta?.title, isMp3)
                        val prog = info.ytProgress()
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    if (isMp3) dlTitle else "$dlTitle • ${ytRequestedQuality(meta?.quality)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                                if (prog != null) {
                                    com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(
                                        progress = { prog },
                                        modifier = Modifier.fillMaxWidth().height(3.dp),
                                        color = if (isMp3) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    )
                                } else {
                                    com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth().height(3.dp),
                                        color = if (isMp3) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    )
                                }
                            }
                            if (prog != null) {
                                Text(
                                    stringResource(
                                        if (isMp3) com.frerox.toolz.R.string.st_SearchScreen_ws_downloading_mp3_pct
                                        else com.frerox.toolz.R.string.st_SearchScreen_ws_downloading_video_pct,
                                        (prog * 100).toInt(),
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isMp3) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                                onClick = { viewModel.cancelTrackedDownload(context, info.id.toString()) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text(
                                    stringResource(com.frerox.toolz.R.string.st_SearchScreen_ws_dl_cancel),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    // Finished downloads — success shows the HONEST saved quality
                    // (actual vs asked), failure shows the worker's reason. Both
                    // stay until dismissed; nothing vanishes silently.
                    finishedDownloads.forEach { info ->
                        val meta = trackedMeta[info.id.toString()]
                        val isMp3 = meta?.isMp3 ?: mp3IdSet.contains(info.id.toString())
                        val dlTitle = info.ytTitle(meta?.title, isMp3)
                        when (info.state) {
                            WorkInfo.State.SUCCEEDED -> {
                                Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        stringResource(com.frerox.toolz.R.string.st_SearchScreen_ws_dl_done_title),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            if (isMp3) stringResource(com.frerox.toolz.R.string.st_SearchScreen_ws_dl_done_mp3, dlTitle)
                                            else stringResource(com.frerox.toolz.R.string.st_SearchScreen_ws_dl_done_video, dlTitle, info.ytHonestQuality(meta?.quality)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            modifier = Modifier.weight(1f),
                                        )
                                        com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                                            onClick = { viewModel.openDownload(context, info) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        ) {
                                            Text(stringResource(com.frerox.toolz.R.string.st_SearchScreen_ws_dl_open), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                        com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                                            onClick = { viewModel.dismissTrackedDownload(info.id.toString()) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        ) {
                                            Text(stringResource(com.frerox.toolz.R.string.st_SearchScreen_ws_dl_dismiss), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                            WorkInfo.State.FAILED -> {
                                Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        stringResource(com.frerox.toolz.R.string.st_SearchScreen_ws_dl_failed_title),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            listOfNotNull(dlTitle, info.ytError()?.take(60)).joinToString(" — "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            modifier = Modifier.weight(1f),
                                        )
                                        com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                                            onClick = { viewModel.dismissTrackedDownload(info.id.toString()) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        ) {
                                            Text(stringResource(com.frerox.toolz.R.string.st_SearchScreen_ws_dl_dismiss), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                            else -> {
                                Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        stringResource(com.frerox.toolz.R.string.st_SearchScreen_ws_dl_cancelled),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                    )
                                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                                        onClick = { viewModel.dismissTrackedDownload(info.id.toString()) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    ) {
                                        Text(stringResource(com.frerox.toolz.R.string.st_SearchScreen_ws_dl_dismiss), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Content area
            Box(modifier = Modifier.weight(1f)) {
                PageContent(
                    uiState         = uiState,
                    history         = history,
                    bookmarks       = bookmarks,
                    quickLinks      = quickLinks,
                    browserHistory  = browserHistory,
                    onResultClick   = { result ->
                        vibrationManager?.vibrateNavigation()
                        viewModel.openTab(result.url)
                        onResultClick(result.url)
                    },
                    onLongPress     = { longPressedResult = it },
                    onLoadMore      = viewModel::loadMore,
                    onBackClick     = onBackClick,
                    onUrlOpen       = { url -> vibrationManager?.vibrateNavigation(); viewModel.openTab(url); onResultClick(url) },
                    onResumeTab     = { id, url -> vibrationManager?.vibrateNavigation(); viewModel.switchTab(id); onResultClick(url) },
                    onAddQuickLink  = { showAddQuickLink = true },
                    onEditQuickLink = { editingQuickLink = it },
                    onEditBookmark  = { editingBookmark = it },
                    onRemoveBookmark = viewModel::removeBookmark,
                    onDeleteHistory = viewModel::deleteHistory,
                    onClearHistory  = { showClearHistoryDialog = true },
                    onDeleteBrowserHistory = viewModel::removeBrowserHistory,
                    onClearBrowserHistory = viewModel::clearBrowserHistory,
                    onSeeAllBookmarks = { showBookmarksAll = true },
                    onRetry         = viewModel::retrySearch,
                    onSearch        = viewModel::onSearch,
                    onReturnToDashboard = onBackClick,
                    onOpenDnsSettings = { showSearchOptions = true },
                    onOpenEngineSettings = { showSearchOptions = true },
                    siteCandidatesFn = viewModel::siteFilterCandidates,
                    onCategorySelected = viewModel::setSearchCategory,
                    onSiteFilter = viewModel::applySiteFilter,
                    onClearSiteFilter = viewModel::clearSiteFilter,
                    onVideoPlay = viewModel::playVideo,
                    onVideoDownload = viewModel::showVideoDownloadSheet,
                    onImageDownload = { url -> viewModel.downloadImage(url, context) },
                    activeVideoId = activeVideoId,
                    onStopVideo = viewModel::stopVideoPlayback,
                    onVideoFullscreen = { result ->
                        fullscreenVideo = result
                        viewModel.stopVideoPlayback()
                    },
                    onOpenHistory = { showHistory = true },
                    onCopyMathResult = { result ->
                        val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clip.setPrimaryClip(ClipData.newPlainText("Math Result", result))
                        Toast.makeText(context, context.getString(com.frerox.toolz.R.string.st_SearchScreen_ws_copied), Toast.LENGTH_SHORT).show()
                    },
                    onOpenCalculator = {
                        vibrationManager?.vibrateNavigation()
                        onResultClick(com.frerox.toolz.ui.navigation.Screen.Calculator.route)
                    },
                )

                // Floating tab pill — bottom-center
                androidx.compose.animation.AnimatedVisibility(
                    visible  = !uiState.isActive,
                    enter    = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit     = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding(),
                ) {
                    FloatingSearchDock(
                        tabCount = uiState.tabs.size,
                        onManageTabs = onManageTabs,
                        onNewTab = { viewModel.clearSearch(); viewModel.onActiveChange(true) }
                    )
                }
            }
        }

        // ── Full-screen History (root level, above search chrome) ──
        androidx.compose.animation.AnimatedVisibility(
            visible = showHistory,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
                slideInVertically(androidx.compose.animation.core.tween(220)) { it / 8 },
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)) +
                slideOutVertically(androidx.compose.animation.core.tween(160)) { it / 8 },
        ) {
            HistoryScreen(
                searches = history,
                visited = browserHistory,
                onBack = { showHistory = false },
                onSearchAgain = { q -> showHistory = false; viewModel.onSearch(q) },
                onOpenUrl = { url -> showHistory = false; viewModel.openTab(url); onResultClick(url) },
                onDeleteSearch = viewModel::deleteHistory,
                onClearSearches = viewModel::clearHistory,
                onRemoveVisited = viewModel::removeBrowserHistory,
                onClearVisited = viewModel::clearBrowserHistory,
            )
        }

        // ── Fullscreen video (root level, above everything) ──
        fullscreenVideo?.let { fsResult ->
            val fsVideoId = youTubeVideoId(fsResult.url)
            if (fsVideoId != null) {
                FullscreenVideoOverlay(
                    result = fsResult,
                    videoId = fsVideoId,
                    playbackHeight = viewModel.preferredVideoHeight.value,
                    onClose = { fullscreenVideo = null },
                    onOpenInBrowser = {
                        try {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://www.youtube.com/watch?v=$fsVideoId")
                                )
                            )
                        } catch (_: Exception) { }
                    },
                    onDownload = { viewModel.showVideoDownloadSheet(fsResult) },
                )
            }
        }

        // ── Dim behind dropdown
        if (dimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
                    .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {
                        viewModel.onActiveChange(false)
                    }
            )
        }

        // ── Dropdown overlay (suggestions + history)
        AnimatedVisibility(
            visible  = showDropdown,
            enter    = expandVertically(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) + fadeIn(tween(150)),
            exit     = shrinkVertically(tween(150)) + fadeOut(tween(100)),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 74.dp)
                .padding(horizontal = 12.dp),
        ) {
            ExpressiveSurface(
                shape          = RoundedCornerShape(20.dp),
                color          = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (uiState.suggestions.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        uiState.suggestions.take(6).forEachIndexed { i, s ->
                            SuggestionRow(
                                text     = s,
                                onSearch = { viewModel.onSearch(s); viewModel.onActiveChange(false) },
                                onFill   = { viewModel.onQueryChange(s) },
                                highlightQuery = uiState.query,
                            )
                            if (i < uiState.suggestions.lastIndex.coerceAtMost(5)) {
                                ExpressiveDivider(
                                    modifier  = Modifier.padding(horizontal = 20.dp),
                                    thickness = 0.5.dp,
                                    color     = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    val filteredHistory = history.filter {
                        uiState.query.isBlank() || it.query.contains(uiState.query, ignoreCase = true)
                    }
                    if (filteredHistory.isNotEmpty()) {
                        if (uiState.suggestions.isNotEmpty()) {
                            ExpressiveDivider(
                                color     = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                thickness = 1.dp,
                            )
                        }
                        Row(
                            modifier          = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.st_SearchScreen_r1e2),
                                style      = MaterialTheme.typography.labelMedium,
                                color      = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                modifier   = Modifier.weight(1f),
                            )
                            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                                onClick        = { viewModel.clearHistory() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            ) {
                                Text(
                                    stringResource(R.string.st_SearchScreen_c9a0),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        filteredHistory.take(5).forEachIndexed { _, entry ->
                            HistoryRow(
                                query    = entry.query,
                                onSearch = { viewModel.onSearch(entry.query); viewModel.onActiveChange(false) },
                                onDelete = { viewModel.deleteHistory(entry.id) },
                                highlightQuery = uiState.query,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════
//  PAGE CONTENT  — state machine with Crossfade
// ══════════════════════════════════════════════════════════

@Composable
private fun PageContent(
    uiState: SearchUiState,
    history: List<SearchHistoryEntry>,
    bookmarks: List<BookmarkEntry>,
    quickLinks: List<QuickLinkEntry>,
    browserHistory: List<com.frerox.toolz.data.browser.BrowserHistoryItem>,
    onResultClick: (SearchResult) -> Unit,
    onLongPress: (SearchResult) -> Unit,
    onLoadMore: () -> Unit,
    onBackClick: () -> Unit,
    onUrlOpen: (String) -> Unit,
    onResumeTab: (String, String) -> Unit = { _, _ -> },
    onAddQuickLink: () -> Unit,
    onEditQuickLink: (QuickLinkEntry) -> Unit,
    onEditBookmark: (BookmarkEntry) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onDeleteBrowserHistory: (String) -> Unit,
    onClearBrowserHistory: () -> Unit,
    onSeeAllBookmarks: () -> Unit,
    onRetry: () -> Unit,
    onSearch: (String) -> Unit,
    onReturnToDashboard: () -> Unit = {},
    onOpenDnsSettings: () -> Unit = {},
    onOpenEngineSettings: () -> Unit = {},
    siteCandidatesFn: (List<SearchResult>) -> List<String> = { emptyList() },
    onCategorySelected: (SearchCategory) -> Unit = {},
    onCopyMathResult: (String) -> Unit = {},
    onOpenCalculator: () -> Unit = {},
    siteCandidates: List<String> = emptyList(),
    onSiteFilter: (String) -> Unit = {},
    onClearSiteFilter: () -> Unit = {},
    onVideoPlay: (SearchResult) -> Unit = {},
    onVideoDownload: (SearchResult) -> Unit = {},
    onImageDownload: (String) -> Unit = {},
    activeVideoId: String? = null,
    onStopVideo: () -> Unit = {},
    onVideoFullscreen: (SearchResult) -> Unit = {},
    onOpenHistory: () -> Unit = {},
) {
    val vibrationManager = LocalVibrationManager.current

    // Distinct hosts worth filtering by — derived from the raw result list so the
    // candidate chips stay stable even while a site filter is applied.
    val siteCandidates = remember(uiState.results) { siteCandidatesFn(uiState.results) }

    val visibleResults = uiState.siteFilter?.let { host ->
        uiState.results.filter { r ->
            runCatching { java.net.URI(r.url).host?.removePrefix("www.") }.getOrNull() == host
        }
    } ?: uiState.results

    val screenState = when {
        uiState.phase == SearchPhase.Loading                               -> "loading"
        visibleResults.isNotEmpty()                                        -> "results"
        uiState.phase == SearchPhase.Results && uiState.error != null      -> "error"
        uiState.phase == SearchPhase.Results && uiState.results.isEmpty()  -> "error"
        else                                                               -> "home"
    }

    // Haptic on search results arrival
    LaunchedEffect(uiState.phase, uiState.error) {
        when {
            uiState.phase == SearchPhase.Results && uiState.error == null && uiState.results.isNotEmpty() ->
                vibrationManager?.vibrateSuccess()
            uiState.phase == SearchPhase.Results && uiState.error != null ->
                vibrationManager?.vibrateError()
        }
    }

    Crossfade(
        targetState   = screenState,
        animationSpec = tween(260),
        label         = "pageState",
    ) { state ->
        when (state) {
            "loading" -> Column(Modifier.fillMaxSize()) {
                // Skeleton mirrors ResultsPage LazyColumn EXACT: contentPadding start16 top12 end16 bottom120, spacedBy 10dp
                // Shimmer internals include chips -> siteFilter -> count -> cards in same order as real items
                Box(Modifier.fillMaxSize().padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 120.dp)) {
                    when (uiState.category) {
                        SearchCategory.IMAGES -> ImageGridShimmer()
                        SearchCategory.VIDEOS -> VideoListShimmer()
                        else -> SearchShimmer()
                    }
                }
            }

            "error" -> Column(Modifier.fillMaxSize()) {
                SearchCategoryChips(
                    selectedCategory = uiState.category,
                    onCategorySelected = onCategorySelected,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                val errorType = when (uiState.error) {
                    is SearchError.Offline      -> ErrorType.OFFLINE
                    is SearchError.DnsError     -> ErrorType.DNS_ERROR
                    is SearchError.NetworkError -> ErrorType.NETWORK_ERROR
                    is SearchError.RateLimited  -> ErrorType.RATE_LIMITED
                    is SearchError.NoResults    -> ErrorType.NO_RESULTS
                    else                        -> ErrorType.GENERIC
                }
                val errorTitle = when (uiState.error) {
                    is SearchError.Offline      -> stringResource(R.string.st_SearchScreen_y3o4)
                    is SearchError.DnsError     -> stringResource(R.string.st_SearchScreen_d5r6)
                    is SearchError.RateLimited  -> stringResource(R.string.st_SearchScreen_r7l8)
                    is SearchError.NoResults    -> stringResource(R.string.st_SearchScreen_n9r0)
                    is SearchError.NetworkError -> stringResource(R.string.st_SearchScreen_c1e2)
                    else                        -> stringResource(R.string.st_SearchScreen_s3e4)
                }
                Box(Modifier.fillMaxSize()) {
                    ErrorState(
                        title               = errorTitle,
                        message             = uiState.error?.userMessage() ?: "Nothing found for \"${uiState.query}\"",
                        onRetry             = onRetry,
                        errorType           = errorType,
                        onReturnToDashboard = onReturnToDashboard,
                        onOpenDnsSettings   = onOpenDnsSettings,
                        onOpenEngineSettings = onOpenEngineSettings,
                        modifier            = Modifier.align(Alignment.Center),
                    )
                }
            }

            "results" -> ResultsPage(
                uiState            = uiState,
                visibleResults     = visibleResults,
                siteCandidates     = siteCandidates,
                onResultClick      = onResultClick,
                onLongPress        = onLongPress,
                onLoadMore         = onLoadMore,
                onBackClick        = onBackClick,
                onCategorySelected = onCategorySelected,
                onCopyMathResult   = onCopyMathResult,
                onOpenCalculator   = onOpenCalculator,
                onSiteFilter       = onSiteFilter,
                onClearSiteFilter  = onClearSiteFilter,
                onVideoPlay        = onVideoPlay,
                onVideoDownload    = onVideoDownload,
                onImageDownload    = onImageDownload,
                activeVideoId      = activeVideoId,
                onStopVideo        = onStopVideo,
                onVideoFullscreen  = onVideoFullscreen,
            )

            else -> HomePage(
                uiState             = uiState,
                history             = history,
                bookmarks           = bookmarks,
                quickLinks          = quickLinks,
                browserHistory      = browserHistory,
                onUrlOpen           = onUrlOpen,
                onResumeTab          = onResumeTab,
                onAddQuickLink      = onAddQuickLink,
                onEditQuickLink     = onEditQuickLink,
                onEditBookmark      = onEditBookmark,
                onRemoveBookmark    = onRemoveBookmark,
                onDeleteHistory     = onDeleteHistory,
                onClearHistory      = onClearHistory,
                onDeleteBrowserHistory = onDeleteBrowserHistory,
                onClearBrowserHistory = onClearBrowserHistory,
                onSeeAllBookmarks   = onSeeAllBookmarks,
                onSearch            = onSearch,
                onOpenHistory       = onOpenHistory,
            )
        }
    }
}

// ══════════════════════════════════════════════════════════
//  HOME PAGE
// ══════════════════════════════════════════════════════════

@Composable
private fun HomePage(
    uiState: SearchUiState,
    history: List<SearchHistoryEntry>,
    bookmarks: List<BookmarkEntry>,
    quickLinks: List<QuickLinkEntry>,
    browserHistory: List<com.frerox.toolz.data.browser.BrowserHistoryItem>,
    onUrlOpen: (String) -> Unit,
    onResumeTab: (String, String) -> Unit,
    onAddQuickLink: () -> Unit,
    onEditQuickLink: (QuickLinkEntry) -> Unit,
    onEditBookmark: (BookmarkEntry) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onDeleteBrowserHistory: (String) -> Unit,
    onClearBrowserHistory: () -> Unit,
    onSeeAllBookmarks: () -> Unit,
    onSearch: (String) -> Unit,
    onOpenHistory: () -> Unit = {},
) {
    val listState = rememberLazyListState()

    // "Always land at the top when entering the tool": fires on every composition
    // entry of HomePage. The scroll is deferred one frame because LazyColumn restores
    // a remembered scroll position AFTER first composition — an immediate scroll on
    // entry gets overwritten by that restoration (the "scroll-to-top doesn't work"
    // bug). Unconditional: the user asked for top on EVERY tool entry.
    LaunchedEffect(Unit) {
        listState.scrollToItem(0)
        withFrameNanos { }
        listState.scrollToItem(0)
    }

    LazyColumn(
        state           = listState,
        modifier        = Modifier
            .fillMaxSize()
            .fadingEdges(),
        contentPadding  = PaddingValues(
            top    = 20.dp,
            bottom = 120.dp,
            start  = 20.dp,
            end    = 20.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        // ── 1. Greeting & Stats Card ─────────────────────
        if (uiState.showGreetingCard) {
            item(key = "greeting") {
                BrowserPulseCard(
                    userName = uiState.userName,
                    engine = uiState.searchEngine,
                    tabCount = uiState.tabs.size,
                    isPrivate = uiState.isIncognito,
                    bookmarkCount = bookmarks.size,
                )
            }
        }

        // ── 2. Continue Browsing (Open Tabs) ─────────────
        if (uiState.tabs.isNotEmpty()) {
            item(key = "continueBrowsing") {
                ContinueBrowsingSection(
                    tabs = uiState.tabs,
                    onOpen = { onResumeTab(it.id, it.url) },
                )
            }
        }

        // ── 3. Quick Links (Top Sites) ───────────────────
        item(key = "quickLinks") {
            QuickLinksSection(
                quickLinks     = quickLinks,
                onTileClick    = { onUrlOpen(it) },
                onAddClick     = onAddQuickLink,
                onEditClick    = { onEditQuickLink(it) },
            )
        }

        // ── 4. Bookmarks ─────────────────────────────────
        if (bookmarks.isNotEmpty()) {
            item(key = "bookmarks") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title       = stringResource(R.string.st_SearchScreen_bookmarks),
                        actionLabel = if (bookmarks.size > 3) stringResource(R.string.st_SearchScreen_see_all) else null,
                        onAction    = onSeeAllBookmarks,
                    )
                    LazyRow(
                        contentPadding        = PaddingValues(end = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(bookmarks, key = { it.id }) { bm ->
                            BookmarkCard(
                                title = bm.title,
                                url = bm.url,
                                onClick = { onUrlOpen(bm.url) },
                                onLongClick = { onEditBookmark(bm) }
                            )
                        }
                    }
                }
            }
        }

        // ── 5. History entry: one card into the full History screen ───
        item(key = "historyCard") {
            HistoryEntryCard(
                searchCount = history.size,
                visitedCount = browserHistory.size,
                onClick = onOpenHistory,
            )
        }
    }
}

@Composable
private fun BrowserPulseCard(
    userName: String,
    engine: String,
    tabCount: Int,
    isPrivate: Boolean,
    bookmarkCount: Int,
) {
    // Redesigned after the dashboard status hero (DashboardStatusHero):
    // no bordered card, no metric chips. Flat hero block: coloured eyebrow,
    // reserved two-line headline block (no height bounce), one quiet stats
    // line, and the same fixed 36dp icon well the hero reserves.
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greeting = when (hour) {
        in 0..4 -> "Good night"
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
    val name = userName.takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty()
    val engineLabel = engine.lowercase().replaceFirstChar { it.titlecase() }
    val eyebrow = if (isPrivate) "PRIVATE BROWSING" else "WEB SEARCH"
    val eyebrowColor = if (isPrivate) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    val wellColor = if (isPrivate) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer
    val wellContent = if (isPrivate) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
    val wellIcon = when {
        isPrivate -> Icons.Rounded.VisibilityOff
        hour in 0..4 || hour >= 18 -> Icons.Rounded.NightsStay
        else -> Icons.Rounded.WbSunny
    }
    // Reserve exactly two headline lines (dashboard hero pattern) so the
    // block height never changes with greeting/name length.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val headlineLine = MaterialTheme.typography.headlineSmall.lineHeight.let {
        if (it == androidx.compose.ui.unit.TextUnit.Unspecified) MaterialTheme.typography.headlineSmall.fontSize else it
    }
    val reservedHeight = with(density) { (headlineLine * 2).toDp() }
    val statsLine = listOf(
        if (tabCount == 1) "1 tab open" else "$tabCount tabs open",
        if (bookmarkCount == 1) "1 saved page" else "$bookmarkCount saved pages",
        engineLabel,
    ).joinToString("  \u00b7  ")

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f).heightIn(min = reservedHeight + 24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelLarge,
                color = eyebrowColor,
                maxLines = 1,
            )
            Text(
                text = "$greeting$name",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = statsLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        ExpressiveSurface(
            shape = RoundedCornerShape(16.dp),
            color = wellColor,
            contentColor = wellContent,
            modifier = Modifier.size(36.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(wellIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────
//  HISTORY: one entry card on home -> full-screen History screen.
//  Flat M3 list (no per-row cards), in-screen filter, day grouping,
//  relative times, overflow clear with confirmation.
// ──────────────────────────────────────────────────────────────────────────

@Composable
private fun HistoryEntryCard(
    searchCount: Int,
    visitedCount: Int,
    onClick: () -> Unit,
) {
    ExpressiveSurface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .18f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ExpressiveSurface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.History, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text("History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        searchCount == 0 && visitedCount == 0 -> "No history yet"
                        visitedCount == 0 -> "$searchCount searches"
                        searchCount == 0 -> "$visitedCount visited pages"
                        else -> "$visitedCount pages \u00b7 $searchCount searches"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun historyDayLabel(timestamp: Long, now: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val todayStart = cal.apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    val yesterdayStart = todayStart - 24L * 60 * 60 * 1000
    val weekStart = todayStart - 6L * 24 * 60 * 60 * 1000
    return when {
        timestamp >= todayStart -> "Today"
        timestamp >= yesterdayStart -> "Yesterday"
        timestamp >= weekStart -> "This week"
        else -> "Older"
    }
}

private fun historyRelTime(timestamp: Long, now: Long): String {
    val diffMin = ((now - timestamp) / 60_000L).coerceAtLeast(0)
    return when {
        diffMin < 1 -> "Just now"
        diffMin < 60 -> "${diffMin}m ago"
        diffMin < 60 * 24 -> {
            val h = diffMin / 60
            when (historyDayLabel(timestamp, now)) {
                "Today" -> "${h}h ago"
                "Yesterday" -> "Yesterday"
                else -> java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
            }
        }
        else -> when (historyDayLabel(timestamp, now)) {
            "Yesterday" -> "Yesterday"
            else -> java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
        }
    }
}

private enum class HistoryTab { ALL, PAGES, SEARCHES }
private enum class HistoryClearTarget { NONE, SEARCHES, PAGES, ALL }

@Composable
private fun HistoryScreen(
    searches: List<SearchHistoryEntry>,
    visited: List<com.frerox.toolz.data.browser.BrowserHistoryItem>,
    onBack: () -> Unit,
    onSearchAgain: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onDeleteSearch: (Long) -> Unit,
    onClearSearches: () -> Unit,
    onRemoveVisited: (String) -> Unit,
    onClearVisited: () -> Unit,
) {
    var filter by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(HistoryTab.ALL) }
    var menuOpen by remember { mutableStateOf(false) }
    var clearTarget by remember { mutableStateOf(HistoryClearTarget.NONE) }
    val now = remember { System.currentTimeMillis() }

    val q = filter.trim().lowercase()
    val pageRows = visited.filter {
        tab != HistoryTab.SEARCHES && (q.isEmpty() || it.title.lowercase().contains(q) || it.url.lowercase().contains(q))
    }
    val searchRows = searches.filter {
        tab != HistoryTab.PAGES && (q.isEmpty() || it.query.lowercase().contains(q))
    }
    // Unified rows grouped by day, newest first within each day.
    val grouped = remember(pageRows, searchRows, now) {
        val pages = pageRows.map { Triple(it.visitedAt, "page", it as Any) }
        val srchs = searchRows.map { Triple(it.timestamp, "search", it as Any) }
        (pages + srchs)
            .sortedByDescending { it.first }
            .groupBy { historyDayLabel(it.first, now) }
    }
    val groupOrder = listOf("Today", "Yesterday", "This week", "Older")

    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.fillMaxHeight().widthIn(max = 840.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExpressiveIconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(22.dp))
                }
                Text(
                    "History",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                Box {
                    ExpressiveIconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "History options", modifier = Modifier.size(22.dp))
                    }
                    ExpressiveDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Clear searches") },
                            leadingIcon = { Icon(Icons.Rounded.SearchOff, null) },
                            enabled = searches.isNotEmpty(),
                            onClick = { menuOpen = false; clearTarget = HistoryClearTarget.SEARCHES },
                        )
                        DropdownMenuItem(
                            text = { Text("Clear visited pages") },
                            leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null) },
                            enabled = visited.isNotEmpty(),
                            onClick = { menuOpen = false; clearTarget = HistoryClearTarget.PAGES },
                        )
                        DropdownMenuItem(
                            text = { Text("Clear all history", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                            enabled = searches.isNotEmpty() || visited.isNotEmpty(),
                            onClick = { menuOpen = false; clearTarget = HistoryClearTarget.ALL },
                        )
                    }
                }
            }

            ExpressiveOutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                placeholder = { Text("Search history") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                trailingIcon = {
                    if (filter.isNotEmpty()) {
                        ExpressiveIconButton(onClick = { filter = "" }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear filter", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                ),
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                com.frerox.toolz.ui.components.ExpressiveFilterChip(
                    selected = tab == HistoryTab.ALL,
                    onClick = { tab = HistoryTab.ALL },
                    label = { Text("All") },
                )
                com.frerox.toolz.ui.components.ExpressiveFilterChip(
                    selected = tab == HistoryTab.PAGES,
                    onClick = { tab = HistoryTab.PAGES },
                    label = { Text("Pages${if (visited.isNotEmpty()) " \u00b7 ${visited.size}" else ""}") },
                )
                com.frerox.toolz.ui.components.ExpressiveFilterChip(
                    selected = tab == HistoryTab.SEARCHES,
                    onClick = { tab = HistoryTab.SEARCHES },
                    label = { Text("Searches${if (searches.isNotEmpty()) " \u00b7 ${searches.size}" else ""}") },
                )
            }

            if (searches.isEmpty() && visited.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    ExpressiveSurface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(72.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("No history yet", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Searches and visited pages will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            } else if (grouped.values.all { it.isEmpty() }) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("No matches for \u201c$filter\u201d", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Nothing in your history matches that search.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(onClick = { filter = "" }, shape = RoundedCornerShape(14.dp)) {
                        Text("Clear search")
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().fadingEdges(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 120.dp),
                ) {
                    groupOrder.filter { grouped[it]?.isNotEmpty() == true }.forEach { label ->
                        item(key = "group-$label") {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
                            )
                        }
                        items(grouped.getValue(label), key = { row ->
                            if (row.second == "page") "p" + (row.third as com.frerox.toolz.data.browser.BrowserHistoryItem).url
                            else "s" + (row.third as SearchHistoryEntry).id
                        }) { row ->
                            if (row.second == "page") {
                                val item = row.third as com.frerox.toolz.data.browser.BrowserHistoryItem
                                HistoryListRow(
                                    title = item.title.ifBlank { BrowserAddressResolver.displayHost(item.url) },
                                    subtitle = BrowserAddressResolver.displayHost(item.url) + " \u00b7 " + historyRelTime(item.visitedAt, now),
                                    icon = { PrivacyFaviconImage(url = item.url, size = 20.dp) },
                                    onClick = { onOpenUrl(item.url) },
                                    onRemove = { onRemoveVisited(item.url) },
                                    removeDescription = "Remove ${item.title.ifBlank { item.url }} from history",
                                )
                            } else {
                                val entry = row.third as SearchHistoryEntry
                                HistoryListRow(
                                    title = entry.query,
                                    subtitle = historyRelTime(entry.timestamp, now),
                                    icon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { onSearchAgain(entry.query) },
                                    onRemove = { onDeleteSearch(entry.id) },
                                    removeDescription = "Remove search ${entry.query}",
                                )
                            }
                            ExpressiveDivider(
                                modifier = Modifier.padding(start = 68.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            )
                        }
                    }
                }
            }
        }
    }

    if (clearTarget != HistoryClearTarget.NONE) {
        val (title, text) = when (clearTarget) {
            HistoryClearTarget.SEARCHES -> "Clear searches?" to "All recent searches will be removed. Visited pages stay."
            HistoryClearTarget.PAGES -> "Clear visited pages?" to "All visited pages will be removed. Recent searches stay."
            else -> "Clear all history?" to "Recent searches and visited pages will all be removed. This cannot be undone."
        }
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { clearTarget = HistoryClearTarget.NONE },
            icon = { Icon(Icons.Rounded.DeleteSweep, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(title) },
            text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveButton(
                    onClick = {
                        when (clearTarget) {
                            HistoryClearTarget.SEARCHES -> onClearSearches()
                            HistoryClearTarget.PAGES -> onClearVisited()
                            HistoryClearTarget.ALL -> { onClearSearches(); onClearVisited() }
                            HistoryClearTarget.NONE -> Unit
                        }
                        clearTarget = HistoryClearTarget.NONE
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("Clear") }
            },
            dismissButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { clearTarget = HistoryClearTarget.NONE }) { Text("Cancel") }
            },
            shape = RoundedCornerShape(24.dp),
        )
    }
}

@Composable
private fun HistoryListRow(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    removeDescription: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 4.dp, top = 10.dp, bottom = 10.dp, end = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ExpressiveSurface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) { icon() }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ExpressiveIconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = removeDescription, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ContinueBrowsingSection(tabs: List<com.frerox.toolz.data.browser.TabEntry>, onOpen: (com.frerox.toolz.data.browser.TabEntry) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(title = "Continue browsing")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(end = 4.dp)) {
            items(tabs.sortedByDescending { it.lastAccessed }.take(1), key = { it.id }) { tab ->
                ExpressiveSurface(
                    onClick = { onOpen(tab) },
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .35f)),
                    modifier = Modifier.width(190.dp).height(112.dp),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PrivacyFaviconImage(url = tab.url, size = 20.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                BrowserAddressResolver.displayHost(tab.url),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (tab.isPrivate) {
                                Spacer(Modifier.weight(1f))
                                Icon(Icons.Rounded.VisibilityOff, null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Text(tab.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserHistorySection(
    items: List<com.frerox.toolz.data.browser.BrowserHistoryItem>,
    onOpen: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(title = "Recently visited", actionLabel = "Clear", onAction = onClear)
        ExpressiveSurface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .3f)),
        ) {
            Column {
                // Show only the single most recent visit
                items.firstOrNull()?.let { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpen(item.url) }
                            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PrivacyFaviconImage(url = item.url, size = 22.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(BrowserAddressResolver.displayHost(item.url), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        ExpressiveIconButton(onClick = { onRemove(item.url) }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(com.frerox.toolz.R.string.st_SearchScreen_ws_remove_history_desc), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════
//  GREETING HEADER
// ══════════════════════════════════════════════════════════

@Composable
private fun GreetingHeader(userName: String) {
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when {
        hour < 5  -> stringResource(R.string.st_SearchScreen_greeting_night)
        hour < 12 -> stringResource(R.string.st_SearchScreen_greeting_morning)
        hour < 18 -> stringResource(R.string.st_SearchScreen_greeting_afternoon)
        else      -> stringResource(R.string.st_SearchScreen_greeting_evening)
    }
    val name = if (userName.isNotBlank()) ", $userName" else ""

    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    AnimatedVisibility(
        visible = visible,
        enter   = fadeIn(tween(500)) + slideInVertically(
            initialOffsetY = { it / 5 },
            animationSpec  = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow),
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "$greeting$name",
                style      = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color      = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                stringResource(R.string.st_SearchScreen_where_to),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ══════════════════════════════════════════════════════════
//  QUICK LINKS SECTION
// ══════════════════════════════════════════════════════════

@Composable
private fun QuickLinksSection(
    quickLinks: List<QuickLinkEntry>,
    onTileClick: (String) -> Unit,
    onAddClick: () -> Unit,
    onEditClick: (QuickLinkEntry) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(title = stringResource(R.string.st_SearchScreen_quick_access))
        LazyRow(
            contentPadding        = PaddingValues(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(quickLinks, key = { it.id }) { ql ->
                QuickAccessTile(
                    title       = ql.title,
                    url         = ql.url,
                    onClick     = { onTileClick(ql.url) },
                    onLongClick = { onEditClick(ql) },
                )
            }
            item { AddQuickAccessTile(onClick = onAddClick) }
        }
    }
}


// ══════════════════════════════════════════════════════════
//  RESULTS PAGE
// ══════════════════════════════════════════════════════════

@Composable
private fun ResultsPage(
    uiState: SearchUiState,
    visibleResults: List<SearchResult>,
    siteCandidates: List<String>,
    onResultClick: (SearchResult) -> Unit,
    onLongPress: (SearchResult) -> Unit,
    onLoadMore: () -> Unit,
    onBackClick: () -> Unit,
    onCategorySelected: (SearchCategory) -> Unit = {},
    onCopyMathResult: (String) -> Unit = {},
    onOpenCalculator: () -> Unit = {},
    onSiteFilter: (String) -> Unit = {},
    onClearSiteFilter: () -> Unit = {},
    onVideoPlay: (SearchResult) -> Unit = {},
    onVideoDownload: (SearchResult) -> Unit = {},
    onImageDownload: (String) -> Unit = {},
    activeVideoId: String? = null,
    onStopVideo: () -> Unit = {},
    onVideoFullscreen: (SearchResult) -> Unit = {},
) {
    val listState = rememberLazyListState()

    // Trigger load-more when 4 items from end — distinct + throttle to avoid rapid double-fire
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = info.totalItemsCount
            if (total == 0) false else last >= total - 4
        }.collect { nearEnd ->
            if (nearEnd && uiState.canLoadMore && uiState.phase == SearchPhase.Results) {
                onLoadMore()
            }
        }
    }

    LazyColumn(
        state           = listState,
        modifier        = Modifier
            .fillMaxSize()
            .fadingEdges(),
        contentPadding  = PaddingValues(
            start  = 16.dp,
            top    = 12.dp,
            end    = 16.dp,
            bottom = 120.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Category filter chips
        item(key = "categoryChips") {
            SearchCategoryChips(
                selectedCategory   = uiState.category,
                onCategorySelected = onCategorySelected,
                modifier           = Modifier.animateItem(),
            )
        }

        // Site filter: quick "only this domain" chips + active-filter indicator
        if (uiState.siteFilter != null || siteCandidates.isNotEmpty()) {
            item(key = "siteFilter") {
                Row(
                    modifier = Modifier.fillMaxWidth().animateItem(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    uiState.siteFilter?.let { host ->
                        ExpressiveSurface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    host,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                ExpressiveIconButton(onClick = onClearSiteFilter, modifier = Modifier.size(24.dp)) {
                                    Icon(
                                        Icons.Rounded.Close, "Clear site filter",
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    }
                    if (uiState.siteFilter == null) {
                        siteCandidates.forEach { host ->
                            ExpressiveSurface(
                                onClick = { onSiteFilter(host) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    host,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Instant math result card
        uiState.mathResult?.let { math ->
            item(key = "mathResult") {
                InstantMathCard(
                    mathResult       = math,
                    onCopy           = onCopyMathResult,
                    onOpenCalculator = onOpenCalculator,
                    modifier         = Modifier.animateItem(
                        fadeInSpec = tween(250),
                        placementSpec = spring(Spring.DampingRatioLowBouncy),
                    ),
                )
            }
        }

        item(key = "resultsCount") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, bottom = 2.dp)
                    .animateItem(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.st_SearchScreen_results_count, visibleResults.size),
                    style    = MaterialTheme.typography.labelSmall,
                    color    = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                )
                // Search latency feedback — closes the loop on "did the tool actually do work".
                uiState.searchDurationMs?.takeIf { uiState.siteFilter == null }?.let { ms ->
                    Text(
                        "• %.1fs".format(ms / 1000.0),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    )
                }
            }
        }

        if (uiState.results.isEmpty() && (uiState.category == SearchCategory.IMAGES || uiState.category == SearchCategory.VIDEOS) && uiState.phase == SearchPhase.Results) {
            item(key = "mediaEmpty") {
                ProviderUnavailableCard(
                    category = uiState.category,
                    onSearchAll = { onCategorySelected(SearchCategory.ALL) },
                    modifier = Modifier.animateItem(),
                )
            }
        }

        itemsIndexed(
            items = visibleResults,
            key   = { index, result -> "${result.url}_$index" },
        ) { index, result ->
            when (uiState.category) {
                // Image results come in pairs inside a single row — a 2-up grid shows
                // twice the media per screen vs. stacking full-width cards. Odd indexes
                // render as the right half of the previous item's row.
                SearchCategory.IMAGES -> {
                    if (index % 2 == 0) {
                        val second = visibleResults.getOrNull(index + 1)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .animateItem(
                                    fadeInSpec    = tween(300, delayMillis = (index * 35).coerceAtMost(400)),
                                    placementSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow),
                                ),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(Modifier.weight(1f).fillMaxHeight()) {
                                NativeImageCard(
                                    result   = result,
                                    onClick  = { onResultClick(result) },
                                    onDownload = { onImageDownload(result.imageUrl ?: result.url) },
                                    onLongClick = { onLongPress(result) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Box(Modifier.weight(1f).fillMaxHeight()) {
                                if (second != null) {
                                    NativeImageCard(
                                        result   = second,
                                        onClick  = { onResultClick(second) },
                                        onDownload = { onImageDownload(second.imageUrl ?: second.url) },
                                        onLongClick = { onLongPress(second) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    // Placeholder to keep uniform row height when odd count
                                    Spacer(modifier = Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                }
                SearchCategory.VIDEOS -> {
                    val ytId = youTubeVideoId(result.url)
                    val isPlaying = ytId != null && ytId == activeVideoId
                    NativeVideoCard(
                        result   = result,
                        // Thumbnail press on a YouTube video starts the inline embed;
                        // non-YouTube results open in the browser as before.
                        onClick  = {
                            if (ytId != null) onVideoPlay(result) else onResultClick(result)
                        },
                        onDownload = if (ytId != null) {
                            { onVideoDownload(result) }
                        } else null,
                        isPlaying = isPlaying,
                        videoId = ytId,
                        onClosePlayer = onStopVideo,
                        onFullscreen = { onVideoFullscreen(result) },
                        modifier = Modifier.animateItem(
                            fadeInSpec    = tween(300, delayMillis = (index * 35).coerceAtMost(400)),
                            placementSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow),
                        ),
                    )
                }
                else -> {
                    SearchResultCard(
                        result      = result,
                        onClick     = { onResultClick(result) },
                        onLongClick = { onLongPress(result) },
                        modifier    = Modifier.animateItem(
                            fadeInSpec    = tween(300, delayMillis = (index * 35).coerceAtMost(400)),
                            placementSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow),
                        ),
                    )
                }
            }
        }

        // Footer
        item(key = "footer") {
            when {
                uiState.phase == SearchPhase.LoadingMore -> {
                    Box(
                        modifier         = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        com.frerox.toolz.ui.components.ToolzLoadingIndicator(
                            modifier = Modifier.size(32.dp),
                            color    = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                uiState.canLoadMore && uiState.results.isNotEmpty() -> {
                    Column(
                        modifier            = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                            onClick = onLoadMore,
                            shape   = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.ExpandMore, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.st_SearchScreen_l5m6))
                        }
                        Text(
                            stringResource(R.string.st_SearchScreen_r7m8),
                            style  = MaterialTheme.typography.labelSmall,
                            color  = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        )
                    }
                }
                !uiState.canLoadMore && uiState.results.isNotEmpty() -> {
                    Column(
                        modifier            = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            stringResource(R.string.st_SearchScreen_y9e0),
                            style  = MaterialTheme.typography.bodyMedium,
                            color  = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                        )
                        com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton(
                            onClick = onBackClick,
                            shape   = RoundedCornerShape(14.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack, null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.st_SearchScreen_b1h2))
                        }
                    }
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════
//  TAB COUNT FAB
// ══════════════════════════════════════════════════════════


// ══════════════════════════════════════════════════════════
//  BOTTOM SHEETS
// ══════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchSettingsSheet(
    onDismiss: () -> Unit,
    currentEngine: String,
    onEngineClick: () -> Unit,
    adBlockEnabled: Boolean,
    onAdBlockToggle: (Boolean) -> Unit,
    currentDns: String,
    onDnsClick: () -> Unit,
    safeSearch: Boolean,
    onSafeSearchToggle: (Boolean) -> Unit,
    isIncognito: Boolean,
    onIncognitoToggle: () -> Unit,
    autofillEnabled: Boolean,
    onAutofillToggle: (Boolean) -> Unit,
    showGreetingCard: Boolean = false,
    onGreetingCardToggle: (Boolean) -> Unit = {},
) {
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        shape            = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor   = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(R.string.st_SearchScreen_s3s4),
                style      = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))

            // Engine Selection Card
            ExpressiveSurface(
                onClick        = onEngineClick,
                shape          = RoundedCornerShape(20.dp),
                color          = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier       = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier              = Modifier.padding(16.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ExpressiveSurface(
                        modifier = Modifier.size(40.dp),
                        shape    = RoundedCornerShape(12.dp),
                        color    = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Search, null,
                                modifier = Modifier.size(20.dp),
                                tint     = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.st_SearchScreen_s5e6),
                            style      = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            currentEngine.lowercase().replaceFirstChar(Char::uppercase),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight, null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(4.dp))

            SettingsToggleRow(
                title    = "Show Greeting & Stats",
                subtitle = "Display quick browser pulse card on home",
                checked  = showGreetingCard,
                onCheckedChange = onGreetingCardToggle,
                leadingIcon = {
                    Icon(
                        Icons.Rounded.WavingHand, null,
                        modifier = Modifier.size(20.dp),
                        tint = if (showGreetingCard) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            SettingsToggleRow(
                title    = stringResource(R.string.st_SearchScreen_s7s8),
                subtitle = stringResource(R.string.st_SearchScreen_f9e0),
                checked  = safeSearch,
                onCheckedChange = onSafeSearchToggle,
                leadingIcon = {
                    Icon(
                        Icons.Rounded.FamilyRestroom, null,
                        modifier = Modifier.size(20.dp),
                        tint = if (safeSearch) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            SettingsToggleRow(
                title    = stringResource(R.string.st_SearchScreen_a1b2),
                subtitle = stringResource(R.string.st_SearchScreen_b3d4),
                checked  = adBlockEnabled,
                onCheckedChange = onAdBlockToggle,
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Shield, null,
                        modifier = Modifier.size(20.dp),
                        tint = if (adBlockEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            SettingsToggleRow(
                title    = stringResource(R.string.st_SearchScreen_i5m6),
                subtitle = stringResource(R.string.st_SearchScreen_d7s8),
                checked  = isIncognito,
                onCheckedChange = { onIncognitoToggle() },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.VisibilityOff, null,
                        modifier = Modifier.size(20.dp),
                        tint = if (isIncognito) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            SettingsToggleRow(
                title    = stringResource(R.string.st_SearchScreen_p9a0),
                subtitle = stringResource(R.string.st_SearchScreen_f1c2),
                checked  = autofillEnabled,
                onCheckedChange = onAutofillToggle,
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Key, null,
                        modifier = Modifier.size(20.dp),
                        tint = if (autofillEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )

            Spacer(Modifier.height(4.dp))
            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(4.dp))

            // DNS row — tappable link
            ExpressiveSurface(
                onClick        = onDnsClick,
                shape          = RoundedCornerShape(16.dp),
                color          = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier       = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier              = Modifier.padding(16.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ExpressiveSurface(
                        modifier = Modifier.size(40.dp),
                        shape    = RoundedCornerShape(12.dp),
                        color    = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Dns, null,
                                modifier = Modifier.size(20.dp),
                                tint     = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.st_SearchScreen_d3p4),
                            style      = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            currentDns.lowercase().replaceFirstChar(Char::uppercase),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight, null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SecuritySheet(
    onDismiss: () -> Unit,
    currentProvider: String,
    adBlockEnabled: Boolean,
    isIncognito: Boolean,
    autofillEnabled: Boolean,
    onAdBlockToggle: (Boolean) -> Unit,
    onIncognitoToggle: (Boolean) -> Unit,
    onAutofillToggle: (Boolean) -> Unit,
    onPresetSelect: (String) -> Unit,
    onDnsClick: () -> Unit,
    onCustomizeAdBlock: () -> Unit,
) {
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        shape            = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor   = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.st_SearchScreen_p5s6), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))

            // Presets
            Text(stringResource(R.string.st_SearchScreen_p7r8), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("LOW" to stringResource(R.string.st_SearchScreen_s9t0), "BASIC" to stringResource(R.string.st_SearchScreen_e1n2), "MAX" to stringResource(R.string.st_SearchScreen_m3a4)).forEach { (k, l) ->
                    com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                        onClick   = { onPresetSelect(k) },
                        shape     = RoundedCornerShape(14.dp),
                        modifier  = Modifier.weight(1f),
                    ) { Text(l, style = MaterialTheme.typography.labelMedium) }
                }
            }
            Spacer(Modifier.height(12.dp))
            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(4.dp))

            Column {
                SettingsToggleRow(stringResource(R.string.st_SearchScreen_a1b2), stringResource(R.string.st_SearchScreen_z5b6), adBlockEnabled, onAdBlockToggle,
                    leadingIcon = { Icon(Icons.Rounded.Shield, null, Modifier.size(20.dp), tint = if (adBlockEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) })
                
                AnimatedVisibility(visible = adBlockEnabled) {
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                        onClick = onCustomizeAdBlock,
                        modifier = Modifier.padding(start = 54.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.st_SearchScreen_c7b8), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            SettingsToggleRow(stringResource(R.string.st_SearchScreen_i5m6), stringResource(R.string.st_SearchScreen_n9h0), isIncognito, onIncognitoToggle,
                leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null, Modifier.size(20.dp), tint = if (isIncognito) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) })
            SettingsToggleRow(stringResource(R.string.st_SearchScreen_p9a0), stringResource(R.string.st_SearchScreen_b1v2), autofillEnabled, onAutofillToggle,
                leadingIcon = { Icon(Icons.Rounded.Key, null, Modifier.size(20.dp), tint = if (autofillEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) })

            Spacer(Modifier.height(12.dp))
            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(4.dp))

            // DNS Selection Card
            ExpressiveSurface(
                onClick        = onDnsClick,
                shape          = RoundedCornerShape(20.dp),
                color          = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier       = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier              = Modifier.padding(16.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ExpressiveSurface(
                        modifier = Modifier.size(40.dp),
                        shape    = RoundedCornerShape(12.dp),
                        color    = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Dns, null,
                                modifier = Modifier.size(20.dp),
                                tint     = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.st_SearchScreen_d3p4),
                            style      = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            currentProvider.lowercase().replaceFirstChar(Char::uppercase),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight, null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchEngineSheet(
    onDismiss: () -> Unit,
    currentEngine: String,
    engineHealth: Map<String, com.frerox.toolz.data.search.engine.EngineHealth> = emptyMap(),
    onEngineSelect: (String) -> Unit,
) {
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        shape            = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor   = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.st_SearchScreen_s5e6), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.st_SearchScreen_choose_engine), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))

            val engines = listOf(
                "META"       to ("Meta Search (Recommended)" to "Parallel search across Yahoo, Qwant, Marginalia, DuckDuckGo & Bing with consensus ranking"),
                "YAHOO"      to ("Yahoo Search" to "Fast, reliable web and news results"),
                "QWANT"      to ("Qwant" to "Privacy-first European search engine with independent web & media indexing"),
                "MARGINALIA" to ("Marginalia" to "Independent search engine focusing on non-commercial and text-rich web"),
                "BING"       to (stringResource(R.string.st_SearchScreen_b7i8) to stringResource(R.string.st_SearchScreen_m9s0)),
                "DUCKDUCKGO" to ("DuckDuckGo" to "Privacy-first search with no tracking and instant-answer support"),
            )

            engines.forEach { entry ->
                val key = entry.first
                val pair = entry.second
                val name = pair.first
                val desc = pair.second
                val selected = currentEngine == key
                val health = engineHealth[key]
                ExpressiveSurface(
                    onClick        = { onEngineSelect(key) },
                    shape          = RoundedCornerShape(16.dp),
                    color          = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier       = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier              = Modifier.padding(14.dp),
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ExpressiveSurface(
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.1f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    when(key) {
                                        "META" -> Icons.Rounded.Hub
                                        "YAHOO" -> Icons.Rounded.Language
                                        "QWANT" -> Icons.Rounded.Shield
                                        "MARGINALIA" -> Icons.Rounded.AutoStories
                                        "BING" -> Icons.Rounded.TravelExplore
                                        "DUCKDUCKGO" -> Icons.Rounded.Security
                                        else -> Icons.Rounded.Search
                                    },
                                    null,
                                    modifier = Modifier.size(20.dp),
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                name,
                                style      = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color      = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        // Live engine health dot (AI's choice)
                        if (health != null) {
                            val (dotColor, dotLabel) = when (health) {
                                com.frerox.toolz.data.search.engine.EngineHealth.OK -> Color(0xFF4CAF50) to "OK"
                                com.frerox.toolz.data.search.engine.EngineHealth.COOLDOWN -> Color(0xFFFFC107) to "Cooling down"
                                com.frerox.toolz.data.search.engine.EngineHealth.FAILING -> Color(0xFFF44336) to "Failing"
                            }
                            Box {
                                ExpressiveSurface(
                                    shape = CircleShape,
                                    color = dotColor,
                                    modifier = Modifier.size(10.dp).align(Alignment.Center),
                                ) { }
                            }
                        }
                        if (selected) {
                            Icon(
                                Icons.Rounded.CheckCircle, null,
                                modifier = Modifier.size(20.dp),
                                tint     = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DnsSheet(
    onDismiss: () -> Unit,
    currentProvider: String,
    customDns: String,
    onProviderSelect: (String) -> Unit,
    onCustomDnsChange: (String) -> Unit,
    benchmarks: Map<String, Long?> = emptyMap(),
    isBenchmarking: Boolean = false,
    onRunBenchmark: () -> Unit = {},
    onApplyFastest: () -> Unit = {}
) {
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        shape            = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor   = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.st_SearchScreen_doh), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.st_SearchScreen_e9t0), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                
                ExpressiveIconButton(
                    onClick = onRunBenchmark,
                    enabled = !isBenchmarking,
                    colors = IconButtonDefaults.filledTonalIconButtonColors()
                ) {
                    if (isBenchmarking) {
                        com.frerox.toolz.ui.components.ToolzWavyCircularProgressIndicator(modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Rounded.Speed, "Benchmark")
                    }
                }
            }
            
            Spacer(Modifier.height(8.dp))

            // Fastest / Auto Option
            ExpressiveSurface(
                onClick        = onApplyFastest,
                shape          = RoundedCornerShape(20.dp),
                color          = if (isBenchmarking) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) 
                                 else MaterialTheme.colorScheme.primaryContainer,
                modifier       = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier              = Modifier.padding(16.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.1f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.st_SearchScreen_a1f2),
                            style      = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color      = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            stringResource(R.string.st_SearchScreen_a3s4),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        )
                    }
                    if (isBenchmarking) {
                        com.frerox.toolz.ui.components.ToolzWavyCircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            val providers = listOf(
                "SYSTEM"            to (stringResource(R.string.st_SearchScreen_s5d6) to stringResource(R.string.st_SearchScreen_n7e8)),
                "ADGUARD"           to (stringResource(R.string.st_SearchScreen_a9g0) to stringResource(R.string.st_SearchScreen_a1t2)),
                "ADGUARD_FAMILY"    to (stringResource(R.string.st_SearchScreen_a3f4) to stringResource(R.string.st_SearchScreen_a5c6)),
                "CLOUDFLARE"        to (stringResource(R.string.st_SearchScreen_c7l8) to stringResource(R.string.st_SearchScreen_f9p0)),
                "CLOUDFLARE_FAMILY" to (stringResource(R.string.st_SearchScreen_c1f2) to stringResource(R.string.st_SearchScreen_m3a5)),
                "GOOGLE"            to (stringResource(R.string.st_SearchScreen_g5p6) to stringResource(R.string.st_SearchScreen_r7g8)),
                "QUAD9"             to (stringResource(R.string.st_SearchScreen_q9a0) to stringResource(R.string.st_SearchScreen_s1f2)),
                "NEXTDNS"           to (stringResource(R.string.st_SearchScreen_n3d5) to stringResource(R.string.st_SearchScreen_c5f6)),
                "MULLVAD_EXTENDED"  to (stringResource(R.string.st_SearchScreen_m7e8) to stringResource(R.string.st_SearchScreen_a9b3)),
                "CONTROLD"          to (stringResource(R.string.st_SearchScreen_c1d3) to stringResource(R.string.st_SearchScreen_f5f6)),
                "CLEANBROWSING_SECURITY" to (stringResource(R.string.st_SearchScreen_c7b9) to stringResource(R.string.st_SearchScreen_h9s0)),
                "CUSTOM"            to (stringResource(R.string.st_SearchScreen_c1u2) to stringResource(R.string.st_SearchScreen_y3o5)),
            )
            
            providers.forEach { entry ->
                val key = entry.first
                val pair = entry.second
                val name = pair.first
                val desc = pair.second
                val selected = currentProvider == key
                val latency = benchmarks[key.lowercase()]
                
                ExpressiveSurface(
                    onClick        = { onProviderSelect(key) },
                    shape          = RoundedCornerShape(16.dp),
                    color          = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier       = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier              = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    name,
                                    style      = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color      = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                                
                                if (latency != null) {
                                    val color = when {
                                        latency < 50  -> Color(0xFF4CAF50)
                                        latency < 150 -> Color(0xFFFFC107)
                                        else          -> Color(0xFFF44336)
                                    }
                                    Text(
                                        "${latency}ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = color,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp).background(color.copy(alpha = 0.1f), RoundedCornerShape(4.dp))
                                    )
                                }
                            }
                            Text(
                                desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (selected) {
                            Icon(
                                Icons.Rounded.CheckCircle, null,
                                modifier = Modifier.size(20.dp),
                                tint     = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            if (currentProvider == "CUSTOM") {
                Spacer(Modifier.height(4.dp))
                ExpressiveOutlinedTextField(
                    value         = customDns,
                    onValueChange = onCustomDnsChange,
                    label         = { Text(stringResource(R.string.st_SearchScreen_d5h6)) },
                    placeholder   = { Text(stringResource(R.string.st_SearchScreen_e7u8)) },
                    singleLine    = true,
                    shape         = RoundedCornerShape(16.dp),
                    modifier      = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResultActionsSheet(
    result: SearchResult,
    onDismiss: () -> Unit,
    onBookmarkToggle: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onFilterSite: () -> Unit = {},
) {
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        shape            = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor   = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            // Result preview header
            Row(
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier              = Modifier.padding(bottom = 16.dp),
            ) {
                FaviconImage(url = result.url, size = 32.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(result.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(result.displayUrl, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            Spacer(Modifier.height(8.dp))

            // Engine section — shows exactly which engines returned this result, so
            // the compact "✓ N engines" badge on the card is explorable. The primary
            // (highest-ranked) engine is highlighted.
            if (result.engines.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 10.dp),
                ) {
                    Text(
                        "Found on",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                    result.engines.forEachIndexed { idx, engineLabel ->
                        ExpressiveSurface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (idx == 0) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .background(
                                            sourceAccentColor(engineLabel),
                                            androidx.compose.foundation.shape.CircleShape,
                                        ),
                                )
                                Text(
                                    sourceLabel(engineLabel),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                )
                            }
                        }
                    }
                }
                ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                Spacer(Modifier.height(8.dp))
            }

            ActionRow(Icons.Rounded.BookmarkAdd, stringResource(R.string.st_SearchScreen_save_bookmarks), onBookmarkToggle)
            ActionRow(Icons.Rounded.FilterAlt, "Only show results from ${result.displayUrl}", onFilterSite)
            ActionRow(Icons.Rounded.Share, stringResource(R.string.st_SearchScreen_share_link), onShare)
            ActionRow(Icons.Rounded.ContentCopy, stringResource(R.string.st_SearchScreen_copy_url), onCopy)
        }
    }
}

@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllBookmarksSheet(
    bookmarks: List<BookmarkEntry>,
    onDismiss: () -> Unit,
    onBookmarkClick: (String) -> Unit,
    onEdit: (BookmarkEntry) -> Unit,
    onDelete: (String) -> Unit,
) {
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        shape            = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor   = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Text(
                stringResource(R.string.st_SearchScreen_all_bookmarks),
                style      = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier   = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            LazyColumn(
                modifier       = Modifier.heightIn(max = 480.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(bookmarks, key = { it.id }) { bm ->
                    ExpressiveSurface(
                        onClick  = { onBookmarkClick(bm.url) },
                        shape    = RoundedCornerShape(16.dp),
                        color    = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier              = Modifier.padding(12.dp),
                            verticalAlignment     = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FaviconImage(url = bm.url, size = 28.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bm.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(bm.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            var showMenu by remember { mutableStateOf(false) }
                            Box {
                                ExpressiveIconButton(onClick = { showMenu = true }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.MoreVert, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                                }
                                ExpressiveDropdownMenu(showMenu, { showMenu = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(com.frerox.toolz.R.string.st_SearchScreen_ws_edit)) }, leadingIcon = { Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp)) }, onClick = { onEdit(bm); showMenu = false })
                                    DropdownMenuItem(text = { Text(stringResource(com.frerox.toolz.R.string.st_SearchScreen_ws_delete), color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Rounded.Delete, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error) }, onClick = { onDelete(bm.url); showMenu = false })
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ══════════════════════════════════════════════════════════
//  ONBOARDING DIALOG
// ══════════════════════════════════════════════════════════

@Composable
private fun OnboardingDialog(onDismiss: () -> Unit) {
    com.frerox.toolz.ui.components.ExpressiveAlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            ExpressiveSurface(modifier = Modifier.size(56.dp), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Shield, null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        },
        title = { Text(stringResource(R.string.st_SearchScreen_onboarding_title), fontWeight = FontWeight.Bold) },
        text  = {
            Text(
                stringResource(R.string.st_SearchScreen_onboarding_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 22.sp,
            )
        },
        confirmButton = {
            com.frerox.toolz.ui.components.ToolzExpressiveButton(onClick = onDismiss, shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.st_SearchScreen_get_started)) }
        },
        shape = RoundedCornerShape(28.dp),
    )
}

// ══════════════════════════════════════════════════════════
//  ADD / EDIT DIALOG
// ══════════════════════════════════════════════════════════

@Composable
fun QuickLinkDialog(
    titleInitial: String = "",
    urlInitial:   String = "",
    dialogTitle:  String = stringResource(R.string.st_SearchScreen_quick_access),
    onDismiss:    () -> Unit,
    onConfirm:    (title: String, url: String) -> Unit,
) {
    var title by remember { mutableStateOf(titleInitial) }
    var url   by remember { mutableStateOf(urlInitial) }

    com.frerox.toolz.ui.components.ExpressiveAlertDialog(
        onDismissRequest = onDismiss,
        title  = { Text(dialogTitle, fontWeight = FontWeight.SemiBold) },
        text   = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExpressiveOutlinedTextField(
                    value         = title,
                    onValueChange = { title = it },
                    label         = { Text(stringResource(R.string.st_SearchScreen_title)) },
                    singleLine    = true,
                    shape         = RoundedCornerShape(14.dp),
                    modifier      = Modifier.fillMaxWidth(),
                )
                ExpressiveOutlinedTextField(
                    value         = url,
                    onValueChange = { url = it },
                    label         = { Text(stringResource(R.string.st_SearchScreen_url)) },
                    placeholder   = { Text(stringResource(R.string.st_SearchScreen_url_hint)) },
                    singleLine    = true,
                    shape         = RoundedCornerShape(14.dp),
                    modifier      = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            com.frerox.toolz.ui.components.ToolzExpressiveButton(
                onClick  = { onConfirm(title.trim(), url.trim()) },
                enabled  = title.isNotBlank() && url.isNotBlank(),
                shape    = RoundedCornerShape(14.dp),
            ) { Text(stringResource(R.string.st_SearchScreen_save)) }
        },
        dismissButton = {
            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onDismiss) { Text(stringResource(R.string.st_SearchScreen_c1a2)) }
        },
        shape = RoundedCornerShape(24.dp),
    )
}

// ── YouTube download banner helpers ──────────────────────────────────────────
// WorkInfo exposes output/progress but NOT input, so title/quality/isMp3 come
// from SearchViewModel.trackedDownloads (snapshotted at enqueue). Output keys
// ("display_name", "requested_quality", "actual_height", "error", "progress")
// mirror the worker companions.

/** Display title: tracked title, else saved file name on success. Never blank. */
private fun WorkInfo.ytTitle(metaTitle: String?, isMp3: Boolean): String {
    return metaTitle?.takeIf { it.isNotBlank() }
        ?: outputData.getString(com.frerox.toolz.worker.VideoDownloadWorker.KEY_DISPLAY_NAME)
            ?.takeIf { it.isNotBlank() }
        ?: if (isMp3) "MP3" else "Video"
}

/** 0..1 progress while RUNNING, or null when nothing reported yet (indeterminate). */
private fun WorkInfo.ytProgress(): Float? {
    if (state != WorkInfo.State.RUNNING) return null
    return progress.getFloat(com.frerox.toolz.worker.VideoDownloadWorker.KEY_PROGRESS, -1f)
        .takeIf { it > 0f }?.coerceIn(0f, 1f)
}

/** Requested quality label from tracked meta ("1080p", "MP3"…). Never blank. */
private fun ytRequestedQuality(metaQuality: String?): String {
    return metaQuality?.takeIf { it.isNotBlank() } ?: "Video"
}

/**
 * Honest saved-quality label from worker output: actual height when known,
 * downgrade suffix when the worker saved lower than asked, requested when the
 * exact height is unknown (yt-dlp path caps at the request, so ≈ requested).
 */
private fun WorkInfo.ytHonestQuality(metaQuality: String?): String {
    val requested = outputData.getString(com.frerox.toolz.worker.VideoDownloadWorker.KEY_REQUESTED_QUALITY)
        ?: ytRequestedQuality(metaQuality)
    val actual = outputData.getInt(com.frerox.toolz.worker.VideoDownloadWorker.KEY_ACTUAL_HEIGHT, -1)
    if (actual <= 0) return requested
    val reqH = requested.replace("p", "", ignoreCase = true).toIntOrNull()
    return if (reqH != null && actual < reqH - 60) "${actual}p (asked $requested)" else "${actual}p"
}

/** Worker-reported failure reason, if any. */
private fun WorkInfo.ytError(): String? {
    return outputData.getString(com.frerox.toolz.worker.VideoDownloadWorker.KEY_ERROR)
        ?.takeIf { it.isNotBlank() }
}
