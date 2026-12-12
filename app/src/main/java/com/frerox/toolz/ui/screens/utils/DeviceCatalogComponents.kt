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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ExpressiveSearchField
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzExpressiveTextButton
import com.frerox.toolz.ui.components.ToolzLoadingIndicator
import com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlinx.coroutines.delay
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
internal fun localizedNotListed(value: String): String =
    if (value == "Not listed") stringResource(R.string.st_Device2_NotListed) else value

/** Kept name from v1; delegates to [localizedNotListed]. */
@Composable
internal fun localizedValue(value: String): String = localizedNotListed(value)

@Composable
internal fun skeletonAlpha(): Float {
    val performanceMode = LocalPerformanceMode.current
    val inf = rememberInfiniteTransition(label = "skeleton")
    val alpha by inf.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    return if (performanceMode) 1f else alpha
}

/**
 * Device render with the GSMArena referer the old screen used. The placeholder
 * box is painted underneath, so a failed or blank load still shows a phone tile.
 * [placeholderIconSize] keeps the v1 call sites (Screen hero tiles) working.
 */
@Composable
internal fun DeviceImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    placeholderIconSize: Dp = 28.dp,
    onImageSettled: ((Boolean) -> Unit)? = null,
) {
    val context = LocalContext.current
    val safeUrl = url.orEmpty()
    val request = remember(safeUrl) {
        ImageRequest.Builder(context)
            .data(safeUrl)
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
        if (safeUrl.isNotBlank()) {
            AsyncImage(
                model = request,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
                onSuccess = { onImageSettled?.invoke(true) },
                onError = { onImageSettled?.invoke(false) },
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
internal fun HeroFactsStrip(facts: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        facts.forEach { (label, value) ->
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun EnrichedRowCard(
    payload: DeviceSpecResponse,
    inCompare: Boolean,
    compareFull: Boolean,
    onClick: () -> Unit,
    onToggleCompare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = payloadDisplayName(payload)
    val factsLine = remember(payload) {
        DeviceSpecMapper.keyFacts(payload.specifications)
            .take(3)
            .joinToString(" · ") { it.value }
            .takeIf { it.isNotBlank() }
    }
    val toggleDescription = stringResource(
        if (inCompare) R.string.st_Device2_RemoveFromCompare else R.string.st_Device2_AddToCompare,
    )
    ExpressiveCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        compactGlass = true,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DeviceImage(
                url = payloadImageUrl(payload),
                modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialTheme.shapes.medium),
                contentScale = ContentScale.Fit,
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                factsLine?.let { facts ->
                    Text(
                        text = facts,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .bouncyClick(
                        enabled = !compareFull || inCompare,
                        onClick = onToggleCompare,
                    )
                    .semantics {
                        contentDescription = toggleDescription
                        if (compareFull && !inCompare) disabled()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.size(36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (inCompare) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) {}
                    Icon(
                        imageVector = if (inCompare) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.AddCircle
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (inCompare) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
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
        compactGlass = true,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (entry.image.isNotBlank()) {
                DeviceImage(
                    url = DeviceSpecMapper.sanitizeImageUrl(entry.image),
                    modifier = Modifier
                        .size(64.dp)
                        .clip(MaterialTheme.shapes.medium),
                    contentScale = ContentScale.Fit,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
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
                val brand = DeviceSpecMapper.brandOf(displayName)
                if (brand != null) {
                    Text(
                        text = brand,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Spacer(Modifier.height(16.dp))
                }
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                when (enrichState) {
                    EnrichState.NOT_LOADED -> Text(
                        text = stringResource(R.string.st_Device2_SpecNotLoaded),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    EnrichState.LOADING -> Row(verticalAlignment = Alignment.CenterVertically) {
                        ToolzLoadingIndicator(modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.st_Device2_LoadingSpec),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    EnrichState.FAILED -> Text(
                        text = stringResource(R.string.st_Device2_SpecFailed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.size(48.dp))
        }
    }
}

@Composable
internal fun CatalogSkeletonRow(modifier: Modifier = Modifier) {
    val loadingLabel = stringResource(R.string.st_Device2_LoadingCatalog)
    val alpha = skeletonAlpha()
    val skeletonColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = alpha)
    ExpressiveCard(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = loadingLabel },
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(skeletonColor),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .height(14.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(skeletonColor),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.6f)
                        .height(12.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(skeletonColor),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(12.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(skeletonColor),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Detail view
// ---------------------------------------------------------------------------

private val DetailSectionPriority = listOf(
    "Display", "Platform", "Memory", "Camera", "Battery", "Body", "Network",
    "Comms", "Sound", "Features", "Launch", "Misc",
)

@Composable
internal fun DetailView(
    payload: DeviceSpecResponse,
    highlightedSection: String?,
    onHighlightSection: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val performanceMode = LocalPerformanceMode.current
    val uiModel = remember(payload) { DeviceSpecMapper.mapResponse(payload, false) }
    val categories = remember(uiModel) {
        uiModel.categories.sortedBy { category ->
            val index = DetailSectionPriority.indexOfFirst { priority ->
                category.name.contains(priority, ignoreCase = true)
            }
            if (index < 0) 99 else index
        }
    }
    val listState = rememberLazyListState()
    val chipsState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val currentSection by remember(categories, listState) {
        derivedStateOf {
            if (categories.isEmpty()) {
                0
            } else {
                (listState.firstVisibleItemIndex - 1).coerceIn(0, categories.lastIndex)
            }
        }
    }

    LaunchedEffect(currentSection) {
        if (categories.isNotEmpty()) {
            chipsState.animateScrollToItem(currentSection)
        }
    }
    LaunchedEffect(highlightedSection) {
        if (highlightedSection != null) {
            delay(900)
            onHighlightSection(null)
        }
    }

    val name = payloadDisplayName(payload)
    val heroFacts = remember(uiModel) {
        val quickByName = uiModel.quickSpecs.associateBy { it.name }
        listOfNotNull(
            quickByName["Display"]?.let { it.name to it.value },
            quickByName["Chipset"]?.let { it.name to it.value },
            quickByName["Battery"]?.let { it.name to it.value },
        )
    }

    val heroUrl = payloadImageUrl(payload)
    var heroSettled by remember(heroUrl) { mutableStateOf(false) }
    var heroLoaded by remember(heroUrl) { mutableStateOf(false) }
    val heroHeight by animateDpAsState(
        targetValue = if (heroUrl.isBlank() || (heroSettled && !heroLoaded)) 120.dp else 220.dp,
        animationSpec = if (performanceMode) {
            tween(90)
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
        },
        label = "detailHeroHeight",
    )

    Column(modifier = modifier.fillMaxSize()) {
        if (categories.size > 2) {
            LazyRow(
                state = chipsState,
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .then(
                        if (performanceMode) {
                            Modifier
                        } else {
                            Modifier.horizontalFadingEdges(chipsState, 14.dp, 14.dp)
                        },
                    ),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = categories,
                    key = { _, category -> category.name },
                ) { index, category ->
                    ExpressiveFilterChip(
                        selected = index == currentSection,
                        onClick = {
                            onHighlightSection(category.name)
                            scope.launch { listState.animateScrollToItem(1 + index) }
                        },
                        label = { Text(category.name) },
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "hero") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(heroHeight)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                        ) {
                            DeviceImage(
                                url = heroUrl,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                contentScale = ContentScale.Fit,
                                placeholderIconSize = 56.dp,
                                onImageSettled = { success ->
                                    heroLoaded = success
                                    heroSettled = true
                                },
                            )
                        }
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DeviceSpecMapper.brandOf(name)
                                ?.takeIf { it.isNotBlank() }
                                ?.let { brand ->
                                    Text(
                                        text = brand,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            Text(
                                text = name,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (heroFacts.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                HeroFactsStrip(heroFacts)
                            }
                        }
                    }
                }
            }

            if (categories.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.st_Device2_NoSpecsListed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 48.dp),
                    )
                }
            }

            itemsIndexed(
                items = categories,
                key = { _, category -> "section-" + category.name },
            ) { _, category ->
                val animatedBg by animateColorAsState(
                    targetValue = if (highlightedSection == category.name) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    animationSpec = if (performanceMode) {
                        tween(90)
                    } else {
                        spring(
                            dampingRatio = 0.8f,
                            stiffness = Spring.StiffnessMediumLow,
                        )
                    },
                    label = "detailSectionBg",
                )
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = animatedBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(8.dp))
                        category.items.forEachIndexed { rowIndex, row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                            ) {
                                Text(
                                    text = row.name,
                                    modifier = Modifier.weight(0.42f),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = localizedNotListed(row.value),
                                    modifier = Modifier.weight(0.58f),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (rowIndex != category.items.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailFooterPill(
    inCompare: Boolean,
    compareFull: Boolean,
    showGsmarena: Boolean,
    onToggleCompare: () -> Unit,
    onOpenGsmarena: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .navigationBarsPadding()
            .liquidGlassEffect(shape = CircleShape, refractionFactor = 0.7f)
            .fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ToolzExpressiveButton(
                onClick = onToggleCompare,
                enabled = inCompare || !compareFull,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = stringResource(
                        when {
                            inCompare -> R.string.st_Device2_RemoveFromCompareShort
                            compareFull -> R.string.st_Device2_CompareFullCount
                            else -> R.string.st_Device2_AddToCompareShort
                        },
                    ),
                )
            }
            if (showGsmarena) {
                ToolzOutlinedExpressiveButton(onClick = onOpenGsmarena) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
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

// ---------------------------------------------------------------------------
// Compare tray + view
// ---------------------------------------------------------------------------

@Composable
internal fun CompareTray(
    visible: Boolean,
    compare: List<DeviceSpecResponse>,
    onRemove: (DeviceSpecResponse) -> Unit,
    onClear: () -> Unit,
    onCompare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val performanceMode = LocalPerformanceMode.current
    val removeDescription = stringResource(R.string.st_Device2_RemoveFromCompare)
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (performanceMode) {
            fadeIn(tween(90))
        } else {
            slideInVertically(
                animationSpec = spring(
                    dampingRatio = 0.8f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                initialOffsetY = { it / 2 },
            ) + fadeIn(
                spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
            )
        },
        exit = if (performanceMode) {
            fadeOut(tween(90))
        } else {
            slideOutVertically(
                animationSpec = spring(
                    dampingRatio = 0.8f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                targetOffsetY = { it / 2 },
            ) + fadeOut(
                spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
            )
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val trayShape = RoundedCornerShape(28.dp)
            Surface(
                shape = trayShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassEffect(shape = trayShape, refractionFactor = 0.7f),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val chipsScroll = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .horizontalScroll(chipsScroll)
                            .then(
                                if (performanceMode) {
                                    Modifier
                                } else {
                                    Modifier.horizontalFadingEdges(chipsScroll, 12.dp, 12.dp)
                                },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        compare.forEach { payload ->
                            val payloadName = payloadDisplayName(payload)
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 4.dp, end = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    DeviceImage(
                                        url = payloadImageUrl(payload),
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Fit,
                                        placeholderIconSize = 16.dp,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = payloadName,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 72.dp),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .bouncyClick { onRemove(payload) }
                                            .semantics { contentDescription = removeDescription },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${compare.size}/3",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.weight(1f))
                        ToolzExpressiveTextButton(onClick = onClear) {
                            Text(stringResource(R.string.st_Device2_Clear))
                        }
                        ToolzExpressiveButton(
                            onClick = onCompare,
                            enabled = compare.size >= 2,
                        ) {
                            Text(
                                stringResource(
                                    if (compare.size >= 2) {
                                        R.string.st_Device2_Compare
                                    } else {
                                        R.string.st_Device2_AddOneMoreCompare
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
internal fun CompareView(
    payloads: List<DeviceSpecResponse>,
    differencesOnly: Boolean,
    onDifferencesOnlyChange: (Boolean) -> Unit,
    compareQuery: String,
    onCompareQueryChange: (String) -> Unit,
    compareResults: List<DeviceSpecResponse>,
    isCompareSearching: Boolean,
    searchExpanded: Boolean,
    onSearchExpandedChange: (Boolean) -> Unit,
    onAdd: (DeviceSpecResponse) -> Unit,
    onRemove: (DeviceSpecResponse) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val performanceMode = LocalPerformanceMode.current
    val sections = remember(payloads) { DeviceSpecMapper.buildCompareRows(payloads) }
    val differCount = sections.sumOf { section -> section.rows.count { it.differs } }
    val visibleSections = remember(sections, differencesOnly) {
        if (differencesOnly) {
            sections
                .map { section -> section.copy(rows = section.rows.filter { it.differs }) }
                .filter { it.rows.isNotEmpty() }
        } else {
            sections.filter { it.rows.isNotEmpty() }
        }
    }
    val includedIdentities = remember(payloads) {
        payloads.map { deviceIdentity(it) }.toSet()
    }
    val visibleResults = remember(compareResults, includedIdentities) {
        compareResults
            .filter { deviceIdentity(it) !in includedIdentities }
            .take(5)
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.st_Device2_SpecsDiffer, differCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
                ToolzExpressiveTextButton(onClick = onClear) {
                    Text(stringResource(R.string.st_Device2_Clear))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpressiveFilterChip(
                    selected = !differencesOnly,
                    onClick = { onDifferencesOnlyChange(false) },
                    label = { Text(stringResource(R.string.st_Device2_AllSpecs)) },
                )
                ExpressiveFilterChip(
                    selected = differencesOnly,
                    onClick = { onDifferencesOnlyChange(true) },
                    label = { Text(stringResource(R.string.st_Device2_DifferencesOnly)) },
                )
            }

            if (payloads.size < 3) {
                if (!searchExpanded) {
                    ToolzExpressiveTextButton(onClick = { onSearchExpandedChange(true) }) {
                        Icon(
                            imageVector = Icons.Rounded.AddCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.st_Device2_AddDevice))
                    }
                } else {
                    AnimatedVisibility(
                        visible = searchExpanded,
                        enter = if (performanceMode) {
                            fadeIn(tween(90))
                        } else {
                            expandVertically(
                                spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                            ) + fadeIn(
                                spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                            )
                        },
                        exit = if (performanceMode) {
                            fadeOut(tween(90))
                        } else {
                            shrinkVertically(
                                spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                            ) + fadeOut(
                                spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                            )
                        },
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressiveSearchField(
                                query = compareQuery,
                                onQueryChange = onCompareQueryChange,
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = {
                                    Text(stringResource(R.string.st_Device2_AddDeviceSearch))
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Search, contentDescription = null)
                                },
                                trailingIcon = {
                                    if (compareQuery.isNotEmpty()) {
                                        IconButton(onClick = { onCompareQueryChange("") }) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = stringResource(
                                                    R.string.st_Device2_ClearSearch,
                                                ),
                                            )
                                        }
                                    }
                                },
                            )
                            Box(
                                modifier = Modifier
                                    .heightIn(max = 280.dp)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    isCompareSearching -> ToolzLoadingIndicator(
                                        modifier = Modifier.size(24.dp),
                                    )

                                    compareQuery.isBlank() -> Spacer(Modifier.size(1.dp))

                                    visibleResults.isEmpty() -> Text(
                                        text = stringResource(R.string.st_Device2_NoResults),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(8.dp),
                                    )

                                    else -> LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(
                                            items = visibleResults,
                                            key = { it.sourceUrl + it.matchedDevice },
                                        ) { result ->
                                            val resultName = payloadDisplayName(result)
                                            val subtitle = remember(result) {
                                                listOfNotNull(
                                                    DeviceSpecMapper.brandOf(resultName),
                                                    DeviceSpecMapper.keyFacts(result.specifications)
                                                        .firstOrNull()?.value,
                                                ).joinToString(" · ")
                                            }
                                            Surface(
                                                shape = MaterialTheme.shapes.medium,
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        onAdd(result)
                                                        onSearchExpandedChange(false)
                                                    },
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                ) {
                                                    DeviceImage(
                                                        url = payloadImageUrl(result),
                                                        modifier = Modifier
                                                            .size(44.dp)
                                                            .clip(MaterialTheme.shapes.medium),
                                                        contentScale = ContentScale.Fit,
                                                        placeholderIconSize = 22.dp,
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = resultName,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            text = subtitle,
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
                        }
                    }
                }
            }
        }

        when {
            payloads.size < 2 -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.size(72.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AddCircle,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.st_Device2_AddDeviceToCompare),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            differencesOnly && differCount == 0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.size(72.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.st_Device2_NoDifferences),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            else -> {
                val density = LocalDensity.current
                val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
                val valuesViewportWidthDp = (screenWidthDp - 112.dp).coerceAtLeast(0.dp)
                val maxOffsetPx = with(density) {
                    (144.dp * payloads.size - valuesViewportWidthDp).coerceAtLeast(0.dp).toPx()
                }
                var hOffsetPx by remember(payloads.size) { mutableFloatStateOf(0f) }
                val clampedOffsetPx = hOffsetPx.coerceIn(0f, maxOffsetPx)
                val hDrag = Modifier.pointerInput(maxOffsetPx) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        hOffsetPx = (hOffsetPx - dragAmount).coerceIn(0f, maxOffsetPx)
                        change.consume()
                    }
                }
                val compareListState = rememberLazyListState()
                val removeDeviceDescription = stringResource(R.string.st_Device2_RemoveDevice)

                Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(modifier = Modifier.width(112.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clipToBounds()
                                .then(hDrag),
                        ) {
                        Row(
                            modifier = Modifier.graphicsLayer { translationX = -clampedOffsetPx },
                        ) {
                            payloads.forEach { payload ->
                                val payloadName = payloadDisplayName(payload)
                                Column(
                                    modifier = Modifier
                                        .width(144.dp)
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    DeviceImage(
                                        url = payloadImageUrl(payload),
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(MaterialTheme.shapes.medium),
                                        contentScale = ContentScale.Fit,
                                        placeholderIconSize = 24.dp,
                                    )
                                    Text(
                                        text = payloadName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = DeviceSpecMapper.brandOf(payloadName) ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .bouncyClick { onRemove(payload) }
                                            .semantics {
                                                contentDescription = removeDeviceDescription
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    )

                    LazyColumn(
                        state = compareListState,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 32.dp),
                    ) {
                        visibleSections.forEach { section ->
                            item(key = "sec:" + section.name) {
                                Text(
                                    text = section.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(
                                        start = 16.dp,
                                        top = 20.dp,
                                        bottom = 8.dp,
                                    ),
                                )
                            }
                            items(
                                items = section.rows,
                                key = { row -> section.name + ":" + row.key },
                            ) { row ->
                                Column(modifier = Modifier.animateItem()) {
                                    Row(verticalAlignment = Alignment.Top) {
                                        Text(
                                            text = row.key,
                                            modifier = Modifier
                                                .width(112.dp)
                                                .padding(8.dp),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clipToBounds()
                                                .then(hDrag),
                                        ) {
                                        Row(
                                            modifier = Modifier.graphicsLayer {
                                                translationX = -clampedOffsetPx
                                            },
                                        ) {
                                            row.values.forEach { value ->
                                                Box(
                                                    modifier = Modifier
                                                        .width(144.dp)
                                                        .background(
                                                            if (row.differs) {
                                                                MaterialTheme.colorScheme.primaryContainer
                                                                    .copy(alpha = 0.45f)
                                                            } else {
                                                                Color.Transparent
                                                            },
                                                            MaterialTheme.shapes.small,
                                                        )
                                                        .padding(8.dp),
                                                ) {
                                                    Text(
                                                        text = localizedNotListed(value),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = if (row.differs) {
                                                            FontWeight.SemiBold
                                                        } else {
                                                            FontWeight.Normal
                                                        },
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 4,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                        }
                                    }
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                        modifier = Modifier.padding(start = 16.dp),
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
