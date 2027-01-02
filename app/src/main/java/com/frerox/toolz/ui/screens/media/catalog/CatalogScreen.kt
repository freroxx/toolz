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

package com.frerox.toolz.ui.screens.media.catalog

import android.graphics.Shader
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MicExternalOn
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R
import com.frerox.toolz.data.catalog.CatalogTrack
import com.frerox.toolz.data.catalog.DownloadQualitySpec
import com.frerox.toolz.data.catalog.OfflineCatalogMatcher
import com.frerox.toolz.data.catalog.normalizeYoutubeUrl
import com.frerox.toolz.data.music.MusicRepository
import com.frerox.toolz.data.music.MusicTrack
import com.frerox.toolz.ui.components.ExpressiveCarousel
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.ExpressiveSearchField
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ExpressiveAlertDialog
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzExpressiveIconButton
import com.frerox.toolz.ui.components.ToolzExpressiveTextButton
import com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.AlbumArtImage
import com.frerox.toolz.ui.screens.media.rememberDynamicColors
import com.frerox.toolz.ui.components.ToolzWavyCircularProgressIndicator
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager
import com.frerox.toolz.ui.theme.toolzBackground
import java.util.Locale
import kotlin.math.max
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.frerox.toolz.ui.components.ExpressiveAssistChip
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveRadioButton
import com.frerox.toolz.ui.components.ExpressiveSurface

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CatalogContent(
    catalogViewModel: CatalogViewModel,
    musicRepository: MusicRepository,
    localTracks: List<MusicTrack>,
    currentTrack: MusicTrack?,
    gridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    onPlayTrack: (Uri, String, String, String, String) -> Unit,
    onPlayInKaraoke: (Uri, String, String, String, String) -> Unit,
    onEnqueue: (CatalogTrack, Boolean) -> Unit
) {
    val state by catalogViewModel.uiState.collectAsState()
    val hasSeenOnboarding by catalogViewModel.hasSeenOnboarding.collectAsState()
    val vibrationManager = LocalVibrationManager.current
    val performanceMode = LocalPerformanceMode.current
    val configuration = LocalConfiguration.current
    val isDark = LocalIsDarkTheme.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val playlists by musicRepository.allPlaylists.collectAsState(initial = emptyList())
    val offlineMatcher = remember(localTracks) { OfflineCatalogMatcher(localTracks) }
    val downloadedSourceUrls = remember(localTracks) {
        localTracks
            .filter { it.sourceUrl != null && (it.path != null || it.album == "Toolz Downloads") }
            .mapNotNull { it.sourceUrl?.normalizeYoutubeUrl() }
            .toSet()
    }

    var selectedTrackForDownload by remember { mutableStateOf<CatalogTrack?>(null) }
    var trackForAction by remember { mutableStateOf<CatalogTrack?>(null) }
    var playlistTargetTrack by remember { mutableStateOf<CatalogTrack?>(null) }
    var showPlaylistPicker by remember { mutableStateOf(false) }

    state.offlineSongToPlay?.let { track ->
        ExpressiveOfflineNotice(
            track = track,
            onDismiss = { catalogViewModel.hideOfflineNotice() },
            onPlayOffline = {
                catalogViewModel.resolveAndPlay(track) { uri, title, artist, thumbUrl, sourceUrl ->
                    onPlayTrack(uri, title, artist, thumbUrl, sourceUrl)
                }
            },
            onStreamOnline = {
                catalogViewModel.resolveAndPlay(track, forceOnline = true) { uri, title, artist, thumbUrl, sourceUrl ->
                    onPlayTrack(uri, title, artist, thumbUrl, sourceUrl)
                }
            }
        )
    }

    var focusedTrack by remember { mutableStateOf<CatalogTrack?>(null) }
    var focusedTrackSize by remember { mutableStateOf(Size.Zero) }
    var focusedTrackRadius by remember { mutableStateOf(20.dp) }
    var shockwaveOffset by remember { mutableStateOf(Offset.Zero) }
    var shockwaveKey by remember { mutableStateOf(0) }
    var showShockwave by remember { mutableStateOf(false) }
    var focusStartMs by remember { mutableStateOf(0L) }
    val isReturning = remember { mutableStateOf(false) }
    var rootCoordinates by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }

    // One animated value drives the whole focus pull-back: the catalog behind
    // the focused card blurs and dims in sync, then releases on dismissal.
    // Read it inside graphicsLayer/draw blocks only, so the animation stays on
    // the render thread and never recomposes the grid.
    val focusBackdrop = animateFloatAsState(
        targetValue = if (focusedTrack != null && !isReturning.value && !performanceMode) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (isReturning.value) 280 else 380,
            easing = FastOutSlowInEasing,
        ),
        label = "catalogFocusBackdrop",
    )

    fun resetFocus() {
        if (focusedTrack == null || isReturning.value) return
        val elapsed = System.currentTimeMillis() - focusStartMs
        val minHoldMs = if (performanceMode) 0L else (720L - elapsed).coerceAtLeast(0L)
        scope.launch {
            if (minHoldMs > 0L) delay(minHoldMs)
            isReturning.value = true
            delay(320)
            focusedTrack = null
            isReturning.value = false
        }
    }

    LaunchedEffect(focusedTrack, state.error) {
        if (state.error != null) {
            resetFocus()
        }
        if (focusedTrack != null && !isReturning.value) {
            delay(12000) // 12 seconds safety timeout
            resetFocus()
        }
    }

    var focusedTrackLayoutMode by remember { mutableStateOf<LayoutMode>(LayoutMode.LIST) }

    val onResolveAndPlay: (CatalogTrack, androidx.compose.ui.layout.LayoutCoordinates, androidx.compose.ui.unit.Dp, LayoutMode) -> Unit = { track, coords, radius, mode ->
        if (focusedTrack == null && rootCoordinates != null) {
            val positionInRoot = rootCoordinates!!.localPositionOf(coords, Offset.Zero)
            focusedTrack = track
            focusedTrackLayoutMode = mode
            focusedTrackSize = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
            focusedTrackRadius = radius
            shockwaveOffset = positionInRoot
            shockwaveKey++
            focusStartMs = System.currentTimeMillis()
            showShockwave = !performanceMode
            isReturning.value = false
            vibrationManager?.vibrateClick()
            
            catalogViewModel.resolveAndPlay(track) { uri, title, artist, thumbUrl, sourceUrl ->
                onPlayTrack(uri, title, artist, thumbUrl, sourceUrl)
                resetFocus()
            }
        }
    }

    if (!hasSeenOnboarding) {
        CatalogOnboardingDialog(onDismiss = { catalogViewModel.dismissOnboarding() })
    }

    selectedTrackForDownload?.let { track ->
        val format by catalogViewModel.downloadFormat.collectAsState()
        val quality by catalogViewModel.downloadQuality.collectAsState()
        DownloadOptionsBottomSheet(
            onDismiss = { selectedTrackForDownload = null },
            currentFormat = format,
            currentQuality = quality,
            onFormatSelected = { catalogViewModel.setDownloadFormat(it) },
            onQualitySelected = { catalogViewModel.setDownloadQuality(it) },
            onStartDownload = {
                catalogViewModel.downloadTrack(track)
                selectedTrackForDownload = null
            }
        )
    }

    trackForAction?.let { track ->
        CatalogTrackActionsSheet(
            track = track,
            isDownloaded = offlineMatcher.isDownloadedExact(track),
            onDismiss = { trackForAction = null },
            onPlayNow = {
                catalogViewModel.resolveAndPlay(track) { uri, title, artist, thumbUrl, sourceUrl ->
                    onPlayTrack(uri, title, artist, thumbUrl, sourceUrl)
                }
                trackForAction = null
            },
            onPlayNext = {
                onEnqueue(track, true)
                trackForAction = null
            },
            onDownload = {
                selectedTrackForDownload = track
                trackForAction = null
            },
            onAddToPlaylist = {
                playlistTargetTrack = track
                trackForAction = null
                showPlaylistPicker = true
            },
            onOpenKaraoke = {
                catalogViewModel.resolveAndPlay(track) { uri, title, artist, thumbUrl, sourceUrl ->
                    onPlayInKaraoke(uri, title, artist, thumbUrl, sourceUrl)
                }
                trackForAction = null
            }
        )
    }

    if (showPlaylistPicker && playlistTargetTrack != null) {
        ExpressiveAlertDialog(
            onDismissRequest = { showPlaylistPicker = false },
            title = { Text(stringResource(R.string.st_CatalogScreen_atp1), fontWeight = FontWeight.SemiBold) },
            text = {
                if (playlists.isEmpty()) {
                    Text(
                        stringResource(R.string.st_CatalogScreen_capilf2),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(playlists) { playlist ->
                            ExpressiveCard(
                                onClick = {
                                    playlistTargetTrack?.let { selected ->
                                        catalogViewModel.addToPlaylist(playlist, selected)
                                    }
                                    showPlaylistPicker = false
                                    playlistTargetTrack = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                compactGlass = true
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(playlist.name, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${playlist.trackUris.size} tracks",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = {
                    showPlaylistPicker = false
                    playlistTargetTrack = null
                }) { Text(stringResource(R.string.st_CatalogScreen_c3)) }
            }
        )
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val layoutInfo = gridState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val totalItems = layoutInfo.totalItemsCount
            totalItems > 0 &&
                lastVisible >= totalItems - 6 &&
                !state.isLoading &&
                !state.isLoadingMore &&
                !state.isLoadingRecommendations &&
                !state.isLoadingMoreRecommendations &&
                state.canLoadMore
        }
    }

    LaunchedEffect(shouldLoadMore, state.query, state.justForYou.size, state.tracks.size) {
        if (shouldLoadMore) {
            catalogViewModel.loadMore()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootCoordinates = it }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = focusBackdrop.value
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        // Quantize blur radius to 2dp steps so Skia doesn't re-allocate
                        // a full-screen Gaussian RenderEffect kernel 120x/sec (fixes visible lag).
                        val steppedDp = (kotlin.math.round((progress * 14f) / 2f) * 2f)
                        if (steppedDp >= 2f) {
                            val radiusPx = steppedDp.dp.toPx()
                            renderEffect = android.graphics.RenderEffect
                                .createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
                                .asComposeRenderEffect()
                        } else {
                            renderEffect = null
                        }
                    } else {
                        alpha = 1f - progress * 0.22f
                    }
                }
        ) {
            val columns = when {
                state.layoutMode == LayoutMode.LIST -> 1
                configuration.screenWidthDp > 600 -> 4
                else -> 2
            }
                LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(columns),
                state = gridState,
                modifier = Modifier.fillMaxSize().fadingEdges(top = 2.dp, bottom = 64.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 120.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalItemSpacing = 12.dp
            ) {
                // Determine max spans where needed (not strictly maxLineSpan in staggered, just FullLine)
                val fullSpan = StaggeredGridItemSpan.FullLine
                // Actions live in the adaptive top app bar now: refresh, layout
                // switch and scroll-to-top are global chrome, not catalog content.
                item(span = StaggeredGridItemSpan.FullLine) {
                    CatalogSearchBar(
                        query = state.query,
                        onQueryChange = { catalogViewModel.onSearchQueryChange(it) },
                        onClear = {
                            catalogViewModel.onSearchQueryChange("")
                            catalogViewModel.loadStorefront(currentTrack)
                        }
                    )
                }

                item(span = StaggeredGridItemSpan.FullLine) {
                    GenreFilterChips(
                        selectedGenre = state.selectedGenre,
                        onGenreSelected = { catalogViewModel.onGenreSelected(it) }
                    )
                }
                state.error?.let { message ->
                    item(span = StaggeredGridItemSpan.FullLine) {
                        ErrorCard(
                            message = message,
                            onRetry = {
                                catalogViewModel.clearError()
                                if (state.query.isBlank()) catalogViewModel.loadStorefront(currentTrack)
                                else catalogViewModel.onSearchQueryChange(state.query)
                            }
                        )
                    }
                }

                if (state.query.isBlank()) {
                    if (state.isLoading || (state.isRefreshing && state.quickPicks.isEmpty() && state.trending.isEmpty())) {
                        item(key = "all_skeleton", span = StaggeredGridItemSpan.FullLine) {
                            CatalogAllPageSkeleton(listMode = state.layoutMode == LayoutMode.LIST)
                        }
                    } else {
                        if (state.quickPicks.isNotEmpty()) {
                            item(span = StaggeredGridItemSpan.FullLine) {
                                SectionHeader(
                                    title = stringResource(R.string.st_CatalogScreen_qp6),
                                    subtitle = "Picked for you",
                                    icon = Icons.Rounded.AutoAwesome
                                )
                            }
                            item(span = StaggeredGridItemSpan.FullLine) {
                                FeaturedCarousel(
                                    tracks = state.quickPicks,
                                    focusedTrackUrl = focusedTrack?.sourceUrl,
                                    onTrackClick = { track, coords ->
                                        onResolveAndPlay(track, coords, 20.dp, LayoutMode.FEATURED)
                                    },
                                    onLongClick = { track ->
                                        vibrationManager?.vibrateLongClick()
                                        trackForAction = track
                                    }
                                )
                            }
                        }

                        item(span = StaggeredGridItemSpan.FullLine) {
                            SectionHeader(
                                title = stringResource(R.string.st_CatalogScreen_tr7),
                                subtitle = "${state.trending.size.coerceAtMost(10)} tracks",
                                icon = Icons.AutoMirrored.Rounded.TrendingUp
                            )
                        }
                        catalogTrackRows(
                            tracks = state.trending.take(10),
                            layoutMode = state.layoutMode,
                            downloadedSourceUrls = downloadedSourceUrls,
                            downloadingTracks = state.downloadingTracks,
                            focusedTrackUrl = focusedTrack?.sourceUrl,
                            onTrackClick = { track, coords, radius, mode ->
                                onResolveAndPlay(track, coords, radius, mode)
                            },
                            onTrackDownload = { selectedTrackForDownload = it },
                            onTrackLongPress = { track ->
                                vibrationManager?.vibrateLongClick()
                                trackForAction = track
                            }
                        )

                        item(span = StaggeredGridItemSpan.FullLine) {
                            SectionHeader(
                                title = stringResource(R.string.st_CatalogScreen_rec8),
                                subtitle = state.recommendationTitle.removePrefix("Just for you · ").ifBlank {
                                    "Based on your listening"
                                },
                                icon = Icons.Rounded.Star
                            )
                        }
                        if ((state.isLoadingRecommendations || state.isRefreshing) && state.justForYou.isEmpty()) {
                            item(span = StaggeredGridItemSpan.FullLine) { RecommendationSkeleton() }
                        } else {
                            catalogTrackRows(
                                tracks = state.justForYou,
                                layoutMode = state.layoutMode,
                                downloadedSourceUrls = downloadedSourceUrls,
                                downloadingTracks = state.downloadingTracks,
                                focusedTrackUrl = focusedTrack?.sourceUrl,
                                onTrackClick = { track, coords, radius, mode ->
                                    onResolveAndPlay(track, coords, radius, mode)
                                },
                                onTrackDownload = { selectedTrackForDownload = it },
                                onTrackLongPress = { track ->
                                    vibrationManager?.vibrateLongClick()
                                    trackForAction = track
                                }
                            )
                        }
                        if (state.isLoadingMoreRecommendations) {
                            item(span = StaggeredGridItemSpan.FullLine) { RecommendationSkeleton(compact = true) }
                        }
                    }
                } else {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        SectionHeader(
                            title = if (state.selectedGenre != null) state.selectedGenre!! else "Search Results",
                            subtitle = if (state.selectedGenre != null) "Song-focused genre results" else "Tap to play, long press for actions",
                            icon = if (state.selectedGenre != null) Icons.Rounded.Category else Icons.Rounded.Search
                        )
                    }

                    if (state.isLoading || !state.hasCompletedSearch) {
                        item(span = StaggeredGridItemSpan.FullLine) { CatalogSectionSkeleton(listMode = state.layoutMode == LayoutMode.LIST) }
                    } else if (state.tracks.isEmpty() && state.error == null) {
                        item(span = StaggeredGridItemSpan.FullLine) {
                            ExpressiveSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Rounded.SearchOff, null, modifier = Modifier.size(56.dp).alpha(0.35f))
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        stringResource(R.string.st_CatalogScreen_nmf9) + " \"${state.query}\"",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        stringResource(R.string.st_CatalogScreen_tan10),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        catalogTrackRows(
                            tracks = state.tracks,
                            layoutMode = state.layoutMode,
                            downloadedSourceUrls = downloadedSourceUrls,
                            downloadingTracks = state.downloadingTracks,
                            focusedTrackUrl = focusedTrack?.sourceUrl,
                            onTrackClick = { track, coords, radius, mode ->
                                onResolveAndPlay(track, coords, radius, mode)
                            },
                            onTrackDownload = { selectedTrackForDownload = it },
                            onTrackLongPress = { track ->
                                vibrationManager?.vibrateLongClick()
                                trackForAction = track
                            }
                        )
                    }

                    if (state.isLoadingMore) {
                        item(span = StaggeredGridItemSpan.FullLine) { RecommendationSkeleton(compact = true) }
                    }
                }
            }
        }

        if (!performanceMode) {
            focusedTrack?.let { track ->
                val focusColors = rememberDynamicColors(
                    artworkUri = track.thumbnailUrl,
                    isDark = isDark,
                )
                FocusedTrackOverlay(
                    track = track,
                    offset = shockwaveOffset,
                    size = focusedTrackSize,
                    radius = focusedTrackRadius,
                    color = focusColors.primary,
                    layoutMode = focusedTrackLayoutMode,
                    isDiscover = focusedTrackLayoutMode == LayoutMode.FEATURED,
                    isReturning = isReturning.value,
                    onDismiss = ::resetFocus,
                    shockwaveSlot = {
                        if (showShockwave) {
                            FocusShockwave(
                                offset = shockwaveOffset,
                                size = focusedTrackSize,
                                radius = focusedTrackRadius,
                                color = focusColors.primary,
                                animationKey = shockwaveKey,
                                onFinished = { showShockwave = false },
                            )
                        }
                    }
                )
            }
        }
    }
}
private fun LazyStaggeredGridScope.catalogTrackRows(
    tracks: List<CatalogTrack>,
    layoutMode: LayoutMode,
    downloadedSourceUrls: Set<String>,
    downloadingTracks: Map<String, Float>,
    focusedTrackUrl: String?,
    onTrackClick: (CatalogTrack, androidx.compose.ui.layout.LayoutCoordinates, androidx.compose.ui.unit.Dp, LayoutMode) -> Unit,
    onTrackDownload: (CatalogTrack) -> Unit,
    onTrackLongPress: (CatalogTrack) -> Unit
) {
    if (layoutMode == LayoutMode.LIST) {
        this.itemsIndexed(
            items = tracks,
            key = { _, track -> track.sourceUrl },
            span = { _, _ -> StaggeredGridItemSpan.FullLine }
        ) { _, track ->
            var itemCoords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }

            CatalogListCard(
                track = track,
                isDownloaded = downloadedSourceUrls.contains(track.sourceUrl.normalizeYoutubeUrl()),
                progress = downloadingTracks[track.id] ?: downloadingTracks[track.sourceUrl],
                isFocused = focusedTrackUrl == track.sourceUrl,
                onClick = { itemCoords?.let { onTrackClick(track, it, 16.dp, LayoutMode.LIST) } },
                onDownload = { onTrackDownload(track) },
                onLongPress = { onTrackLongPress(track) },
                onMore = { onTrackLongPress(track) },
                modifier = Modifier
                    .animateItem()
                    .onGloballyPositioned { itemCoords = it }
            )
        }
    } else {
        this.itemsIndexed(
            items = tracks,
            key = { _, track -> track.sourceUrl },
            span = { _, _ -> StaggeredGridItemSpan.SingleLane }
        ) { _, track ->
            var itemCoords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }

            CatalogGridCard(
                track = track,
                isDownloaded = downloadedSourceUrls.contains(track.sourceUrl.normalizeYoutubeUrl()),
                progress = downloadingTracks[track.id] ?: downloadingTracks[track.sourceUrl],
                isFocused = focusedTrackUrl == track.sourceUrl,
                onClick = { itemCoords?.let { onTrackClick(track, it, 16.dp, LayoutMode.GRID) } },
                onDownload = { onTrackDownload(track) },
                onLongPress = { onTrackLongPress(track) },
                onMore = { onTrackLongPress(track) },
                modifier = Modifier
                    .animateItem()
                    .onGloballyPositioned { itemCoords = it }
            )
        }
    }
}
@Composable
private fun SectionHeader(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 22.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExpressiveSurface(
            modifier = Modifier.size(34.dp),
            shape = RoundedCornerShape(11.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
@Composable
private fun FocusedTrackOverlay(
    track: CatalogTrack,
    offset: Offset,
    size: Size,
    radius: androidx.compose.ui.unit.Dp,
    color: Color,
    layoutMode: LayoutMode,
    isDiscover: Boolean,
    isReturning: Boolean,
    onDismiss: () -> Unit,
    shockwaveSlot: @Composable () -> Unit = {},
) {
    val overlayScaleTarget = if (layoutMode == LayoutMode.LIST) 1.06f else 1.09f

    // Entry starts slightly recessed and resolves cleanly into sharp focus.
    val scale = remember { Animatable(0.95f) }
    val alpha = remember { Animatable(0f) }
    val settle = remember { Animatable(0f) }

    LaunchedEffect(isReturning) {
        if (isReturning) {
            alpha.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
            scale.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        } else {
            settle.snapTo(1f)
            launch {
                scale.animateTo(
                    targetValue = overlayScaleTarget,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
            launch { alpha.animateTo(1f, tween(200, easing = FastOutSlowInEasing)) }
            launch { settle.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }
        }
    }

    val density = LocalDensity.current
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.38f))
            .graphicsLayer { this.alpha = alpha.value }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onDismiss,
            )
    ) {
        // Draw the shockwave ABOVE the dim scrim so it travels vividly across the entire screen.
        shockwaveSlot()
        Box(
            modifier = Modifier
                .offset { IntOffset(offset.x.toInt(), offset.y.toInt()) }
                .size(with(density) { size.width.toDp() }, with(density) { size.height.toDp() })
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    shadowElevation = if (isReturning) 0f else 28.dp.toPx()
                    spotShadowColor = color.copy(alpha = 0.72f)
                    ambientShadowColor = color.copy(alpha = 0.55f)
                    clip = true
                    shape = RoundedCornerShape(radius)
                }
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(radius))
                .border(
                    width = if (isReturning) 0.dp else 1.5.dp,
                    color = color.copy(alpha = if (isReturning) 0f else 0.55f),
                    shape = RoundedCornerShape(radius)
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Focus motion blur: strongest on the first frames,
                        // resolved before the card finishes scaling up.
                        val smear = settle.value
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            if (smear > 0.02f) {
                                val radiusPx = smear * 10.dp.toPx()
                                renderEffect = android.graphics.RenderEffect
                                    .createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
                                    .asComposeRenderEffect()
                            } else {
                                renderEffect = null
                            }
                        }
                    }
            ) {
                if (isDiscover) {
                    FeaturedCarouselItem(
                        track = track,
                        isFocused = true,
                        color = color,
                        staticScale = true,
                        onClick = onDismiss,
                    )
                } else if (layoutMode == LayoutMode.GRID) {
                    CatalogGridCard(
                        track = track,
                        isDownloaded = false,
                        progress = null,
                        isFocused = true,
                        onClick = onDismiss,
                        onDownload = {},
                        onLongPress = {},
                        onMore = {}
                    )
                } else {
                    CatalogListCard(
                        track = track,
                        isDownloaded = false,
                        progress = null,
                        isFocused = true,
                        onClick = onDismiss,
                        onDownload = {},
                        onLongPress = {},
                        onMore = {}
                    )
                }
            }
        }
    }
}

/**
 * A single, quick ripple from the tapped card's bounds.
 *
 * Three coordinated layers announce the lift without becoming decoration:
 * a soft body glow, a bright leading ring, and a slower echo. Everything is
 * eased with a long, decelerating curve so the wave visibly "arrives" rather
 * than snapping out at a linear rate, and the whole gesture is over in ~650ms.
 */
@Composable
private fun FocusShockwave(
    offset: Offset,
    size: Size,
    @Suppress("UNUSED_PARAMETER") radius: androidx.compose.ui.unit.Dp,
    color: Color,
    animationKey: Int,
    onFinished: () -> Unit,
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(animationKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 860,
                easing = CubicBezierEasing(0.16f, 0.78f, 0.24f, 1f),
            ),
        )
        onFinished()
    }

    // Pure drawCircle shockwave: GPU-accelerated, zero rounded-rect tessellation lag,
    // zero per-frame Brush allocations, travels cleanly past every corner of the screen.
    Canvas(modifier = Modifier.fillMaxSize()) {
        val p = progress.value
        if (p >= 1f) return@Canvas

        val cx = offset.x + size.width * 0.5f
        val cy = offset.y + size.height * 0.5f
        val origin = Offset(cx, cy)
        val baseR = minOf(size.width, size.height) * 0.35f
        val maxR = kotlin.math.hypot(this.size.width.toDouble(), this.size.height.toDouble()).toFloat() * 1.05f

        // Hold high visibility through mid-screen before smoothly fading out.
        val fade = (1f - (p * p * 0.95f)).coerceIn(0f, 1f)
        val r1 = baseR + (maxR - baseR) * p

        // 1. Subtle expanding color flash wash behind the wave front.
        drawCircle(
            color = color.copy(alpha = 0.16f * fade),
            radius = r1,
            center = origin
        )

        // 2. Thick, vivid primary shockwave ring traveling the entire screen.
        drawCircle(
            color = color.copy(alpha = 0.95f * fade),
            radius = r1,
            center = origin,
            style = Stroke(width = (10f - 5.5f * p).dp.toPx())
        )

        // 3. Delayed secondary echo ring for flagship optical depth.
        val p2 = ((p - 0.14f) / 0.86f).coerceIn(0f, 1f)
        if (p2 > 0f) {
            val fade2 = (1f - p2 * p2).coerceIn(0f, 1f)
            val r2 = baseR + (maxR - baseR) * p2
            drawCircle(
                color = color.copy(alpha = 0.65f * fade2),
                radius = r2,
                center = origin,
                style = Stroke(width = (5.5f - 3.0f * p2).dp.toPx())
            )
        }

        // 4. Crisp bright inner highlight flash on the first moments of the tap.
        if (p < 0.28f) {
            val q = p / 0.28f
            drawCircle(
                color = Color.White.copy(alpha = 0.55f * (1f - q)),
                radius = baseR + 28.dp.toPx() * q,
                center = origin,
                style = Stroke(width = 3.dp.toPx())
            )
        }
    }
}
@Composable
private fun FeaturedCarousel(
    tracks: List<CatalogTrack>,
    focusedTrackUrl: String?,
    onTrackClick: (CatalogTrack, androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
    onLongClick: (CatalogTrack) -> Unit
) {
    ExpressiveCarousel(
        items = tracks,
        preferredItemWidth = 260.dp,
        itemSpacing = 16.dp,
        modifier = Modifier.fillMaxWidth()
    ) { track ->
        var itemCoords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
        val isFocused = focusedTrackUrl == track.sourceUrl
        
        FeaturedCarouselItem(
            track = track,
            isFocused = isFocused,
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { itemCoords = it }
                .combinedClickable(
                    onClick = { itemCoords?.let { onTrackClick(track, it) } },
                    onLongClick = { onLongClick(track) }
                )
        )
    }
}


@Composable
private fun FeaturedCarouselItem(
    modifier: Modifier = Modifier,
    track: CatalogTrack,
    isFocused: Boolean,
    color: Color = MaterialTheme.colorScheme.primary,
    staticScale: Boolean = false,
    parallaxOffset: Float = 0f,
    onClick: () -> Unit = {},
) {
    val scale by animateFloatAsState(if (isFocused && !staticScale) 1.05f else 1f, label = "featuredScale")
    
    ExpressiveCard(
        onClick = onClick,
        modifier = modifier
            .width(240.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.20f),
        border = if (isFocused) BorderStroke(3.dp, color) else null
    ) {
        Box(modifier = Modifier.clip(RoundedCornerShape(20.dp))) {
            AlbumArtImage(
                url = track.thumbnailUrl,
                seed = track.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.5f)
                    .graphicsLayer { translationX = parallaxOffset },
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.4f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.85f)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Text(
                    text = track.title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium.copy(
                        shadow = androidx.compose.ui.graphics.Shadow(
                            color = Color.Black.copy(alpha = 0.5f),
                            offset = Offset(2f, 2f),
                            blurRadius = 4f
                        )
                    ),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.labelMedium.copy(
                        shadow = androidx.compose.ui.graphics.Shadow(
                            color = Color.Black.copy(alpha = 0.5f),
                            offset = Offset(1f, 1f),
                            blurRadius = 2f
                        )
                    ),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
@Composable
private fun GenreFilterChips(
    selectedGenre: String?,
    onGenreSelected: (String?) -> Unit
) {
    val genres = listOf(
        "Pop", "Hip Hop", "R&B", "Afrobeats", "Amapiano", "Electronic", "Rock", "Jazz", "K-Pop", "Lo-fi"
    )
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
    ) {
        item {
            ExpressiveFilterChip(
                selected = selectedGenre == null,
                onClick = { onGenreSelected(null) },
                label = { Text("All") },
                leadingIcon = { Icon(Icons.Rounded.LibraryMusic, null, modifier = Modifier.size(18.dp)) }
            )
        }
        items(genres) { genre ->
            ExpressiveFilterChip(
                selected = selectedGenre == genre,
                onClick = { onGenreSelected(if (selectedGenre == genre) null else genre) },
                label = { Text(genre) }
            )
        }
    }
}
@Composable
private fun CatalogSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit
) {
    ExpressiveSearchField(
        query = query,
        onQueryChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        placeholder = {
            Text(
                text = "Search artists, songs...",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                ExpressiveIconButton(
                    onClick = onClear,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent
        )
    )
}

@Composable
private fun CatalogGridCard(
    modifier: Modifier = Modifier,
    track: CatalogTrack,
    isDownloaded: Boolean,
    progress: Float?,
    isFocused: Boolean = false,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onLongPress: () -> Unit,
    onMore: () -> Unit
) {
    ExpressiveCard(
        onClick = onClick,
        onLongClick = onLongPress,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f),
        border = if (isFocused) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f))
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp))) {
                AlbumArtImage(
                    url = track.thumbnailUrl,
                    seed = track.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = isDownloaded,
                    enter = fadeIn() + scaleIn(initialScale = 0.8f),
                    exit = fadeOut() + scaleOut(targetScale = 0.8f),
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                ) {
                    ExpressiveSurface(
                        shape = RoundedCornerShape(9.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        tonalElevation = 6.dp
                    ) {
                        Icon(
                            Icons.Rounded.CloudDone,
                            contentDescription = "Downloaded",
                            modifier = Modifier.padding(4.dp).size(13.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                if (!isFocused) {
                    ExpressiveSurface(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                        shape = RoundedCornerShape(9.dp),
                        color = Color.Black.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = formatDuration(track.duration),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Row(modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)) {
                        DownloadButton(
                            isDownloaded = isDownloaded,
                            progress = progress,
                            onDownload = onDownload,
                            compact = true
                        )
                    }
                }
            }
            Spacer(Modifier.height(9.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = track.artist,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(Modifier.height(6.dp))
        }
    }
}
@Composable
private fun CatalogListCard(
    modifier: Modifier = Modifier,
    track: CatalogTrack,
    isDownloaded: Boolean,
    progress: Float?,
    isFocused: Boolean = false,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onLongPress: () -> Unit,
    onMore: () -> Unit
) {
    ExpressiveCard(
        onClick = onClick,
        onLongClick = onLongPress,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        containerColor = if (isFocused) Color.Transparent
        else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f),
        border = if (isFocused) BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.16f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                AlbumArtImage(
                    url = track.thumbnailUrl,
                    seed = track.title,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(13.dp)),
                    contentScale = ContentScale.Crop
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = isDownloaded,
                    enter = fadeIn() + scaleIn(initialScale = 0.8f),
                    exit = fadeOut() + scaleOut(targetScale = 0.8f),
                    modifier = Modifier.align(Alignment.TopStart).offset(x = (-4).dp, y = (-4).dp)
                ) {
                    ExpressiveSurface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        tonalElevation = 6.dp,
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface)
                    ) {
                        Icon(
                            Icons.Rounded.CloudDone,
                            contentDescription = "Downloaded",
                            modifier = Modifier.padding(3.dp).size(10.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        track.artist,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        " · ${formatDuration(track.duration)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1
                    )
                }
            }
            if (!isFocused) {
                Spacer(Modifier.width(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    DownloadButton(
                        isDownloaded = isDownloaded,
                        progress = progress,
                        onDownload = onDownload,
                        compact = true
                    )
                    ExpressiveIconButton(
                        onClick = onMore,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "More actions",
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
@Composable
private fun CompactDurationBadge(duration: Long) {
    ExpressiveSurface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                Icons.Rounded.WifiTethering,
                null,
                modifier = Modifier.size(10.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = formatDuration(duration),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
@Composable
private fun DurationBadge(duration: Long) {
    ExpressiveSurface(
        shape = RoundedCornerShape(8.dp),
        color = Color.Black.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Text(
            text = formatDuration(duration),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold
        )
    }
}


@Composable
private fun DownloadButton(
    isDownloaded: Boolean,
    progress: Float?,
    onDownload: () -> Unit,
    compact: Boolean = false
) {
    AnimatedContent(
        targetState = when {
            isDownloaded -> 2
            progress != null -> 1
            else -> 0
        },
        label = "catalogDownloadButton"
    ) { state ->
        when (state) {
            2 -> ExpressiveSurface(
                modifier = Modifier.size(if (compact) 34.dp else 40.dp),
                shape = RoundedCornerShape(if (compact) 12.dp else 14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.st_CatalogScreen_d11),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(if (compact) 16.dp else 18.dp)
                    )
                }
            }

            1 -> Box(
                modifier = Modifier
                    .size(if (compact) 34.dp else 40.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(if (compact) 12.dp else 14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                com.frerox.toolz.ui.components.ToolzWavyCircularProgressIndicator(
                    progress = { (progress ?: 0f).coerceIn(0f, 1f) },
                    modifier = Modifier.size(if (compact) 24.dp else 28.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    strokeCap = StrokeCap.Round
                )
            }

            else -> ExpressiveIconButton(
                onClick = onDownload,
                modifier = Modifier.size(if (compact) 34.dp else 40.dp),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(
                    Icons.Rounded.FileDownload,
                    contentDescription = stringResource(R.string.st_CatalogScreen_dwn16),
                    modifier = Modifier.size(if (compact) 18.dp else 20.dp)
                )
            }
        }
    }
}
@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    ExpressiveSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.82f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Close, null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(12.dp))
            Text(
                message,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onRetry) { Text(stringResource(R.string.st_CatalogScreen_c3)) }
        }
    }
}
@Composable
private fun HeroSkeleton() {
    val brush = shimmerBrush()
    ExpressiveSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .height(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(brush)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(brush)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .height(16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(brush)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(brush)
                    )
                }
            }
        }
    }
}
@Composable
private fun CatalogAllPageSkeleton(listMode: Boolean) {
    val brush = shimmerBrush()
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Quick Picks header + horizontal carousel skeleton matching live FeaturedCarousel
        SkeletonSectionHeader(brush)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            repeat(2) {
                Box(
                    modifier = Modifier
                        .width(240.dp)
                        .height(176.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(brush)
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        // Trending header + matching row/grid skeleton
        SkeletonSectionHeader(brush)
        CatalogSectionSkeleton(listMode = listMode)

        Spacer(Modifier.height(6.dp))
        // Recommended header + compact row skeleton
        SkeletonSectionHeader(brush)
        RecommendationSkeleton(compact = true)
    }
}

@Composable
private fun SkeletonSectionHeader(brush: Brush) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(brush)
        )
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(brush)
            )
            Box(
                modifier = Modifier
                    .width(84.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(brush)
            )
        }
    }
}

@Composable
private fun CatalogSectionSkeleton(listMode: Boolean) {
    val brush = shimmerBrush()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (listMode) {
            repeat(4) {
                ExpressiveSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.12f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(brush)
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.55f)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(brush)
                            )
                            Spacer(Modifier.height(4.dp)) // Pixel-perfect match for list card
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.3f)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(brush)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(brush)
                        )
                        Spacer(Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                    }
                }
            }
        } else {
            repeat(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(2) {
                        ExpressiveSurface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.12f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(brush)
                                )
                                Spacer(Modifier.height(10.dp)) // Pixel-perfect match for grid card
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.75f)
                                        .height(14.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(brush)
                                )
                                Spacer(Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.45f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(brush)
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
private fun RecommendationSkeleton(compact: Boolean = false) {
    val brush = shimmerBrush()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(if (compact) 2 else 5) {
            ExpressiveSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(brush)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .height(18.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(brush)
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.4f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(brush)
                        )
                    }
                }
            }
        }
    }
}
@Composable
private fun shimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "catalogShimmer")
    val shift by transition.animateFloat(
        initialValue = -1000f,
        targetValue = 2500f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)),
            repeatMode = RepeatMode.Restart
        ),
        label = "catalogShimmerShift"
    )

    return Brush.linearGradient(
        colors = listOf(
            Color.Transparent,
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
            Color.Transparent
        ),
        start = Offset(shift, shift),
        end = Offset(shift + 800f, shift + 800f)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogTrackActionsSheet(
    track: CatalogTrack,
    isDownloaded: Boolean,
    onDismiss: () -> Unit,
    onPlayNow: () -> Unit,
    onPlayNext: () -> Unit,
    onDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenKaraoke: () -> Unit
) {
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumArtImage(
                    url = track.thumbnailUrl,
                    seed = track.title,
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(22.dp)),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExpressiveAssistChip(
                            onClick = {},
                            enabled = false,
                            label = { Text(formatDuration(track.duration)) }
                        )
                        ExpressiveAssistChip(
                            onClick = {},
                            enabled = false,
                            label = { Text(if (isDownloaded) stringResource(R.string.st_CatalogScreen_d11) else stringResource(R.string.st_CatalogScreen_on12)) },
                            leadingIcon = {
                                Icon(
                                    if (isDownloaded) Icons.Rounded.Check else Icons.Rounded.GraphicEq,
                                    null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            ExpressiveDivider()
            Spacer(Modifier.height(8.dp))

            CatalogActionRow(stringResource(R.string.st_CatalogScreen_pn13), Icons.Rounded.PlayArrow, onPlayNow)
            CatalogActionRow(stringResource(R.string.st_CatalogScreen_pnx14), Icons.AutoMirrored.Rounded.QueueMusic, onPlayNext)
            CatalogActionRow(if (isDownloaded) stringResource(R.string.st_CatalogScreen_ds15) else stringResource(R.string.st_CatalogScreen_dwn16), Icons.Rounded.Download, onDownload, enabled = !isDownloaded)
            CatalogActionRow(stringResource(R.string.st_CatalogScreen_atp1), Icons.AutoMirrored.Rounded.PlaylistAdd, onAddToPlaylist)
            CatalogActionRow(stringResource(R.string.st_CatalogScreen_pik17), Icons.Rounded.MicExternalOn, onOpenKaraoke)
        }
    }
}
@Composable
private fun CatalogActionRow(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    ExpressiveCard(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (enabled) 0.95f else 0.55f),
        compactGlass = true
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            Spacer(Modifier.width(14.dp))
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        }
    }
}
@Composable
fun CatalogOnboardingDialog(onDismiss: () -> Unit) {
    ExpressiveAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                ExpressiveSurface(
                    modifier = Modifier.size(78.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Science, null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.st_CatalogScreen_wtc18),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
        },
        text = {
            Text(
                stringResource(R.string.st_CatalogScreen_wtc_desc19),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            ToolzExpressiveButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(stringResource(R.string.st_CatalogScreen_se20), fontWeight = FontWeight.Bold)
            }
        },
        shape = RoundedCornerShape(32.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadOptionsBottomSheet(
    onDismiss: () -> Unit,
    currentFormat: String,
    currentQuality: String,
    onFormatSelected: (String) -> Unit,
    onQualitySelected: (String) -> Unit,
    onStartDownload: () -> Unit
) {
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
                .navigationBarsPadding()
        ) {
            Text(stringResource(R.string.st_CatalogScreen_dwn16), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.st_CatalogScreen_cht1tbs21),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))

            Text(stringResource(R.string.st_CatalogScreen_f22), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("M4A", "OPUS", "MP3").forEachIndexed { index, format ->
                    SegmentedButton(
                        selected = currentFormat == format,
                        onClick = { onFormatSelected(format) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 3)
                    ) {
                        Text(format)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            Text(stringResource(R.string.st_CatalogScreen_q23), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            val qualitySpecs = DownloadQualitySpec.forFormat(currentFormat)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                qualitySpecs.forEach { spec ->
                    val selected = currentQuality == spec.key
                    ExpressiveSurface(
                        onClick = { onQualitySelected(spec.key) },
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExpressiveRadioButton(selected = selected, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${spec.label} · ${spec.bitrateLabel}", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        spec.approxMbPerMin,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    spec.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            if (currentFormat.equals("OPUS", ignoreCase = true)) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Note: Cover art embeds most reliably in M4A and MP3.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(28.dp))

            com.frerox.toolz.ui.components.ToolzExpressiveButton(
                onClick = onStartDownload,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Rounded.Download, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.st_CatalogScreen_sd27), fontWeight = FontWeight.Bold)
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpinningDownloadPopup(
    track: CatalogTrack,
    progress: Float,
    onCancel: () -> Unit,
    onHide: () -> Unit
) {
    val rotation = rememberInfiniteTransition(label = "catalogDownloadRotation")
    val angle by rotation.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2_800, easing = LinearEasing), RepeatMode.Restart),
        label = "catalogDownloadAngle"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
        label = "catalogDownloadProgress"
    )

    ExpressiveAlertDialog(
        onDismissRequest = onHide,
        confirmButton = {},
        title = null,
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    com.frerox.toolz.ui.components.ExpressiveThickWavyCircularProgressIndicator(
                        progress = { animatedProgress },
                        size = 164.dp,
                        strokeWidth = 10.dp,
                    )
                    AlbumArtImage(
                        url = track.thumbnailUrl,
                        seed = track.title,
                        modifier = Modifier
                            .size(128.dp)
                            .clip(CircleShape)
                            .graphicsLayer { rotationZ = angle },
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text(track.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(22.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ToolzOutlinedExpressiveButton(
                        onClick = onCancel,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Text("Cancel")
                    }
                    ToolzExpressiveButton(
                        onClick = onHide,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Text("Hide")
                    }
                }
            }
        },
        shape = RoundedCornerShape(30.dp)
    )
}

private fun formatDuration(millis: Long): String {
    val totalSeconds = millis / 1_000L
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes >= 60) {
        val hours = minutes / 60
        val remainingMinutes = minutes % 60
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, remainingMinutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
    }
}
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveOfflineNotice(
    track: CatalogTrack,
    onDismiss: () -> Unit,
    onPlayOffline: () -> Unit,
    onStreamOnline: () -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExpressiveSurface(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Rounded.CloudDone,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "We noticed…",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "You already have \"${track.title}\" in your offline collection. Would you like to play the local version to save data and battery?",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(24.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    com.frerox.toolz.ui.components.ToolzExpressiveButton(
                        onClick = onPlayOffline,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Play Offline", fontWeight = FontWeight.Bold)
                    }
                    com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton(
                        onClick = onStreamOnline,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Stream Online", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

