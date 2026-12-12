/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.ui.screens.utils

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frerox.toolz.R
import com.frerox.toolz.data.battery.BatteryStatus
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ExpressiveRefreshIndicator
import com.frerox.toolz.ui.components.ExpressiveStatePill
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.StaggeredEntrance
import com.frerox.toolz.ui.components.ToolzExpressiveIconButton
import com.frerox.toolz.ui.components.ToolzLoadingIndicator
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.theme.toolzBackground
import java.util.Locale
import kotlin.math.abs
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
    var show7Days by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ExpressiveTopAppBar(
                title = stringResource(R.string.st_Tool_BatteryInfo),
                subtitle = stringResource(R.string.st_BatteryInfoScreen_c3d4),
                navigationIcon = {
                    ToolzExpressiveIconButton(
                        onClick = onBack,
                        modifier = Modifier.padding(8.dp),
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
                        modifier = Modifier.padding(end = 8.dp),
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
                            Text(
                                text = stringResource(R.string.st_Battery2_ReadFailed),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(Modifier.height(12.dp))
                            TextButton(onClick = viewModel::refresh) {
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

                val historySamples = if (show7Days) state.samples7d else state.samples24h
                val historyLevels = historySamples.mapNotNull { it.level }

                // Usage rows are built here (outside LazyColumn items) so the
                // card can be omitted entirely when there is nothing to show.
                val usageRows = mutableListOf<Triple<ImageVector, String, String>>()
                val drainRate = stats?.drainPerHourPercent
                if (drainRate != null && !snapshot.isCharging) {
                    usageRows.add(
                        Triple(
                            Icons.Rounded.BatteryStd,
                            stringResource(R.string.st_Battery2_DrainLabel),
                            stringResource(R.string.st_Battery2_DrainRate, drainRate),
                        ),
                    )
                }
                val chargeRate = stats?.chargePerHourPercent
                if (chargeRate != null && snapshot.isCharging) {
                    usageRows.add(
                        Triple(
                            Icons.Rounded.BatteryChargingFull,
                            stringResource(R.string.st_Battery2_ChargeLabel),
                            stringResource(R.string.st_Battery2_DrainRate, chargeRate),
                        ),
                    )
                }
                val averageCurrentMa = stats?.averageCurrentMa
                if (averageCurrentMa != null) {
                    usageRows.add(
                        Triple(
                            Icons.Rounded.ElectricBolt,
                            stringResource(R.string.st_Battery2_AvgCurrentLabel),
                            formatCurrentMa(averageCurrentMa),
                        ),
                    )
                }
                val estimatedHealth = stats?.estimatedHealthPercent
                if (estimatedHealth != null) {
                    usageRows.add(
                        Triple(
                            Icons.Rounded.HealthAndSafety,
                            stringResource(R.string.st_Battery2_HealthEstimateLabel),
                            stringResource(
                                R.string.st_Battery2_HealthEstimateValue,
                                estimatedHealth.roundToInt(),
                            ),
                        ),
                    )
                }
                val chargeCounterMah = snapshot.chargeCounterMah
                if (chargeCounterMah != null) {
                    usageRows.add(
                        Triple(
                            Icons.Rounded.Info,
                            stringResource(R.string.st_BatteryInfoScreen_u1v2),
                            "${formatGrouped(chargeCounterMah)} mAh",
                        ),
                    )
                }
                val capacityMah = snapshot.capacityMah
                if (capacityMah != null && capacityMah > 0) {
                    usageRows.add(
                        Triple(
                            Icons.Rounded.BatteryFull,
                            stringResource(R.string.st_Battery2_CapacityLabel),
                            "${formatGrouped(capacityMah.toLong())} mAh",
                        ),
                    )
                }
                val currentNowUa = snapshot.currentNowUa
                val voltageMv = snapshot.voltageMv
                if (currentNowUa != null && currentNowUa != 0 && voltageMv != null) {
                    val watts = abs(currentNowUa.toLong()) / 1_000_000.0 * (voltageMv / 1000.0)
                    usageRows.add(
                        Triple(
                            Icons.Rounded.Bolt,
                            stringResource(R.string.st_Battery2_PowerLabel),
                            String.format(Locale.US, "%.1f W", watts),
                        ),
                    )
                }

                val remoteSpec = state.remoteSpec
                val batteryCategory = remoteSpec?.categories?.find {
                    it.name.contains("Battery", ignoreCase = true)
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .fadingEdges(top = 16.dp, bottom = 16.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Hero
                    item {
                        StaggeredEntrance(index = 0) {
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.extraLarge,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    BatteryGauge(
                                        level = snapshot.level,
                                        statusLabel = statusLabel,
                                        isChargingOrFull = snapshot.isCharging,
                                        isDischarging = snapshot.status == BatteryStatus.DISCHARGING,
                                    )

                                    val pillText = if (snapshot.isPlugged) {
                                        "$statusLabel · $powerSourceLabel"
                                    } else {
                                        statusLabel
                                    }
                                    val pillIcon = when {
                                        snapshot.isFull -> Icons.Rounded.BatteryFull
                                        snapshot.isCharging -> Icons.Rounded.BatteryChargingFull
                                        else -> Icons.Rounded.Power
                                    }
                                    val pillColor = if (
                                        snapshot.status == BatteryStatus.DISCHARGING &&
                                        (snapshot.level ?: 100) <= 20
                                    ) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                    ExpressiveStatePill(
                                        text = pillText,
                                        icon = pillIcon,
                                        color = pillColor,
                                    )

                                    val etaFull = stats?.etaFullMinutes
                                    val etaEmpty = stats?.etaEmptyMinutes
                                    if (etaFull != null) {
                                        Text(
                                            text = stringResource(
                                                R.string.st_Battery2_EtaToFull,
                                                formatDuration(etaFull),
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    } else if (etaEmpty != null) {
                                        Text(
                                            text = stringResource(
                                                R.string.st_Battery2_EtaRemaining,
                                                formatDuration(etaEmpty),
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    if (currentNowUa != null && currentNowUa != 0) {
                                        val formattedCurrent = formatCurrent(currentNowUa)
                                        val currentText = if (snapshot.isCharging) {
                                            stringResource(
                                                R.string.st_Battery2_CurrentCharging,
                                                formattedCurrent,
                                            )
                                        } else {
                                            stringResource(
                                                R.string.st_Battery2_CurrentUsing,
                                                formattedCurrent,
                                            )
                                        }
                                        val displayText = if (voltageMv != null) {
                                            val watts = abs(currentNowUa.toLong()) /
                                                1_000_000.0 * (voltageMv / 1000.0)
                                            "$currentText · " +
                                                String.format(Locale.US, "%.1f W", watts)
                                        } else {
                                            currentText
                                        }
                                        Text(
                                            text = displayText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    if (snapshot.sandbox) {
                                        Text(
                                            text = stringResource(R.string.st_Battery2_SandboxCaption),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Status
                    item {
                        StaggeredEntrance(index = 1) {
                            ExpressiveCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = stringResource(R.string.st_Battery2_StatusTitle),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    BatteryInfoRow(
                                        icon = Icons.Rounded.ElectricBolt,
                                        label = stringResource(R.string.st_Battery2_StatusTitle),
                                        value = statusLabel,
                                    )
                                    BatteryInfoRow(
                                        icon = Icons.Rounded.HealthAndSafety,
                                        label = stringResource(R.string.st_BatteryInfoScreen_k1l2),
                                        value = healthLabel,
                                    )
                                    val temperatureC = snapshot.temperatureC
                                    if (temperatureC != null) {
                                        BatteryInfoRow(
                                            icon = Icons.Rounded.Thermostat,
                                            label = stringResource(R.string.st_BatteryInfoScreen_m3n4),
                                            value = formatTemperatureC(temperatureC),
                                        )
                                    }
                                    if (snapshot.isPlugged) {
                                        BatteryInfoRow(
                                            icon = Icons.Rounded.Usb,
                                            label = stringResource(R.string.st_BatteryInfoScreen_g3h4),
                                            value = powerSourceLabel,
                                        )
                                    }
                                    val technology = snapshot.technology
                                    if (!technology.isNullOrBlank()) {
                                        BatteryInfoRow(
                                            icon = Icons.Rounded.Memory,
                                            label = stringResource(R.string.st_BatteryInfoScreen_e1f2),
                                            value = technology,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // History
                    item {
                        StaggeredEntrance(index = 2) {
                            ExpressiveCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.st_Battery2_History),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ExpressiveFilterChip(
                                            selected = !show7Days,
                                            onClick = { show7Days = false },
                                            label = {
                                                Text(stringResource(R.string.st_Battery2_Range24h))
                                            },
                                        )
                                        ExpressiveFilterChip(
                                            selected = show7Days,
                                            onClick = { show7Days = true },
                                            label = {
                                                Text(stringResource(R.string.st_Battery2_Range7d))
                                            },
                                        )
                                    }
                                    if (historyLevels.size >= 2) {
                                        val lowestLevel = historyLevels.min()
                                        val highestLevel = historyLevels.max()
                                        val nowLevel = snapshot.level ?: historyLevels.last()
                                        BatteryHistoryChart(
                                            samples = historySamples,
                                            description = stringResource(
                                                R.string.st_Battery2_HistoryDescription,
                                                lowestLevel,
                                                highestLevel,
                                            ),
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.st_Battery2_HistoryRange,
                                                lowestLevel,
                                                nowLevel,
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    } else {
                                        Text(
                                            text = stringResource(R.string.st_Battery2_HistoryEmpty),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Usage stats
                    if (usageRows.isNotEmpty()) {
                        item {
                            StaggeredEntrance(index = 3) {
                                ExpressiveCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.large,
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = stringResource(R.string.st_Battery2_UsageTitle),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        usageRows.forEach { (icon, label, value) ->
                                            BatteryInfoRow(
                                                icon = icon,
                                                label = label,
                                                value = value,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Device specs (remote)
                    if (state.isRemoteLoading && remoteSpec == null) {
                        item {
                            StaggeredEntrance(index = 4) {
                                ExpressiveCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.large,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ToolzLoadingIndicator(modifier = Modifier.size(28.dp))
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = stringResource(R.string.st_Battery2_LoadingSpecs),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    } else if (remoteSpec != null && batteryCategory != null) {
                        item {
                            StaggeredEntrance(index = 4) {
                                ExpressiveCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.large,
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = remoteSpec.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (remoteSpec.isFromCache) {
                                                Text(
                                                    text = stringResource(
                                                        R.string.st_DeviceInfoScreen_k1l2,
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(12.dp))
                                        batteryCategory.items.forEach { detail ->
                                            Column(
                                                modifier = Modifier.padding(vertical = 6.dp),
                                            ) {
                                                Text(
                                                    text = detail.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = detail.value,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        }
                                        TextButton(onClick = onOpenDeviceInfo) {
                                            Text(stringResource(R.string.st_Battery2_OpenDeviceInfo))
                                        }
                                    }
                                }
                            }
                        }
                    } else if (state.remoteError != null && remoteSpec == null && !state.isSandboxed) {
                        item {
                            StaggeredEntrance(index = 4) {
                                ExpressiveCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.large,
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = state.remoteError
                                                ?: stringResource(R.string.st_Battery2_SpecsUnavailable),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        TextButton(
                                            onClick = {
                                                viewModel.loadRemoteSpecs(forceRefresh = true)
                                            },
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
