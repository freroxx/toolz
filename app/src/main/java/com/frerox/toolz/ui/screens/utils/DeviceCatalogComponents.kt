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

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.frerox.toolz.R
import com.frerox.toolz.data.device.DeviceSpecMapper
import com.frerox.toolz.data.device.DeviceSpecResponse
import com.frerox.toolz.data.device.IndexDeviceEntry
import com.frerox.toolz.data.device.SpecCategory
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ExpressiveSearchField
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzExpressiveIconButton
import com.frerox.toolz.ui.components.ToolzExpressiveTextButton
import kotlinx.coroutines.launch
import java.util.Locale

internal fun payloadDisplayName(payload: DeviceSpecResponse): String =
    payload.matchedDevice.trim().ifBlank {
        payload.searchName.trim().ifBlank { payload.searchQuery.trim() }
    }

internal fun payloadImageUrl(payload: DeviceSpecResponse): String =
    DeviceSpecMapper.sanitizeImageUrl(payload.image.ifBlank { payload.img })

/** The mapper emits the English literal "Not listed"; swap it for the localized string. */
@Composable
internal fun localizedValue(value: String): String {
    val notListed = stringResource(R.string.st_Device2_NotListed)
    return if (value == "Not listed") notListed else value
}

/**
 * Device render with the GSMArena referer the old screen used. The placeholder
 * box is painted underneath, so a failed or blank load still shows a phone tile.
 */
@Composable
internal fun DeviceImage(
    url: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.FillBounds,
    placeholderIconSize: androidx.compose.ui.unit.Dp = 28.dp,
) {
    val context = LocalContext.current
    val request = remember(url) {
        ImageRequest.Builder(context)
            .data(url)
            .httpHeaders(
                NetworkHeaders.Builder()
                    .set("Referer", "https://www.gsmarena.com/")
                    .set(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 " +
                            "(KHTML, like Gecko) Chrome/114.0.0.0 Mobile Safari/537.36",
                    )
                    .build(),
            )
            .crossfade(true)
            .build()
    }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.PhoneAndroid,
            contentDescription = null,
            modifier = Modifier.size(placeholderIconSize),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        )
        if (url.isNotBlank()) {
            AsyncImage(
                model = request,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
            )
        }
    }
}

internal fun iconForCategory(category: String): ImageVector {
    val key = category.lowercase(Locale.getDefault())
    return when {
        "network" in key -> Icons.Rounded.CellTower
        "display" in key -> Icons.Rounded.Smartphone
        "platform" in key -> Icons.Rounded.Memory
        "memory" in key -> Icons.Rounded.Storage
        "camera" in key -> Icons.Rounded.CameraAlt
        "battery" in key -> Icons.Rounded.BatteryChargingFull
        "comms" in key || "wlan" in key -> Icons.Rounded.Wifi
        else -> Icons.Rounded.TableRows
    }
}

internal fun iconForSpec(name: String): ImageVector {
    val key = name.lowercase(Locale.getDefault())
    return when {
        "display" in key || "size" in key -> Icons.Rounded.Smartphone
        "chipset" in key || "cpu" in key || "os" in key -> Icons.Rounded.Memory
        "memory" in key || "storage" in key -> Icons.Rounded.Storage
        "camera" in key -> Icons.Rounded.CameraAlt
        "battery" in key || "charging" in key -> Icons.Rounded.BatteryChargingFull
        else -> Icons.Rounded.PhoneAndroid
    }
}

// ---------------------------------------------------------------------------
// Catalog rows
// ---------------------------------------------------------------------------

@Composable
internal fun EnrichedRowCard(
    payload: DeviceSpecResponse,
    inCompare: Boolean,
    onClick: () -> Unit,
    onToggleCompare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = payloadDisplayName(payload)
    val facts = remember(payload) { DeviceSpecMapper.keyFacts(payload.specifications) }
    ExpressiveCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DeviceImage(
                url = payloadImageUrl(payload),
                modifier = Modifier
                    .size(72.dp)
                    .clip(MaterialTheme.shapes.medium),
                placeholderIconSize = 32.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                DeviceSpecMapper.brandOf(name)?.let { brand ->
                    Text(
                        text = brand,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                facts.take(3).forEach { fact ->
                    val label = when (fact.kind) {
                        DeviceSpecMapper.KeyFactKind.DISPLAY ->
                            stringResource(R.string.st_DeviceInfoScreen_e1f2)
                        DeviceSpecMapper.KeyFactKind.CHIPSET ->
                            stringResource(R.string.st_Device2_Chipset)
                        DeviceSpecMapper.KeyFactKind.BATTERY ->
                            stringResource(R.string.st_DeviceInfoScreen_g3h4)
                    }
                    Text(
                        text = "$label — ${fact.value}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            ToolzExpressiveIconButton(onClick = onToggleCompare) {
                Icon(
                    imageVector = if (inCompare) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircle,
                    contentDescription = stringResource(
                        if (inCompare) {
                            R.string.st_Device2_RemoveFromCompare
                        } else {
                            R.string.st_Device2_AddToCompare
                        },
                    ),
                )
            }
        }
    }
}

@Composable
internal fun IndexRowCard(
    entry: IndexDeviceEntry,
    enrichState: EnrichState,
    onClick: () -> Unit,
    onEnrichRequest: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(entry.devId) {
        if (enrichState == EnrichState.NOT_LOADED) {
            onEnrichRequest(entry.devId)
        }
    }
    val displayName = entry.name.ifBlank { entry.model }
    ExpressiveCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (entry.image.isNotBlank()) {
                DeviceImage(
                    url = DeviceSpecMapper.sanitizeImageUrl(entry.image),
                    modifier = Modifier
                        .size(72.dp)
                        .clip(MaterialTheme.shapes.medium),
                    placeholderIconSize = 32.dp,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when (enrichState) {
                        EnrichState.NOT_LOADED -> stringResource(R.string.st_Device2_SpecNotLoaded)
                        EnrichState.LOADING -> stringResource(R.string.st_Device2_LoadingSpec)
                        EnrichState.FAILED -> stringResource(R.string.st_Device2_SpecFailed)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun CatalogSkeletonRow(modifier: Modifier = Modifier) {
    val loadingLabel = stringResource(R.string.st_Device2_LoadingCatalog)
    ExpressiveCard(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = loadingLabel },
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.6f)
                        .height(14.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(12.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(12.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Detail view
// ---------------------------------------------------------------------------

@Composable
internal fun DetailView(
    payload: DeviceSpecResponse,
    modifier: Modifier = Modifier,
) {
    val uiModel = remember(payload) {
        DeviceSpecMapper.mapResponse(payload, payload.cached == true)
    }
    val name = payloadDisplayName(payload)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val hasChips = uiModel.categories.size > 2
    val sectionOffset = if (hasChips) 2 else 1

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "hero") {
            ExpressiveCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column {
                    DeviceImage(
                        url = payloadImageUrl(payload),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentScale = ContentScale.Fit,
                        placeholderIconSize = 56.dp,
                    )
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        DeviceSpecMapper.brandOf(name)?.let { brand ->
                            Text(
                                text = brand,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val facts = DeviceSpecMapper.keyFacts(payload.specifications)
                        facts.forEach { fact ->
                            val label = when (fact.kind) {
                                DeviceSpecMapper.KeyFactKind.DISPLAY ->
                                    stringResource(R.string.st_DeviceInfoScreen_e1f2)
                                DeviceSpecMapper.KeyFactKind.CHIPSET ->
                                    stringResource(R.string.st_Device2_Chipset)
                                DeviceSpecMapper.KeyFactKind.BATTERY ->
                                    stringResource(R.string.st_DeviceInfoScreen_g3h4)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(0.4f),
                                )
                                Text(
                                    text = fact.value,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(0.6f),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (hasChips) {
            item(key = "chips") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(uiModel.categories, key = { _, category -> category.name }) { index, category ->
                        ExpressiveFilterChip(
                            selected = false,
                            onClick = {
                                scope.launch {
                                    listState.animateScrollToItem(sectionOffset + index)
                                }
                            },
                            label = { Text(category.name) },
                        )
                    }
                }
            }
        }

        if (uiModel.categories.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.st_Device2_NoSpecsListed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        itemsIndexed(
            items = uiModel.categories,
            key = { _, category -> "section-" + category.name },
        ) { _, category ->
            SpecCategoryCard(category = category)
        }
    }
}

@Composable
private fun SpecCategoryCard(
    category: SpecCategory,
    modifier: Modifier = Modifier,
) {
    ExpressiveCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(modifier = Modifier.padding(bottom = 12.dp)) {
            Row(
                modifier = Modifier.padding(16.dp),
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
                        imageVector = iconForCategory(category.name),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                category.items.forEachIndexed { index, detail ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = detail.name,
                            modifier = Modifier.weight(0.4f),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = localizedValue(detail.value),
                            modifier = Modifier.weight(0.6f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (index != category.items.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Compare tray + view
// ---------------------------------------------------------------------------

@Composable
internal fun CompareTray(
    compare: List<DeviceSpecResponse>,
    onRemove: (DeviceSpecResponse) -> Unit,
    onClear: () -> Unit,
    onCompareClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                compare.forEach { payload ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DeviceImage(
                                url = payloadImageUrl(payload),
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(MaterialTheme.shapes.small),
                                placeholderIconSize = 16.dp,
                            )
                            Text(
                                text = payloadDisplayName(payload),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 110.dp),
                            )
                            ToolzExpressiveIconButton(
                                onClick = { onRemove(payload) },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.st_Device2_RemoveDevice),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = "${compare.size}/3",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ToolzExpressiveTextButton(onClick = onClear) {
                Text(stringResource(R.string.st_Device2_Clear))
            }
            ToolzExpressiveButton(
                onClick = onCompareClick,
                enabled = compare.size >= 2,
            ) {
                Text(stringResource(R.string.st_Device2_Compare))
            }
        }
    }
}

@Composable
internal fun CompareView(
    payloads: List<DeviceSpecResponse>,
    onClose: () -> Unit,
    onRemove: (DeviceSpecResponse) -> Unit,
    onClear: () -> Unit,
    onAdd: (DeviceSpecResponse) -> Unit,
    compareQuery: String,
    onCompareQueryChange: (String) -> Unit,
    compareResults: List<DeviceSpecResponse>,
    modifier: Modifier = Modifier,
) {
    var differencesOnly by remember { mutableStateOf(false) }
    val sections = remember(payloads) { DeviceSpecMapper.buildCompareRows(payloads) }
    val differCount = sections.sumOf { section -> section.rows.count { it.differs } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.st_Device2_CompareTitle),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            ToolzExpressiveIconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.st_Device2_Close),
                )
            }
        }
        Text(
            text = stringResource(R.string.st_Device2_SpecsDiffer, differCount),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExpressiveFilterChip(
                selected = !differencesOnly,
                onClick = { differencesOnly = false },
                label = { Text(stringResource(R.string.st_Device2_AllSpecs)) },
            )
            ExpressiveFilterChip(
                selected = differencesOnly,
                onClick = { differencesOnly = true },
                label = { Text(stringResource(R.string.st_Device2_DifferencesOnly)) },
            )
            Spacer(Modifier.weight(1f))
            ToolzExpressiveTextButton(onClick = onClear) {
                Text(stringResource(R.string.st_Device2_Clear))
            }
        }

        if (payloads.size < 3) {
            ExpressiveSearchField(
                query = compareQuery,
                onQueryChange = onCompareQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.st_Device2_AddDeviceSearch)) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                },
            )
            val includedIdentities = payloads.map { deviceIdentity(it) }.toSet()
            val visibleResults = compareResults
                .filter { deviceIdentity(it) !in includedIdentities }
                .take(5)
            if (visibleResults.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleResults.forEach { result ->
                        ExpressiveCard(
                            onClick = { onAdd(result) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                DeviceImage(
                                    url = payloadImageUrl(result),
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(MaterialTheme.shapes.medium),
                                    placeholderIconSize = 22.dp,
                                )
                                Text(
                                    text = payloadDisplayName(result),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (differencesOnly && differCount == 0) {
            Text(
                text = stringResource(R.string.st_Device2_NoDifferences),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
            ) {
                item(key = "table") {
                    Column(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        // Device headers
                        Row(modifier = Modifier.padding(vertical = 8.dp)) {
                            Box(modifier = Modifier.width(120.dp))
                            payloads.forEach { payload ->
                                val name = payloadDisplayName(payload)
                                Column(
                                    modifier = Modifier
                                        .widthIn(min = 150.dp)
                                        .padding(horizontal = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    DeviceImage(
                                        url = payloadImageUrl(payload),
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(MaterialTheme.shapes.medium),
                                        placeholderIconSize = 32.dp,
                                    )
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    DeviceSpecMapper.brandOf(name)?.let { brand ->
                                        Text(
                                            text = brand,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    ToolzExpressiveIconButton(
                                        onClick = { onRemove(payload) },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(
                                                R.string.st_Device2_RemoveDevice,
                                            ),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Sections + rows
                        sections.forEach { section ->
                            val visibleRows = if (differencesOnly) {
                                section.rows.filter { it.differs }
                            } else {
                                section.rows
                            }
                            if (visibleRows.isEmpty()) return@forEach
                            Text(
                                text = section.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                            )
                            visibleRows.forEach { row ->
                                Row(
                                    modifier = Modifier.padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(120.dp)
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = row.key,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    row.values.forEach { value ->
                                        Box(
                                            modifier = Modifier
                                                .widthIn(min = 150.dp)
                                                .background(
                                                    if (row.differs) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                            .copy(alpha = 0.35f)
                                                    } else {
                                                        Color.Transparent
                                                    },
                                                    MaterialTheme.shapes.small,
                                                )
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                        ) {
                                            Text(
                                                text = localizedValue(value),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
