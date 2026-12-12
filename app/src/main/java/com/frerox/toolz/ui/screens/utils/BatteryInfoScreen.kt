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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frerox.toolz.R
import com.frerox.toolz.data.battery.BatteryHealth
import com.frerox.toolz.data.battery.BatteryStatus
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveRefreshIndicator
import com.frerox.toolz.ui.components.ExpressiveStatePill
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.StaggeredEntrance
import com.frerox.toolz.ui.components.ToolzConnectedButtonGroup
import com.frerox.toolz.ui.components.ToolzExpressiveIconButton
import com.frerox.toolz.ui.components.ToolzExpressiveTextButton
import com.frerox.toolz.ui.components.ToolzLoadingIndicator
import com.frerox.toolz.ui.components.ToolzTonalExpressiveButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassTile
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.toolzBackground
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryInfoScreen(
    viewModel: BatteryInfoViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onOpenDeviceInfo: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pullState = rememberPullToRefreshState()
    val performanceMode = LocalPerformanceMode.current
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val listState = rememberLazyListState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val refreshRotation by animateFloatAsState(
        targetValue = if (state.isRefreshing) 360f else 0f,
        animationSpec = if (performanceMode) {
            tween(90)
        } else {
            tween(700, easing = LinearEasing)
        },
        label = "batteryRefreshRotation",
    )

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
                            modifier = Modifier.graphicsLayer { rotationZ = refreshRotation },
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
            indicator = {
                ExpressiveRefreshIndicator(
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
                            ToolzLoadingIndicator()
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
                val pillText = if (snapshot.isCharging) {
                    "$statusLabel · $powerSourceLabel"
                } else {
                    statusLabel
                }
                val pillIcon = when {
                    snapshot.isFull -> Icons.Rounded.BatteryFull
                    snapshot.isCharging -> Icons.Rounded.BatteryChargingFull
                    else -> Icons.Rounded.Power
                }
                val pillColor = if (isLow) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }

                val etaFull = stats?.etaFullMinutes
                val etaEmpty = stats?.etaEmptyMinutes
                val etaText = if (etaFull != null) {
                    stringResource(R.string.st_Battery2_EtaToFull, formatDuration(etaFull))
                } else if (etaEmpty != null) {
                    stringResource(R.string.st_Battery2_EtaRemaining, formatDuration(etaEmpty))
                } else {
                    null
                }

                val liveTiles = mutableListOf<Triple<ImageVector, String, String>>()
                val currentNowUa = snapshot.currentNowUa
                if (currentNowUa != null && currentNowUa != 0) {
                    liveTiles.add(
                        Triple(
                            Icons.Rounded.ElectricBolt,
                            formatCurrent(currentNowUa),
                            stringResource(R.string.st_Battery2_LiveCurrent),
                        ),
                    )
                }
                val powerWatts = stats?.powerWatts
                if (powerWatts != null) {
                    liveTiles.add(
                        Triple(
                            Icons.Rounded.Bolt,
                            String.format(Locale.US, "%.1f W", powerWatts),
                            stringResource(R.string.st_Battery2_PowerLabel),
                        ),
                    )
                }
                val temperatureC = snapshot.temperatureC
                if (temperatureC != null) {
                    liveTiles.add(
                        Triple(
                            Icons.Rounded.Thermostat,
                            formatTemperatureC(temperatureC),
                            stringResource(R.string.st_Battery2_LiveTemp),
                        ),
                    )
                }

                val drainRate = stats?.drainPerHourPercent
                val chargeRate = stats?.chargePerHourPercent
                val averageCurrentMa = stats?.averageCurrentMa
                val estimatedHealth = stats?.estimatedHealthPercent
                val capacityMah = snapshot.capacityMah
                val chargeCounterMah = snapshot.chargeCounterMah
                val hasUsageRows = (!snapshot.isCharging && drainRate != null) ||
                    (snapshot.isCharging && chargeRate != null) ||
                    averageCurrentMa != null ||
                    powerWatts != null ||
                    estimatedHealth != null ||
                    (capacityMah != null && capacityMah > 0) ||
                    chargeCounterMah != null
                val technology = snapshot.technology
                val hasFollowingRows = snapshot.isPlugged || !technology.isNullOrBlank()
                val detailsVisible = true

                val tileShape = MaterialTheme.shapes.medium
                val tileTint = MaterialTheme.colorScheme.surfaceContainerHigh

                val remoteSpec = state.remoteSpec

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .then(
                            if (performanceMode) {
                                Modifier
                            } else {
                                Modifier.fadingEdges(listState, top = 12.dp, bottom = 24.dp)
                            },
                        ),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    item {
                        StaggeredEntrance(
                            index = 0,
                            delayMillis = 0L,
                            enter = fadeIn(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                ),
                            ) + scaleIn(
                                initialScale = 0.97f,
                                animationSpec = spring(
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                BatteryGauge(
                                    level = snapshot.level,
                                    statusLabel = statusLabel,
                                    isLow = isLow,
                                )
                                Spacer(Modifier.height(16.dp))
                                ExpressiveStatePill(
                                    text = pillText,
                                    icon = pillIcon,
                                    color = pillColor,
                                    isFilled = isLow,
                                )
                                Spacer(Modifier.height(12.dp))
                                AnimatedContent(
                                    targetState = etaText,
                                    transitionSpec = {
                                        (fadeIn(
                                            animationSpec = if (performanceMode) {
                                                tween(90)
                                            } else {
                                                tween(180)
                                            },
                                        )).togetherWith(
                                            fadeOut(
                                                animationSpec = if (performanceMode) {
                                                    tween(90)
                                                } else {
                                                    tween(120)
                                                },
                                            ),
                                        ).using(SizeTransform(clip = false))
                                    },
                                    label = "batteryEta",
                                ) { text ->
                                    if (text != null) {
                                        Text(
                                            text = text,
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                AnimatedVisibility(
                                    visible = liveTiles.isNotEmpty(),
                                    enter = fadeIn(
                                        animationSpec = if (performanceMode) {
                                            tween(90)
                                        } else {
                                            tween(200)
                                        },
                                    ) + expandVertically(
                                        animationSpec = if (performanceMode) {
                                            tween(90)
                                        } else {
                                            tween(200)
                                        },
                                    ),
                                    exit = fadeOut(
                                        animationSpec = if (performanceMode) {
                                            tween(90)
                                        } else {
                                            tween(200)
                                        },
                                    ) + shrinkVertically(
                                        animationSpec = if (performanceMode) {
                                            tween(90)
                                        } else {
                                            tween(200)
                                        },
                                    ),
                                ) {
                                    Column {
                                        Spacer(Modifier.height(20.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            liveTiles.forEach { (icon, value, label) ->
                                                Surface(
                                                    shape = tileShape,
                                                    color = if (liquidGlassEnabled) {
                                                        Color.Transparent
                                                    } else {
                                                        tileTint
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 56.dp)
                                                        .liquidGlassTile(
                                                            shape = tileShape,
                                                            tint = tileTint,
                                                        )
                                                        .semantics(mergeDescendants = true) {},
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(
                                                            horizontal = 8.dp,
                                                            vertical = 12.dp,
                                                        ),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                    ) {
                                                        Icon(
                                                            icon,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                        Spacer(Modifier.height(6.dp))
                                                        Text(
                                                            text = value,
                                                            style = MaterialTheme.typography.titleMedium.copy(
                                                                fontFeatureSettings = "tnum",
                                                            ),
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                        )
                                                        Spacer(Modifier.height(2.dp))
                                                        Text(
                                                            text = label,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (snapshot.sandbox) {
                                    Spacer(Modifier.height(12.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                Icons.Rounded.Info,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.st_Battery2_SandboxCaption),
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        StaggeredEntrance(
                            index = 1,
                            delayMillis = 70L,
                            enter = fadeIn(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                ),
                            ) + scaleIn(
                                initialScale = 0.97f,
                                animationSpec = spring(
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = stringResource(R.string.st_Battery2_History),
                                    style = MaterialTheme.typography.titleLarge,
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
                                        (fadeIn(
                                            animationSpec = if (performanceMode) {
                                                tween(90)
                                            } else {
                                                tween(200)
                                            },
                                        )).togetherWith(
                                            fadeOut(
                                                animationSpec = if (performanceMode) {
                                                    tween(90)
                                                } else {
                                                    tween(200)
                                                },
                                            ),
                                        )
                                    },
                                    label = "batteryHistoryRange",
                                ) { range ->
                                    val samplesForRange = if (range == HistoryRange.LAST_7_DAYS) {
                                        state.samples7d
                                    } else {
                                        state.samples24h
                                    }
                                    val levelsForRange = samplesForRange.mapNotNull { it.level }
                                    val endMs = snapshot.timestampMs
                                    val startMs = endMs - if (range == HistoryRange.LAST_7_DAYS) {
                                        7L * 24L * 60L * 60L * 1000L
                                    } else {
                                        24L * 60L * 60L * 1000L
                                    }
                                    if (levelsForRange.size >= 2) {
                                        val lowestLevel = levelsForRange.min()
                                        val highestLevel = levelsForRange.max()
                                        val nowLevel = snapshot.level ?: levelsForRange.last()
                                        val firstTs = samplesForRange
                                            .filter { it.level != null && it.timestampMs >= startMs }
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
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            BatteryHistoryChart(
                                                samples = samplesForRange,
                                                description = stringResource(
                                                    R.string.st_Battery2_HistoryDescriptionFull,
                                                    lowestLevel,
                                                    highestLevel,
                                                    nowLevel,
                                                ),
                                                range = range,
                                                startMs = startMs,
                                                endMs = endMs,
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
                                            Spacer(Modifier.height(4.dp))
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
                                                    text = stringResource(
                                                        R.string.st_Battery2_SamplesCount,
                                                        levelsForRange.size,
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            val sessionStartLevel = stats?.sessionStartLevel
                                            val sessionDurationMinutes = stats?.sessionDurationMinutes
                                            if (
                                                sessionStartLevel != null &&
                                                sessionDurationMinutes != null &&
                                                sessionStartLevel != snapshot.level
                                            ) {
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = stringResource(
                                                        R.string.st_Battery2_SessionRange,
                                                        sessionStartLevel,
                                                        nowLevel,
                                                        formatDuration(
                                                            sessionDurationMinutes.toInt(),
                                                        ),
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(160.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(
                                                    Icons.Rounded.History,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(32.dp),
                                                )
                                                Spacer(Modifier.height(12.dp))
                                                Text(
                                                    text = stringResource(R.string.st_Battery2_HistoryEmptyTitle),
                                                    style = MaterialTheme.typography.titleMedium,
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = stringResource(R.string.st_Battery2_HistoryEmptyBody),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.padding(horizontal = 24.dp),
                                                )
                                                if (
                                                    range == HistoryRange.LAST_24H &&
                                                    state.samples24h.isEmpty() &&
                                                    state.samples7d.isNotEmpty()
                                                ) {
                                                    Spacer(Modifier.height(6.dp))
                                                    Text(
                                                        text = stringResource(R.string.st_Battery2_HistoryIn7d),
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

                    item {
                        StaggeredEntrance(
                            index = 2,
                            delayMillis = 140L,
                            enter = fadeIn(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                ),
                            ) + scaleIn(
                                initialScale = 0.97f,
                                animationSpec = spring(
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = stringResource(R.string.st_Battery2_DetailsTitle),
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Spacer(Modifier.height(12.dp))
                                AnimatedVisibility(
                                    visible = detailsVisible,
                                    enter = fadeIn(
                                        animationSpec = if (performanceMode) {
                                            tween(90)
                                        } else {
                                            tween(200)
                                        },
                                    ),
                                    exit = fadeOut(
                                        animationSpec = if (performanceMode) {
                                            tween(90)
                                        } else {
                                            tween(200)
                                        },
                                    ),
                                ) {
                                    ExpressiveCard(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.large,
                                        compactGlass = true,
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(
                                                horizontal = 20.dp,
                                                vertical = 8.dp,
                                            ),
                                        ) {
                                            BatteryInfoRow(
                                                icon = Icons.Rounded.HealthAndSafety,
                                                label = stringResource(R.string.st_Battery2_LabelHealth),
                                                value = healthLabel,
                                                valueColor = if (snapshot.health != BatteryHealth.GOOD) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                            if (hasUsageRows) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(start = 44.dp),
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(
                                                        alpha = 0.5f,
                                                    ),
                                                )
                                                Text(
                                                    text = stringResource(R.string.st_Battery2_UsageTitle),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                                                )
                                                if (!snapshot.isCharging && drainRate != null) {
                                                    BatteryInfoRow(
                                                        icon = Icons.Rounded.BatteryStd,
                                                        label = stringResource(R.string.st_Battery2_DrainLabel),
                                                        value = stringResource(
                                                            R.string.st_Battery2_DrainRate,
                                                            drainRate,
                                                        ),
                                                    )
                                                }
                                                if (snapshot.isCharging && chargeRate != null) {
                                                    BatteryInfoRow(
                                                        icon = Icons.Rounded.BatteryChargingFull,
                                                        label = stringResource(R.string.st_Battery2_ChargeLabel),
                                                        value = stringResource(
                                                            R.string.st_Battery2_DrainRate,
                                                            chargeRate,
                                                        ),
                                                    )
                                                }
                                                if (averageCurrentMa != null) {
                                                    BatteryInfoRow(
                                                        icon = Icons.Rounded.ElectricBolt,
                                                        label = stringResource(R.string.st_Battery2_AvgCurrentLabel),
                                                        value = formatCurrentMa(averageCurrentMa),
                                                    )
                                                }
                                                if (powerWatts != null) {
                                                    BatteryInfoRow(
                                                        icon = Icons.Rounded.Bolt,
                                                        label = stringResource(R.string.st_Battery2_PowerLabel),
                                                        value = String.format(
                                                            Locale.US,
                                                            "%.1f W",
                                                            powerWatts,
                                                        ),
                                                    )
                                                }
                                                if (estimatedHealth != null) {
                                                    BatteryInfoRow(
                                                        icon = Icons.Rounded.HealthAndSafety,
                                                        label = stringResource(
                                                            R.string.st_Battery2_HealthEstimateLabel,
                                                        ),
                                                        value = stringResource(
                                                            R.string.st_Battery2_HealthEstimateValue,
                                                            estimatedHealth.roundToInt(),
                                                        ),
                                                        valueColor = if (estimatedHealth < 80f) {
                                                            MaterialTheme.colorScheme.tertiary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurface
                                                        },
                                                    )
                                                }
                                                if (capacityMah != null && capacityMah > 0) {
                                                    BatteryInfoRow(
                                                        icon = Icons.Rounded.BatteryFull,
                                                        label = stringResource(R.string.st_Battery2_CapacityLabel),
                                                        value = "${formatGrouped(capacityMah.toLong())} mAh",
                                                    )
                                                }
                                                if (chargeCounterMah != null) {
                                                    BatteryInfoRow(
                                                        icon = Icons.Rounded.Info,
                                                        label = stringResource(R.string.st_BatteryInfoScreen_u1v2),
                                                        value = "${formatGrouped(chargeCounterMah)} mAh",
                                                    )
                                                }
                                            }
                                            if (hasFollowingRows) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(start = 44.dp),
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(
                                                        alpha = 0.5f,
                                                    ),
                                                )
                                                if (snapshot.isPlugged) {
                                                    BatteryInfoRow(
                                                        icon = Icons.Rounded.Usb,
                                                        label = stringResource(R.string.st_Battery2_LabelSource),
                                                        value = powerSourceLabel,
                                                    )
                                                }
                                                if (!technology.isNullOrBlank()) {
                                                    BatteryInfoRow(
                                                        icon = Icons.Rounded.Memory,
                                                        label = stringResource(R.string.st_Battery2_LabelTechnology),
                                                        value = technology,
                                                        demoted = true,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!state.isSandboxed) {
                        when {
                            remoteSpec != null -> {
                                item {
                                    StaggeredEntrance(
                                        index = 3,
                                        delayMillis = 210L,
                                        enter = fadeIn(
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                            ),
                                        ) + scaleIn(
                                            initialScale = 0.97f,
                                            animationSpec = spring(
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        ),
                                    ) {
                                        ExpressiveCard(
                                            onClick = onOpenDeviceInfo,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = MaterialTheme.shapes.large,
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                                    .heightIn(min = 56.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Smartphone,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                                Spacer(Modifier.width(12.dp))
                                                val specSubtitle = if (remoteSpec.name.isNotBlank()) {
                                                    remoteSpec.name
                                                } else {
                                                    stringResource(R.string.st_Battery2_DeviceSpecsSubtitle)
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = stringResource(R.string.st_Battery2_DeviceSpecsTitle),
                                                        style = MaterialTheme.typography.titleMedium,
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = specSubtitle,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                if (remoteSpec.isFromCache) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = MaterialTheme.colorScheme.primaryContainer,
                                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    ) {
                                                        Text(
                                                            text = stringResource(
                                                                R.string.st_DeviceInfoScreen_k1l2,
                                                            ),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            modifier = Modifier.padding(
                                                                horizontal = 8.dp,
                                                                vertical = 2.dp,
                                                            ),
                                                        )
                                                    }
                                                    Spacer(Modifier.width(8.dp))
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
                            state.isRemoteLoading -> {
                                item {
                                    StaggeredEntrance(
                                        index = 3,
                                        delayMillis = 210L,
                                        enter = fadeIn(
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                            ),
                                        ) + scaleIn(
                                            initialScale = 0.97f,
                                            animationSpec = spring(
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        ),
                                    ) {
                                        ExpressiveCard(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = MaterialTheme.shapes.large,
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                                    .heightIn(min = 56.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Smartphone,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                                Spacer(Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = stringResource(R.string.st_Battery2_DeviceSpecsTitle),
                                                        style = MaterialTheme.typography.titleMedium,
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = stringResource(R.string.st_Battery2_LoadingSpecs),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                ToolzLoadingIndicator(modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                }
                            }
                            state.remoteError != null -> {
                                item {
                                    StaggeredEntrance(
                                        index = 3,
                                        delayMillis = 210L,
                                        enter = fadeIn(
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                            ),
                                        ) + scaleIn(
                                            initialScale = 0.97f,
                                            animationSpec = spring(
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        ),
                                    ) {
                                        ExpressiveCard(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = MaterialTheme.shapes.large,
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                                    .heightIn(min = 56.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    Icons.Rounded.ErrorOutline,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                                Spacer(Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = stringResource(
                                                            R.string.st_Battery2_SpecsUnavailableTitle,
                                                        ),
                                                        style = MaterialTheme.typography.titleMedium,
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = stringResource(R.string.st_Battery2_SpecsUnavailable),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                ToolzExpressiveTextButton(
                                                    onClick = { viewModel.loadRemoteSpecs(true) },
                                                ) {
                                                    Text(stringResource(R.string.st_BatteryInfoScreen_g7h8))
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
    }
}
