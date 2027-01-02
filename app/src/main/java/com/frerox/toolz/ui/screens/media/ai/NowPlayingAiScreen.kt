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

package com.frerox.toolz.ui.screens.media.ai

import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import com.frerox.toolz.ui.screens.media.RevampedNowPlayingBackground
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AlignHorizontalLeft
import androidx.compose.material.icons.automirrored.rounded.AlignHorizontalRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader as AndroidShader
import androidx.compose.ui.util.lerp
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.frerox.toolz.data.ai.AiSettingsHelper
import com.frerox.toolz.ui.components.AlbumArtImage
import com.frerox.toolz.ui.components.LargeExpressiveShape
import com.frerox.toolz.ui.components.SmallExpressiveShape
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzExpressiveIconButton
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.KaraokeMicIcon
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import com.frerox.toolz.ui.screens.media.BreathingDotsIndicator
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.util.VibrationManager
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveDropdownMenu
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface

// ─────────────────────────────────────────────────────────────────────────────
// Root Sheet
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingAiBottomSheet(
    viewModel: NowPlayingAiViewModel,
    onDismiss: () -> Unit,
    vibrationManager: VibrationManager,
    onSeek: (Long) -> Unit = {},
    onPlayRecommendation: (AiRecommendation) -> Unit = {},
    onToggleKaraoke: () -> Unit = {},
    onSetMutedByAi: (Boolean) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    
    // Connect the volume callback
    LaunchedEffect(Unit) {
        viewModel.onSetMutedByAi = onSetMutedByAi
    }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = Color.Transparent,
        contentWindowInsets = { WindowInsets(0) },
        dragHandle = null,
        blurBehind = liquidGlassEnabled,
        // The glass sheet already carries depth; a lighter scrim keeps the
        // now-playing artwork present instead of turning the backdrop into mud.
        scrimColor = Color.Black.copy(alpha = if (liquidGlassEnabled) 0.42f else 0.65f)
    ) {
        NowPlayingAiContent(
            uiState = uiState,
            viewModel = viewModel,
            onDismiss = onDismiss,
            vibrationManager = vibrationManager,
            onSeek = onSeek,
            onPlayRecommendation = onPlayRecommendation,
            onToggleKaraoke = onToggleKaraoke,
            onSetMutedByAi = onSetMutedByAi
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Content shell
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun NowPlayingAiContent(
    uiState: NowPlayingAiUiState,
    viewModel: NowPlayingAiViewModel,
    onDismiss: () -> Unit,
    vibrationManager: VibrationManager,
    onSeek: (Long) -> Unit = {},
    onPlayRecommendation: (AiRecommendation) -> Unit = {},
    onToggleKaraoke: () -> Unit = {},
    onSetMutedByAi: (Boolean) -> Unit = {}
) {
    val performanceMode = LocalPerformanceMode.current
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val glassConfig = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current
    val useSheetGlassScope = liquidGlassEnabled && !performanceMode && !glassConfig.performanceMode
    val sheetShape = RoundedCornerShape(topStart = 44.dp, topEnd = 44.dp)

    LaunchedEffect(uiState.isAiEnabled) {
        if (!uiState.isAiEnabled && uiState.selectedTab != AiTab.Lyrics) {
            viewModel.selectTab(AiTab.Lyrics)
        }
    }

    val sheetBody: @Composable () -> Unit = {
    RevampedNowPlayingBackground(
        artworkUri = uiState.currentSong?.coverUrl,
        performanceMode = performanceMode,
        modifier = Modifier
            .fillMaxSize()
            .clip(sheetShape)
    ) {
        var showLyricsArchSheet by remember { mutableStateOf(false) }

        if (showLyricsArchSheet) {
            LyricsArchitectureSheet(onDismiss = { showLyricsArchSheet = false })
        }

        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            AiHeader(
                uiState = uiState,
                onTabSelected = {
                    vibrationManager.vibrateClick()
                    viewModel.selectTab(it)
                },
                onRefresh = {
                    vibrationManager.vibrateClick()
                    viewModel.refreshCurrentTab()
                },
                onOpenLyricsInfo = {
                    showLyricsArchSheet = true
                },
                onDismiss = onDismiss,
                onToggleKaraoke = onToggleKaraoke
            )

            Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = uiState.selectedTab,
                    transitionSpec = {
                        if (performanceMode) {
                            fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                        } else {
                            val dir = if (targetState.index > initialState.index) 1 else -1
                            (fadeIn(tween(280)) + slideInHorizontally(
                                spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                            ) { dir * it / 3 })
                                .togetherWith(
                                    fadeOut(tween(180)) + slideOutHorizontally(
                                        spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                                    ) { -dir * it / 3 }
                                )
                        }
                    },
                    label = "AiTabContent"
                ) { tab ->
                    when (tab) {
                        AiTab.Lyrics     -> LyricsTab(uiState.lyricsState, viewModel, vibrationManager, uiState.performanceMode, onSeek)
                        AiTab.MoreInfo   -> MoreInfoTab(uiState.moreInfoState, uiState.isGroqKeyMissing, viewModel::saveGroqKey)
                        AiTab.MusicTaste -> TasteTab(uiState.tasteState, uiState.isGroqKeyMissing, viewModel::saveGroqKey, onRecommendationClick = onPlayRecommendation)
                    }
                }
            }
        }
    }
    }
    if (useSheetGlassScope) {
        val gravityAngle = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassGravityAngle.current
        com.frerox.toolz.ui.liquidglass.engine.GlassScope(
            modifier = Modifier.fillMaxSize().clip(sheetShape),
            appearance = with(glassConfig) {
                com.frerox.toolz.ui.liquidglass.engine.GlassAppearance().let { base ->
                    val scale = (refractionDp / com.frerox.toolz.ui.liquidglass.LiquidGlassDefaults.REFRACTION_DP).coerceIn(0.25f, 2.25f)
                    base.copy(
                        strength = (base.strength * scale).coerceIn(18f, 160f),
                        aberration = (base.aberration * scale).coerceIn(0f, 40f),
                        blurRadius = 1.5.dp,
                        lightAngleDeg = gravityAngle,
                    )
                }
            },
        ) {
            sheetBody()
        }
    } else {
        sheetBody()
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Header
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun AiHeader(
    uiState: NowPlayingAiUiState,
    onTabSelected: (AiTab) -> Unit,
    onRefresh: () -> Unit,
    onOpenLyricsInfo: () -> Unit = {},
    onDismiss: () -> Unit,
    onToggleKaraoke: () -> Unit = {}
) {
    val performanceMode = LocalPerformanceMode.current
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val glassBackdrop = LocalLiquidGlassBackdrop.current
    Column(modifier = Modifier.padding(top = 14.dp)) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                ExpressiveSurface(
                    modifier = Modifier.size(38.dp),
                    shape = RoundedCornerShape(13.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "Music Overview",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    AnimatedContent(targetState = uiState.isReconnecting, label = "micStatus") { reconnecting ->
                        if (reconnecting) {
                            Text(
                                stringResource(R.string.st_NowPlayingAiScreen_rm2),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Black
                            )
                        } else {
                            Text(
                                stringResource(R.string.st_NowPlayingAiScreen_pf3),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ToolzExpressiveIconButton(
                    onClick = onOpenLyricsInfo,
                    modifier = Modifier.size(40.dp),
                    shape = SmallExpressiveShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = "Lyrics information",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }

                ToolzExpressiveIconButton(
                    onClick = onRefresh,
                    modifier = Modifier.size(40.dp),
                    shape = SmallExpressiveShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.st_NowPlayingAiScreen_r4),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                ToolzExpressiveIconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(40.dp),
                    shape = SmallExpressiveShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        val tabs = remember(uiState.isAiEnabled) {
            if (uiState.isAiEnabled) {
                listOf(AiTab.Lyrics, AiTab.MoreInfo, AiTab.MusicTaste)
            } else {
                listOf(AiTab.Lyrics)
            }
        }
        val tabRail: @Composable RowScope.() -> Unit = {
            tabs.forEach { tab ->
                val isSelected = uiState.selectedTab == tab
                val weight by animateFloatAsState(
                    if (isSelected) 1.25f else 1f,
                    if (performanceMode) snap() else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                    label = "aiTabW"
                )
                ExpressiveSurface(
                    onClick = { onTabSelected(tab) },
                    modifier = Modifier
                        .weight(weight)
                        .height(44.dp),
                    shape = SmallExpressiveShape,
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else Color.Transparent
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(
                                imageVector = when (tab) {
                                    AiTab.Lyrics     -> Icons.Rounded.Lyrics
                                    AiTab.MoreInfo   -> Icons.AutoMirrored.Rounded.MenuBook
                                    AiTab.MusicTaste -> Icons.Rounded.Recommend
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                            AnimatedVisibility(
                                visible = isSelected,
                                enter = fadeIn(tween(180)) + expandHorizontally(tween(220, easing = FastOutSlowInEasing)),
                                exit  = fadeOut(tween(100)) + shrinkHorizontally(tween(180, easing = FastOutSlowInEasing))
                            ) {
                                Text(
                                    tab.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    letterSpacing = 0.3.sp
                                )
                            }
                        }
                    }
                }
            }
        }
        if (liquidGlassEnabled && glassBackdrop != null) {
            GlassCard(
                backdrop = glassBackdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(52.dp),
                shape = LargeExpressiveShape,
                tint = MaterialTheme.colorScheme.surface.copy(alpha = 0.10f)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = tabRail
                )
            }
        } else {
            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(52.dp),
                shape = LargeExpressiveShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = tabRail
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        ExpressiveDivider(modifier = Modifier.alpha(0.06f))
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Lyrics Tab
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun LyricsTab(
    state: AiLyricsState,
    viewModel: NowPlayingAiViewModel,
    vibrationManager: VibrationManager,
    performanceMode: Boolean = LocalPerformanceMode.current,
    onSeek: (Long) -> Unit = {}
) {
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val playbackPosition by viewModel.playbackPositionMs.collectAsState()
    val listState = rememberLazyListState()

    val syncedPosition = playbackPosition + 250L

    val currentLineIndex by remember(syncedPosition, state.syncedLyrics) {
        derivedStateOf {
            if (state.isSynced && state.syncedLyrics.isNotEmpty()) {
                state.syncedLyrics.indexOfLast { it.timeMs <= syncedPosition }.coerceAtLeast(0)
            } else -1
        }
    }

    val isAutoScrollInFlight = remember { mutableStateOf(false) }
    val customFonts by viewModel.customFonts.collectAsState()
    val downloadedFonts by viewModel.downloadedFontIds.collectAsState()
    val resolvedLyricsFontFamily = remember(state.lyricsFontId, customFonts, downloadedFonts) {
        viewModel.resolveLyricsFontFamily(state.lyricsFontId, customFonts)
    }

    LaunchedEffect(Unit) {
        if (state.isAutoScrollEnabled && currentLineIndex >= 0) {
            isAutoScrollInFlight.value = true
            listState.scrollToItem(index = currentLineIndex, scrollOffset = -250)
            isAutoScrollInFlight.value = false
        }
    }

    LaunchedEffect(currentLineIndex, state.isAutoScrollEnabled, state.alwaysSync) {
        val shouldScroll = state.isAutoScrollEnabled || state.alwaysSync
        if (shouldScroll && currentLineIndex >= 0) {
            isAutoScrollInFlight.value = true
            if (performanceMode) {
                listState.scrollToItem(
                    index = currentLineIndex,
                    scrollOffset = -250
                )
            } else {
                listState.animateScrollToItem(
                    index = currentLineIndex,
                    scrollOffset = -250
                )
            }
            isAutoScrollInFlight.value = false
        }
    }

    val isScrolling = listState.isScrollInProgress
    LaunchedEffect(isScrolling) {
        if (isScrolling && !isAutoScrollInFlight.value && state.isAutoScrollEnabled && !state.alwaysSync) {
            viewModel.onManualScroll()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            state.isLoading -> AiShimmerLyrics()

            state.lyrics.isEmpty() || state.lyrics == "Lyrics not found." ->
                AiEmptyState(
                    icon = Icons.Rounded.Lyrics,
                    message = stringResource(R.string.st_NowPlayingAiScreen_nlf5),
                    sub = stringResource(R.string.st_NowPlayingAiScreen_trtfl6)
                )

            state.isSynced -> {
                AnimatedContent(
                    targetState = state.layout,
                    transitionSpec = {
                         fadeIn(tween(500), initialAlpha = 0.1f) togetherWith fadeOut(tween(400))
                    },
                    label = "lyricLayoutAnim"
                ) { layout ->
                        val lyricsWithStops = remember(state.syncedLyrics) {
                        if (state.syncedLyrics.isEmpty()) return@remember emptyList<LyricsLine>()
                        
                        val result = mutableListOf<LyricsLine>()
                        for (i in 0 until state.syncedLyrics.size - 1) {
                            result.add(state.syncedLyrics[i])
                            val currentLineEnd = state.syncedLyrics[i].timeMs + 4000L 
                            val nextLineStart = state.syncedLyrics[i+1].timeMs
                            if (nextLineStart - currentLineEnd > 6000L) {
                                result.add(LyricsLine(
                                    timeMs = currentLineEnd + 1000L,
                                    content = "[STOP_INDICATOR]",
                                    words = emptyList()
                                ))
                            }
                        }
                        result.add(state.syncedLyrics.last())
                        result
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .fadingEdges(top = 72.dp, bottom = 100.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 80.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                        horizontalAlignment = when (layout) {
                            LyricsLayout.LEFT -> Alignment.Start
                            LyricsLayout.CENTER -> Alignment.CenterHorizontally
                            LyricsLayout.RIGHT -> Alignment.End
                        }
                    ) {
                        itemsIndexed(lyricsWithStops) { index, line ->
                            val isCurrent = remember(currentLineIndex, lyricsWithStops, index) {
                                if (currentLineIndex < 0) false
                                else {
                                    val originalLine = state.syncedLyrics.getOrNull(currentLineIndex)
                                    originalLine != null && line.timeMs == originalLine.timeMs && line.content == originalLine.content
                                }
                            }

                            SyncedLyricLine(
                                line = line,
                                isCurrent = isCurrent,
                                playbackPosition = syncedPosition,
                                alignment = when (layout) {
                                    LyricsLayout.LEFT -> TextAlign.Start
                                    LyricsLayout.CENTER -> TextAlign.Center
                                    LyricsLayout.RIGHT -> TextAlign.End
                                },
                                performanceMode = performanceMode,
                                isSeekEnabled = state.isSeekEnabled,
                                onClick = {
                                    vibrationManager.vibrateClick()
                                    viewModel.updateProgress(line.timeMs)
                                    onSeek(line.timeMs)
                                },
                                font = state.fontFamily,
                                resolvedFontFamily = resolvedLyricsFontFamily,
                                isWordSyncEnabled = state.isWordSyncEnabled
                            )
                        }
                    }
                }
            }

            else -> {
                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .fadingEdges(top = 32.dp, bottom = 80.dp)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    MarkdownText(
                        markdown = state.lyrics,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            lineHeight = 32.sp,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                            textAlign = TextAlign.Center
                        )
                    )
                    Spacer(Modifier.height(120.dp))
                }
            }
        }

        if (!state.isLoading && state.isSynced && !state.alwaysSync) {
            val fabScale by animateFloatAsState(
                if (state.isAutoScrollEnabled) 1f else 1.04f,
                spring(Spring.DampingRatioMediumBouncy),
                label = "fabScale"
            )
            ToolzExpressiveButton(
                onClick = {
                    vibrationManager.vibrateClick()
                    viewModel.toggleAutoScroll()
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 22.dp, bottom = 22.dp)
                    .height(56.dp)
                    .scale(fabScale),
                shape = LargeExpressiveShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isAutoScrollEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (state.isAutoScrollEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                ),
                contentPadding = PaddingValues(horizontal = 20.dp)
            ) {
                Crossfade(state.isAutoScrollEnabled, animationSpec = tween(220), label = "syncIcon") { active ->
                    Icon(
                        if (active) Icons.Rounded.Sync else Icons.Rounded.SyncDisabled,
                        null,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    if (state.isAutoScrollEnabled) stringResource(R.string.st_NowPlayingAiScreen_s7) else stringResource(R.string.st_NowPlayingAiScreen_m8),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun SyncedLyricLine(
    line: LyricsLine,
    isCurrent: Boolean,
    playbackPosition: Long,
    alignment: TextAlign,
    performanceMode: Boolean = LocalPerformanceMode.current,
    onClick: () -> Unit = {},
    isSeekEnabled: Boolean = true,
    font: LyricsFont = LyricsFont.SANS_SERIF,
    resolvedFontFamily: androidx.compose.ui.text.font.FontFamily? = null,
    isWordSyncEnabled: Boolean = true
) {
    val lineAlpha by animateFloatAsState(
        if (isCurrent) 1f else 0.35f,
        if (performanceMode) snap() else tween(350),
        label = "lineAlpha"
    )

    val fontFamily = resolvedFontFamily ?: font.toFontFamily()

    val primary = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        if (isPressed && isSeekEnabled) 0.96f else 1f,
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )

    if (line.words.isNotEmpty() && isWordSyncEnabled) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                    alpha = lineAlpha
                }
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {},
                    onLongClick = if (isSeekEnabled) onClick else null
                ),
            horizontalArrangement = when (alignment) {
                TextAlign.Start -> Arrangement.Start
                TextAlign.Center -> Arrangement.Center
                TextAlign.End -> Arrangement.End
                else -> Arrangement.Center
            },
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            line.words.forEach { word ->
                WordView(
                    word = word,
                    playbackPosition = playbackPosition,
                    isLineCurrent = isCurrent,
                    performanceMode = performanceMode,
                    fontFamily = fontFamily
                )
            }
        }
    } else if (line.content == "[STOP_INDICATOR]") {
        BreathingDotsIndicator(
            isActive = isCurrent,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            activeColor = primary,
            inactiveColor = dim
        )
    } else {
        val animFrac by animateFloatAsState(
            if (isCurrent) 1f else 0f,
            if (performanceMode) snap() else tween(550),
            label = "lineAnim"
        )
        val color = if (performanceMode) (if (isCurrent) primary else dim) else lerpColor(dim, primary, animFrac)
        val scale by animateFloatAsState(
            if (isCurrent) 1.05f else 1f,
            if (performanceMode) snap() else spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow),
            label = "lineScale"
        )
        Text(
            text = line.content,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Black,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                textAlign = alignment,
                fontFamily = fontFamily
            ),
            color = color,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale * pressScale
                    scaleY = scale * pressScale
                    alpha = lineAlpha
                }
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {},
                    onLongClick = if (isSeekEnabled) onClick else null
                )
        )
    }
}

@Composable
fun WordView(
    word: LyricsWord,
    playbackPosition: Long,
    isLineCurrent: Boolean,
    performanceMode: Boolean = LocalPerformanceMode.current,
    fontFamily: androidx.compose.ui.text.font.FontFamily = androidx.compose.ui.text.font.FontFamily.Default
) {
    val isActive = playbackPosition in word.startTimeMs..(word.startTimeMs + word.durationMs)
    val isPast = playbackPosition > (word.startTimeMs + word.durationMs)
    
    val animFrac by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = if (performanceMode) snap() else spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "wordAnim"
    )

    val isLight = !isSystemInDarkTheme()
    val highlightColor = if (isLight) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 1f)
    }
    
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    val pastColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f) 

    val baseColor = if (isPast) pastColor else dim
    val color = if (performanceMode) (if (isActive) highlightColor else baseColor) else lerpColor(baseColor, highlightColor, animFrac)
    val wordScale = 1f + (0.05f * animFrac)

    Text(
        text = word.word + " ",
        style = MaterialTheme.typography.headlineSmall.copy(
            fontWeight = FontWeight.Black,
            fontSize = 32.sp,
            letterSpacing = if (performanceMode) (-1.2).sp else ((-1.2).sp * (0.85f + 0.15f * animFrac)),
            lineHeight = 42.sp,
            fontFamily = fontFamily
        ),
        color = color,
        modifier = Modifier
            .graphicsLayer {
                scaleX = wordScale
                scaleY = wordScale
                if (!performanceMode) {
                    translationY = -1.5.dp.toPx() * animFrac
                }
            }
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// More Info Tab
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun MoreInfoTab(state: AiMoreInfoState, isKeyMissing: Boolean, onSaveKey: (String) -> Unit) {
    if (isKeyMissing) {
        GroqApiKeySetupUI(onSaveKey = onSaveKey)
        return
    }

    when {
        state.isLoading -> AiShimmerInfo()

        state.artistVitals.isEmpty() && state.songMeaning.isEmpty() ->
            AiEmptyState(
                icon = Icons.AutoMirrored.Rounded.MenuBook,
                message = "No insights yet",
                sub = "Tap Refresh to generate insights"
            )

        else -> Column(
            modifier = Modifier
                .fillMaxSize()
                .run {
                    if (state.isLoading) this
                    else fadingEdges(top = 20.dp, bottom = 40.dp)
                }
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (state.artistVitals.isNotEmpty()) {
                InfoCard(
                    title = stringResource(R.string.st_NowPlayingAiScreen_ah26),
                    content = state.artistVitals,
                    icon = Icons.Rounded.Person,
                    accentColor = MaterialTheme.colorScheme.primary
                )
            }
            if (state.songMeaning.isNotEmpty()) {
                InfoCard(
                    title = stringResource(R.string.st_NowPlayingAiScreen_dm27),
                    content = state.songMeaning,
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    accentColor = MaterialTheme.colorScheme.secondary
                )
            }
            Spacer(Modifier.height(60.dp))
        }
    }
}

@Composable
fun InfoCard(title: String, content: String, icon: ImageVector, accentColor: Color) {
    ExpressiveSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.18f))
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExpressiveSurface(
                    modifier = Modifier.size(38.dp),
                    shape = RoundedCornerShape(13.dp),
                    color = accentColor.copy(alpha = 0.12f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = accentColor, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    title.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.2.sp,
                    color = accentColor
                )
            }
            Spacer(Modifier.height(16.dp))
            ExpressiveDivider(modifier = Modifier.alpha(0.07f))
            Spacer(Modifier.height(16.dp))
            Text(
                text = content,
                style = MaterialTheme.typography.bodyMedium.copy(
                    lineHeight = 26.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                )
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Taste / Recommendations Tab
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun TasteTab(
    state: AiTasteState,
    isKeyMissing: Boolean,
    onSaveKey: (String) -> Unit,
    onRecommendationClick: (AiRecommendation) -> Unit = {}
) {
    if (isKeyMissing) {
        GroqApiKeySetupUI(onSaveKey = onSaveKey)
        return
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val scrollState = rememberScrollState()
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(bottom = 80.dp)
    ) {
        // Section 1: Curated For You
        RecommendationSection(
            title = stringResource(R.string.st_NowPlayingAiScreen_cfy28),
            subtitle = stringResource(R.string.st_NowPlayingAiScreen_botvots29),
            icon = Icons.Rounded.Recommend,
            accentColor = MaterialTheme.colorScheme.primary,
            isLoading = state.isLoadingCurated,
            recommendations = state.curatedRecommendations,
            onRecommendationClick = onRecommendationClick,
            context = context
        )

        Spacer(Modifier.height(12.dp))

        // Section 2: Same Artist
        RecommendationSection(
            title = stringResource(R.string.st_NowPlayingAiScreen_mfa30),
            subtitle = stringResource(R.string.st_NowPlayingAiScreen_stbtsc31),
            icon = Icons.Rounded.Person,
            accentColor = MaterialTheme.colorScheme.secondary,
            isLoading = state.isLoadingArtist,
            recommendations = state.artistRecommendations,
            onRecommendationClick = onRecommendationClick,
            context = context
        )
    }
}

@Composable
private fun RecommendationSection(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    isLoading: Boolean,
    recommendations: List<AiRecommendation>,
    onRecommendationClick: (AiRecommendation) -> Unit,
    context: android.content.Context
) {
    Column {
        Row(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExpressiveSurface(
                modifier = Modifier.size(34.dp), 
                shape = RoundedCornerShape(12.dp), 
                color = accentColor.copy(alpha = 0.15f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = accentColor, modifier = Modifier.size(18.dp))
                }
            }
            Column {
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.5.sp,
                    color = accentColor
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        when {
            isLoading -> AiShimmerTaste()
            recommendations.isEmpty() -> {
                Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.st_NowPlayingAiScreen_nrf32),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                }
            }
            else -> LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(recommendations) { rec ->
                    RecommendationCard(
                        rec = rec, 
                        onPlay = { onRecommendationClick(rec) },
                        onViewOnYouTube = {
                            rec.videoId?.let { id ->
                                val intent = android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://www.youtube.com/watch?v=$id")
                                )
                                context.startActivity(intent)
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecommendationCard(
    rec: AiRecommendation, 
    onPlay: () -> Unit,
    onViewOnYouTube: () -> Unit = {}
) {
    var showMenu by remember { mutableStateOf(false) }

    Box {
        ExpressiveSurface(
            modifier = Modifier
                .width(260.dp)
                .height(300.dp)
                .combinedClickable(
                    onClick = onPlay,
                    onLongClick = { showMenu = true }
                ),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceColorAtElevation(4.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = rec.thumbnailUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.15f)
                        .blur(20.dp),
                    contentScale = ContentScale.Crop,
                    error = painterResource(android.R.drawable.ic_media_play)
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                )
                            )
                        )
                )

                Column(modifier = Modifier.padding(22.dp)) {
                    ExpressiveSurface(
                        modifier = Modifier.size(80.dp),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shadowElevation = 8.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AlbumArtImage(
                                url = rec.thumbnailUrl,
                                seed = rec.title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                                iconSize = 32.dp
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    Text(
                        rec.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        rec.artist.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(14.dp))
                    ExpressiveDivider(modifier = Modifier.alpha(0.07f))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        rec.explanation,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                ExpressiveSurface(
                    onClick = onPlay,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .size(48.dp)
                        .bouncyClick {},
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 6.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        ExpressiveDropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.st_NowPlayingAiScreen_pn33), fontWeight = FontWeight.SemiBold) },
                onClick = {
                    showMenu = false
                    onPlay()
                },
                leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) }
            )
            if (rec.videoId != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.st_NowPlayingAiScreen_voyt34), fontWeight = FontWeight.SemiBold) },
                    onClick = {
                        showMenu = false
                        onViewOnYouTube()
                    },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Utilities
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun MarkdownText(markdown: String, style: androidx.compose.ui.text.TextStyle) {
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val annotated = remember(markdown, primary, onSurface) {
        parseMarkdown(markdown, primary, onSurface)
    }
    Text(
        text = annotated,
        style = style,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center
    )
}

fun parseMarkdown(text: String, primaryColor: Color, onSurfaceColor: Color): AnnotatedString =
    buildAnnotatedString {
        text.split("\n").forEachIndexed { i, line ->
            when {
                line.startsWith("# ") -> withStyle(SpanStyle(fontWeight = FontWeight.Black, fontSize = 24.sp, color = primaryColor)) {
                    append(line.drop(2))
                }
                line.startsWith("## ") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 19.sp)) {
                    append(line.drop(3))
                }
                else -> {
                    line.split("**").forEachIndexed { j, part ->
                        if (j % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Black, color = onSurfaceColor)) {
                            appendInlineItalic(part)
                        } else appendInlineItalic(part)
                    }
                }
            }
            if (i < text.split("\n").size - 1) append("\n")
        }
    }

private fun AnnotatedString.Builder.appendInlineItalic(text: String) {
    text.split("*").forEachIndexed { i, part ->
        if (i % 2 == 1) withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(part) }
        else append(part)
    }
}

@Composable
fun AiShimmerLyrics() {
    Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val widths = listOf(0.4f, 0.85f, 0.6f, 0.9f, 0.5f, 0.78f, 0.45f, 0.88f, 0.55f, 0.72f)
        widths.forEach { w ->
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth(w)
                    .height(26.dp)
                    .clip(RoundedCornerShape(13.dp))
            )
        }
    }
}

@Composable
fun AiShimmerInfo() {
    Column(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        repeat(2) {
            ShimmerBox(
                Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(28.dp))
            )
        }
    }
}

@Composable
fun AiShimmerTaste() {
    Row(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        repeat(2) {
            ShimmerBox(
                Modifier
                    .size(260.dp, 300.dp)
                    .clip(RoundedCornerShape(32.dp))
            )
        }
    }
}

@Composable
fun ShimmerBox(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.04f,
        targetValue = 0.13f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "shimmerA"
    )
    Box(modifier = modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)))
}

@Composable
fun AiEmptyState(
    icon: ImageVector,
    message: String,
    sub: String
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(40.dp)
        ) {
            ExpressiveSurface(
                modifier = Modifier.size(72.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                }
            }
            Text(
                message,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                textAlign = TextAlign.Center
            )
            Text(
                sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun AiSparkleButton(onClick: () -> Unit) {
    val performanceMode = LocalPerformanceMode.current
    if (performanceMode) {
        ExpressiveSurface(
            onClick = onClick,
            modifier = Modifier.size(46.dp).bouncyClick {},
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            shadowElevation = 0.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp))
            }
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "sparkle")
    val glowScale by transition.animateFloat(
        1f, 1.22f,
        infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "sScale"
    )
    val glowAlpha by transition.animateFloat(
        0.08f, 0.28f,
        infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "sAlpha"
    )

    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .scale(glowScale)
                .alpha(glowAlpha)
                .background(
                    Brush.radialGradient(listOf(MaterialTheme.colorScheme.primary, Color.Transparent)),
                    CircleShape
                )
        )
        ExpressiveSurface(
            onClick = onClick,
            modifier = Modifier.size(46.dp).bouncyClick {},
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            shadowElevation = 6.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp))
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

@Composable
fun GroqApiKeySetupUI(
    onSaveKey: (String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var key by remember { mutableStateOf("") }
    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ExpressiveSurface(
            modifier = Modifier.size(64.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.Key,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        Text(
            stringResource(R.string.st_NowPlayingAiScreen_gkr19),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp
        )

        Text(
            stringResource(R.string.st_NowPlayingAiScreen_gkr_desc20),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        ExpressiveOutlinedTextField(
            value = key,
            onValueChange = { key = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.st_NowPlayingAiScreen_gak21)) },
            placeholder = { Text(stringResource(R.string.st_NowPlayingAiScreen_gak_hint22)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            )
        )

        com.frerox.toolz.ui.components.ToolzExpressiveButton(
            onClick = { if (key.isNotBlank()) onSaveKey(key) },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            enabled = key.isNotBlank()
        ) {
            Text(stringResource(R.string.st_NowPlayingAiScreen_sak23), fontWeight = FontWeight.Bold)
        }

        com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
            onClick = {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://console.groq.com/keys"))
                context.startActivity(intent)
            }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.st_NowPlayingAiScreen_gkfcgc24), fontWeight = FontWeight.Bold)
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
            }
        }

        Spacer(Modifier.height(8.dp))
        ExpressiveDivider(modifier = Modifier.alpha(0.1f))
        Spacer(Modifier.height(8.dp))

        Text(
            stringResource(R.string.st_NowPlayingAiScreen_hts25),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.primary
        )

        val steps = AiSettingsHelper.tutorials["Groq"] ?: emptyList()
        steps.forEachIndexed { index, step ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressiveSurface(
                    modifier = Modifier.size(24.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    step,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    }
}
