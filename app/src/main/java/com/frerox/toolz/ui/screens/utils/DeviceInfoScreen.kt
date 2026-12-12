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

package com.frerox.toolz.ui.screens.utils

import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frerox.toolz.R
import com.frerox.toolz.data.battery.BatteryHealth
import com.frerox.toolz.data.battery.BatteryStatus
import com.frerox.toolz.data.device.CameraFacing
import com.frerox.toolz.data.device.DeviceSpecMapper
import com.frerox.toolz.data.device.LocalDeviceInfo
import com.frerox.toolz.data.device.SPEC_BRANDS
import com.frerox.toolz.data.device.brandOf
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ExpressiveRefreshIndicator
import com.frerox.toolz.ui.components.ExpressiveSearchField
import com.frerox.toolz.ui.components.ExpressiveStatePill
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.StaggeredEntrance
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzExpressiveIconButton
import com.frerox.toolz.ui.components.ToolzExpressiveTextButton
import com.frerox.toolz.ui.components.ToolzLoadingIndicator
import com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.toolzBackground
import java.util.Locale

private enum class Dest { Tabs, Detail, Enriching, Compare }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceInfoScreen(
    viewModel: DeviceInfoViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onOpenBatteryInfo: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = rememberToolzHapticFeedback()
    val performanceMode = LocalPerformanceMode.current

    val tabsBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState())
    val detailBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState())
    val compareBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState())

    val myDeviceListState = rememberLazyListState()
    val catalogListState = rememberLazyListState()

    val dest = when {
        state.showCompare -> Dest.Compare
        state.detailPayload != null -> Dest.Detail
        state.detailEntry != null -> Dest.Enriching
        else -> Dest.Tabs
    }

    val defaultTitle = stringResource(R.string.st_Tool_DeviceInfo)
    val title = when (dest) {
        Dest.Tabs -> defaultTitle
        Dest.Detail -> {
            val payload = state.detailPayload
            if (payload != null) {
                (brandOf(payload.matchedDevice) ?: payload.matchedDevice).ifBlank { defaultTitle }
            } else {
                defaultTitle
            }
        }
        Dest.Enriching -> state.detailEntry?.let { it.name.ifBlank { it.model } }
            ?.ifBlank { defaultTitle } ?: defaultTitle
        Dest.Compare -> stringResource(R.string.st_Device2_CompareTitle)
    }

    BackHandler(enabled = state.showCompare || state.detailPayload != null || state.detailEntry != null) {
        if (state.showCompare) {
            viewModel.setShowCompare(false)
        } else {
            viewModel.closeDetail()
        }
    }

    Box(modifier = Modifier.fillMaxSize().toolzBackground()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ExpressiveTopAppBar(
                title = title,
                navigationIcon = {
                    ToolzExpressiveIconButton(
                        onClick = {
                            when {
                                state.showCompare -> viewModel.setShowCompare(false)
                                state.detailPayload != null || state.detailEntry != null -> {
                                    viewModel.closeDetail()
                                }
                                else -> onBack()
                            }
                        },
                        modifier = Modifier.padding(8.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        ),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.st_DeviceInfoScreen_e5f6),
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                ),
                scrollBehavior = when (dest) {
                    Dest.Tabs -> tabsBehavior
                    Dest.Detail, Dest.Enriching -> detailBehavior
                    Dest.Compare -> compareBehavior
                },
                titleHorizontalAlignment = Alignment.Start,
                modifier = Modifier.statusBarsPadding(),
            )

            AnimatedContent(
                targetState = dest,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    if (performanceMode) {
                        fadeIn(tween(90)) togetherWith fadeOut(tween(90))
                    } else {
                        (fadeIn(
                            spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ) + slideInVertically(
                            initialOffsetY = { it / 12 },
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )) togetherWith (fadeOut() + slideOutVertically(
                            targetOffsetY = { -it / 12 },
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )) using SizeTransform(clip = false)
                    }
                },
                label = "deviceDest",
            ) { currentDest ->
                when (currentDest) {
                    Dest.Tabs -> Column(modifier = Modifier.fillMaxSize()) {
                        DeviceTabs(
                            selected = state.tab,
                            onSelect = { tab ->
                                haptic.tick()
                                viewModel.setTab(tab)
                            },
                        )
                        AnimatedContent(
                            targetState = state.tab,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            transitionSpec = {
                                if (performanceMode) {
                                    fadeIn(tween(90)) togetherWith fadeOut(tween(90))
                                } else {
                                    val toCatalog = targetState == DeviceInfoTab.CATALOG
                                    (slideInHorizontally(
                                        initialOffsetX = { w -> if (toCatalog) w / 4 else -w / 4 },
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    ) + fadeIn(
                                        spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    )) togetherWith (slideOutHorizontally(
                                        targetOffsetX = { w -> if (toCatalog) -w / 4 else w / 4 },
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    ) + fadeOut())
                                }
                            },
                            label = "deviceTabs",
                        ) { tab ->
                            when (tab) {
                                DeviceInfoTab.MY_DEVICE -> MyDeviceTab(
                                    state = state,
                                    viewModel = viewModel,
                                    listState = myDeviceListState,
                                    scrollBehavior = tabsBehavior,
                                    onOpenBatteryInfo = onOpenBatteryInfo,
                                )
                                DeviceInfoTab.CATALOG -> CatalogTab(
                                    state = state,
                                    viewModel = viewModel,
                                    listState = catalogListState,
                                    scrollBehavior = tabsBehavior,
                                )
                            }
                        }
                    }

                    Dest.Detail -> {
                        val payload = state.detailPayload
                        if (payload != null) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                DetailView(
                                    payload = payload,
                                    highlightedSection = state.highlightedSection,
                                    onHighlightSection = viewModel::setHighlightedSection,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                val inCompare = state.compare.any {
                                    deviceIdentity(it) == deviceIdentity(payload)
                                }
                                DetailFooterPill(
                                    inCompare = inCompare,
                                    compareFull = state.compare.size >= 3 && !inCompare,
                                    showGsmarena = isGsmarenaUrl(payload.sourceUrl),
                                    onToggleCompare = { viewModel.toggleCompare(payload) },
                                    onOpenGsmarena = {
                                        try {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(payload.sourceUrl)),
                                            )
                                        } catch (e: Exception) {
                                            Log.w("DeviceInfo", "No browser available for GSMArena link", e)
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.BottomCenter),
                                )
                            }
                        } else {
                            Box(modifier = Modifier.fillMaxSize())
                        }
                    }

                    Dest.Enriching -> EnrichingDetailPlaceholder(
                        state = state,
                        onRetry = { state.detailEntry?.let(viewModel::openIndexRow) },
                        onClose = viewModel::closeDetail,
                        onSuggestionClick = viewModel::openSuggestion,
                    )

                    Dest.Compare -> CompareView(
                        payloads = state.compare,
                        differencesOnly = state.compareDifferencesOnly,
                        onDifferencesOnlyChange = viewModel::setCompareDifferencesOnly,
                        compareQuery = state.compareQuery,
                        onCompareQueryChange = viewModel::onCompareQueryChange,
                        compareResults = state.compareResults,
                        isCompareSearching = state.isCompareSearching,
                        searchExpanded = state.compareSearchExpanded,
                        onSearchExpandedChange = viewModel::setCompareSearchExpanded,
                        onAdd = { viewModel.toggleCompare(it) },
                        onRemove = viewModel::removeFromCompare,
                        onClear = { viewModel.clearCompare() },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        CompareTray(
            visible = state.compare.isNotEmpty() &&
                state.tab == DeviceInfoTab.CATALOG &&
                state.detailPayload == null &&
                state.detailEntry == null &&
                !state.showCompare,
            compare = state.compare,
            onRemove = viewModel::removeFromCompare,
            onClear = viewModel::clearCompare,
            onCompare = { viewModel.setShowCompare(true) },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

private fun isGsmarenaUrl(url: String): Boolean =
    url.startsWith("https://") && url.contains("gsmarena.com")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceTabs(
    selected: DeviceInfoTab,
    onSelect: (DeviceInfoTab) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        SegmentedButton(
            selected = selected == DeviceInfoTab.MY_DEVICE,
            onClick = { onSelect(DeviceInfoTab.MY_DEVICE) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            icon = {
                Icon(
                    Icons.Rounded.PhoneAndroid,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
            label = {
                Text(
                    text = stringResource(R.string.st_Device2_TabMyDevice),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            },
        )
        SegmentedButton(
            selected = selected == DeviceInfoTab.CATALOG,
            onClick = { onSelect(DeviceInfoTab.CATALOG) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            icon = {
                Icon(
                    Icons.Rounded.Apps,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
            label = {
                Text(
                    text = stringResource(R.string.st_Device2_TabCatalog),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Detail placeholder while an index row enriches
// ---------------------------------------------------------------------------

@Composable
private fun EnrichingDetailPlaceholder(
    state: DeviceInfoUiState,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onSuggestionClick: (com.frerox.toolz.data.device.SpecSuggestion) -> Unit,
) {
    val entry = state.detailEntry
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            state.detailSuggestions.isNotEmpty() -> {
                Text(
                    text = stringResource(R.string.st_Device2_NoExactMatch),
                    style = MaterialTheme.typography.titleMedium,
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.detailSuggestions, key = { it.sourceUrl + it.name }) { suggestion ->
                        Surface(
                            onClick = { onSuggestionClick(suggestion) },
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                DeviceImage(
                                    url = DeviceSpecMapper.sanitizeImageUrl(suggestion.image),
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(MaterialTheme.shapes.medium),
                                    contentScale = ContentScale.Fit,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = suggestion.name.ifBlank { suggestion.model },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (suggestion.model.isNotBlank() && suggestion.model != suggestion.name) {
                                        Text(
                                            text = suggestion.model,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            state.detailError != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.size(72.dp),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = when (state.detailError) {
                            "429" -> stringResource(R.string.st_Device2_TooManyRequests)
                            "404" -> stringResource(R.string.st_Device2_SpecUnavailable)
                            else -> state.detailError ?: ""
                        },
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    ToolzExpressiveButton(onClick = onRetry) {
                        Text(stringResource(R.string.st_DeviceInfoScreen_o5p6))
                    }
                    ToolzExpressiveTextButton(onClick = onClose) {
                        Text(stringResource(R.string.st_Device2_Close))
                    }
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ToolzLoadingIndicator(modifier = Modifier.size(40.dp))
                    entry?.let {
                        Text(
                            text = it.name.ifBlank { it.model },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Text(
                        text = stringResource(R.string.st_Device2_LoadingSpec),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// My device tab
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyDeviceTab(
    state: DeviceInfoUiState,
    viewModel: DeviceInfoViewModel,
    listState: LazyListState,
    scrollBehavior: TopAppBarScrollBehavior,
    onOpenBatteryInfo: () -> Unit,
) {
    val pullState = rememberPullToRefreshState()
    val performanceMode = LocalPerformanceMode.current

    PullToRefreshBox(
        isRefreshing = state.isLocalLoading,
        onRefresh = viewModel::refresh,
        state = pullState,
        indicator = {
            ExpressiveRefreshIndicator(
                state = pullState,
                isRefreshing = state.isLocalLoading,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        val listModifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .then(
                if (performanceMode) {
                    Modifier
                } else {
                    Modifier.fadingEdges(listState, top = 12.dp, bottom = 24.dp)
                },
            )
        LazyColumn(
            state = listState,
            modifier = listModifier,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.local == null && state.isLocalLoading) {
                item(key = "hero-skeleton") {
                    HeroSkeleton()
                }
                item(key = "skeleton-sheet-1") {
                    SkeletonSheet()
                }
                item(key = "skeleton-sheet-2") {
                    SkeletonSheet()
                }
            } else {
                item(key = "hero") {
                    StaggeredEntrance(index = 0, delayMillis = 0) {
                        MyDeviceHero(state = state, viewModel = viewModel)
                    }
                }

                state.local?.let { info ->
                    item(key = "battery") {
                        StaggeredEntrance(index = 1, delayMillis = 60) {
                            BatterySection(info = info, onOpenBatteryInfo = onOpenBatteryInfo)
                        }
                    }
                    item(key = "performance") {
                        StaggeredEntrance(index = 2, delayMillis = 120) {
                            PerformanceSection(info)
                        }
                    }
                    item(key = "memory") {
                        StaggeredEntrance(index = 3, delayMillis = 180) {
                            MemorySection(info)
                        }
                    }
                    item(key = "display") {
                        DisplaySection(info)
                    }
                    if (info.cameras.isNotEmpty()) {
                        item(key = "cameras") {
                            CamerasSection(info)
                        }
                    }
                    item(key = "sensors") {
                        SensorsSection(info = info, state = state, viewModel = viewModel)
                    }
                    item(key = "system") {
                        SystemSection(info)
                    }
                }
            }
        }
    }
}

@Composable
private fun MyDeviceHero(state: DeviceInfoUiState, viewModel: DeviceInfoViewModel) {
    val ownSpec = state.ownSpec
    val local = state.local
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (!ownSpec?.image.isNullOrBlank()) {
                    DeviceImage(
                        url = ownSpec.image,
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PhoneAndroid,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
            }
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val eyebrow = (ownSpec?.name?.let { brandOf(it) } ?: local?.brand).orEmpty()
                if (eyebrow.isNotBlank()) {
                    Text(
                        text = eyebrow,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                val name = ownSpec?.name?.takeIf { it.isNotBlank() } ?: local?.model
                if (!name.isNullOrBlank()) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                    )
                }
                val subline = listOfNotNull(
                    local?.hardware?.takeIf { it.isNotBlank() },
                    local?.device?.takeIf { it.isNotBlank() },
                ).joinToString(" • ")
                if (subline.isNotBlank()) {
                    Text(
                        text = subline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (ownSpec != null) {
                    val facts = listOf("Display", "Chipset", "Battery").mapNotNull { target ->
                        ownSpec.quickSpecs.firstOrNull { it.name == target }?.let { it.name to it.value }
                    }
                    if (facts.isNotEmpty()) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                        )
                        Spacer(Modifier.height(12.dp))
                        HeroFactsStrip(facts = facts)
                    }
                } else if (state.ownSpecLoading) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(3) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(14.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.7f)
                                        .height(10.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                )
                            }
                        }
                    }
                } else if (state.ownSpecError != null) {
                    Text(
                        text = state.ownSpecError ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    ToolzExpressiveTextButton(onClick = { viewModel.loadOwnSpecs(true) }) {
                        Text(stringResource(R.string.st_DeviceInfoScreen_o5p6))
                    }
                }

                val showCachedPill = ownSpec?.isFromCache == true
                val showLoadingPill = state.ownSpecLoading
                val showFullSpecs = state.ownSpecResponse != null
                if (showCachedPill || showLoadingPill || showFullSpecs) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (showCachedPill) {
                            ExpressiveStatePill(
                                text = stringResource(R.string.st_DeviceInfoScreen_k1l2),
                                icon = Icons.Rounded.Storage,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        if (showLoadingPill) {
                            ExpressiveStatePill(
                                text = stringResource(R.string.st_DeviceInfoScreen_i9j0),
                                icon = Icons.Rounded.Refresh,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (showFullSpecs) {
                            ToolzExpressiveTextButton(onClick = viewModel::openOwnDetail) {
                                Text(stringResource(R.string.st_Device2_ViewFullSpecs))
                            }
                        }
                    }
                }

                if (state.isSandboxed) {
                    Text(
                        text = stringResource(R.string.st_Device2_SandboxCaption),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroSkeleton() {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SkeletonBox(Modifier.fillMaxWidth(0.4f).height(14.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.6f).height(14.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.5f).height(10.dp))
            }
        }
    }
}

@Composable
private fun SkeletonSheet() {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SkeletonBox(Modifier.fillMaxWidth(0.4f).height(16.dp))
            SkeletonBox(Modifier.fillMaxWidth().height(12.dp))
            SkeletonBox(Modifier.fillMaxWidth(0.8f).height(12.dp))
            SkeletonBox(Modifier.fillMaxWidth(0.6f).height(12.dp))
        }
    }
}

@Composable
private fun SkeletonBox(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

@Composable
private fun SectionSheet(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(12.dp))
                Text(text = title, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun DeviceInfoRow(
    label: String,
    value: String,
    dividerBelow: Boolean = true,
    maxLabelLines: Int = Int.MAX_VALUE,
    maxValueLines: Int = Int.MAX_VALUE,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(0.42f),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = maxLabelLines,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            modifier = Modifier.weight(0.58f),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = maxValueLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (dividerBelow) {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
        )
    }
}

@Composable
private fun PlainProgressBar(
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    LinearProgressIndicator(
        progress = progress,
        modifier = modifier
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp)),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        drawStopIndicator = {},
    )
}

@Composable
private fun BatterySection(
    info: LocalDeviceInfo,
    onOpenBatteryInfo: () -> Unit,
) {
    SectionSheet(
        icon = Icons.Rounded.BatteryChargingFull,
        title = stringResource(R.string.st_DeviceInfoScreen_g3h4),
    ) {
        val battery = info.battery
        if (battery == null) {
            Text(
                text = stringResource(R.string.st_Device2_BatteryUnavailable),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val rows = mutableListOf<Pair<String, String>>()
            // Status (label/value resolved below via composable helpers)
            val statusLabel = stringResource(R.string.st_Device2_LabelStatus)
            val healthLabel = stringResource(R.string.st_Device2_LabelHealth)
            val technologyLabel = stringResource(R.string.st_Device2_LabelTechnology)
            val voltageLabel = stringResource(R.string.st_Device2_LabelVoltage)
            val temperatureLabel = stringResource(R.string.st_Device2_LabelTemperature)
            val capacityLabel = stringResource(R.string.st_Device2_LabelCapacity)
            rows.add(healthLabel to batteryHealthLabel(battery.health))
            if (battery.status != BatteryStatus.UNKNOWN) {
                rows.add(statusLabel to batteryStatusLabel(battery.status))
            }
            battery.technology?.takeIf { it.isNotBlank() }?.let { rows.add(technologyLabel to it) }
            battery.voltageMv?.let { rows.add(voltageLabel to "$it mV") }
            battery.temperatureC?.let {
                rows.add(temperatureLabel to String.format(Locale.US, "%.1f °C", it))
            }
            battery.capacityMah?.let { rows.add(capacityLabel to "$it mAh") }

            val level = battery.level
            if (level != null) {
                DeviceInfoRow(
                    label = stringResource(R.string.st_Device2_LabelLevel),
                    value = "$level%",
                    dividerBelow = false,
                )
                PlainProgressBar(
                    progress = { level / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                )
                if (rows.isNotEmpty()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                    )
                }
            }
            rows.forEachIndexed { index, (label, value) ->
                DeviceInfoRow(
                    label = label,
                    value = value,
                    dividerBelow = index != rows.lastIndex,
                )
            }
            ToolzExpressiveTextButton(onClick = onOpenBatteryInfo) {
                Text(stringResource(R.string.st_Device2_OpenBatteryInfo))
            }
        }
    }
}

@Composable
private fun batteryHealthLabel(health: BatteryHealth): String = when (health) {
    BatteryHealth.GOOD -> stringResource(R.string.st_DeviceInfoScreen_health_good)
    BatteryHealth.OVERHEAT -> stringResource(R.string.st_DeviceInfoScreen_health_overheating)
    BatteryHealth.DEAD -> stringResource(R.string.st_DeviceInfoScreen_health_dead)
    BatteryHealth.OVER_VOLTAGE -> stringResource(R.string.st_DeviceInfoScreen_health_over_voltage)
    BatteryHealth.FAILURE -> stringResource(R.string.st_DeviceInfoScreen_health_failure)
    BatteryHealth.COLD -> stringResource(R.string.st_DeviceInfoScreen_health_cold)
    BatteryHealth.UNKNOWN -> stringResource(R.string.st_DeviceInfoScreen_health_unknown)
}

@Composable
private fun batteryStatusLabel(status: BatteryStatus): String = when (status) {
    BatteryStatus.CHARGING -> stringResource(R.string.st_BatteryInfoScreen_status_charging)
    BatteryStatus.FULL -> stringResource(R.string.st_BatteryInfoScreen_status_full)
    BatteryStatus.DISCHARGING -> stringResource(R.string.st_BatteryInfoScreen_status_discharging)
    BatteryStatus.NOT_CHARGING -> stringResource(R.string.st_BatteryInfoScreen_status_not_charging)
    BatteryStatus.UNKNOWN -> stringResource(R.string.st_BatteryInfoScreen_status_unknown)
}

@Composable
private fun PerformanceSection(info: LocalDeviceInfo) {
    val rows = mutableListOf<Pair<String, String>>()
    if (info.soc.isNotBlank() && info.soc.trim() != "0") {
        rows.add(stringResource(R.string.st_Device2_LabelSoc) to info.soc)
    }
    rows.add(stringResource(R.string.st_Device2_LabelCores) to info.cpuCores.toString())
    info.cpuFreqMhz?.takeIf { it > 0 }?.let {
        rows.add(stringResource(R.string.st_Device2_LabelMaxFrequency) to formatCpuFreq(it))
    }
    rows.add(stringResource(R.string.st_Device2_LabelArchitecture) to info.cpuArch)
    if (info.glEsVersion.isNotBlank()) {
        rows.add(stringResource(R.string.st_Device2_LabelGlEs) to info.glEsVersion)
    }
    SectionSheet(
        icon = Icons.Rounded.Memory,
        title = stringResource(R.string.st_DeviceInfoScreen_a7b8),
    ) {
        rows.forEachIndexed { index, (label, value) ->
            DeviceInfoRow(label, value, dividerBelow = index != rows.lastIndex)
        }
    }
}

@Composable
private fun MemorySection(info: LocalDeviceInfo) {
    SectionSheet(
        icon = Icons.Rounded.Storage,
        title = stringResource(R.string.st_Device2_SecMemory),
    ) {
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelRam),
            value = "${formatGbNumber(info.availRamBytes)} / ${formatGbNumber(info.totalRamBytes)} GB",
            dividerBelow = false,
        )
        PlainProgressBar(
            progress = { usedFraction(info.totalRamBytes, info.availRamBytes) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
        )
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
        )
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelStorage),
            value = "${formatGbNumber(info.availStorageBytes)} / ${formatGbNumber(info.totalStorageBytes)} GB",
            dividerBelow = false,
        )
        PlainProgressBar(
            progress = { usedFraction(info.totalStorageBytes, info.availStorageBytes) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DisplaySection(info: LocalDeviceInfo) {
    val rows = mutableListOf<Pair<String, String>>()
    rows.add(
        stringResource(R.string.st_Device2_LabelResolution) to
            "${info.screenWidthPx} × ${info.screenHeightPx}",
    )
    if (info.screenSizeInches > 0) {
        rows.add(
            stringResource(R.string.st_Device2_LabelSize) to
                String.format(Locale.US, "%.1f in", info.screenSizeInches),
        )
    }
    rows.add(
        stringResource(R.string.st_Device2_LabelDensity) to "${info.screenDensityDpi} dpi",
    )
    if (info.refreshRateHz > 0) {
        rows.add(
            stringResource(R.string.st_Device2_LabelRefreshRate) to "${info.refreshRateHz} Hz",
        )
    }
    SectionSheet(
        icon = Icons.Rounded.Smartphone,
        title = stringResource(R.string.st_DeviceInfoScreen_e1f2),
    ) {
        rows.forEachIndexed { index, (label, value) ->
            DeviceInfoRow(label, value, dividerBelow = index != rows.lastIndex)
        }
    }
}

@Composable
private fun facingLabel(facing: CameraFacing): String = when (facing) {
    CameraFacing.BACK -> stringResource(R.string.st_Device2_RearCamera)
    CameraFacing.FRONT -> stringResource(R.string.st_Device2_FrontCamera)
    CameraFacing.EXTERNAL -> stringResource(R.string.st_Device2_ExternalCamera)
    CameraFacing.OTHER -> stringResource(R.string.st_Device2_OtherCamera)
}

@Composable
private fun CamerasSection(info: LocalDeviceInfo) {
    SectionSheet(
        icon = Icons.Rounded.CameraAlt,
        title = stringResource(R.string.st_Device2_SecCameras),
    ) {
        val order = listOf(
            CameraFacing.BACK,
            CameraFacing.FRONT,
            CameraFacing.EXTERNAL,
            CameraFacing.OTHER,
        )
        order.forEach { facing ->
            val group = info.cameras.filter { it.facing == facing }
            if (group.isNotEmpty()) {
                val baseLabel = facingLabel(facing)
                val multi = group.size > 1
                if (multi) {
                    Text(
                        text = baseLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                    )
                }
                group.forEachIndexed { index, lens ->
                    val label = if (multi) {
                        val baseWord = baseLabel.removeSuffix(" camera")
                        "$baseWord ${index + 1}"
                    } else {
                        baseLabel
                    }
                    val parts = mutableListOf(String.format(Locale.US, "%.1f MP", lens.megapixels))
                    lens.focalLengthsMm.firstOrNull()?.let { focal ->
                        parts.add(String.format(Locale.US, "%.0f mm", focal))
                    }
                    lens.apertures.firstOrNull()?.let { aperture ->
                        parts.add(String.format(Locale.US, "ƒ/%.1f", aperture))
                    }
                    DeviceInfoRow(
                        label = label,
                        value = parts.joinToString(" · "),
                        dividerBelow = index != group.lastIndex,
                    )
                }
            }
        }
    }
}

@Composable
private fun SensorsSection(
    info: LocalDeviceInfo,
    state: DeviceInfoUiState,
    viewModel: DeviceInfoViewModel,
) {
    val expanded = state.sensorsExpanded
    val performanceMode = LocalPerformanceMode.current
    var showAll by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (!expanded) showAll = false
    }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (performanceMode) {
            tween(90)
        } else {
            spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "sensorsChevron",
    )

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .bouncyClick { viewModel.setSensorsExpanded(!expanded) }
                    .semantics {
                        stateDescription = if (expanded) "Expanded" else "Collapsed"
                    },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sensors,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.st_DeviceInfoScreen_k7l8),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = rotation },
                )
            }
            Spacer(Modifier.height(8.dp))

            if (!expanded) {
                DeviceInfoRow(
                    label = stringResource(R.string.st_DeviceInfoScreen_k7l8),
                    value = stringResource(
                        R.string.st_DeviceInfoScreen_detected_sensors,
                        info.sensors.size,
                    ),
                    dividerBelow = false,
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = if (performanceMode) {
                    fadeIn(tween(90))
                } else {
                    expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    ) + fadeIn()
                },
                exit = if (performanceMode) {
                    fadeOut(tween(90))
                } else {
                    shrinkVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    ) + fadeOut()
                },
            ) {
                Column {
                    val visibleSensors = if (showAll) info.sensors else info.sensors.take(8)
                    visibleSensors.forEachIndexed { index, sensor ->
                        DeviceInfoRow(
                            label = sensor.name,
                            value = sensor.vendor,
                            dividerBelow = index != visibleSensors.lastIndex,
                            maxLabelLines = 1,
                        )
                    }
                    if (info.sensors.size > 8) {
                        ToolzExpressiveTextButton(onClick = { showAll = !showAll }) {
                            Text(
                                stringResource(
                                    if (showAll) {
                                        R.string.st_Device2_ShowFewerSensors
                                    } else {
                                        R.string.st_Device2_ShowAllSensors
                                    },
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemSection(info: LocalDeviceInfo) {
    val rows = mutableListOf<Pair<String, String>>()
    rows.add(
        stringResource(R.string.st_Device2_LabelAndroidVersion) to
            "${info.androidVersion} (API ${info.apiLevel})",
    )
    rows.add(stringResource(R.string.st_Device2_LabelSecurityPatch) to info.securityPatch)
    rows.add(stringResource(R.string.st_Device2_LabelKernel) to info.kernelVersion)
    rows.add(stringResource(R.string.st_Device2_LabelBuild) to info.buildId)
    rows.add(stringResource(R.string.st_Device2_LabelCodename) to info.device)
    rows.add(stringResource(R.string.st_Device2_LabelHardware) to info.hardware)
    info.wifiIp?.takeIf { it.isNotBlank() }?.let {
        rows.add(stringResource(R.string.st_Device2_LabelWifiIp) to it)
    }
    rows.add(
        stringResource(R.string.st_Device2_LabelRooted) to
            stringResource(
                if (info.isRooted) R.string.st_Device2_RootedYes else R.string.st_Device2_RootedNo,
            ),
    )
    SectionSheet(
        icon = Icons.Rounded.Android,
        title = stringResource(R.string.st_DeviceInfoScreen_i5j6),
    ) {
        rows.forEachIndexed { index, (label, value) ->
            DeviceInfoRow(label, value, dividerBelow = index != rows.lastIndex)
        }
    }
}

// ---------------------------------------------------------------------------
// Disc state (sandbox / invalid / error / empty)
// ---------------------------------------------------------------------------

@Composable
private fun DiscState(
    icon: ImageVector,
    title: String,
    body: String? = null,
    buttonText: String? = null,
    onButton: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.size(72.dp),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        if (body != null) {
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(max = 280.dp),
                textAlign = TextAlign.Center,
            )
        }
        if (buttonText != null && onButton != null) {
            ToolzExpressiveTextButton(onClick = onButton) {
                Text(buttonText)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Catalog tab
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun CatalogTab(
    state: DeviceInfoUiState,
    viewModel: DeviceInfoViewModel,
    listState: LazyListState,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val pullState = rememberPullToRefreshState()
    val brandsState = rememberLazyListState()
    val performanceMode = LocalPerformanceMode.current

    val trayVisible = state.compare.isNotEmpty() &&
        state.detailPayload == null &&
        state.detailEntry == null &&
        !state.showCompare

    val shouldLoadMore by remember(state.rows.size, state.isLoadingMore, state.endReached) {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            last >= state.rows.size - 8
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && !state.isLoadingMore && !state.endReached && !state.isSandboxed) {
            viewModel.loadMore()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExpressiveSearchField(
                query = state.query,
                onQueryChange = viewModel::onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(stringResource(R.string.st_Device2_SearchPlaceholder))
                },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = viewModel::clearQuery) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.st_Device2_ClearSearch),
                            )
                        }
                    }
                },
                onSearch = { viewModel.submitQuery() },
            )
            LazyRow(
                state = brandsState,
                modifier = Modifier.then(
                    if (performanceMode) {
                        Modifier
                    } else {
                        Modifier.horizontalFadingEdges(brandsState, left = 14.dp, right = 14.dp)
                    },
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(SPEC_BRANDS, key = { it }) { brand ->
                    ExpressiveFilterChip(
                        selected = state.brand == brand,
                        onClick = { viewModel.setBrand(brand) },
                        label = { Text(brand) },
                    )
                }
            }
            LaunchedEffect(state.brand) {
                val index = SPEC_BRANDS.indexOf(state.brand)
                if (index >= 0) {
                    brandsState.animateScrollToItem(index)
                }
            }
            Box(modifier = Modifier.height(20.dp)) {
                if (state.rows.isNotEmpty()) {
                    Text(
                        text = if (state.matchingTotal > 0) {
                            stringResource(
                                R.string.st_Device2_Showing,
                                state.rows.size,
                                state.matchingTotal,
                            )
                        } else {
                            stringResource(
                                R.string.st_Device2_Counts,
                                state.totalInRedis,
                                state.indexTotal ?: 0,
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            AnimatedVisibility(
                visible = state.isCatalogLoading && state.rows.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(4.dp),
            ) {
                ToolzWavyLinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = state.isCatalogLoading,
            onRefresh = viewModel::retryCatalog,
            state = pullState,
            indicator = {
                ExpressiveRefreshIndicator(
                    state = pullState,
                    isRefreshing = state.isCatalogLoading,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            val listModifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .then(
                    if (performanceMode) {
                        Modifier
                    } else {
                        Modifier.fadingEdges(listState, top = 12.dp, bottom = 24.dp)
                    },
                )
            LazyColumn(
                state = listState,
                modifier = listModifier,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = if (trayVisible) 128.dp else 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    state.isSandboxed -> item(key = "sandbox") {
                        DiscState(
                            icon = Icons.Rounded.Info,
                            title = stringResource(R.string.st_Device2_SandboxCaption),
                        )
                    }
                    state.invalidQuery -> item(key = "invalid") {
                        DiscState(
                            icon = Icons.Rounded.Close,
                            title = stringResource(R.string.st_Device2_InvalidSearch),
                            buttonText = stringResource(R.string.st_Device2_ClearSearch),
                            onButton = viewModel::clearQuery,
                        )
                    }
                    state.catalogError != null && state.rows.isEmpty() -> item(key = "error") {
                        DiscState(
                            icon = Icons.Rounded.Refresh,
                            title = state.catalogError
                                ?: stringResource(R.string.st_Device2_CatalogUnavailable),
                            buttonText = stringResource(R.string.st_DeviceInfoScreen_o5p6),
                            onButton = viewModel::retryCatalog,
                        )
                    }
                    state.isCatalogLoading && state.rows.isEmpty() -> items(
                        5,
                        key = { "skeleton-$it" },
                    ) {
                        CatalogSkeletonRow()
                    }
                    !state.isCatalogLoading && state.rows.isEmpty() -> item(key = "empty") {
                        DiscState(
                            icon = Icons.Rounded.Search,
                            title = stringResource(R.string.st_Device2_NoResults),
                            buttonText = if (state.query.isNotBlank() || state.brand != "All") {
                                stringResource(R.string.st_Device2_ClearSearch)
                            } else {
                                null
                            },
                            onButton = {
                                viewModel.setBrand("All")
                                viewModel.clearQuery()
                            },
                        )
                    }
                }

                items(
                    items = state.rows,
                    key = { it.stableKey },
                ) { row ->
                    Box(
                        modifier = Modifier.animateItem(
                            fadeInSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            fadeOutSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ),
                    ) {
                        when (row) {
                            is CatalogRow.Enriched -> {
                                val inCompare = state.compare.any {
                                    deviceIdentity(it) == deviceIdentity(row.payload)
                                }
                                EnrichedRowCard(
                                    payload = row.payload,
                                    inCompare = inCompare,
                                    compareFull = state.compare.size >= 3 && !inCompare,
                                    onClick = { viewModel.openDetail(row.payload) },
                                    onToggleCompare = { viewModel.toggleCompare(row.payload) },
                                )
                            }
                            is CatalogRow.Index -> IndexRowCard(
                                entry = row.entry,
                                enrichState = row.enrichState,
                                onClick = { viewModel.openIndexRow(row.entry) },
                                onEnrichRequest = viewModel::enrichRow,
                            )
                        }
                    }
                }

                item(key = "footer") {
                    when {
                        state.isLoadingMore -> Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ToolzLoadingIndicator(modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.st_Device2_LoadingMore),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        state.catalogError != null && state.rows.isNotEmpty() -> Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = state.catalogError ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            ToolzExpressiveTextButton(onClick = viewModel::retryLoadMore) {
                                Text(stringResource(R.string.st_DeviceInfoScreen_o5p6))
                            }
                        }

                        state.endReached && state.rows.isNotEmpty() -> Text(
                            text = stringResource(R.string.st_Device2_Attribution),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp),
                        )

                        else -> Spacer(Modifier.height(1.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Formatting helpers
// ---------------------------------------------------------------------------

private fun formatGbNumber(bytes: Long): String =
    String.format(Locale.US, "%.1f", bytes / 1_073_741_824.0)

private fun usedFraction(total: Long, available: Long): Float =
    if (total <= 0L) {
        0f
    } else {
        ((total - available).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

private fun formatCpuFreq(mhz: Int): String =
    if (mhz >= 1000) {
        String.format(Locale.US, "%.2f GHz", mhz / 1000.0)
    } else {
        "$mhz MHz"
    }
