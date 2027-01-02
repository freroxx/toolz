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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.frerox.toolz.data.music.MusicTrack
import com.frerox.toolz.ui.components.AlbumArtImage
import com.frerox.toolz.ui.components.ExpressiveAlertDialog
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ToolzExpressiveTextButton
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.screens.media.DynamicColors
import com.frerox.toolz.ui.screens.media.QueueEntry
import com.frerox.toolz.ui.screens.media.rememberDynamicColors
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveSurface
import com.frerox.toolz.ui.components.ToolzTonalExpressiveIconButton

/**
 * Dashboard-inspired reorder engine for the music queue.
 *
 * Uses live layout info so the dragged row stays glued to the finger across
 * swaps and edge autoscroll. Only commits the single final reorder to ExoPlayer
 * when the finger lifts, avoiding async binder IPC fighting the drag gesture.
 */
@Stable
private class QueueReorderState(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
    private val edgePx: Float,
    var canSwapWith: (key: Any) -> Boolean,
    var onSwap: (dragged: Any, target: Any) -> Unit,
    var onDrop: () -> Unit,
    var onTick: () -> Unit,
) {
    var draggedKey by mutableStateOf<Any?>(null)
        private set
    private var settlingKey by mutableStateOf<Any?>(null)
    private var travel by mutableFloatStateOf(0f)
    private var anchor = 0f
    private var expectedIndex = -1
    private val settle = Animatable(0f)
    private var autoScrollJob: Job? = null
    private var settleJob: Job? = null

    val isDragging: Boolean get() = draggedKey != null

    fun isLifted(key: Any): Boolean = key == draggedKey || key == settlingKey

    fun translationOf(key: Any): Float = when (key) {
        draggedKey -> {
            val current = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.offset
            anchor + travel - (current ?: anchor.toInt())
        }
        settlingKey -> settle.value
        else -> 0f
    }

    fun start(key: Any) {
        val me = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return
        settleJob?.cancel()
        settlingKey = null
        anchor = me.offset.toFloat()
        travel = 0f
        expectedIndex = me.index
        draggedKey = key
        onTick()
        autoScrollJob?.cancel()
        autoScrollJob = scope.launch { autoScrollLoop() }
    }

    fun drag(dy: Float) {
        val key = draggedKey ?: return
        val layout = listState.layoutInfo
        val me = layout.visibleItemsInfo.firstOrNull { it.key == key } ?: return
        val lo = layout.viewportStartOffset - anchor
        val hi = maxOf(layout.viewportEndOffset - me.size - anchor, lo)
        travel = (travel + dy).coerceIn(lo, hi)
        trySwap()
    }

    fun finish() {
        val key = draggedKey ?: return
        autoScrollJob?.cancel()
        val from = translationOf(key)
        settlingKey = key
        draggedKey = null
        onDrop()
        settleJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            settle.snapTo(from)
            settle.animateTo(
                targetValue = 0f,
                animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium)
            )
            settlingKey = null
        }
    }

    private var lastSwapAtMs = 0L

    private fun trySwap() {
        val key = draggedKey ?: return
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastSwapAtMs < 48L) return
        val infos = listState.layoutInfo.visibleItemsInfo
        val me = infos.firstOrNull { it.key == key } ?: return
        val center = anchor + travel + me.size / 2f
        val target = infos.firstOrNull {
            it.key != key && canSwapWith(it.key) && center >= it.offset && center < it.offset + it.size
        } ?: return
        lastSwapAtMs = now
        expectedIndex = target.index
        onSwap(key, target.key)
        onTick()
    }

    private suspend fun autoScrollLoop() {
        var last = withFrameNanos { it }
        while (draggedKey != null) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
            last = now
            val layout = listState.layoutInfo
            val me = layout.visibleItemsInfo.firstOrNull { it.key == draggedKey } ?: continue
            val top = anchor + travel
            val bottom = top + me.size
            val startEdge = layout.viewportStartOffset + edgePx
            val endEdge = layout.viewportEndOffset - edgePx
            val speed = when {
                top < startEdge -> -((startEdge - top) / edgePx).coerceIn(0f, 1f) * MAX_SCROLL_PX_PER_SECOND
                bottom > endEdge -> ((bottom - endEdge) / edgePx).coerceIn(0f, 1f) * MAX_SCROLL_PX_PER_SECOND
                else -> 0f
            }
            if (speed != 0f) listState.scrollBy(speed * dt)
            trySwap()
        }
    }

    private companion object {
        const val MAX_SCROLL_PX_PER_SECOND = 1_400f
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun QueueSheet(
    queue: List<QueueEntry>,
    currentTrack: MusicTrack,
    currentQueueIndex: Int = 0,
    onTrackSelect: (MusicTrack) -> Unit,
    onQueueIndexSelect: (Int) -> Unit = {},
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    onShuffleRemaining: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val haptic = rememberToolzHapticFeedback()
    val dynamicColors = rememberDynamicColors(currentTrack.thumbnailUri, LocalIsDarkTheme.current)
    var showClearQueueDialog by remember { mutableStateOf(false) }

    val baseOffset = remember(queue, currentQueueIndex) {
        if (queue.isEmpty()) 0 else (currentQueueIndex.coerceIn(0, queue.size - 1) + 1)
    }
    val upstreamUpcoming = remember(queue, baseOffset) {
        if (queue.isEmpty() || baseOffset >= queue.size) emptyList()
        else queue.subList(baseOffset, queue.size)
    }

    // Local mutable snapshot while dragging so swaps are instant with zero binder lag.
    val localUpcoming = remember { mutableStateListOf<QueueEntry>() }
    var dragStartKey by remember { mutableStateOf<String?>(null) }
    var pendingCommitExpectedIds by remember { mutableStateOf<List<String>?>(null) }
    var pendingCommitAtMs by remember { mutableLongStateOf(0L) }

    val lazyListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val edgePx = with(LocalDensity.current) { 72.dp.toPx() }

    val liveUpstream by rememberUpdatedState(upstreamUpcoming)
    val liveBaseOffset by rememberUpdatedState(baseOffset)
    val liveOnMove by rememberUpdatedState(onMove)
    val liveHaptic by rememberUpdatedState(haptic)

    val reorder = remember(lazyListState) {
        QueueReorderState(
            listState = lazyListState,
            scope = scope,
            edgePx = edgePx,
            canSwapWith = { false },
            onSwap = { _, _ -> },
            onDrop = {},
            onTick = {}
        )
    }

    // Keep callbacks always reading fresh queue snapshot, offset, and move lambda.
    SideEffect {
        reorder.canSwapWith = { key -> key is String && localUpcoming.any { it.id == key } }
        reorder.onSwap = { dragged, target ->
            val from = localUpcoming.indexOfFirst { it.id == dragged }
            val to = localUpcoming.indexOfFirst { it.id == target }
            if (from >= 0 && to >= 0 && from != to) {
                val moved = localUpcoming.removeAt(from)
                localUpcoming.add(to, moved)
            }
        }
        reorder.onDrop = {
            val movedId = dragStartKey
            dragStartKey = null
            if (movedId != null) {
                val upstream = liveUpstream
                val fromIdx = upstream.indexOfFirst { it.id == movedId }
                val toIdx = localUpcoming.indexOfFirst { it.id == movedId }
                if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                    val expectedIds = localUpcoming.map { it.id }
                    pendingCommitExpectedIds = expectedIds
                    pendingCommitAtMs = System.currentTimeMillis()
                    liveOnMove(liveBaseOffset + fromIdx, liveBaseOffset + toIdx)
                }
            }
        }
        reorder.onTick = { liveHaptic.tick() }
    }

    // Keep local snapshot in sync with ExoPlayer without snapping back during an in-flight IPC move.
    LaunchedEffect(upstreamUpcoming, reorder.draggedKey, pendingCommitExpectedIds) {
        if (reorder.draggedKey != null) return@LaunchedEffect

        val expected = pendingCommitExpectedIds
        val upstreamIds = upstreamUpcoming.map { it.id }
        if (expected != null) {
            if (upstreamIds == expected) {
                pendingCommitExpectedIds = null
            } else {
                val remaining = 1_500L - (System.currentTimeMillis() - pendingCommitAtMs)
                if (remaining > 0L) {
                    delay(remaining)
                }
                pendingCommitExpectedIds = null
                localUpcoming.clear()
                localUpcoming.addAll(liveUpstream)
                return@LaunchedEffect
            }
        }

        if (localUpcoming.size != upstreamUpcoming.size || localUpcoming.map { it.id } != upstreamIds) {
            localUpcoming.clear()
            localUpcoming.addAll(upstreamUpcoming)
        }
    }

    val isScrolled by remember {
        derivedStateOf { lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 24 }
    }
    val scrimAlpha by animateFloatAsState(
        targetValue = if (isScrolled) 1f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "queueScrimAlpha"
    )
    val dragTintAlpha by animateFloatAsState(
        targetValue = if (reorder.isDragging) 0.04f else 0f,
        animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium),
        label = "queueDragTint"
    )

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = { WindowInsets(0) },
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 14.dp, bottom = 4.dp)
                    .size(if (reorder.isDragging) 44.dp else 32.dp, 4.dp)
                    .clip(CircleShape)
                    .background(
                        if (reorder.isDragging) dynamicColors.primary.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    )
                    .animateContentSize(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
            )
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .drawWithCache {
                    onDrawWithContent {
                        drawContent()
                        if (dragTintAlpha > 0f) {
                            drawRect(dynamicColors.primary.copy(alpha = dragTintAlpha))
                        }
                    }
                }
        ) {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                item(key = "queue_title_row", contentType = "header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Up next",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            AnimatedContent(
                                targetState = localUpcoming.size,
                                transitionSpec = {
                                    (fadeIn(tween(160)) + scaleIn(initialScale = 0.7f))
                                        .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 0.7f))
                                },
                                label = "queueCount"
                            ) { count ->
                                if (count > 0) {
                                    Text(
                                        "$count",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (onShuffleRemaining != null && localUpcoming.size >= 2) {
                                ToolzTonalExpressiveIconButton(
                                    onClick = {
                                        haptic.tick()
                                        onShuffleRemaining()
                                    },
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle upcoming", modifier = Modifier.size(19.dp))
                                }
                            }
                            AnimatedVisibility(
                                visible = localUpcoming.isNotEmpty(),
                                enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.85f),
                                exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.85f)
                            ) {
                                ToolzTonalExpressiveIconButton(
                                    onClick = {
                                        haptic.longClick()
                                        showClearQueueDialog = true
                                    },
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear queue", modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }

                item(key = "now_playing_hero", contentType = "hero") {
                    NowPlayingHeroCard(
                        track = currentTrack,
                        dynamicColors = dynamicColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp)
                    )
                }

                item(key = "up_next_label", contentType = "sub_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Coming up",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AnimatedVisibility(visible = reorder.isDragging) {
                            Text(
                                "Drop to reorder",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = dynamicColors.primary
                            )
                        }
                    }
                }

                if (localUpcoming.isEmpty()) {
                    item(key = "empty_state", contentType = "empty") {
                        QueueEmptyState(modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                    }
                } else {
                    itemsIndexed(
                        items = localUpcoming,
                        key = { _, entry -> entry.id },
                        contentType = { _, _ -> "queue_row" }
                    ) { rowIndex, entry ->
                        val lifted = reorder.isLifted(entry.id)
                        val beingDragged = reorder.draggedKey == entry.id
                        val realQueueIndex = baseOffset + rowIndex

                        val handleDragModifier = Modifier.pointerInput(entry.id, reorder) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (localUpcoming.none { it.id == entry.id }) return@awaitEachGesture
                                down.consume()
                                dragStartKey = entry.id
                                reorder.start(entry.id)
                                try {
                                    verticalDrag(down.id) { change ->
                                        val dy = change.positionChange().y
                                        change.consume()
                                        reorder.drag(dy)
                                    }
                                } finally {
                                    reorder.finish()
                                }
                            }
                        }

                        val bodyLongPressDragModifier = Modifier.pointerInput(entry.id, reorder) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    if (localUpcoming.any { it.id == entry.id }) {
                                        dragStartKey = entry.id
                                        reorder.start(entry.id)
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    reorder.drag(dragAmount.y)
                                },
                                onDragEnd = { reorder.finish() },
                                onDragCancel = { reorder.finish() }
                            )
                        }

                        QueueItemRow(
                            entry = entry,
                            isLifted = lifted,
                            isBeingDragged = beingDragged,
                            translationYProvider = { reorder.translationOf(entry.id) },
                            dragHandleModifier = handleDragModifier,
                            onTrackSelect = { onQueueIndexSelect(realQueueIndex) },
                            onRemove = {
                                val idxInUpstream = upstreamUpcoming.indexOfFirst { it.id == entry.id }
                                if (idxInUpstream >= 0) onRemove(baseOffset + idxInUpstream)
                            },
                            dynamicColors = dynamicColors,
                            modifier = Modifier
                                .padding(bottom = 8.dp)
                                .zIndex(if (lifted) 10f else 0f)
                                .then(if (lifted) Modifier else Modifier.animateItem(
                                    placementSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)
                                ))
                                .then(bodyLongPressDragModifier)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(20.dp)
                    .graphicsLayer { alpha = scrimAlpha }
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surface,
                                MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                            )
                        )
                    )
            )
        }
    }

    if (showClearQueueDialog) {
        ExpressiveAlertDialog(
            onDismissRequest = { showClearQueueDialog = false },
            icon = { Icon(Icons.Rounded.DeleteSweep, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Clear the queue?") },
            text = {
                Text(
                    "Playback will stop and ${localUpcoming.size} upcoming " +
                        "${if (localUpcoming.size == 1) "track" else "tracks"} will be removed."
                )
            },
            confirmButton = {
                ToolzExpressiveTextButton(
                    onClick = {
                        onClear()
                        showClearQueueDialog = false
                    }
                ) { Text("Clear queue", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                ToolzExpressiveTextButton(onClick = { showClearQueueDialog = false }) {
                    Text("Keep tracks")
                }
            },
        )
    }
}

@Composable
private fun NowPlayingHeroCard(
    track: MusicTrack,
    dynamicColors: DynamicColors,
    modifier: Modifier = Modifier
) {
    val reducedEffects = LocalPerformanceMode.current
    val heroShape = RoundedCornerShape(24.dp)

    ExpressiveCard(
        modifier = modifier,
        shape = heroShape,
        containerColor = androidx.compose.ui.graphics.lerp(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            dynamicColors.primary,
            0.10f
        ),
        compactGlass = true,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(heroShape)
        ) {
            if (!reducedEffects) {
                AsyncImage(
                    model = track.thumbnailUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize().blur(18.dp).alpha(0.32f),
                    error = rememberVectorPainter(Icons.Rounded.MusicNote)
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                dynamicColors.primary.copy(alpha = if (reducedEffects) 0.18f else 0.24f),
                                dynamicColors.secondary.copy(alpha = if (reducedEffects) 0.08f else 0.12f)
                            )
                        )
                    )
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveSurface(
                    modifier = Modifier.size(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    AlbumArtImage(
                        url = track.thumbnailUri,
                        seed = track.uri,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        iconSize = 24.dp
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        track.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        track.artist?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown artist",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PlayingBarsIndicator()
            }
        }
    }
}

@Composable
private fun QueueEmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ExpressiveSurface(
            modifier = Modifier.size(60.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.QueuePlayNext,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "Nothing queued yet",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "Tracks you add up next appear here",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun QueueItemRow(
    entry: QueueEntry,
    isLifted: Boolean,
    isBeingDragged: Boolean,
    translationYProvider: () -> Float,
    dragHandleModifier: Modifier,
    onTrackSelect: () -> Unit,
    onRemove: () -> Unit,
    dynamicColors: DynamicColors,
    modifier: Modifier = Modifier
) {
    val qTrack = entry.track
    var isPendingDelete by remember(entry.id) { mutableStateOf(false) }

    LaunchedEffect(isPendingDelete) {
        if (isPendingDelete) {
            delay(2800)
            if (isPendingDelete) onRemove()
        }
    }

    if (isPendingDelete) {
        ExpressiveSurface(
            modifier = modifier
                .fillMaxWidth()
                .height(66.dp)
                .clickable { isPendingDelete = false },
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                    Text(
                        "Removed \"${qTrack.title}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    "Undo",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        return
    }

    val scale by animateFloatAsState(
        targetValue = if (isBeingDragged) 1.025f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "queueRowScale"
    )
    val elevation by animateDpAsState(
        targetValue = if (isBeingDragged) 10.dp else 0.dp,
        animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium),
        label = "queueRowElev"
    )
    val containerColor by animateColorAsState(
        targetValue = if (isBeingDragged) MaterialTheme.colorScheme.surfaceContainerHighest
        else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium),
        label = "queueRowBg"
    )
    val borderColor = if (isBeingDragged) dynamicColors.primary.copy(alpha = 0.45f) else Color.Transparent

    ExpressiveSurface(
        onClick = onTrackSelect,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = if (isLifted) translationYProvider() else 0f
                scaleX = scale
                scaleY = scale
                alpha = if (isBeingDragged) 0.98f else 1f
            },
        shape = RoundedCornerShape(18.dp),
        shadowElevation = elevation,
        tonalElevation = if (isBeingDragged) 4.dp else 0.dp,
        color = containerColor,
        border = if (isBeingDragged) BorderStroke(1.dp, borderColor) else null
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveSurface(
                modifier = Modifier.size(46.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                AlbumArtImage(
                    url = qTrack.thumbnailUri,
                    seed = qTrack.uri,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    iconSize = 22.dp
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    qTrack.title,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    qTrack.artist?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown artist",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ExpressiveIconButton(
                onClick = { isPendingDelete = true },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove from queue",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp)
                )
            }
            // Immediate touch-down drag handle — no long-press lag.
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .then(dragHandleModifier),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "Drag to reorder",
                    tint = if (isBeingDragged) dynamicColors.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
