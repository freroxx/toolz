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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.frerox.toolz.R
import com.frerox.toolz.data.battery.BatteryHealth
import com.frerox.toolz.data.device.CameraFacing
import com.frerox.toolz.data.device.LocalDeviceInfo
import com.frerox.toolz.data.device.SPEC_BRANDS
import com.frerox.toolz.ui.components.ExpressiveCard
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
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.theme.toolzBackground
import java.util.Locale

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
    val isDetailOpen = state.detailPayload != null || state.detailEntry != null
    val isRefreshing = when (state.tab) {
        DeviceInfoTab.MY_DEVICE -> state.isLocalLoading
        DeviceInfoTab.CATALOG -> state.isCatalogLoading
    }

    BackHandler(enabled = isDetailOpen || state.showCompare) {
        if (state.showCompare) {
            viewModel.setShowCompare(false)
        } else {
            viewModel.closeDetail()
        }
    }

    val defaultTitle = stringResource(R.string.st_DeviceInfoScreen_a1b2)
    val compareTitle = stringResource(R.string.st_Device2_CompareTitle)
    val title = when {
        state.detailPayload != null ->
            payloadDisplayName(state.detailPayload!!).ifBlank { defaultTitle }
        state.detailEntry != null ->
            state.detailEntry!!.name.ifBlank { state.detailEntry!!.model }.ifBlank { defaultTitle }
        state.showCompare -> compareTitle
        else -> defaultTitle
    }

    Scaffold(
        topBar = {
            ExpressiveTopAppBar(
                title = title,
                navigationIcon = {
                    ToolzExpressiveIconButton(
                        onClick = {
                            when {
                                state.showCompare -> viewModel.setShowCompare(false)
                                isDetailOpen -> viewModel.closeDetail()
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
                actions = {
                    if (!isDetailOpen && !state.showCompare) {
                        ToolzExpressiveIconButton(
                            onClick = {
                                haptic.tick()
                                viewModel.refresh()
                            },
                            enabled = !isRefreshing,
                            modifier = Modifier.padding(end = 8.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.st_DeviceInfoScreen_g7h8),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                ),
                modifier = Modifier.statusBarsPadding(),
            )
        },
        bottomBar = {
            when {
                state.showCompare -> Unit
                state.detailPayload != null -> DetailFooter(
                    state = state,
                    onOpenCurrentUrl = {
                        val url = state.detailPayload?.sourceUrl.orEmpty()
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (_: Exception) {
                            // No browser available; tapping simply does nothing.
                        }
                    },
                    viewModel = viewModel,
                )
                state.tab == DeviceInfoTab.CATALOG && !isDetailOpen && state.compare.isNotEmpty() ->
                    CompareTray(
                        compare = state.compare,
                        onRemove = viewModel::removeFromCompare,
                        onClear = viewModel::clearCompare,
                        onCompareClick = { viewModel.setShowCompare(true) },
                    )
                else -> Unit
            }
        },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .toolzBackground()
                .padding(top = padding.calculateTopPadding()),
        ) {
            when {
                state.showCompare -> CompareView(
                    payloads = state.compare,
                    onClose = { viewModel.setShowCompare(false) },
                    onRemove = viewModel::removeFromCompare,
                    onClear = viewModel::clearCompare,
                    onAdd = viewModel::toggleCompare,
                    compareQuery = state.compareQuery,
                    onCompareQueryChange = viewModel::onCompareQueryChange,
                    compareResults = state.compareResults,
                )

                state.detailPayload != null -> DetailView(payload = state.detailPayload!!)

                state.detailEntry != null -> EnrichingDetailPlaceholder(
                    state = state,
                    onRetry = { state.detailEntry?.let(viewModel::openIndexRow) },
                    onClose = viewModel::closeDetail,
                    onSuggestionClick = viewModel::openSuggestion,
                )

                else -> Column(modifier = Modifier.fillMaxSize()) {
                    DeviceTabs(
                        selected = state.tab,
                        onSelect = { tab ->
                            haptic.tick()
                            viewModel.setTab(tab)
                        },
                    )
                    when (state.tab) {
                        DeviceInfoTab.MY_DEVICE -> MyDeviceTab(
                            state = state,
                            viewModel = viewModel,
                            onOpenBatteryInfo = onOpenBatteryInfo,
                        )
                        DeviceInfoTab.CATALOG -> CatalogTab(
                            state = state,
                            viewModel = viewModel,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailFooter(
    state: DeviceInfoUiState,
    onOpenCurrentUrl: () -> Unit,
    viewModel: DeviceInfoViewModel,
) {
    val payload = state.detailPayload ?: return
    val inCompare = state.compare.any { deviceIdentity(it) == deviceIdentity(payload) }
    val canAdd = inCompare || state.compare.size < 3
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolzExpressiveButton(
                onClick = { viewModel.toggleCompare(payload) },
                enabled = canAdd,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    stringResource(
                        if (inCompare) {
                            R.string.st_Device2_RemoveFromCompareShort
                        } else {
                            R.string.st_Device2_AddToCompareShort
                        },
                    ),
                )
            }
            if (payload.sourceUrl.contains("gsmarena.com")) {
                OutlinedButton(onClick = onOpenCurrentUrl) {
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.st_Device2_ViewOnGsmarena))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceTabs(
    selected: DeviceInfoTab,
    onSelect: (DeviceInfoTab) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        SegmentedButton(
            selected = selected == DeviceInfoTab.MY_DEVICE,
            onClick = { onSelect(DeviceInfoTab.MY_DEVICE) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            icon = {},
            label = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.st_Device2_TabMyDevice), fontWeight = FontWeight.SemiBold)
                }
            },
        )
        SegmentedButton(
            selected = selected == DeviceInfoTab.CATALOG,
            onClick = { onSelect(DeviceInfoTab.CATALOG) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            icon = {},
            label = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.st_Device2_TabCatalog), fontWeight = FontWeight.SemiBold)
                }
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
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when {
            state.detailSuggestions.isNotEmpty() -> {
                Text(
                    text = stringResource(R.string.st_Device2_NoExactMatch),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.detailSuggestions, key = { it.sourceUrl + it.name }) { suggestion ->
                        ExpressiveCard(
                            onClick = { onSuggestionClick(suggestion) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                DeviceImage(
                                    url = com.frerox.toolz.data.device.DeviceSpecMapper.sanitizeImageUrl(suggestion.image),
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(MaterialTheme.shapes.medium),
                                    placeholderIconSize = 24.dp,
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
                            }
                        }
                    }
                }
            }

            state.detailError != null -> {
                Text(
                    text = when (state.detailError) {
                        "429" -> stringResource(R.string.st_Device2_TooManyRequests)
                        "404" -> stringResource(R.string.st_Device2_SpecUnavailable)
                        else -> state.detailError
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToolzExpressiveTextButton(onClick = onRetry) {
                        Text(stringResource(R.string.st_DeviceInfoScreen_o5p6))
                    }
                    ToolzExpressiveTextButton(onClick = onClose) {
                        Text(stringResource(R.string.st_Device2_Close))
                    }
                }
            }

            else -> {
                ToolzLoadingIndicator(modifier = Modifier.size(48.dp))
                entry?.let {
                    Text(
                        text = it.name.ifBlank { it.model },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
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

// ---------------------------------------------------------------------------
// My device tab
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyDeviceTab(
    state: DeviceInfoUiState,
    viewModel: DeviceInfoViewModel,
    onOpenBatteryInfo: () -> Unit,
) {
    val pullState = rememberPullToRefreshState()
    var sensorsExpanded by remember { mutableStateOf(false) }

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
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "hero") {
                StaggeredEntrance(index = 0) {
                    MyDeviceHero(state = state)
                }
            }

            val quickSpecs = state.ownSpec?.quickSpecs.orEmpty()
            if (quickSpecs.isNotEmpty()) {
                item(key = "quickspecs") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(quickSpecs, key = { it.name }) { item ->
                            ExpressiveCard(
                                modifier = Modifier.width(160.dp),
                                shape = MaterialTheme.shapes.medium,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = iconForSpec(item.name),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = item.value,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!state.isSandboxed && state.ownSpecLoading && state.ownSpec == null) {
                item(key = "own-loading") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ToolzLoadingIndicator(modifier = Modifier.size(28.dp))
                        Text(
                            text = stringResource(R.string.st_DeviceInfoScreen_i9j0),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!state.isSandboxed && state.ownSpecError != null && state.ownSpec == null) {
                item(key = "own-error") {
                    ExpressiveCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = state.ownSpecError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            ToolzExpressiveTextButton(onClick = { viewModel.loadOwnSpecs(force = true) }) {
                                Text(stringResource(R.string.st_DeviceInfoScreen_o5p6))
                            }
                        }
                    }
                }
            }

            if (state.local == null && state.isLocalLoading) {
                item(key = "local-loading") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ToolzLoadingIndicator(modifier = Modifier.size(28.dp))
                        Text(
                            text = stringResource(R.string.st_DeviceInfoScreen_i9j0),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            state.local?.let { info ->
                item(key = "software") {
                    SoftwareSection(info)
                }
                item(key = "processor") {
                    ProcessorSection(info)
                }
                item(key = "memory") {
                    MemorySection(info)
                }
                item(key = "display") {
                    DisplaySection(info)
                }
                if (info.glEsVersion.isNotBlank()) {
                    item(key = "graphics") {
                        LocalSectionCard(
                            icon = Icons.Rounded.DeveloperBoard,
                            title = stringResource(R.string.st_Device2_SecGraphics),
                        ) {
                            DeviceInfoRow(
                                label = stringResource(R.string.st_Device2_LabelGlEs),
                                value = info.glEsVersion,
                                dividerBelow = false,
                            )
                        }
                    }
                }
                item(key = "battery") {
                    BatterySection(info = info, onOpenBatteryInfo = onOpenBatteryInfo)
                }
                if (info.cameras.isNotEmpty()) {
                    item(key = "cameras") {
                        CamerasSection(info)
                    }
                }
                item(key = "sensors") {
                    SensorsSection(
                        info = info,
                        expanded = sensorsExpanded,
                        onToggle = { sensorsExpanded = !sensorsExpanded },
                    )
                }
                item(key = "connectivity") {
                    ConnectivitySection(info)
                }
            }

            if (state.ownSpecResponse != null) {
                item(key = "market") {
                    ExpressiveCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.st_Device2_FullSpecsAvailable),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            ToolzExpressiveTextButton(onClick = viewModel::openOwnDetail) {
                                Text(stringResource(R.string.st_Device2_ViewFullSpecs))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MyDeviceHero(state: DeviceInfoUiState) {
    val ownSpec = state.ownSpec
    val local = state.local
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (!ownSpec?.image.isNullOrBlank()) {
                    DeviceImage(
                        url = ownSpec.image,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        placeholderIconSize = 56.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PhoneAndroid,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
            }
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = ownSpec?.name?.takeIf { it.isNotBlank() } ?: local?.model.orEmpty(),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val subline = listOfNotNull(
                    local?.brand?.takeIf { it.isNotBlank() },
                    local?.hardware?.takeIf { it.isNotBlank() },
                ).joinToString(" • ")
                if (subline.isNotBlank()) {
                    Text(
                        text = subline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val showLoadingPill = state.ownSpecLoading
                val showCachedPill = ownSpec?.isFromCache == true
                if (showLoadingPill || showCachedPill || state.isSandboxed) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showLoadingPill) {
                            ExpressiveStatePill(
                                text = stringResource(R.string.st_DeviceInfoScreen_i9j0),
                                icon = Icons.Rounded.Refresh,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (showCachedPill) {
                            ExpressiveStatePill(
                                text = stringResource(R.string.st_DeviceInfoScreen_k1l2),
                                icon = Icons.Rounded.Storage,
                                color = MaterialTheme.colorScheme.secondary,
                            )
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
private fun SoftwareSection(info: LocalDeviceInfo) {
    LocalSectionCard(
        icon = Icons.Rounded.Android,
        title = stringResource(R.string.st_DeviceInfoScreen_i5j6),
    ) {
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelAndroidVersion),
            value = "${info.androidVersion} (API ${info.apiLevel})",
        )
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelBuild),
            value = info.buildId,
        )
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelSecurityPatch),
            value = info.securityPatch,
        )
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelKernel),
            value = info.kernelVersion,
            dividerBelow = false,
        )
    }
}

@Composable
private fun ProcessorSection(info: LocalDeviceInfo) {
    LocalSectionCard(
        icon = Icons.Rounded.Memory,
        title = stringResource(R.string.st_DeviceInfoScreen_a7b8),
    ) {
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelSoc),
            value = info.soc,
        )
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelCores),
            value = info.cpuCores.toString(),
        )
        info.cpuFreqMhz?.let { mhz ->
            DeviceInfoRow(
                label = stringResource(R.string.st_Device2_LabelMaxFrequency),
                value = formatCpuFreq(mhz),
            )
        }
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelArchitecture),
            value = info.cpuArch,
            dividerBelow = false,
        )
    }
}

@Composable
private fun MemorySection(info: LocalDeviceInfo) {
    LocalSectionCard(
        icon = Icons.Rounded.Storage,
        title = stringResource(R.string.st_Device2_SecMemory),
    ) {
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelRam),
            value = "${formatGbNumber(info.availRamBytes)} / ${formatGbNumber(info.totalRamBytes)} GB",
        )
        ToolzWavyLinearProgressIndicator(
            progress = { usedFraction(info.totalRamBytes, info.availRamBytes) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
        )
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelStorage),
            value = "${formatGbNumber(info.availStorageBytes)} / ${formatGbNumber(info.totalStorageBytes)} GB",
            dividerBelow = false,
        )
        ToolzWavyLinearProgressIndicator(
            progress = { usedFraction(info.totalStorageBytes, info.availStorageBytes) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DisplaySection(info: LocalDeviceInfo) {
    LocalSectionCard(
        icon = Icons.Rounded.Smartphone,
        title = stringResource(R.string.st_DeviceInfoScreen_e1f2),
    ) {
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelResolution),
            value = "${info.screenWidthPx} × ${info.screenHeightPx}",
        )
        if (info.screenSizeInches > 0) {
            DeviceInfoRow(
                label = stringResource(R.string.st_Device2_LabelSize),
                value = String.format(Locale.US, "%.1f in", info.screenSizeInches),
            )
        }
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelDensity),
            value = "${info.screenDensityDpi} dpi",
        )
        if (info.refreshRateHz > 0) {
            DeviceInfoRow(
                label = stringResource(R.string.st_Device2_LabelRefreshRate),
                value = "${info.refreshRateHz} Hz",
                dividerBelow = false,
            )
        }
    }
}

@Composable
private fun BatterySection(
    info: LocalDeviceInfo,
    onOpenBatteryInfo: () -> Unit,
) {
    LocalSectionCard(
        icon = Icons.Rounded.BatteryChargingFull,
        title = stringResource(R.string.st_DeviceInfoScreen_g3h4),
    ) {
        val battery = info.battery
        if (battery == null) {
            Text(
                text = stringResource(R.string.st_Device2_BatteryUnavailable),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            battery.level?.let { level ->
                DeviceInfoRow(
                    label = stringResource(R.string.st_Device2_LabelLevel),
                    value = "$level%",
                )
            }
            DeviceInfoRow(
                label = stringResource(R.string.st_Device2_LabelHealth),
                value = batteryHealthLabel(battery.health),
            )
            battery.technology?.takeIf { it.isNotBlank() }?.let { technology ->
                DeviceInfoRow(
                    label = stringResource(R.string.st_Device2_LabelTechnology),
                    value = technology,
                )
            }
            battery.voltageMv?.let { voltage ->
                DeviceInfoRow(
                    label = stringResource(R.string.st_Device2_LabelVoltage),
                    value = "$voltage mV",
                )
            }
            battery.temperatureC?.let { temperature ->
                DeviceInfoRow(
                    label = stringResource(R.string.st_Device2_LabelTemperature),
                    value = String.format(Locale.US, "%.1f °C", temperature),
                )
            }
            battery.capacityMah?.let { capacity ->
                DeviceInfoRow(
                    label = stringResource(R.string.st_Device2_LabelCapacity),
                    value = "$capacity mAh",
                    dividerBelow = false,
                )
            }
        }
        ToolzExpressiveTextButton(onClick = onOpenBatteryInfo) {
            Text(stringResource(R.string.st_Device2_OpenBatteryInfo))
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
private fun CamerasSection(info: LocalDeviceInfo) {
    LocalSectionCard(
        icon = Icons.Rounded.CameraAlt,
        title = stringResource(R.string.st_Device2_SecCameras),
    ) {
        info.cameras.forEachIndexed { index, lens ->
            val label = when (lens.facing) {
                CameraFacing.FRONT -> stringResource(R.string.st_Device2_FrontCamera)
                CameraFacing.BACK -> stringResource(R.string.st_Device2_RearCamera)
                CameraFacing.EXTERNAL -> stringResource(R.string.st_Device2_ExternalCamera)
                CameraFacing.OTHER -> stringResource(R.string.st_Device2_OtherCamera)
            }
            val parts = mutableListOf(
                String.format(Locale.US, "%.1f MP", lens.megapixels),
            )
            lens.focalLengthsMm.firstOrNull()?.let { focal ->
                parts.add(
                    if (focal == focal.toInt().toFloat()) {
                        "${focal.toInt()} mm"
                    } else {
                        String.format(Locale.US, "%.1f mm", focal)
                    },
                )
            }
            lens.apertures.firstOrNull()?.let { aperture ->
                parts.add(String.format(Locale.US, "ƒ/%.1f", aperture))
            }
            DeviceInfoRow(
                label = label,
                value = parts.joinToString(" · "),
                dividerBelow = index != info.cameras.lastIndex,
            )
        }
    }
}

@Composable
private fun SensorsSection(
    info: LocalDeviceInfo,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    LocalSectionCard(
        icon = Icons.Rounded.Sensors,
        title = stringResource(R.string.st_DeviceInfoScreen_k7l8),
    ) {
        DeviceInfoRow(
            label = stringResource(R.string.st_DeviceInfoScreen_k7l8),
            value = stringResource(
                R.string.st_DeviceInfoScreen_detected_sensors,
                info.sensors.size,
            ),
            dividerBelow = false,
        )
        if (info.sensors.isNotEmpty()) {
            ToolzExpressiveTextButton(onClick = onToggle) {
                Text(
                    if (expanded) {
                        stringResource(R.string.st_Device2_ShowFewerSensors)
                    } else {
                        "${stringResource(R.string.st_Device2_ShowAllSensors)} (${info.sensors.size})"
                    },
                )
            }
            if (expanded) {
                info.sensors.forEachIndexed { index, sensor ->
                    DeviceInfoRow(
                        label = sensor.name,
                        value = sensor.vendor,
                        dividerBelow = index != info.sensors.lastIndex,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectivitySection(info: LocalDeviceInfo) {
    LocalSectionCard(
        icon = Icons.Rounded.Wifi,
        title = stringResource(R.string.st_DeviceInfoScreen_o1p2),
    ) {
        info.wifiIp?.takeIf { it.isNotBlank() }?.let { ip ->
            DeviceInfoRow(
                label = stringResource(R.string.st_Device2_LabelWifiIp),
                value = ip,
            )
        }
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelCodename),
            value = info.device,
        )
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelHardware),
            value = info.hardware,
        )
        DeviceInfoRow(
            label = stringResource(R.string.st_Device2_LabelRooted),
            value = stringResource(
                if (info.isRooted) R.string.st_Device2_RootedYes else R.string.st_Device2_RootedNo,
            ),
            dividerBelow = false,
        )
    }
}

@Composable
private fun LocalSectionCard(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ExpressiveCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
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
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(0.4f),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            modifier = Modifier.weight(0.6f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    if (dividerBelow) {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
        )
    }
}

// ---------------------------------------------------------------------------
// Catalog tab
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogTab(
    state: DeviceInfoUiState,
    viewModel: DeviceInfoViewModel,
) {
    val pullState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = state.isCatalogLoading,
        onRefresh = viewModel::refresh,
        state = pullState,
        indicator = {
            ExpressiveRefreshIndicator(
                state = pullState,
                isRefreshing = state.isCatalogLoading,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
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
                        Icon(Icons.Rounded.Search, contentDescription = null)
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
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SPEC_BRANDS, key = { it }) { brand ->
                        ExpressiveFilterChip(
                            selected = state.brand == brand,
                            onClick = { viewModel.setBrand(brand) },
                            label = { Text(brand) },
                        )
                    }
                }
                if (!state.isCatalogLoading && state.rows.isNotEmpty()) {
                    Text(
                        text = if (state.indexTotal != null) {
                            stringResource(
                                R.string.st_Device2_Counts,
                                state.totalInRedis,
                                state.indexTotal,
                            )
                        } else {
                            stringResource(
                                R.string.st_Device2_Showing,
                                state.rows.size,
                                state.matchingTotal,
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.isSandboxed) {
                    item(key = "sandbox") {
                        ExpressiveCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = stringResource(R.string.st_Device2_SandboxCaption),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                if (state.invalidQuery) {
                    item(key = "invalid") {
                        ExpressiveCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.st_Device2_InvalidSearch),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                ToolzExpressiveTextButton(onClick = viewModel::clearQuery) {
                                    Text(stringResource(R.string.st_Device2_ClearSearch))
                                }
                            }
                        }
                    }
                } else if (!state.isSandboxed && state.catalogError != null && state.rows.isEmpty()) {
                    item(key = "error") {
                        ExpressiveCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = state.catalogError
                                        ?: stringResource(R.string.st_Device2_CatalogUnavailable),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                ToolzExpressiveTextButton(onClick = viewModel::retryCatalog) {
                                    Text(stringResource(R.string.st_DeviceInfoScreen_o5p6))
                                }
                            }
                        }
                    }
                } else if (
                    !state.isSandboxed && state.isCatalogLoading && state.rows.isEmpty()
                ) {
                    items(6, key = { "skeleton-$it" }) {
                        CatalogSkeletonRow()
                    }
                } else if (
                    !state.isSandboxed && !state.isCatalogLoading && state.rows.isEmpty()
                ) {
                    item(key = "empty") {
                        ExpressiveCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.st_Device2_NoResults),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (state.query.isNotBlank() || state.brand != "All") {
                                    ToolzExpressiveTextButton(
                                        onClick = {
                                            viewModel.setBrand("All")
                                            viewModel.clearQuery()
                                        },
                                    ) {
                                        Text(stringResource(R.string.st_Device2_ClearSearch))
                                    }
                                }
                            }
                        }
                    }
                }

                items(
                    items = state.rows,
                    key = { row ->
                        when (row) {
                            is CatalogRow.Enriched -> "e:" + deviceIdentity(row.payload)
                            is CatalogRow.Index -> "i:" + row.entry.devId
                        }
                    },
                ) { row ->
                    when (row) {
                        is CatalogRow.Enriched -> EnrichedRowCard(
                            payload = row.payload,
                            inCompare = state.compare.any {
                                deviceIdentity(it) == deviceIdentity(row.payload)
                            },
                            onClick = { viewModel.openDetail(row.payload) },
                            onToggleCompare = { viewModel.toggleCompare(row.payload) },
                        )
                        is CatalogRow.Index -> IndexRowCard(
                            entry = row.entry,
                            enrichState = row.enrichState,
                            onClick = { viewModel.openIndexRow(row.entry) },
                            onEnrichRequest = viewModel::enrichRow,
                        )
                    }
                }

                if (!state.isSandboxed && state.rows.size > 1) {
                    item(key = "sentinel") {
                        LaunchedEffect(state.rows.size, state.isLoadingMore, state.endReached) {
                            if (!state.isLoadingMore && !state.endReached) {
                                viewModel.loadMore()
                            }
                        }
                        Spacer(Modifier.height(1.dp))
                    }
                }

                item(key = "footer") {
                    when {
                        state.isLoadingMore -> Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ToolzLoadingIndicator(modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.st_Device2_LoadingMore),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        !state.endReached && !state.isSandboxed -> Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            ToolzExpressiveTextButton(onClick = viewModel::loadMore) {
                                Text(stringResource(R.string.st_Device2_ShowMore))
                            }
                        }

                        state.catalogError != null && state.rows.isNotEmpty() -> Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = state.catalogError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            ToolzExpressiveTextButton(onClick = viewModel::retryLoadMore) {
                                Text(stringResource(R.string.st_DeviceInfoScreen_o5p6))
                            }
                        }

                        state.rows.isNotEmpty() -> Text(
                            text = stringResource(R.string.st_Device2_Attribution),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 320.dp)
                                .padding(top = 8.dp),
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

private fun formatCpuFreq(mhz: Int): String {
    if (mhz < 1000) return "$mhz MHz"
    val ghz = String.format(Locale.US, "%.2f", mhz / 1000.0)
        .trimEnd('0')
        .trimEnd('.')
    return "$ghz GHz"
}
