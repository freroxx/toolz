package com.frerox.toolz.ui.screens.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.frerox.toolz.data.browser.BrowserAddressResolver
import com.frerox.toolz.data.browser.BrowserHistoryItem
import com.frerox.toolz.data.browser.BrowserReadingItem
import com.frerox.toolz.data.browser.FaviconResolver
import com.frerox.toolz.data.search.BookmarkEntry
import com.frerox.toolz.ui.screens.dashboard.DashShape
import com.frerox.toolz.ui.screens.dashboard.DashSpace
import com.frerox.toolz.ui.screens.search.components.PrivacyFaviconImage
import com.frerox.toolz.ui.components.ExpressiveSurface

/**
 * Internal new-tab page. The omnibox pill is the search box; this page only
 * gets the user somewhere fast (saved sites, recent pages, read-later).
 * Private tabs show a single explanatory header and no rails.
 */
@Composable
fun BrowserStartPage(
    isPrivate: Boolean,
    bookmarks: List<BookmarkEntry>,
    history: List<BrowserHistoryItem>,
    readingList: List<BrowserReadingItem>,
    onFocusAddress: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onNewPrivateTab: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.fillMaxSize().background(colors.surface),
        contentAlignment = Alignment.TopCenter,
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxHeight().widthIn(max = 840.dp),
        contentPadding = PaddingValues(
            start = DashSpace.Xl, end = DashSpace.Xl,
            top = DashSpace.Section, bottom = 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(DashSpace.Xxl),
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "Edit address", onClick = onFocusAddress),
                verticalArrangement = Arrangement.spacedBy(DashSpace.S),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DashSpace.S),
                ) {
                    if (isPrivate) {
                        Icon(
                            Icons.Rounded.VisibilityOff, null,
                            Modifier.size(20.dp),
                            tint = colors.primary,
                        )
                    }
                    Text(
                        if (isPrivate) "Private tab" else "Toolz Browser",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                Text(
                    if (isPrivate) "Nothing from this tab goes into history"
                    else "Search or enter a web address",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        if (!isPrivate && bookmarks.isNotEmpty()) item {
            StartPageRail(
                heading = "Saved sites",
                entries = bookmarks.take(10).map { it.title to it.url },
                onOpenUrl = onOpenUrl,
            )
        }

        if (!isPrivate && history.isNotEmpty()) {
            if (history.size >= 2) {
                item {
                    StartPageRail(
                        heading = "Pick up where you left off",
                        entries = history.take(6).map { it.title to it.url },
                        onOpenUrl = onOpenUrl,
                    )
                }
            } else {
                item {
                    val visit = history.first()
                    Column(verticalArrangement = Arrangement.spacedBy(DashSpace.M)) {
                        Text(
                            "Pick up where you left off",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        ExpressiveSurface(
                            onClick = { onOpenUrl(visit.url) },
                            shape = DashShape.Tile,
                            color = colors.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = DashSpace.M, vertical = DashSpace.S),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DashSpace.M),
                            ) {
                                PrivacyFaviconImage(url = visit.url, size = 20.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        visit.title.ifBlank { BrowserAddressResolver.displayHost(visit.url) },
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        BrowserAddressResolver.displayHost(visit.url),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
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

        if (!isPrivate && readingList.isNotEmpty()) item {
            StartPageRail(
                heading = "Read later",
                entries = readingList.take(10).map { it.title to it.url },
                onOpenUrl = onOpenUrl,
            )
        }
    }
    }
}

@Composable
private fun StartPageRail(
    heading: String,
    entries: List<Pair<String, String>>,
    onOpenUrl: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DashSpace.M)) {
        Text(heading, style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(DashSpace.M)) {
            items(entries, key = { it.second }) { (title, url) ->
                ExpressiveSurface(
                    onClick = { onOpenUrl(url) },
                    shape = DashShape.Card,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.width(176.dp).heightIn(min = 132.dp),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Thumbnail proxy: the site favicon, cropped to the card top.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(88.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            val thumbUrl = rememberThumbUrl(url)
                            if (thumbUrl != null) {
                                AsyncImage(
                                    model = thumbUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                        .clip(DashShape.Card),
                                )
                            } else {
                                PrivacyFaviconImage(url, 28.dp)
                            }
                        }
                        Column(
                            Modifier.padding(horizontal = DashSpace.M, vertical = DashSpace.S),
                            verticalArrangement = Arrangement.spacedBy(DashSpace.Xs),
                        ) {
                            Text(
                                title.ifBlank { BrowserAddressResolver.displayHost(url) },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                BrowserAddressResolver.displayHost(url),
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
    }
}

@Composable
private fun rememberThumbUrl(url: String): String? =
    try {
        java.net.URI(url).host ?: return null
        FaviconResolver.directFaviconUrl(url)
    } catch (_: Exception) {
        null
    }
