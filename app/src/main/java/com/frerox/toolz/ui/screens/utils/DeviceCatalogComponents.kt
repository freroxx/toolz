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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveSurface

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
    shape: Shape = RoundedCornerShape(16.dp),
    wellColor: Color = Color.White,
    showBorder: Boolean = true,
    onImageSettled: ((Boolean) -> Unit)? = null,
    crossfadeMs: Int = 120,
) {
    val context = LocalContext.current
    val performanceMode = LocalPerformanceMode.current
    val safeUrl = url.orEmpty()
    val request = remember(safeUrl, performanceMode, crossfadeMs) {
        val builder = ImageRequest.Builder(context)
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
        if (performanceMode) {
            builder.crossfade(false)
        } else {
            builder.crossfade(crossfadeMs)
        }
        builder.build()
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(wellColor)
            .then(
                if (showBorder) {
                    Modifier.border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        shape,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.PhoneAndroid,
            contentDescription = null,
            modifier = Modifier.size(placeholderIconSize),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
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
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        facts.forEach { (label, value) ->
            ExpressiveSurface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = iconForSpec(label),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = label.uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
    onLongClick: (() -> Unit)? = null,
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
        onLongClick = onLongClick,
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
                modifier = Modifier.size(64.dp),
                contentScale = ContentScale.Fit,
                crossfadeMs = 80,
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
                    ExpressiveSurface(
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
    onLongClick: (() -> Unit)? = null,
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
        onLongClick = onLongClick,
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
                url = DeviceSpecMapper.sanitizeImageUrl(entry.image),
                modifier = Modifier.size(64.dp),
                contentScale = ContentScale.Fit,
                crossfadeMs = 80,
            )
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
internal fun CatalogSkeletonRow(modifier: Modifier = Modifier, alpha: Float = 1f) {
    val loadingLabel = stringResource(R.string.st_Device2_LoadingCatalog)
    val skeletonColor = MaterialTheme.colorScheme.surfaceContainerHighest
    ExpressiveCard(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha }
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
    onLongPressHero: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val performanceMode = LocalPerformanceMode.current
    val fontScale = LocalDensity.current.fontScale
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
    var entered by remember(payload) { mutableStateOf(performanceMode) }
    LaunchedEffect(payload, performanceMode) {
        if (!performanceMode) {
            delay(20)
            entered = true
        }
    }

    LaunchedEffect(currentSection) {
        if (categories.isNotEmpty()) {
            chipsState.animateScrollToItem(currentSection)
        }
    }
    LaunchedEffect(highlightedSection) {
        if (highlightedSection != null) {
            delay(1600)
            onHighlightSection(null)
        }
    }

    val name = payloadDisplayName(payload)
    val heroFacts = remember(payload) {
        DeviceSpecMapper.keyFacts(payload.specifications).map { fact ->
            val label = when (fact.kind) {
                DeviceSpecMapper.KeyFactKind.DISPLAY -> "Display"
                DeviceSpecMapper.KeyFactKind.CHIPSET -> "Chipset"
                DeviceSpecMapper.KeyFactKind.BATTERY -> "Battery"
            }
            label to fact.value
        }
    }

    val heroUrl = payloadImageUrl(payload)
    val heroHeight = remember(heroUrl) { if (heroUrl.isBlank()) 128.dp else 216.dp }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLarge = maxWidth >= 600.dp
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = if (isLarge) Alignment.CenterHorizontally else Alignment.Start,
        ) {
        if (categories.size > 2) {
            LazyRow(
                state = chipsState,
                modifier = Modifier
                    .padding(top = 6.dp, bottom = 10.dp)
                    .then(if (isLarge) Modifier.widthIn(max = 840.dp).fillMaxWidth() else Modifier)
                    .then(
                        if (performanceMode) {
                            Modifier
                        } else {
                            Modifier.horizontalFadingEdges(chipsState, 16.dp, 16.dp)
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
                            scope.launch {
                                if (performanceMode) {
                                    listState.scrollToItem(1 + index)
                                } else {
                                    listState.animateScrollToItem(1 + index)
                                }
                            }
                        },
                        label = { Text(category.name, maxLines = 1) },
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .then(if (isLarge) Modifier.widthIn(max = 840.dp).fillMaxWidth() else Modifier)
                .then(
                    if (performanceMode) {
                        Modifier
                    } else {
                        Modifier.fadingEdges(listState, top = 16.dp, bottom = 36.dp)
                    },
                ),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = if (fontScale > 1.15f) 168.dp else 118.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "hero") {
                AnimatedVisibility(
                    visible = entered,
                    enter = if (performanceMode) {
                        fadeIn(tween(90))
                    } else {
                        fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                            slideInVertically(
                                initialOffsetY = { it / 14 },
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                            ) +
                            scaleIn(
                                initialScale = 0.96f,
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                            )
                    },
                ) {
                    ExpressiveCard(
                        onClick = {},
                        onLongClick = onLongPressHero,
                        shape = RoundedCornerShape(28.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        compactGlass = true,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (isLarge) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(0.42f)
                                        .height(heroHeight)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color.White)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                            RoundedCornerShape(20.dp),
                                        )
                                        .padding(14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    DeviceImage(
                                        url = heroUrl,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Fit,
                                        placeholderIconSize = 52.dp,
                                        shape = RoundedCornerShape(14.dp),
                                        wellColor = Color.Transparent,
                                        showBorder = false,
                                        crossfadeMs = 200,
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DeviceSpecMapper.brandOf(name)
                                        ?.takeIf { it.isNotBlank() }
                                        ?.let { brand ->
                                            Text(
                                                text = brand,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (heroFacts.isNotEmpty()) {
                                        Spacer(Modifier.height(4.dp))
                                        HeroFactsStrip(heroFacts)
                                    }
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(heroHeight)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Color.White)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                            RoundedCornerShape(22.dp),
                                        )
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    DeviceImage(
                                        url = heroUrl,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Fit,
                                        placeholderIconSize = 52.dp,
                                        shape = RoundedCornerShape(14.dp),
                                        wellColor = Color.Transparent,
                                        showBorder = false,
                                        crossfadeMs = 200,
                                    )
                                }
                                Column(
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    DeviceSpecMapper.brandOf(name)
                                        ?.takeIf { it.isNotBlank() }
                                        ?.let { brand ->
                                            Text(
                                                text = brand,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (heroFacts.isNotEmpty()) {
                                        Spacer(Modifier.height(6.dp))
                                        HeroFactsStrip(heroFacts)
                                    }
                                }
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
            ) { index, category ->
                val isHighlighted = highlightedSection == category.name
                val animatedBg by animateColorAsState(
                    targetValue = if (isHighlighted) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    animationSpec = if (performanceMode) {
                        tween(90)
                    } else {
                        tween(220, easing = FastOutSlowInEasing)
                    },
                    label = "detailSectionBg",
                )
                val borderColor by animateColorAsState(
                    targetValue = if (isHighlighted) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(220),
                    label = "detailSectionBorder",
                )
                AnimatedVisibility(
                    visible = entered,
                    enter = if (performanceMode) {
                        fadeIn(tween(90))
                    } else {
                        fadeIn(
                            tween(
                                durationMillis = 220,
                                delayMillis = (index.coerceAtMost(5) * 35),
                                easing = FastOutSlowInEasing,
                            ),
                        ) + slideInVertically(
                            initialOffsetY = { it / 16 },
                            animationSpec = tween(
                                durationMillis = 260,
                                delayMillis = (index.coerceAtMost(5) * 35),
                                easing = FastOutSlowInEasing,
                            ),
                        )
                    },
                ) {
                    ExpressiveSurface(
                        shape = RoundedCornerShape(24.dp),
                        color = animatedBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, borderColor, RoundedCornerShape(24.dp)),
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ExpressiveSurface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = iconForCategory(category.name),
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                }
                                Text(
                                    text = category.name,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            category.items.forEachIndexed { rowIndex, row ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = row.name,
                                        modifier = Modifier.weight(0.38f),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = localizedNotListed(row.value),
                                        modifier = Modifier.weight(0.62f),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                if (rowIndex != category.items.lastIndex) {
                                    ExpressiveDivider(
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
    val performanceMode = LocalPerformanceMode.current
    val fontScale = LocalDensity.current.fontScale
    val pillShape = if (fontScale > 1.15f) MaterialTheme.shapes.extraLarge else CircleShape
    var shown by remember { mutableStateOf(performanceMode) }
    LaunchedEffect(performanceMode) {
        if (!performanceMode) {
            delay(60)
            shown = true
        }
    }
    AnimatedVisibility(
        visible = shown,
        modifier = modifier,
        enter = if (performanceMode) {
            fadeIn(tween(90))
        } else {
            slideInVertically(
                initialOffsetY = { it / 2 },
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
            ) + fadeIn(tween(180))
        },
    ) {
        ExpressiveSurface(
            shape = pillShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .navigationBarsPadding()
                .liquidGlassEffect(shape = pillShape, refractionFactor = 0.7f)
                .fillMaxWidth(),
        ) {
            if (fontScale > 1.15f) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ToolzExpressiveButton(
                        onClick = onToggleCompare,
                        enabled = inCompare || !compareFull,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(
                                when {
                                    inCompare -> R.string.st_Device2_RemoveFromCompareShort
                                    compareFull -> R.string.st_Device2_CompareFullCount
                                    else -> R.string.st_Device2_AddToCompareShort
                                },
                            ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    if (showGsmarena) {
                        ToolzOutlinedExpressiveButton(
                            onClick = onOpenGsmarena,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.st_Device2_ViewOnGsmarena),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ToolzExpressiveButton(
                        onClick = onToggleCompare,
                        enabled = inCompare || !compareFull,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(
                                when {
                                    inCompare -> R.string.st_Device2_AddedShort
                                    compareFull -> R.string.st_Device2_CompareFullShort
                                    else -> R.string.st_Device2_Compare
                                },
                            ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    if (showGsmarena) {
                        ToolzOutlinedExpressiveButton(
                            onClick = onOpenGsmarena,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.st_Device2_GsmarenaShort),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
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
    visible: Boolean,
    compare: List<DeviceSpecResponse>,
    onRemove: (DeviceSpecResponse) -> Unit,
    onClear: () -> Unit,
    onCompare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val performanceMode = LocalPerformanceMode.current
    val chipsScroll = rememberScrollState()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (performanceMode) {
            fadeIn(tween(90))
        } else {
            slideInVertically(
                animationSpec = spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium),
                initialOffsetY = { it / 3 },
            ) + fadeIn(spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium))
        },
        exit = if (performanceMode) {
            fadeOut(tween(90))
        } else {
            slideOutVertically(
                animationSpec = spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium),
                targetOffsetY = { it / 3 },
            ) + fadeOut(spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium))
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val trayShape = RoundedCornerShape(28.dp)
            ExpressiveSurface(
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .then(
                                if (performanceMode) {
                                    Modifier
                                } else {
                                    Modifier.horizontalFadingEdges(chipsScroll, left = 16.dp, right = 16.dp)
                                },
                            )
                            .horizontalScroll(chipsScroll),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        compare.forEach { payload ->
                            val payloadName = payloadDisplayName(payload)
                            val payloadIdentity = deviceIdentity(payload)
                            var chipVisible by remember(payloadIdentity) { mutableStateOf(false) }
                            LaunchedEffect(payloadIdentity) { chipVisible = true }
                            AnimatedVisibility(
                                visible = chipVisible,
                                enter = if (performanceMode) {
                                    fadeIn(tween(90))
                                } else {
                                    fadeIn(tween(150, easing = FastOutSlowInEasing)) +
                                        scaleIn(
                                            initialScale = 0.9f,
                                            animationSpec = spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium),
                                        )
                                },
                                exit = if (performanceMode) {
                                    fadeOut(tween(90))
                                } else {
                                    fadeOut(tween(120)) + shrinkHorizontally(tween(120))
                                },
                            ) {
                            ExpressiveSurface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 4.dp, end = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    DeviceImage(
                                        url = payloadImageUrl(payload),
                                        modifier = Modifier.size(32.dp),
                                        contentScale = ContentScale.Fit,
                                        placeholderIconSize = 16.dp,
                                        shape = RoundedCornerShape(10.dp),
                                        crossfadeMs = 80,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = payloadName,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 80.dp),
                                    )
                                    val removeDescription = stringResource(
                                        R.string.st_Device2_RemoveFromCompareNamed,
                                        payloadName,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .bouncyClick { onRemove(payload) }
                                            .semantics {
                                                contentDescription = removeDescription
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val compareCountDescription = stringResource(
                            R.string.st_Device2_CompareCountA11y,
                            compare.size,
                        )
                        Text(
                            text = "${compare.size}/3",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.semantics(mergeDescendants = true) {
                                contentDescription = compareCountDescription
                            },
                        )
                        Spacer(Modifier.weight(1f))
                        ToolzExpressiveTextButton(
                            onClick = onClear,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.st_Device2_Clear))
                        }
                        ToolzExpressiveButton(
                            onClick = onCompare,
                            enabled = compare.size >= 2,
                            modifier = Modifier.heightIn(min = 48.dp),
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
@OptIn(ExperimentalFoundationApi::class)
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
    val haptic = rememberToolzHapticFeedback()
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

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExtraWide = maxWidth > 960.dp
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = if (isExtraWide) Alignment.TopCenter else Alignment.TopStart,
        ) {
            Column(
                modifier = if (isExtraWide) {
                    Modifier.fillMaxHeight().widthIn(max = 960.dp).fillMaxWidth()
                } else {
                    Modifier.fillMaxSize()
                },
            ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = differCount,
                    transitionSpec = {
                        fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                    },
                    label = "differCount",
                ) { count ->
                    Text(
                        text = stringResource(R.string.st_Device2_SpecsDiffer, count),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                        },
                    )
                }
            }
            if (payloads.isNotEmpty()) {
                ToolzExpressiveTextButton(onClick = onClear) {
                    Text(stringResource(R.string.st_Device2_Clear))
                }
            }
        }

        Row(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExpressiveFilterChip(
                selected = !differencesOnly,
                onClick = { onDifferencesOnlyChange(false) },
                label = { Text(stringResource(R.string.st_Device2_AllSpecs)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            ExpressiveFilterChip(
                selected = differencesOnly,
                onClick = { onDifferencesOnlyChange(true) },
                label = { Text(stringResource(R.string.st_Device2_DifferencesOnly)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }

        if (payloads.size < 3) {
            val addDeviceDescription = stringResource(
                if (payloads.size == 2) {
                    R.string.st_Device2_AddDeviceOneSlot
                } else {
                    R.string.st_Device2_AddDevice
                },
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp),
            ) {
                AnimatedContent(
                    targetState = searchExpanded,
                    transitionSpec = {
                        if (performanceMode) {
                            (fadeIn(tween(90)) togetherWith fadeOut(tween(90)))
                                .using(SizeTransform(clip = false))
                        } else {
                            ((fadeIn(tween(180, easing = FastOutSlowInEasing)) + expandVertically(
                                tween(180, easing = FastOutSlowInEasing),
                            )) togetherWith (fadeOut(tween(150, easing = FastOutSlowInEasing)) + shrinkVertically(
                                tween(150, easing = FastOutSlowInEasing),
                            ))).using(SizeTransform(clip = false))
                        }
                    },
                    label = "compareAddDevice",
                ) { expanded ->
                    if (!expanded) {
                    ToolzExpressiveTextButton(
                        onClick = { onSearchExpandedChange(true) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = addDeviceDescription },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.st_Device2_AddDevice))
                    }
                    } else {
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
                                    ExpressiveIconButton(onClick = {
                                        haptic.tick()
                                        onCompareQueryChange("")
                                    }) {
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
                                .heightIn(min = 48.dp, max = 240.dp)
                                .fillMaxWidth(),
                        ) {
                            when {
                                isCompareSearching -> Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ToolzLoadingIndicator(
                                        modifier = Modifier.size(24.dp),
                                    )
                                }

                                compareQuery.isBlank() -> Spacer(Modifier.height(48.dp))

                                visibleResults.isEmpty() -> Text(
                                    text = stringResource(R.string.st_Device2_NoResults),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(8.dp),
                                )

                                else -> LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 240.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(
                                        items = visibleResults,
                                        key = { deviceIdentity(it) },
                                    ) { result ->
                                        val resultName = payloadDisplayName(result)
                                        val subtitle = remember(result) {
                                            listOfNotNull(
                                                DeviceSpecMapper.brandOf(resultName),
                                                DeviceSpecMapper.keyFacts(result.specifications)
                                                    .firstOrNull()?.value,
                                            ).joinToString(" · ")
                                        }
                                        ExpressiveCard(
                                            onClick = {
                                                onAdd(result)
                                                onSearchExpandedChange(false)
                                            },
                                            modifier = Modifier
                                                .animateItem(
                                                    fadeInSpec = null,
                                                    fadeOutSpec = if (performanceMode) null else tween(90, easing = FastOutSlowInEasing),
                                                    placementSpec = if (performanceMode) {
                                                        null
                                                    } else {
                                                        spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium)
                                                    },
                                                )
                                                .fillMaxWidth(),
                                            shape = MaterialTheme.shapes.medium,
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            compactGlass = true,
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                DeviceImage(
                                                    url = payloadImageUrl(result),
                                                    modifier = Modifier.size(44.dp),
                                                    contentScale = ContentScale.Fit,
                                                    placeholderIconSize = 22.dp,
                                                    shape = RoundedCornerShape(12.dp),
                                                    crossfadeMs = 80,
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

        ExpressiveSurface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 0.dp,
            modifier = Modifier
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                payloads.size < 2 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .heightIn(min = 240.dp)
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        ExpressiveSurface(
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
                            .fillMaxSize()
                            .heightIn(min = 240.dp)
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        ExpressiveSurface(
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
                        Spacer(Modifier.height(16.dp))
                        ToolzExpressiveButton(
                            onClick = { onDifferencesOnlyChange(false) },
                        ) {
                            Text(stringResource(R.string.st_Device2_AllSpecs))
                        }
                    }
                }

                else -> {
                    val density = LocalDensity.current
                    val screenWidthDp = LocalConfiguration.current.screenWidthDp
                    val hOffsetPx = remember(payloads.size) { mutableFloatStateOf(0f) }
                    val maxOffsetPx = remember(payloads.size, screenWidthDp) {
                        derivedStateOf {
                            val viewportWidthDp = (screenWidthDp - 144).coerceAtLeast(0).toFloat()
                            val totalWidthDp = payloads.size * 156f
                            (totalWidthDp - viewportWidthDp).coerceAtLeast(0f) * density.density
                        }
                    }
                    val canScrollLeft by remember(hOffsetPx) {
                        derivedStateOf { hOffsetPx.value > 4f }
                    }
                    val canScrollRight by remember(hOffsetPx, maxOffsetPx) {
                        derivedStateOf { hOffsetPx.value < maxOffsetPx.value - 4f }
                    }
                    val leftFadeDp by animateDpAsState(
                        targetValue = if (canScrollLeft) 16.dp else 0.dp,
                        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
                        label = "compareLeftFade",
                    )
                    val rightFadeDp by animateDpAsState(
                        targetValue = if (canScrollRight) 16.dp else 0.dp,
                        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
                        label = "compareRightFade",
                    )
                    val scope = rememberCoroutineScope()
                    val stepPx = with(density) { 156.dp.toPx() }
                    fun scrollValuesBy(deltaPx: Float): Boolean {
                        val from = hOffsetPx.value
                        val to = (from + deltaPx).coerceIn(0f, maxOffsetPx.value)
                        if (to == from) return false
                        scope.launch {
                            val anim = Animatable(from)
                            anim.animateTo(to, tween(220, easing = FastOutSlowInEasing)) { hOffsetPx.value = value }
                        }
                        return true
                    }
                    LaunchedEffect(payloads.size) {
                        if (payloads.size == 3) {
                            scrollValuesBy(maxOffsetPx.value - hOffsetPx.value)
                        }
                    }
                    val comparedValuesDescription =
                        stringResource(R.string.st_Device2_ComparedValues)
                    val scrollLeftLabel = stringResource(R.string.st_Device2_ScrollDevicesLeft)
                    val scrollRightLabel = stringResource(R.string.st_Device2_ScrollDevicesRight)
                    val valuesDifferDescription = stringResource(R.string.st_Device2_ValuesDiffer)
                    val scrollLeftEnabled = canScrollLeft
                    val scrollRightEnabled = canScrollRight
                    val valuesActions = buildList {
                        if (scrollLeftEnabled) {
                            add(CustomAccessibilityAction(scrollLeftLabel) {
                                scrollValuesBy(-stepPx)
                            })
                        }
                        if (scrollRightEnabled) {
                            add(CustomAccessibilityAction(scrollRightLabel) {
                                scrollValuesBy(stepPx)
                            })
                        }
                    }
                    val valuesViewportSemantics = Modifier.semantics {
                        contentDescription = comparedValuesDescription
                        if (valuesActions.isNotEmpty()) {
                            customActions = valuesActions
                        }
                    }
                    val dragModifier = Modifier.pointerInput(maxOffsetPx) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            val max = maxOffsetPx.value
                            hOffsetPx.value = (hOffsetPx.value - dragAmount).coerceIn(0f, max)
                            change.consume()
                        }
                    }
                    val translateModifier = Modifier.wrapContentWidth(unbounded = true, align = Alignment.Start).graphicsLayer {
                        translationX = -hOffsetPx.value.coerceIn(0f, maxOffsetPx.value)
                    }
                    val fadeModifier = if (performanceMode) {
                        Modifier
                    } else {
                        Modifier.horizontalFadingEdges(leftFadeDp, rightFadeDp)
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Box(modifier = Modifier.width(112.dp))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clipToBounds()
                                    .then(fadeModifier)
                                    .then(dragModifier),
                            ) {
                                Row(modifier = translateModifier) {
                                    payloads.forEach { payload ->
                                        val payloadName = payloadDisplayName(payload)
                                        key(deviceIdentity(payload)) {
                                            var cellVisible by remember { mutableStateOf(false) }
                                            LaunchedEffect(Unit) { cellVisible = true }
                                            AnimatedVisibility(
                                                visible = cellVisible,
                                                enter = if (performanceMode) {
                                                    fadeIn(tween(90))
                                                } else {
                                                    fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                                        slideInHorizontally(
                                                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                                                        ) { it / 3 }
                                                },
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(156.dp)
                                                        .heightIn(min = 182.dp)
                                                        .padding(8.dp),
                                                ) {
                                                    val removeDescription = stringResource(
                                                        R.string.st_Device2_RemoveFromCompareNamed,
                                                        payloadName,
                                                    )
                                                    Column {
                                                        DeviceImage(
                                                            url = payloadImageUrl(payload),
                                                            modifier = Modifier.size(56.dp),
                                                            contentScale = ContentScale.Fit,
                                                            placeholderIconSize = 24.dp,
                                                            shape = RoundedCornerShape(14.dp),
                                                            crossfadeMs = 80,
                                                        )
                                                        Spacer(Modifier.height(4.dp))
                                                        Text(
                                                            text = payloadName,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.heightIn(min = 40.dp),
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Spacer(Modifier.height(2.dp))
                                                        Box(modifier = Modifier.heightIn(min = 16.dp)) {
                                                            DeviceSpecMapper.brandOf(payloadName)
                                                                ?.let { brand ->
                                                                    Text(
                                                                        text = brand,
                                                                        style = MaterialTheme.typography.bodySmall,
                                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                    )
                                                                }
                                                        }
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.BottomStart)
                                                            .size(48.dp)
                                                            .bouncyClick { onRemove(payload) }
                                                            .semantics {
                                                                contentDescription = removeDescription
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
                            }
                        }

                        ExpressiveDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 16.dp),
                        ) {
                            visibleSections.forEach { section ->
                                stickyHeader(key = "sec:" + section.name) {
                                    Text(
                                        text = section.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, top = 14.dp, bottom = 6.dp),
                                    )
                                }
                                items(
                                    items = section.rows,
                                    key = { row -> section.name + ":" + row.key },
                                ) { row ->
                                    Column(
                                        modifier = Modifier.animateItem(
                                            fadeInSpec = null,
                                            fadeOutSpec = if (performanceMode) null else tween(90, easing = FastOutSlowInEasing),
                                            placementSpec = if (performanceMode) {
                                                null
                                            } else {
                                                spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium)
                                            },
                                        ),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    if (row.differs) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                            .copy(alpha = 0.20f)
                                                    } else {
                                                        Color.Transparent
                                                    },
                                                )
                                                .semantics(mergeDescendants = true) {
                                                    if (row.differs) {
                                                        stateDescription = valuesDifferDescription
                                                    }
                                                },
                                        ) {
                                            Text(
                                                text = row.key,
                                                modifier = Modifier
                                                    .width(112.dp)
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                                    .then(fadeModifier)
                                                    .then(dragModifier)
                                                    .then(valuesViewportSemantics),
                                            ) {
                                                Row(modifier = translateModifier) {
                                                    row.values.forEach { value ->
                                                        Box(
                                                            modifier = Modifier
                                                                .width(156.dp)
                                                                .padding(
                                                                    horizontal = 12.dp,
                                                                    vertical = 8.dp,
                                                                ),
                                                        ) {
                                                            Text(
                                                                text = localizedValue(value),
                                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                                    fontWeight = if (row.differs) {
                                                                        FontWeight.SemiBold
                                                                    } else {
                                                                        FontWeight.Normal
                                                                    },
                                                                ),
                                                                color = if (value == "Not listed") {
                                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                                } else {
                                                                    MaterialTheme.colorScheme.onSurface
                                                                },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        ExpressiveDivider(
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
        }
    }
}
