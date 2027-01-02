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

package com.frerox.toolz.ui.screens.media.sections

import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R
import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.annotation.OptIn as AnnotationOptIn
import androidx.media3.common.util.UnstableApi
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import coil3.compose.AsyncImage
import com.frerox.toolz.data.music.MusicTrack
import com.frerox.toolz.ui.components.*
import com.frerox.toolz.ui.screens.media.MusicUiState
import com.frerox.toolz.ui.screens.media.ai.*
import com.frerox.toolz.ui.screens.media.rememberDynamicColors
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import java.util.Locale

// ─────────────────────────────────────────────────────────────────────────────
// Bottom Bar (MiniPlayer + TabRow)
// ─────────────────────────────────────────────────────────────────────────────

@AnnotationOptIn(UnstableApi::class)
@Composable
fun ScreenBottomBar(
    state: MusicUiState,
    aiState: NowPlayingAiUiState,
    playbackPositionFlow: StateFlow<Long>,
    duration: Long,
    currentTab: Int,
    downloadCount: Int,
    avgDownloadProgress: Float,
    onTabChange: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    onLongClickMiniPlayer: () -> Unit,
    onExpand: () -> Unit,
    isOnline: Boolean,
    isResolving: Boolean = false,
    lyricsFontFamily: FontFamily? = null
) {
    // Do NOT collect playbackPositionFlow here — only MiniPlayer needs it, so
    // PillTabRow never recomposes at 60Hz during synced lyrics playback.

    // NOTE: no animateContentSize here on purpose. The outer Column holds both
    // the MiniPlayer (which grows when expanded to show lyrics) and the PillTabRow
    // dock below it. Animating this container's size with a different spec than the
    // inner lyrics expandVertically made the dock dip downwards first and then rise
    // with the mini player. Without it, the dock stays pinned to the bottom and the
    // mini player grows upwards — the inner AnimatedVisibility already animates.
    Column(modifier = Modifier.navigationBarsPadding()) {
        // MiniPlayer
        AnimatedVisibility(
            visible = state.currentTrack != null || isResolving,
            enter = fadeIn(tween(300)) + slideInVertically(
                animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow),
                initialOffsetY = { it }
            ),
            exit = fadeOut(tween(200)) + slideOutVertically(
                animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow),
                targetOffsetY = { it }
            )
        ) {
            val trackToDisplay = state.currentTrack ?: MusicTrack(
                uri = "loading",
                title = if (isResolving) stringResource(R.string.st_MusicPlayerScreen_rs1) else stringResource(R.string.st_MusicPlayerScreen_ls2),
                artist = "Catalog",
                album = "Online",
                duration = 0
            )

            MiniPlayer(
                track = trackToDisplay,
                isPlaying = state.isPlaying,
                progressFlow = playbackPositionFlow,
                duration = duration,
                onTogglePlay = onTogglePlay,
                onNext = onNext,
                onPrevious = onPrevious,
                onClick = onOpenFullPlayer,
                onLongClick = onLongClickMiniPlayer,
                onExpand = onExpand,
                isExpanded = aiState.isExpandedPill,
                lyricsState = aiState.lyricsState,
                rotationEnabled = state.rotationEnabled,
                artShape = state.artShape,
                downloadCount = downloadCount,
                avgDownloadProgress = avgDownloadProgress,
                isResolving = isResolving,
                lyricsFontFamily = lyricsFontFamily
            )
        }

        // M3 ExpressiveNavigationBar
        val tabItems = remember(state.isOnline, downloadCount, state.karaokeEnabled) {
            listOfNotNull(
                "Tracks" to Icons.Rounded.MusicNote,
                "Library" to Icons.AutoMirrored.Rounded.PlaylistPlay,
                if (state.karaokeEnabled) "Karaoke" to Icons.Rounded.MicExternalOn else null,
                if (state.isOnline) ("Catalog" to (if (downloadCount > 0) Icons.Rounded.CloudDownload else Icons.Rounded.Cloud)) else null
            )
        }

        PillTabRow(
            tabItems = tabItems,
            selectedTab = currentTab.coerceAtMost(tabItems.size - 1),
            onTabChange = {
                if (it < tabItems.size) onTabChange(it)
            }
        )
    }
}

@Composable
private fun PillTabRow(
    tabItems: List<Pair<String, ImageVector>>,
    selectedTab: Int,
    onTabChange: (Int) -> Unit
) {
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val backdrop = LocalLiquidGlassBackdrop.current
    val performanceMode = LocalPerformanceMode.current
    val glassFloating = liquidGlassEnabled && backdrop != null && !performanceMode

    val rowContent = @Composable {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabItems.forEachIndexed { index, (label, icon) ->
                val selected = selectedTab == index
                val iconScale by animateFloatAsState(
                    targetValue = when {
                        performanceMode -> 1f
                        selected -> 1.08f
                        else -> 1f
                    },
                    animationSpec = if (performanceMode) snap() else spring(
                        dampingRatio = 0.55f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "pillTabScale"
                )
                Box(
                    modifier = Modifier
                        .weight(if (selected) 1.5f else 1f)
                        .fillMaxHeight()
                        .padding(vertical = 6.dp, horizontal = 2.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) {
                                if (glassFloating) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.primaryContainer
                            } else Color.Transparent
                        )
                        .semantics {
                            role = Role.Tab
                            this.selected = selected
                            contentDescription = "$label tab"
                        }
                        .bouncyClick { onTabChange(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            icon, null,
                            modifier = Modifier
                                .size(24.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                            tint = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                        )
                        AnimatedVisibility(
                            visible = selected,
                            enter = fadeIn(tween(200)) + expandHorizontally(tween(250)),
                            exit = fadeOut(tween(100)) + shrinkHorizontally(tween(200))
                        ) {
                            Text(
                                label,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (glassFloating) {
        GlassCard(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .height(64.dp),
            shape = CircleShape,
            tint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.35f),
            floating = true
        ) {
            rowContent()
        }
    } else {
        ExpressiveSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .height(64.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
            shadowElevation = if (performanceMode) 0.dp else 4.dp
        ) {
            rowContent()
        }
    }
}

@Composable
fun MiniPlayer(
    track: MusicTrack,
    isPlaying: Boolean,
    progressFlow: StateFlow<Long>,
    duration: Long,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onExpand: () -> Unit = {},
    isExpanded: Boolean = false,
    lyricsState: AiLyricsState? = null,
    rotationEnabled: Boolean = true,
    artShape: String = "SQUARE",
    downloadCount: Int = 0,
    avgDownloadProgress: Float = 0f,
    isResolving: Boolean = false,
    lyricsFontFamily: FontFamily? = null
) {
    val progress by progressFlow.collectAsStateWithLifecycle()
    val performanceMode = LocalPerformanceMode.current
    val isDark = LocalIsDarkTheme.current
    val dynamicColors = rememberDynamicColors(track.thumbnailUri, isDark)
    val targetProgress = if (duration > 0) {
        (progress.toFloat() / duration).coerceIn(0f, 1f)
    } else 0f

    val pauseCd = stringResource(R.string.st_MusicPlayerScreen_pause68)
    val playCd = stringResource(R.string.st_MusicPlayerScreen_play69)
    val enjoyMusicText = stringResource(R.string.st_MusicPlayerScreen_etm87)

    var offsetX by remember { mutableFloatStateOf(0f) }
    var skipDirection by remember { mutableIntStateOf(1) }
    // A track switch can arrive while a swipe is settling. Never let that
    // transient offset carry into the newly selected song.
    LaunchedEffect(track.uri) { offsetX = 0f }
    val animatedOffsetX by animateFloatAsState(
        targetValue = offsetX,
        // No-bounce spring: this drives the snap-back-to-center after every
        // swipe, so any overshoot reads as a jiggle on a UI element the user
        // sees constantly. DampingRatioNoBouncy settles cleanly in one motion.
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "miniSwipeOffset"
    )

    // Progress animation — skip in performance mode
    val animatedProgress by if (performanceMode) {
        remember(targetProgress) { mutableFloatStateOf(targetProgress) }
    } else {
        animateFloatAsState(targetProgress, tween(450, easing = LinearOutSlowInEasing), label = "miniProg")
    }

    // Shared spec for everything that morphs on expand/collapse — corner radius,
    // elevation, and the lyrics panel's own expandVertically/shrinkVertically all use
    // these same numbers so the whole transition settles together as one soft motion
    // instead of several independently-timed animations drifting apart mid-transition.
    val miniPlayerDamping = Spring.DampingRatioLowBouncy
    val miniPlayerStiffness = Spring.StiffnessMediumLow

    // Corner radius morphs between collapsed/expanded
    val cornerRadius by animateDpAsState(
        if (isExpanded) 24.dp else 40.dp,
        if (performanceMode) snap() else spring(dampingRatio = miniPlayerDamping, stiffness = miniPlayerStiffness),
        label = "miniCorner"
    )

    // Persistent art rotation — pauses in place and resumes seamlessly from the same angle.
    val artRotationAnim = remember { Animatable(0f) }
    val shouldSpinArt = rotationEnabled && isPlaying && !performanceMode
    LaunchedEffect(shouldSpinArt) {
        if (!shouldSpinArt) return@LaunchedEffect
        while (true) {
            val start = artRotationAnim.value % 360f
            if (start != artRotationAnim.value) artRotationAnim.snapTo(start)
            val remaining = 360f - start
            val durationMs = (14_000f * (remaining / 360f)).toInt().coerceAtLeast(1)
            artRotationAnim.animateTo(start + remaining, tween(durationMs, easing = LinearEasing))
            artRotationAnim.snapTo(0f)
        }
    }

    // ── Crash-safe lyric resolution ───────────────────────────────────────────
    val currentLyricIndex = remember(progress, lyricsState) {
        val lyrics = lyricsState?.syncedLyrics
        when {
            lyrics.isNullOrEmpty() -> -1
            else -> {
                val idx = lyrics.indexOfLast { it.timeMs <= progress }
                if (idx < 0) -1 else idx
            }
        }
    }
    val currentLyric: String? = remember(currentLyricIndex, lyricsState) {
        val lyrics = lyricsState?.syncedLyrics
        if (currentLyricIndex >= 0 && !lyrics.isNullOrEmpty() && currentLyricIndex < lyrics.size)
            lyrics[currentLyricIndex].content
        else null
    }

    // Elevation animation
    val elevation by animateDpAsState(
        if (performanceMode) 4.dp else if (isExpanded) 16.dp else 8.dp,
        if (performanceMode) snap() else spring(dampingRatio = miniPlayerDamping, stiffness = miniPlayerStiffness),
        label = "miniElev"
    )

    // Font mapping for lyrics (Toolz Fonts resolved upstream, graceful fallback)
    val fontFamily = remember(lyricsFontFamily, lyricsState?.fontFamily) {
        lyricsFontFamily ?: lyricsState?.fontFamily?.toFontFamily() ?: FontFamily.SansSerif
    }

    // NOTE: this outer wrapper used to be a Surface(color = Color.Transparent).
    // Material3's Surface always clips its content to `shape`, which defaults
    // to RectangleShape when unset. So even fully transparent, it was
    // silently clipping everything inside — including the inner Surface's own
    // rounded corners — to a sharp rectangle sitting flush against the
    // rounded pill's bounding box. Most of the pill never touched that
    // boundary, but the two bottom corners' curve met it exactly at the arc,
    // so the outer square clip sliced across the antialiased edge of the
    // inner rounded corner and squared it off. A plain Box has no shape/clip
    // of its own, so the inner Surface below is now the only thing defining
    // this composable's silhouette, and the corners stay smoothly rounded
    // through the whole expand/collapse animation.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .graphicsLayer {
                // Horizontal-only movement: no rotationZ. The previous
                // rotationZ = animatedOffsetX / 20f tilted the pill like a
                // card being flicked away, which read as a diagonal/off-axis
                // motion rather than a clean horizontal swipe. Translation is
                // the only transform now, so the pill slides straight left
                // and right and nothing else.
                translationX = animatedOffsetX
                // Fade starts later and finishes closer to the flick
                // threshold (150) instead of fading fully by 600px of drag,
                // so the pill stays visible through the part of the gesture
                // where the user is actually deciding whether to commit,
                // and only dissolves near the point where it's about to
                // trigger next/previous.
                alpha = 1f - (kotlin.math.abs(animatedOffsetX) / 260f).coerceIn(0f, 0.45f)
            }
            .pointerInput(track.uri) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (offsetX > 150) {
                            skipDirection = -1
                            onPrevious()
                        } else if (offsetX < -150) {
                            skipDirection = 1
                            onNext()
                        }
                        offsetX = 0f
                    },
                    onDragCancel = { offsetX = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        // Rubber-band resistance: raw finger movement is damped
                        // as offsetX grows, so the pill never tracks the finger
                        // 1:1. This is what makes the gesture feel smooth and
                        // controlled rather than a direct, sometimes-jerky
                        // finger-follow — the further you drag, the more it
                        // resists, like pulling against a soft spring.
                        val resistance = 1f - (kotlin.math.abs(offsetX) / 900f).coerceIn(0f, 0.6f)
                        offsetX += dragAmount * resistance
                    }
                )
            }
    ) {
        val appSurface = MaterialTheme.colorScheme.surface
        val appSurfaceVariant = MaterialTheme.colorScheme.surfaceVariant

        val lighterSurface = androidx.compose.ui.graphics.lerp(
            appSurfaceVariant,
            dynamicColors.primary,
            if (isDark) 0.15f else 0.08f
        )
        val darkerSurface = androidx.compose.ui.graphics.lerp(
            appSurface,
            dynamicColors.primary,
            if (isDark) 0.08f else 0.04f
        )

        val miniPlayerShape = RoundedCornerShape(cornerRadius)
        val liquidGlassEnabled = LocalLiquidGlassEnabled.current
        val backdrop = LocalLiquidGlassBackdrop.current

        val containerModifier = if (liquidGlassEnabled && backdrop != null && !performanceMode) {
            Modifier
                .liquidGlassEffect(
                    backdrop = backdrop,
                    shape = miniPlayerShape,
                    tint = lighterSurface.copy(alpha = 0.34f),
                    floating = true
                )
        } else {
            Modifier
                .shadow(elevation, miniPlayerShape, clip = false)
                .clip(miniPlayerShape)
                .background(Brush.verticalGradient(listOf(lighterSurface.copy(alpha = 0.94f), darkerSurface.copy(alpha = 0.94f))))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.18f), miniPlayerShape)
        }

        Box(
            modifier = containerModifier
        ) {
            Box(
                modifier = Modifier
                    // Re-clip here too: combinedClickable's ripple draws
                    // within this Box's own bounds, and without a clip on
                    // this level the ripple can bleed past the rounded
                    // corners even though the parent Box above is already
                    // clipped — each Box only clips its own drawing, not its
                    // children's independently-drawn effects like ripples.
                    .clip(miniPlayerShape)
                    .combinedClickable(
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
            ) {
                // Zero-relayout background progress wash drawn directly in the draw phase.
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .drawBehind {
                            val w = size.width * animatedProgress.coerceIn(0f, 1f)
                            if (w > 0f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            dynamicColors.primary.copy(alpha = if (isExpanded) 0.12f else 0.16f),
                                            dynamicColors.primary.copy(alpha = 0.02f)
                                        ),
                                        startX = 0f,
                                        endX = w
                                    ),
                                    size = Size(w, size.height)
                                )
                            }
                        }
                )

                Column {
                    // ── Always-visible compact row ────────────────────────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val finalArtShape = when {
                        rotationEnabled && !performanceMode -> CircleShape
                        artShape == "CIRCLE" -> CircleShape
                        artShape == "SQUIRCLE" -> RoundedCornerShape(18.dp)
                        else -> RoundedCornerShape(14.dp)
                    }

                    // Consolidated Thumbnail with Pulse and Download/Resolving Indicator
                    val infiniteTransitionPulse = rememberInfiniteTransition(label = "playerPulse")
                    val pulseScalePlayer by if ((downloadCount > 0 || isResolving) && !performanceMode) {
                        infiniteTransitionPulse.animateFloat(
                            initialValue = 1f,
                            targetValue = 1.05f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1000, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "playerPulseScale"
                        )
                    } else {
                        remember { mutableFloatStateOf(1f) }
                    }

                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            // Was Modifier.scale(pulseScalePlayer): a top-level .scale()
                            // reads its state at the modifier-chain level, which forces
                            // every modifier after it in the chain (shadow, clip, border)
                            // to re-evaluate on every pulse tick instead of just being
                            // composited as a transformed layer. graphicsLayer{} reads
                            // the value at draw time instead, so the pulse (which runs
                            // continuously for the whole download/resolve duration, not
                            // just once) no longer forces shadow/clip recompute 60-120
                            // times a second.
                            .graphicsLayer {
                                scaleX = pulseScalePlayer
                                scaleY = pulseScalePlayer
                            }
                            .shadow(if (performanceMode) 2.dp else 6.dp, finalArtShape)
                            .clip(finalArtShape)
                            .then(
                                if (downloadCount > 0 || isResolving) Modifier.border(2.dp, dynamicColors.primary.copy(alpha = 0.6f), finalArtShape)
                                else Modifier
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    rotationZ = if (rotationEnabled && !performanceMode) artRotationAnim.value else 0f
                                }
                        ) {
                            AnimatedContent(
                                targetState = track.uri to track.thumbnailUri,
                                transitionSpec = {
                                    if (performanceMode) {
                                        EnterTransition.None togetherWith ExitTransition.None
                                    } else {
                                        val dir = skipDirection
                                        (fadeIn(tween(280, easing = FastOutSlowInEasing)) +
                                            slideInHorizontally(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) { (it / 3) * dir } +
                                            scaleIn(initialScale = 0.88f, animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow))) togetherWith
                                            (fadeOut(tween(180)) +
                                                slideOutHorizontally(tween(180)) { -(it / 4) * dir } +
                                                scaleOut(targetScale = 0.88f, animationSpec = tween(180)))
                                    }
                                },
                                label = "artTransition"
                            ) { pair ->
                                AlbumArtImage(
                                    url = pair.second,
                                    seed = pair.first,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                    iconSize = 24.dp
                                )
                            }
                        }

                        if (isResolving && !performanceMode) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center
                            ) {
                                ExpressiveContainedLoadingIndicator(modifier = Modifier.size(40.dp), color = Color.White, containerColor = Color.Black.copy(alpha = 0.45f))
                            }
                        }

                        if (downloadCount > 0 && !isResolving) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(48.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f), CircleShape)
                                    .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                com.frerox.toolz.ui.components.ToolzWavyCircularProgressIndicator(
                                    progress = { avgDownloadProgress },
                                    modifier = Modifier.size(42.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                    strokeCap = StrokeCap.Round
                                )
                                if (downloadCount > 1) {
                                    Text(
                                        text = "$downloadCount",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.width(16.dp))

                    // Consolidated Track Info with smooth transitions
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        AnimatedContent(
                            targetState = Triple(
                                track.uri,
                                track.title,
                                track.artist?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown artist"
                            ),
                            transitionSpec = {
                                if (performanceMode) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    val dir = skipDirection
                                    (slideInHorizontally(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) { (it / 4) * dir } +
                                        fadeIn(tween(260, easing = FastOutSlowInEasing))) togetherWith
                                        (slideOutHorizontally(tween(170)) { -(it / 5) * dir } +
                                            fadeOut(tween(150)))
                                }.using(SizeTransform(clip = false))
                            },
                            label = "trackInfoTransition"
                        ) { (_, displayTitle, displayArtist) ->
                            Column {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = displayArtist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    // Expand chevron — solid tonal button inside glass pill (avoids double-stacked glass)
                    val chevronRotF by animateFloatAsState(
                        if (isExpanded) 0f else 180f,
                        if (performanceMode) snap() else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                        label = "chevronF"
                    )
                    ToolzTonalExpressiveIconButton(
                        onClick = onExpand,
                        modifier = Modifier.size(42.dp).bouncyClick { onExpand() },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = dynamicColors.primary.copy(alpha = if (isExpanded) 0.24f else 0.16f),
                            contentColor = dynamicColors.primary
                        ),
                        shape = CircleShape
                    ) {
                        Icon(
                            Icons.Rounded.ExpandLess,
                            contentDescription = if (isExpanded) "Collapse lyrics" else "Expand lyrics",
                            tint = dynamicColors.primary,
                            modifier = Modifier.size(26.dp).rotate(if (performanceMode) (if (isExpanded) 0f else 180f) else chevronRotF)
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    // Play/Pause — crisp solid primary pill inside glass MiniPlayer
                    FilledIconButton(
                        onClick = onTogglePlay,
                        enabled = !isResolving,
                        modifier = Modifier.size(52.dp).alpha(if (isResolving) 0.6f else 1f),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (isResolving) {
                            ExpressiveContainedLoadingIndicator(
                                modifier = Modifier.size(36.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                containerColor = Color.Transparent
                            )
                        } else if (performanceMode) {
                            Icon(
                                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) pauseCd else playCd,
                                modifier = Modifier.size(28.dp)
                            )
                        } else {
                            AnimatedContent(
                                targetState = isPlaying,
                                transitionSpec = {
                                    (scaleIn(initialScale = 0.5f, animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) + fadeIn(tween(140)))
                                        .togetherWith(
                                            scaleOut(targetScale = 0.5f, animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessHigh)) + fadeOut(tween(100))
                                        )
                                },
                                label = "ppMiniMorph"
                            ) { playing ->
                                Icon(
                                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playing) pauseCd else playCd,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }

                // ── Expandable lyrics + progress section ──────────────────────
                // Expands upwards: the dock below stays pinned, the compact row above
                // is pushed up. expandFrom/shrinkTowards = Bottom keeps the bottom
                // edge (adjacent to the dock) fixed. Top-anchored expansion did the
                // opposite — it pushed the dock down first, then the whole bar rose.
                AnimatedVisibility(
                    visible = isExpanded,
                    enter = if (performanceMode) fadeIn() + expandVertically() else
                        fadeIn(tween(280)) + expandVertically(
                            spring(dampingRatio = miniPlayerDamping, stiffness = miniPlayerStiffness),
                            expandFrom = Alignment.Bottom
                        ),
                    exit = if (performanceMode) fadeOut() + shrinkVertically() else
                        fadeOut(tween(200)) + shrinkVertically(
                            spring(dampingRatio = miniPlayerDamping, stiffness = miniPlayerStiffness),
                            shrinkTowards = Alignment.Bottom
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                            .background(
                                color = if (isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.04f),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Thin separator
                        ExpressiveDivider(
                            modifier = Modifier.fillMaxWidth(0.35f).alpha(if (performanceMode) 0.2f else 0.12f)
                        )
                        Spacer(Modifier.height(14.dp))

                        // Lyric line — fixed 64dp height so the pill never layout-shifts per line
                        Box(
                            modifier = Modifier.fillMaxWidth().height(64.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val lyricColor = if (isDark) Color(0xFFDDDDDD) else Color(0xFF333333)

                            if (performanceMode) {
                                // Performance mode: instant text swap, no animation
                                if (currentLyric != null) {
                                    Text(
                                        currentLyric,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                        fontFamily = fontFamily,
                                        color = lyricColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        lineHeight = 22.sp,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.MusicNote,
                                            null,
                                            modifier = Modifier.size(20.dp).alpha(0.35f),
                                            tint = lyricColor
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            stringResource(R.string.st_MusicPlayerScreen_etm87),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = lyricColor.copy(alpha = 0.55f),
                                            fontWeight = FontWeight.Normal,
                                            fontFamily = fontFamily,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            } else {
                                AnimatedContent(
                                    targetState = currentLyric,
                                    transitionSpec = {
                                        (fadeIn(tween(350)) + slideInVertically(
                                            spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)
                                        ) { it / 2 })
                                            .togetherWith(fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it / 2 })
                                    },
                                    label = "miniLyric"
                                ) { lyric ->
                                    if (lyric != null) {
                                        Text(
                                            lyric,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                            fontFamily = fontFamily,
                                            color = lyricColor,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            lineHeight = 22.sp,
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                                        )
                                    } else {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.MusicNote,
                                                null,
                                                modifier = Modifier.size(20.dp).alpha(0.35f),
                                                tint = lyricColor
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                "Enjoy the music",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = lyricColor.copy(alpha = 0.55f),
                                                fontWeight = FontWeight.Normal,
                                                fontFamily = fontFamily,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // Progress bar row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                formatDuration(progress),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            com.frerox.toolz.ui.components.ExpressiveLinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier.weight(1f).height(4.dp).clip(CircleShape),
                                color = dynamicColors.primary,
                                trackColor = dynamicColors.primary.copy(alpha = 0.15f),
                                strokeCap = StrokeCap.Round
                            )
                            Text(
                                formatDuration(duration),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }

            // Thin progress line at bottom — collapsed state only
            AnimatedVisibility(
                visible = !isExpanded,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = if (performanceMode) EnterTransition.None else fadeIn(tween(130)),
                exit = if (performanceMode) ExitTransition.None else fadeOut(tween(90))
            ) {
                com.frerox.toolz.ui.components.ExpressiveLinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp).height(4.dp),
                    color = dynamicColors.primary,
                    trackColor = Color.Transparent,
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}
}

// Alias / alternate name required by task
@Composable
fun MusicBottomBar(
    state: MusicUiState,
    aiState: NowPlayingAiUiState,
    playbackPositionFlow: StateFlow<Long>,
    duration: Long,
    currentTab: Int,
    downloadCount: Int,
    avgDownloadProgress: Float,
    onTabChange: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    onLongClickMiniPlayer: () -> Unit,
    onExpand: () -> Unit,
    isOnline: Boolean,
    isResolving: Boolean = false
) = ScreenBottomBar(
    state = state,
    aiState = aiState,
    playbackPositionFlow = playbackPositionFlow,
    duration = duration,
    currentTab = currentTab,
    downloadCount = downloadCount,
    avgDownloadProgress = avgDownloadProgress,
    onTabChange = onTabChange,
    onTogglePlay = onTogglePlay,
    onNext = onNext,
    onPrevious = onPrevious,
    onOpenFullPlayer = onOpenFullPlayer,
    onLongClickMiniPlayer = onLongClickMiniPlayer,
    onExpand = onExpand,
    isOnline = isOnline,
    isResolving = isResolving
)

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}
