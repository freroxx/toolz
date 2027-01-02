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

package com.frerox.toolz.ui.screens.browser

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopMac
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.frerox.toolz.data.browser.BrowserAddressResolver
import com.frerox.toolz.data.browser.BrowserPermissionType
import com.frerox.toolz.data.browser.BrowserSitePermission
import com.frerox.toolz.data.browser.DownloadItem
import com.frerox.toolz.data.browser.TabEntry
import com.frerox.toolz.ui.components.ExpressiveSwitch
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import com.frerox.toolz.ui.screens.dashboard.DashShape
import com.frerox.toolz.ui.screens.dashboard.DashSpace
import com.frerox.toolz.ui.screens.search.components.PrivacyFaviconImage
import com.frerox.toolz.ui.screens.search.components.safeHostFromUrl
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveSurface

data class OmniboxSuggestion(
    val title: String,
    val url: String,
    val icon: ImageVector,
    val kind: String,
)

/**
 * Single progress line shared by compact pill and expanded bar. Download
 * progress (secondary) replaces page progress (primary); never both.
 */
@Composable
private fun BrowserProgressLine(
    pageFraction: Float,
    downloadFraction: Float,
    modifier: Modifier = Modifier,
) {
    val fraction = when {
        downloadFraction >= 0f -> downloadFraction
        pageFraction >= 0f -> pageFraction
        else -> -1f
    }
    if (fraction >= 0f) {
        com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 3.dp)
                .semantics {
                    contentDescription = if (downloadFraction >= 0f) "Downloading" else "Loading page"
                },
            color = if (downloadFraction >= 0f) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.primary,
            trackColor = Color.Transparent,
        )
    }
}

@Composable
private fun HostLine(
    title: String,
    host: String,
    isPrivate: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        if (title.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isPrivate) {
                    Icon(
                        Icons.Rounded.VisibilityOff, null,
                        Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(DashSpace.Xs))
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        Text(
            host,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Compact bottom chrome: ONE floating pill that is the omnibox plus the
 * primary actions. Back (long-press = Forward), omnibox, tab counter, menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserBottomPill(
    canGoBack: Boolean,
    tabCount: Int,
    isLoading: Boolean,
    pageProgress: Float,
    downloadFraction: Float,
    title: String,
    currentUrl: String,
    isPrivate: Boolean,
    blockedCount: Int,
    editing: Boolean,
    query: TextFieldValue,
    onQueryChange: (TextFieldValue) -> Unit,
    onCommit: () -> Unit,
    onCancelEditing: () -> Unit,
    onOpenEditing: () -> Unit,
    onSiteControls: () -> Unit,
    omniboxFocusRequester: FocusRequester,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onTabs: () -> Unit,
    onMenu: () -> Unit,
    onStop: () -> Unit,
    glassBackdrop: GlassScope?,
    modifier: Modifier = Modifier,
) {
    val glassOn = LocalLiquidGlassEnabled.current && !LocalPerformanceMode.current && glassBackdrop != null
    val isSecure = currentUrl.startsWith("https://", ignoreCase = true)
    val isInternal = currentUrl.isBlank() || currentUrl == "about:blank"
    val host = if (isInternal) "Home" else safeHostFromUrl(currentUrl)
    val secureLabel = when {
        isInternal -> "Internal page"
        isSecure -> "secure connection"
        else -> "not secure, HTTP"
    }
    ExpressiveSurface(
        shape = DashShape.Pill,
        color = if (glassOn) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(
                if (glassOn) Modifier.liquidGlassEffect(
                    backdrop = glassBackdrop,
                    shape = DashShape.Pill,
                    tint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.68f),
                )
                else Modifier
            ),
    ) {
        Box {
            Row(
                modifier = Modifier.padding(horizontal = DashSpace.S, vertical = DashSpace.Xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DashSpace.Xs),
            ) {
                // Back: tap = page back (or exit at history root), long-press = Forward.
                // Hidden while editing: the cancel arrow takes this slot.
                if (!editing) Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClickLabel = if (canGoBack) "Back in page" else "Exit browser",
                            onClick = onBack,
                            onLongClickLabel = "Forward",
                            onLongClick = onForward,
                        )
                        .semantics {
                            contentDescription = if (canGoBack) "Back in page" else "Exit browser"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack, null,
                        Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onSurface.copy(
                            alpha = if (canGoBack) 1f else 0.38f
                        ),
                    )
                }

                if (editing) {
                    ExpressiveIconButton(onClick = onCancelEditing, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Cancel editing address", Modifier.size(22.dp))
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(omniboxFocusRequester)
                            .semantics { contentDescription = "Address or search query" },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { onCommit() }),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (query.text.isEmpty()) {
                                    Text(
                                        "Search or enter address",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                    if (query.text.isNotEmpty()) {
                        ExpressiveIconButton(
                            onClick = { onQueryChange(TextFieldValue("")) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(Icons.Rounded.Close, "Clear address", Modifier.size(22.dp))
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(DashShape.Pill)
                            .clickable(onClickLabel = "Edit address", onClick = onOpenEditing)
                            .padding(horizontal = DashSpace.S)
                            .semantics(mergeDescendants = true) {
                                contentDescription = listOfNotNull(
                                    title.ifBlank { null }, host, secureLabel,
                                ).joinToString(", ")
                                if (isPrivate) stateDescription = "Private tab"
                                customActions = listOf(
                                    CustomAccessibilityAction("Site controls") {
                                        onSiteControls()
                                        true
                                    }
                                )
                                role = Role.Button
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DashSpace.S),
                    ) {
                        Icon(
                            imageVector = when {
                                isInternal -> Icons.Rounded.Language
                                isSecure -> Icons.Rounded.Lock
                                else -> Icons.Rounded.LockOpen
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = when {
                                isInternal -> MaterialTheme.colorScheme.onSurfaceVariant
                                isSecure -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.error
                            },
                        )
                        HostLine(
                            title = if (isInternal) "" else title,
                            host = host,
                            isPrivate = isPrivate,
                            modifier = Modifier.weight(1f),
                        )
                        if (blockedCount > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DashSpace.Xs),
                                modifier = Modifier.semantics {
                                    contentDescription = "$blockedCount trackers blocked"
                                },
                            ) {
                                Icon(
                                    Icons.Rounded.Shield, null,
                                    Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    blockedCount.coerceAtMost(99).toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (isLoading) {
                            ExpressiveIconButton(onClick = onStop, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.Close, "Stop loading", Modifier.size(22.dp))
                            }
                        }
                    }
                }

                // Tab counter: tap opens the tab overview.
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable(onClickLabel = "Tabs overview", onClick = onTabs)
                        .semantics {
                            contentDescription = "Tabs overview, $tabCount tabs"
                            role = Role.Button
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tabCount.coerceAtLeast(1).toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                ExpressiveIconButton(onClick = onMenu, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.MoreVert, "Browser menu", Modifier.size(22.dp))
                }
            }

            BrowserProgressLine(
                pageFraction = if (isLoading) pageProgress else -1f,
                downloadFraction = downloadFraction,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = DashSpace.L),
            )
        }
    }
}

/**
 * Expanded-width top chrome: grouped nav, flex omnibox, bookmark/share/menu.
 * The bottom pill does not exist at this width.
 */
@Composable
fun ExpandedTopChrome(
    canGoBack: Boolean,
    canGoForward: Boolean,
    isBookmarked: Boolean,
    isLoading: Boolean,
    pageProgress: Float,
    downloadFraction: Float,
    title: String,
    currentUrl: String,
    isPrivate: Boolean,
    blockedCount: Int,
    editing: Boolean,
    query: TextFieldValue,
    onQueryChange: (TextFieldValue) -> Unit,
    omniboxFocusRequester: FocusRequester,
    onCommit: () -> Unit,
    onCancelEditing: () -> Unit,
    onOpenEditing: () -> Unit,
    onSiteControls: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onBookmarkToggle: () -> Unit,
    onShare: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSecure = currentUrl.startsWith("https://", ignoreCase = true)
    val isInternal = currentUrl.isBlank() || currentUrl == "about:blank"
    val host = if (isInternal) "Home" else safeHostFromUrl(currentUrl)
    val secureLabel = when {
        isInternal -> "Internal page"
        isSecure -> "secure connection"
        else -> "not secure, HTTP"
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = DashSpace.L, vertical = DashSpace.M),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DashSpace.S),
        ) {
            ExpressiveIconButton(onClick = onBack, modifier = Modifier.size(48.dp), enabled = canGoBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", Modifier.size(22.dp))
            }
            ExpressiveIconButton(onClick = onForward, modifier = Modifier.size(48.dp), enabled = canGoForward) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, "Forward", Modifier.size(22.dp))
            }
            ExpressiveIconButton(onClick = onReloadOrStop, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                    if (isLoading) "Stop loading" else "Reload",
                    Modifier.size(22.dp),
                )
            }

            ExpressiveSurface(
                shape = DashShape.Card,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 0.dp,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp),
            ) {
                if (editing) {
                    Row(
                        modifier = Modifier.padding(horizontal = DashSpace.S),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ExpressiveIconButton(onClick = onCancelEditing, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Cancel editing address", Modifier.size(22.dp))
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(omniboxFocusRequester)
                                .semantics { contentDescription = "Address or search query" },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { onCommit() }),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.text.isEmpty()) {
                                        Text(
                                            "Search or enter address",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    inner()
                                }
                            },
                        )
                        if (query.text.isNotEmpty()) {
                            ExpressiveIconButton(
                                onClick = { onQueryChange(TextFieldValue("")) },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Rounded.Clear, "Clear address", Modifier.size(22.dp))
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 56.dp)
                            .clip(DashShape.Card)
                            .clickable(onClickLabel = "Edit address", onClick = onOpenEditing)
                            .padding(horizontal = DashSpace.M)
                            .semantics(mergeDescendants = true) {
                                contentDescription = listOfNotNull(
                                    title.ifBlank { null }, host, secureLabel,
                                ).joinToString(", ")
                                if (isPrivate) stateDescription = "Private tab"
                                customActions = listOf(
                                    CustomAccessibilityAction("Site controls") {
                                        onSiteControls()
                                        true
                                    }
                                )
                                role = Role.Button
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DashSpace.S),
                    ) {
                        Icon(
                            imageVector = when {
                                isInternal -> Icons.Rounded.Language
                                isSecure -> Icons.Rounded.Lock
                                else -> Icons.Rounded.LockOpen
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = when {
                                isInternal -> MaterialTheme.colorScheme.onSurfaceVariant
                                isSecure -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.error
                            },
                        )
                        HostLine(
                            title = if (isInternal) "" else title,
                            host = host,
                            isPrivate = isPrivate,
                            modifier = Modifier.weight(1f),
                        )
                        if (blockedCount > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DashSpace.Xs),
                                modifier = Modifier.semantics {
                                    contentDescription = "$blockedCount trackers blocked"
                                },
                            ) {
                                Icon(
                                    Icons.Rounded.Shield, null,
                                    Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    blockedCount.coerceAtMost(99).toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        PrivacyFaviconImage(url = currentUrl, size = 20.dp)
                    }
                }
            }

            ExpressiveIconButton(onClick = onBookmarkToggle, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    if (isBookmarked) "Bookmarked. Tap to remove" else "Bookmark this page",
                    Modifier.size(22.dp),
                    tint = if (isBookmarked) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExpressiveIconButton(onClick = onShare, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Share, "Share page", Modifier.size(22.dp))
            }
            ExpressiveIconButton(onClick = onMenu, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.MoreVert, "Browser menu", Modifier.size(22.dp))
            }
        }
        BrowserProgressLine(
            pageFraction = if (isLoading) pageProgress else -1f,
            downloadFraction = downloadFraction,
            modifier = Modifier.padding(horizontal = DashSpace.L),
        )
    }
}

/** Real tab strip for expanded widths: horizontally scrollable, all tabs reachable. */
@Composable
fun ExpandedTabStrip(
    tabs: List<TabEntry>,
    activeTabId: String?,
    onSwitchTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(activeTabId, tabs.size) {
        val idx = tabs.indexOfFirst { it.id == activeTabId }
        if (idx >= 0) runCatching { listState.animateScrollToItem(idx) }
    }
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = DashSpace.L, vertical = DashSpace.Xs),
        horizontalArrangement = Arrangement.spacedBy(DashSpace.S),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(tabs, key = { _, tab -> tab.id }) { index, tab ->
            val isActive = tab.id == activeTabId
            val label = tab.title.ifBlank { BrowserAddressResolver.displayHost(tab.url) }
            ExpressiveSurface(
                onClick = { onSwitchTab(tab.id) },
                shape = DashShape.Tile,
                color = if (isActive) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics {
                        role = Role.Tab
                        selected = isActive
                        stateDescription = "Tab ${index + 1} of ${tabs.size}"
                        contentDescription = "$label, ${BrowserAddressResolver.displayHost(tab.url)}"
                    },
            ) {
                Row(
                    modifier = Modifier.padding(start = DashSpace.M, end = DashSpace.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DashSpace.S),
                ) {
                    if (tab.isPrivate) {
                        Icon(
                            Icons.Rounded.VisibilityOff, null,
                            Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        PrivacyFaviconImage(url = tab.url, size = 18.dp)
                    }
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(140.dp),
                    )
                    if (tabs.size > 1) {
                        ExpressiveIconButton(
                            onClick = { onCloseTab(tab.id) },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                "Close $label",
                                Modifier.size(16.dp),
                                tint = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        item {
            ExpressiveIconButton(
                onClick = onNewTab,
                modifier = Modifier
                    .size(48.dp)
                    .semantics {
                        contentDescription = "New tab"
                        role = Role.Button
                    },
            ) {
                Icon(Icons.Rounded.Add, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun OmniboxSuggestionsPanel(
    suggestions: List<OmniboxSuggestion>,
    firstRowLabel: String,
    onFirstRow: () -> Unit,
    onSelect: (OmniboxSuggestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    ExpressiveSurface(
        shape = DashShape.Card,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(DashSpace.S)) {
            BrowserSuggestionRow(
                icon = Icons.Rounded.Search,
                title = firstRowLabel,
                subtitle = null,
                onClick = onFirstRow,
            )
            if (suggestions.isNotEmpty()) {
                suggestions.forEach { suggestion ->
                    BrowserSuggestionRow(
                        icon = suggestion.icon,
                        title = suggestion.title.ifBlank {
                            BrowserAddressResolver.displayHost(suggestion.url)
                        },
                        subtitle = "${suggestion.kind} \u00B7 ${BrowserAddressResolver.displayHost(suggestion.url)}",
                        onClick = { onSelect(suggestion) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowserSuggestionRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(DashShape.Tile)
            .clickable(onClick = onClick)
            .padding(horizontal = DashSpace.M, vertical = DashSpace.S)
            .semantics(mergeDescendants = true) { role = Role.Button },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DashSpace.M),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun BrowserFindBar(
    query: String,
    onQueryChange: (String) -> Unit,
    matchText: String,
    focusRequester: FocusRequester,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ExpressiveSurface(
        shape = DashShape.Card,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(DashSpace.S),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DashSpace.Xs),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(DashShape.Tile)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = DashSpace.M),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .semantics { contentDescription = "Find in page" },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onNext() }),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    "Find in page",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            inner()
                        }
                    },
                )
            }
            if (matchText.isNotBlank()) {
                Text(
                    matchText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = DashSpace.Xs)
                        .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                )
            }
            ExpressiveIconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.KeyboardArrowUp, "Previous match", Modifier.size(22.dp))
            }
            ExpressiveIconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.KeyboardArrowDown, "Next match", Modifier.size(22.dp))
            }
            ExpressiveIconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Close, "Close find", Modifier.size(20.dp))
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// One menu sheet. Site controls live in its "This site" section; there is no
// second competing sheet. Flat rows, no cards-inside-cards.
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserOptionsSheet(
    currentUrl: String,
    isBookmarked: Boolean,
    isSavedForLater: Boolean,
    isPrivate: Boolean,
    isDesktopMode: Boolean,
    adBlockEnabled: Boolean,
    adScriptEnabled: Boolean,
    blockedRequests: Int,
    downloads: List<DownloadItem>,
    sitePermissions: Map<BrowserPermissionType, BrowserSitePermission>,
    scrollToSiteSection: Boolean,
    glassBackdrop: GlassScope? = null,
    onDismiss: () -> Unit,
    onBookmarkToggle: () -> Unit,
    onReadingListToggle: () -> Unit,
    onToggleFind: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onOpenExternal: () -> Unit,
    onToggleDesktop: (Boolean) -> Unit,
    onToggleAdBlock: () -> Unit,
    onToggleAdScriptBlock: () -> Unit,
    onShowDownloads: () -> Unit,
    onShowPasswords: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onClosePrivateTabs: () -> Unit,
    onOpenReader: () -> Unit,
    onClearBrowsingData: () -> Unit,
    onResetSitePermissions: () -> Unit,
    onRevokePermission: (BrowserPermissionType) -> Unit,
) {
    val host = safeHostFromUrl(currentUrl)
    val isSecure = currentUrl.startsWith("https://", ignoreCase = true)
    val isInternal = currentUrl.isBlank() || currentUrl == "about:blank"
    val activeDownload = downloads.firstOrNull {
        it.status == android.app.DownloadManager.STATUS_RUNNING ||
            it.status == android.app.DownloadManager.STATUS_PENDING
    }
    val scrollState = rememberScrollState()
    LaunchedEffect(scrollToSiteSection) {
        if (scrollToSiteSection) {
            delay(60)
            runCatching { scrollState.animateScrollTo(scrollState.maxValue) }
        }
    }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.browserGlassSheet(glassBackdrop),
        shape = DashShape.Sheet,
        containerColor = if (browserGlassEnabled(glassBackdrop)) Color.Transparent
        else MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = DashSpace.M)
                    .size(width = 48.dp, height = 6.dp)
                    .clip(DashShape.Pill)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .navigationBarsPadding()
                .padding(horizontal = DashSpace.Xl)
                .padding(bottom = DashSpace.Section),
            verticalArrangement = Arrangement.spacedBy(DashSpace.Xxl),
        ) {
            // Header: who this is, and whether the connection is trustworthy.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DashSpace.M),
            ) {
                PrivacyFaviconImage(url = currentUrl, size = 32.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        host.ifBlank { "Current site" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        when {
                            isInternal -> "Internal page"
                            isSecure -> "Secure connection \u00B7 $blockedRequests trackers and ads blocked"
                            else -> "Not secure (HTTP) \u00B7 $blockedRequests trackers and ads blocked"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isSecure && !isInternal) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Quick actions: the four things people do inside a menu, first.
            Row(horizontalArrangement = Arrangement.spacedBy(DashSpace.M)) {
                BrowserQuickAction(
                    icon = Icons.Rounded.Share,
                    label = "Share",
                    onClick = { onShare(); onDismiss() },
                    modifier = Modifier.weight(1f),
                )
                BrowserQuickAction(
                    icon = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    label = if (isBookmarked) "Saved" else "Bookmark",
                    active = isBookmarked,
                    onClick = onBookmarkToggle,
                    modifier = Modifier.weight(1f)
                        .semantics {
                            role = Role.Checkbox
                            stateDescription = if (isBookmarked) "Bookmarked" else "Not bookmarked"
                        },
                )
                BrowserQuickAction(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Copy link",
                    onClick = { onCopy(); onDismiss() },
                    modifier = Modifier.weight(1f),
                )
                BrowserQuickAction(
                    icon = Icons.Rounded.AutoStories,
                    label = "Reader",
                    onClick = { onOpenReader(); onDismiss() },
                    modifier = Modifier.weight(1f),
                )
            }

            BrowserSheetSection("View") {
                BrowserToggleRow(
                    icon = Icons.Rounded.DesktopMac,
                    label = "Desktop site",
                    checked = isDesktopMode,
                    onCheckedChange = { onToggleDesktop(it) },
                )
                BrowserActionRow(
                    icon = Icons.Rounded.Search,
                    label = "Find in page",
                    onClick = { onToggleFind(); onDismiss() },
                )
                BrowserActionRow(
                    icon = Icons.Rounded.OpenInBrowser,
                    label = "Open in external browser",
                    onClick = { onOpenExternal(); onDismiss() },
                )
            }

            BrowserSheetSection("Privacy & security") {
                BrowserToggleRow(
                    icon = Icons.Rounded.Shield,
                    label = "Block ads and trackers",
                    checked = adBlockEnabled,
                    onCheckedChange = { onToggleAdBlock() },
                )
                BrowserToggleRow(
                    icon = Icons.Rounded.CloudOff,
                    label = "Block ad scripts",
                    checked = adScriptEnabled,
                    onCheckedChange = { onToggleAdScriptBlock() },
                )
                BrowserActionRow(
                    icon = Icons.Rounded.VisibilityOff,
                    label = "New private tab",
                    onClick = { onNewPrivateTab(); onDismiss() },
                )
                BrowserActionRow(
                    icon = Icons.Rounded.Close,
                    label = "Close private tabs",
                    onClick = { onClosePrivateTabs(); onDismiss() },
                )
                BrowserActionRow(
                    icon = Icons.Rounded.Key,
                    label = "Passwords",
                    onClick = { onShowPasswords(); onDismiss() },
                )
                BrowserActionRow(
                    icon = Icons.Rounded.DeleteSweep,
                    label = "Clear browsing data",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { onClearBrowsingData(); onDismiss() },
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { heading() },
                verticalArrangement = Arrangement.spacedBy(DashSpace.S),
            ) {
                BrowserSectionTitle("This site")
                if (sitePermissions.isEmpty()) {
                    Text(
                        "No special permissions granted. Camera, microphone, notifications and location will ask when needed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = DashSpace.M),
                    )
                } else {
                    sitePermissions.forEach { (type, perm) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .padding(horizontal = DashSpace.M),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DashSpace.L),
                        ) {
                            Icon(
                                browserPermissionIcon(type), null,
                                Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                browserPermissionLabel(type),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            ExpressiveSurface(
                                shape = DashShape.Pill,
                                color = if (perm == BrowserSitePermission.ALLOW) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.errorContainer
                                },
                            ) {
                                Text(
                                    if (perm == BrowserSitePermission.ALLOW) "Allowed" else "Blocked",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (perm == BrowserSitePermission.ALLOW) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    },
                                    modifier = Modifier.padding(horizontal = DashSpace.S, vertical = DashSpace.Xs),
                                )
                            }
                            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                                onClick = { onRevokePermission(type) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Revoke")
                            }
                        }
                    }
                    com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                        onClick = { onResetSitePermissions(); onDismiss() },
                        shape = DashShape.Tile,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text("Reset permissions for this site")
                    }
                }
            }

            BrowserSheetSection("Actions") {
                if (!isPrivate) {
                    BrowserActionRow(
                        icon = if (isSavedForLater) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        label = if (isSavedForLater) "Remove from read later" else "Read later",
                        onClick = { onReadingListToggle(); onDismiss() },
                    )
                }
                BrowserActionRow(
                    icon = Icons.Rounded.Download,
                    label = if (activeDownload != null) {
                        "Downloads \u00B7 ${(activeDownload.progress * 100).toInt()}%"
                    } else {
                        "Downloads"
                    },
                    onClick = { onShowDownloads(); onDismiss() },
                )
            }
        }
    }
}

@Composable
private fun BrowserSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(start = DashSpace.Xs, bottom = DashSpace.S)
            .semantics { heading() },
    )
}

@Composable
private fun BrowserSheetSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DashSpace.Xs)) {
        BrowserSectionTitle(title)
        content()
    }
}

@Composable
private fun BrowserQuickAction(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ExpressiveSurface(
        onClick = onClick,
        shape = DashShape.Tile,
        color = if (active) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier.heightIn(min = 64.dp),
    ) {
        Column(
            modifier = Modifier.padding(DashSpace.S),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DashSpace.S),
        ) {
            Icon(
                icon, null,
                Modifier.size(24.dp),
                tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BrowserActionRow(
    icon: ImageVector,
    label: String,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(DashShape.Tile)
            .clickable { onClick() }
            .padding(horizontal = DashSpace.M)
            .semantics(mergeDescendants = true) { role = Role.Button },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DashSpace.L),
    ) {
        Icon(
            icon, null,
            Modifier.size(22.dp),
            tint = tint ?: MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (tint != null) tint else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BrowserToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(DashShape.Tile)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
                    onCheckedChange(it)
                },
            )
            .padding(horizontal = DashSpace.M)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DashSpace.L),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Box(Modifier.clearAndSetSemantics {}) {
            ExpressiveSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

internal fun browserPermissionLabel(type: BrowserPermissionType): String = when (type) {
    BrowserPermissionType.CAMERA -> "Camera"
    BrowserPermissionType.MICROPHONE -> "Microphone"
    BrowserPermissionType.NOTIFICATION -> "Notifications"
    BrowserPermissionType.GEOLOCATION -> "Location"
}

internal fun browserPermissionIcon(type: BrowserPermissionType): ImageVector = when (type) {
    BrowserPermissionType.CAMERA -> Icons.Rounded.Videocam
    BrowserPermissionType.MICROPHONE -> Icons.Rounded.Mic
    BrowserPermissionType.NOTIFICATION -> Icons.Rounded.Notifications
    BrowserPermissionType.GEOLOCATION -> Icons.Rounded.LocationOn
}


// ─────────────────────────────────────────────────────────────────────────────
// Shared glass gating for browser sheets/dialogs. The page backdrop (not the
// app-root backdrop) is what browser chrome must sample: sheets float over
// the live WebView. Performance mode and a null backdrop keep the opaque
// surface, since liquidGlassEffect paints no fallback of its own.
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun browserGlassEnabled(backdrop: GlassScope?): Boolean =
    LocalLiquidGlassEnabled.current && !LocalPerformanceMode.current && backdrop != null

@Composable
fun Modifier.browserGlassSheet(backdrop: GlassScope?): Modifier =
    if (browserGlassEnabled(backdrop)) {
        this.liquidGlassEffect(
            backdrop = backdrop,
            shape = DashShape.Sheet,
            tint = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f),
            shadowRadius = 24.dp,
        )
    } else {
        this
    }

@Composable
fun Modifier.browserGlassDialog(backdrop: GlassScope?): Modifier =
    if (browserGlassEnabled(backdrop)) {
        this.liquidGlassEffect(
            backdrop = backdrop,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            tint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
            shadowRadius = 24.dp,
        )
    } else {
        this
    }

@Composable
fun BrowserSheetHandle() {
    Box(
        Modifier
            .padding(top = DashSpace.M)
            .size(48.dp, 6.dp)
            .clip(DashShape.Pill)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
    )
}
