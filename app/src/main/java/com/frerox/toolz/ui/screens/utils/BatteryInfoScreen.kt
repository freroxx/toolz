/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * this file, either express or implied. See the License for the
 * specific language governing permissions and limitations under the
 * License.
 */

package com.frerox.toolz.ui.screens.utils

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frerox.toolz.R
import com.frerox.toolz.data.battery.BatteryHealth
import com.frerox.toolz.data.battery.BatteryStatus
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveContainedLoadingIndicator
import com.frerox.toolz.ui.components.ExpressiveContainedRefreshIndicator
import com.frerox.toolz.ui.components.ExpressiveStatePill
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.ToolzConnectedButtonGroup
import com.frerox.toolz.ui.components.ToolzExpressiveIconButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveButton
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.toolzBackground
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.frerox.toolz.ui.components.ExpressiveDivider

private data class BatteryDetailRow(
    val label: String,
    val value: String,
    val valueColor: Color,
    val demoted: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BatteryInfoScreen(
    viewModel: BatteryInfoViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onOpenDeviceInfo: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pullState = rememberPullToRefreshState()
    val haptic = rememberToolzHapticFeedback()
    val performanceMode = LocalPerformanceMode.current
    val listState = rememberLazyListState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    LaunchedEffect(pullState) {
        snapshotFlow { pullState.distanceFraction >= 1f }
            .distinctUntilChanged()
            .collect { if (it) haptic.tick() }
    }

    Scaffold(
        topBar = {
            ExpressiveTopAppBar(
                title = stringResource(R.string.st_Tool_BatteryInfo),
                subtitle = stringResource(R.string.st_BatteryInfoScreen_c3d4),
                navigationIcon = {
                    ToolzExpressiveIconButton(
                        onClick = onBack,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        ),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.st_BatteryInfoScreen_e5f6),
                        )
                    }
                },
                actions = {
                    ToolzExpressiveIconButton(
                        onClick = { viewModel.refresh() },
                        enabled = !state.isRefreshing,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.st_BatteryInfoScreen_g7h8),
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                ),
                scrollBehavior = scrollBehavior,
                titleHorizontalAlignment = Alignment.Start,
                modifier = Modifier.statusBarsPadding(),
            )
        },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh() },
            state = pullState,
            threshold = 80.dp,
            indicator = {
                ExpressiveContainedRefreshIndicator(
                    state = pullState,
                    isRefreshing = state.isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .toolzBackground()
                .padding(top = padding.calculateTopPadding()),
        ) {
            val snapshot = state.snapshot
            if (snapshot == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (state.readFailed) {
                            Icon(
                                Icons.Rounded.BatteryAlert,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(40.dp),
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.st_Battery2_ReadFailed),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.st_Battery2_ReadFailedBody),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(16.dp))
                            ToolzTonalExpressiveButton(
                                onClick = viewModel::refresh,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.st_BatteryInfoScreen_g7h8))
                            }
                        } else {
                            ExpressiveContainedLoadingIndicator()
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.st_Battery2_ReadingBattery),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                val statusLabel = stringResource(snapshot.status.labelRes())
                val healthLabel = stringResource(snapshot.health.labelRes())
                val powerSourceLabel = stringResource(snapshot.powerSource.labelRes())
                val stats = state.stats

                val isLow = snapshot.status == BatteryStatus.DISCHARGING &&
                    snapshot.level != null &&
                    snapshot.level <= 20

                val etaFull = stats?.etaFullMinutes
                val etaEmpty = stats?.etaEmptyMinutes
                val etaText = if (etaFull != null) {
                    stringResource(R.string.st_Battery2_EtaToFull, formatDuration(etaFull))
                } else if (etaEmpty != null) {
                    stringResource(R.string.st_Battery2_EtaRemaining, formatDuration(etaEmpty))
                } else {
                    null
                }

                val ratePercent = if (snapshot.isCharging) {
                    stats?.chargePerHourPercent
                } else {
                    stats?.drainPerHourPercent
                }
                val rateText: String? = if (ratePercent != null) {
                    stringResource(R.string.st_Battery2_DrainRate, ratePercent)
                } else {
                    null
                }

                val electricalText: String? = when {
                    stats?.powerWatts != null -> String.format(Locale.US, "%.1f W", stats.powerWatts)
                    snapshot.currentNowUa != null && snapshot.currentNowUa != 0 -> formatCurrent(snapshot.currentNowUa)
                    stats?.averageCurrentMa != null -> formatCurrentMa(stats.averageCurrentMa)
                    else -> null
                }

                val tempText = snapshot.temperatureC?.let { formatTemperatureC(it) }
                val primaryText = etaText ?: rateText ?: electricalText
                val liveLineText = listOfNotNull(
                    electricalText?.takeIf { it != primaryText },
                    tempText,
                    rateText?.takeIf { it != primaryText },
                ).joinToString(" · ")
                val liveLineKey = liveLineText.map { if (it.isDigit() || it == '.') '#' else it }.joinToString("")

                val pillText = if (snapshot.isPlugged) "$statusLabel · $powerSourceLabel" else statusLabel
                val pillIcon = when {
                    snapshot.isFull -> Icons.Rounded.BatteryFull
                    snapshot.isCharging -> Icons.Rounded.BatteryChargingFull
                    else -> Icons.Rounded.Power
                }
                val abnormalHealth = snapshot.health in setOf(
                    BatteryHealth.OVERHEAT,
                    BatteryHealth.DEAD,
                    BatteryHealth.OVER_VOLTAGE,
                    BatteryHealth.FAILURE,
                )
                val pillColor = if (isLow || abnormalHealth) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }

                val estimatedHealth = stats?.estimatedHealthPercent
                val capacityMah = snapshot.capacityMah

                val detailRows = mutableListOf<BatteryDetailRow>().apply {
                    add(
                        BatteryDetailRow(
                            label = stringResource(R.string.st_Battery2_LabelHealth),
                            value = healthLabel,
                            valueColor = if (snapshot.health != BatteryHealth.GOOD) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        ),
                    )
                    if (estimatedHealth != null) {
                        add(
                            BatteryDetailRow(
                                label = stringResource(R.string.st_Battery2_HealthEstimateLabel),
                                value = stringResource(
                                    R.string.st_Battery2_HealthEstimateValue,
                                    estimatedHealth.roundToInt(),
                                ),
                                valueColor = if (estimatedHealth < 80f) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            ),
                        )
                    }
                    if (capacityMah != null && capacityMah > 0) {
                        add(
                            BatteryDetailRow(
                                label = stringResource(R.string.st_Battery2_CapacityLabel),
                                value = "${formatGrouped(capacityMah.toLong())} mAh",
                                valueColor = MaterialTheme.colorScheme.onSurface,
                                demoted = true,
                            ),
                        )
                    }
                    snapshot.chargeCounterMah?.let { chargeCounterMah ->
                        add(
                            BatteryDetailRow(
                                label = stringResource(R.string.st_BatteryInfoScreen_u1v2),
                                value = "${formatGrouped(chargeCounterMah)} mAh",
                                valueColor = MaterialTheme.colorScheme.onSurface,
                                demoted = true,
                            ),
                        )
                    }
                    if (snapshot.isPlugged) {
                        add(
                            BatteryDetailRow(
                                label = stringResource(R.string.st_Battery2_LabelSource),
                                value = powerSourceLabel,
                                valueColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    }
                    snapshot.technology?.takeIf { it.isNotBlank() }?.let { technology ->
                        add(
                            BatteryDetailRow(
                                label = stringResource(R.string.st_Battery2_LabelTechnology),
                                value = technology,
                                valueColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    }
                }
                val showDetails = detailRows.size >= 2 || snapshot.health != BatteryHealth.GOOD

                val remoteSpec = state.remoteSpec
                val specsSubtitleFallback = stringResource(R.string.st_Battery2_DeviceSpecsSubtitle)

                val isScrolling by remember(listState) {
                    derivedStateOf { listState.isScrollInProgress }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item(key = "heroHistory") {
                        ExpressiveCard(
                            shape = MaterialTheme.shapes.extraLarge,
                            compactGlass = true,
                            modifier = Modifier
                                .animateItem(
                                    fadeInSpec = if (performanceMode) null else tween(180, easing = FastOutSlowInEasing),
                                    fadeOutSpec = if (performanceMode) null else tween(120, easing = FastOutSlowInEasing),
                                    placementSpec = if (performanceMode || isScrolling) {
                                        null
                                    } else {
                                        spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium)
                                    },
                                )
                                .fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = 20.dp,
                                    bottom = 16.dp,
                                ),
                            ) {
                                ExpressiveStatePill(
                                    text = pillText,
                                    icon = pillIcon,
                                    color = pillColor,
                                    isFilled = isLow,
                                )
                                Spacer(Modifier.height(16.dp))
                                BoxWithConstraints {
                                    val ringSize = (maxWidth * 0.44f).coerceIn(132.dp, 160.dp)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        BatteryGauge(
                                            level = snapshot.level,
                                            ringSize = ringSize,
                                            isLow = isLow,
                                            statusLabel = statusLabel,
                                            modifier = Modifier,
                                        )
                                        Spacer(Modifier.width(16.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            AnimatedVisibility(
                                                visible = primaryText != null,
                                                enter = fadeIn(
                                                    animationSpec = if (performanceMode) {
                                                        tween(90)
                                                    } else {
                                                        tween(200, easing = FastOutSlowInEasing)
                                                    },
                                                ) + expandVertically(
                                                    animationSpec = if (performanceMode) {
                                                        tween(90)
                                                    } else {
                                                        tween(200, easing = FastOutSlowInEasing)
                                                    },
                                                ),
                                                exit = fadeOut(
                                                    animationSpec = if (performanceMode) {
                                                        tween(90)
                                                    } else {
                                                        tween(150)
                                                    },
                                                ) + shrinkVertically(
                                                    animationSpec = if (performanceMode) {
                                                        tween(90)
                                                    } else {
                                                        tween(150)
                                                    },
                                                ),
                                            ) {
                                                AnimatedContent(
                                                    targetState = primaryText,
                                                    transitionSpec = {
                                                        fadeIn(
                                                            animationSpec = if (performanceMode) {
                                                                tween(90)
                                                            } else {
                                                                tween(180, easing = FastOutSlowInEasing)
                                                            },
                                                        ).togetherWith(
                                                            fadeOut(
                                                                animationSpec = if (performanceMode) {
                                                                    tween(90)
                                                                } else {
                                                                    tween(120)
                                                                },
                                                            ),
                                                        ).using(SizeTransform(clip = false))
                                                    },
                                                    label = "primary",
                                                ) { txt ->
                                                    if (txt != null) {
                                                        Text(
                                                            text = txt,
                                                            style = MaterialTheme.typography.headlineMedium.copy(
                                                                fontFeatureSettings = "tnum",
                                                            ),
                                                            color = if (isLow) {
                                                                MaterialTheme.colorScheme.error
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurface
                                                            },
                                                            maxLines = 2,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (liveLineText.isNotBlank()) {
                                    Spacer(Modifier.height(16.dp))
                                    AnimatedContent(
                                        targetState = liveLineKey,
                                        transitionSpec = {
                                            fadeIn(
                                                animationSpec = if (performanceMode) {
                                                    tween(90)
                                                } else {
                                                    tween(180, easing = FastOutSlowInEasing)
                                                },
                                            ).togetherWith(
                                                fadeOut(
                                                    animationSpec = if (performanceMode) {
                                                        tween(90)
                                                    } else {
                                                        tween(120)
                                                    },
                                                ),
                                            ).using(SizeTransform(clip = false))
                                        },
                                        label = "liveLine",
                                    ) {
                                        Text(
                                            text = liveLineText,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                                if (snapshot.sandbox) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = stringResource(R.string.st_Battery2_SandboxCaption),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                ExpressiveDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.st_Battery2_History),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Spacer(Modifier.height(12.dp))
                                ToolzConnectedButtonGroup(
                                    selectedIndex = if (state.historyRange == HistoryRange.LAST_7_DAYS) 1 else 0,
                                    options = listOf(
                                        stringResource(R.string.st_Battery2_Range24h),
                                        stringResource(R.string.st_Battery2_Range7d),
                                    ),
                                    onOptionSelected = {
                                        viewModel.onHistoryRangeSelected(
                                            if (it == 1) {
                                                HistoryRange.LAST_7_DAYS
                                            } else {
                                                HistoryRange.LAST_24H
                                            },
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                )
                                Spacer(Modifier.height(12.dp))
                                AnimatedContent(
                                    targetState = state.historyRange,
                                    transitionSpec = {
                                        fadeIn(
                                            animationSpec = if (performanceMode) {
                                                tween(90)
                                            } else {
                                                tween(200, easing = FastOutSlowInEasing)
                                            },
                                        ).togetherWith(
                                            fadeOut(
                                                animationSpec = if (performanceMode) {
                                                    tween(90)
                                                } else {
                                                    tween(150, easing = FastOutSlowInEasing)
                                                },
                                            ),
                                        ).using(SizeTransform(clip = false))
                                    },
                                    label = "batteryHistoryRange",
                                ) { range ->
                                    val samplesForRange = if (range == HistoryRange.LAST_7_DAYS) {
                                        state.samples7d
                                    } else {
                                        state.samples24h
                                    }
                                    val levels = samplesForRange.mapNotNull { it.level }
                                    val variance = if (levels.size >= 2) levels.max() - levels.min() else 0
                                    val isFlat = levels.size >= 2 && variance < 2
                                    val isEmpty = levels.size < 2
                                    Column(
                                        modifier = Modifier.animateContentSize(
                                            animationSpec = if (performanceMode) {
                                                tween(90)
                                            } else {
                                                tween(200, easing = FastOutSlowInEasing)
                                            },
                                        ),
                                    ) {
                                        when {
                                            isEmpty -> {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 64.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Icon(
                                                            Icons.Rounded.History,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(24.dp),
                                                        )
                                                        Spacer(Modifier.height(8.dp))
                                                        Text(
                                                            text = stringResource(R.string.st_Battery2_HistoryEmptyTitle),
                                                            style = MaterialTheme.typography.titleSmall,
                                                        )
                                                        Spacer(Modifier.height(2.dp))
                                                        Text(
                                                            text = stringResource(R.string.st_Battery2_HistoryEmptyBody),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            textAlign = TextAlign.Center,
                                                            modifier = Modifier.padding(horizontal = 16.dp),
                                                            maxLines = 2,
                                                        )
                                                        if (
                                                            range == HistoryRange.LAST_24H &&
                                                            state.samples24h.isEmpty() &&
                                                            state.samples7d.isNotEmpty()
                                                        ) {
                                                            Spacer(Modifier.height(4.dp))
                                                            Text(
                                                                text = stringResource(R.string.st_Battery2_HistoryIn7d),
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            isFlat -> {
                                                val nowLevel = snapshot.level ?: levels.last()
                                                BatteryHistoryChart(
                                                    samples = samplesForRange,
                                                    description = stringResource(
                                                        R.string.st_Battery2_HistoryDescriptionFull,
                                                        levels.min(),
                                                        levels.max(),
                                                        nowLevel,
                                                    ),
                                                    range = range,
                                                    flatMode = true,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                                Spacer(Modifier.height(8.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.st_Battery2_HistoryFlat, nowLevel),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.st_Battery2_SamplesCount, levels.size),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                            else -> {
                                                val lowestLevel = levels.min()
                                                val highestLevel = levels.max()
                                                val nowLevel = snapshot.level ?: levels.last()
                                                val firstTs = samplesForRange
                                                    .filter { it.level != null }
                                                    .minByOrNull { it.timestampMs }
                                                    ?.timestampMs
                                                val firstLabel = firstTs?.let { ts ->
                                                    val formatter = if (range == HistoryRange.LAST_7_DAYS) {
                                                        DateFormat.getDateTimeInstance(
                                                            DateFormat.SHORT,
                                                            DateFormat.SHORT,
                                                            Locale.getDefault(),
                                                        )
                                                    } else {
                                                        DateFormat.getTimeInstance(
                                                            DateFormat.SHORT,
                                                            Locale.getDefault(),
                                                        )
                                                    }
                                                    formatter.format(Date(ts))
                                                } ?: ""
                                                BatteryHistoryChart(
                                                    samples = samplesForRange,
                                                    description = stringResource(
                                                        R.string.st_Battery2_HistoryDescriptionFull,
                                                        lowestLevel,
                                                        highestLevel,
                                                        nowLevel,
                                                    ),
                                                    range = range,
                                                    flatMode = false,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                                Spacer(Modifier.height(8.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        text = firstLabel,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.st_Battery2_Now),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                Spacer(Modifier.height(2.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        text = stringResource(
                                                            R.string.st_Battery2_HistoryRange,
                                                            lowestLevel,
                                                            nowLevel,
                                                        ),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.st_Battery2_SamplesCount, levels.size),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showDetails) {
                        item(key = "details") {
                            Column(
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = if (performanceMode) null else tween(180, easing = FastOutSlowInEasing),
                                        fadeOutSpec = if (performanceMode) null else tween(120, easing = FastOutSlowInEasing),
                                        placementSpec = if (performanceMode || isScrolling) {
                                            null
                                        } else {
                                            spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium)
                                        },
                                    )
                                    .fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.st_Battery2_DetailsTitle),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Spacer(Modifier.height(12.dp))
                                ExpressiveCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.large,
                                    compactGlass = true,
                                ) {
                                    Column(
                                        modifier = Modifier.padding(
                                            horizontal = 20.dp,
                                            vertical = 4.dp,
                                        ),
                                    ) {
                                        detailRows.forEachIndexed { index, row ->
                                            if (index > 0) {
                                                ExpressiveDivider(
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(
                                                        alpha = 0.5f,
                                                    ),
                                                )
                                            }
                                            BatteryInfoRow(
                                                label = row.label,
                                                value = row.value,
                                                valueColor = row.valueColor,
                                                demoted = row.demoted,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (remoteSpec != null) {
                        item(key = "specsRow") {
                            Row(
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = if (performanceMode) null else tween(180, easing = FastOutSlowInEasing),
                                        fadeOutSpec = if (performanceMode) null else tween(120, easing = FastOutSlowInEasing),
                                        placementSpec = if (performanceMode || isScrolling) {
                                            null
                                        } else {
                                            spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium)
                                        },
                                    )
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .bouncyClick(onClick = onOpenDeviceInfo)
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.Smartphone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.st_Battery2_DeviceSpecsTitle),
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = remoteSpec.name.ifBlank { specsSubtitleFallback },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
