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

package com.frerox.toolz.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private class FadingBrushHolder {
    var key: Triple<Int, Int, Int>? = null
    var brush: Brush? = null
}

/**
 * Smooth multi-stop vertical fading edges using an offscreen DstIn mask.
 * Uses a 7-stop smoothstep ease curve on each active edge so content dissolves
 * progressively without harsh banding.
 */
fun Modifier.fadingEdges(
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
): Modifier {
    if (top <= 0.dp && bottom <= 0.dp) return this
    return composed {
        // Holder lives in composition scope; the cached brush depends on the
        // laid-out size, which only exists in draw — so rebuild lazily there
        // when the (edgePx, edgePx, sizePx) key changes. Both phases run on
        // the UI thread, so a plain var holder is confined safely.
        val holder = remember { FadingBrushHolder() }
        this
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()

                val topPx = top.toPx().coerceAtLeast(0f)
                val bottomPx = bottom.toPx().coerceAtLeast(0f)
                val height = size.height

                if (height > 0f && (topPx > 0f || bottomPx > 0f)) {
                    // Quantized to 4px so spring frames mostly reuse the brush.
                    val key = Triple(topPx.toInt() / 4, bottomPx.toInt() / 4, height.toInt() / 4)
                    var brush = holder.brush
                    if (holder.key != key || brush == null) {
                        val topStop = (topPx / height).coerceIn(0f, 0.49f)
                        val bottomStop = ((height - bottomPx) / height).coerceIn(0.51f, 1f)

                        val stops = buildList {
                            if (topStop > 0f) {
                                add(0f to Color.Transparent)
                                add((topStop * 0.14f) to Color.Black.copy(alpha = 0.04f))
                                add((topStop * 0.30f) to Color.Black.copy(alpha = 0.16f))
                                add((topStop * 0.48f) to Color.Black.copy(alpha = 0.38f))
                                add((topStop * 0.68f) to Color.Black.copy(alpha = 0.66f))
                                add((topStop * 0.86f) to Color.Black.copy(alpha = 0.89f))
                                add(topStop to Color.Black)
                            } else {
                                add(0f to Color.Black)
                            }
                            if (bottomStop < 1f) {
                                val span = 1f - bottomStop
                                add(bottomStop to Color.Black)
                                add((bottomStop + span * 0.14f) to Color.Black.copy(alpha = 0.89f))
                                add((bottomStop + span * 0.32f) to Color.Black.copy(alpha = 0.66f))
                                add((bottomStop + span * 0.52f) to Color.Black.copy(alpha = 0.38f))
                                add((bottomStop + span * 0.70f) to Color.Black.copy(alpha = 0.16f))
                                add((bottomStop + span * 0.86f) to Color.Black.copy(alpha = 0.04f))
                                add(1f to Color.Transparent)
                            } else {
                                add(1f to Color.Black)
                            }
                        }.toTypedArray()

                        brush = Brush.verticalGradient(*stops)
                        holder.key = key
                        holder.brush = brush
                    }

                    brush?.let { cached ->
                        drawRect(
                            brush = cached,
                            blendMode = BlendMode.DstIn,
                        )
                    }
                }
            }
    }
}

/**
 * Scroll-aware vertical fading edges for [ScrollState]. Each edge smoothly
 * animates in only when there is content to scroll toward in that direction.
 */
fun Modifier.fadingEdges(
    scrollState: ScrollState,
    top: Dp = 20.dp,
    bottom: Dp = 32.dp,
    fadeScale: Float = 1f,
): Modifier = composed {
    val scale = fadeScale.coerceAtLeast(0f)
    val topDp by animateDpAsState(
        targetValue = (if (scrollState.canScrollBackward) top else 0.dp) * scale,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "fadingEdgeTop",
    )
    val bottomDp by animateDpAsState(
        targetValue = (if (scrollState.canScrollForward) bottom else 0.dp) * scale,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "fadingEdgeBottom",
    )
    fadingEdges(top = topDp, bottom = bottomDp)
}

/**
 * Scroll-aware vertical fading edges for [LazyListState].
 */
fun Modifier.fadingEdges(
    listState: LazyListState,
    top: Dp = 12.dp,
    bottom: Dp = 20.dp,
    fadeScale: Float = 1f,
): Modifier = composed {
    val scale = fadeScale.coerceAtLeast(0f)
    val topDp by animateDpAsState(
        targetValue = (if (listState.canScrollBackward) top else 0.dp) * scale,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "lazyFadingEdgeTop",
    )
    val bottomDp by animateDpAsState(
        targetValue = (if (listState.canScrollForward) bottom else 0.dp) * scale,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "lazyFadingEdgeBottom",
    )
    fadingEdges(top = topDp, bottom = bottomDp)
}

/**
 * Scroll-aware vertical fading edges for [LazyGridState].
 */
fun Modifier.fadingEdges(
    gridState: LazyGridState,
    top: Dp = 12.dp,
    bottom: Dp = 20.dp,
    fadeScale: Float = 1f,
): Modifier = composed {
    val scale = fadeScale.coerceAtLeast(0f)
    val topDp by animateDpAsState(
        targetValue = (if (gridState.canScrollBackward) top else 0.dp) * scale,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "gridFadingEdgeTop",
    )
    val bottomDp by animateDpAsState(
        targetValue = (if (gridState.canScrollForward) bottom else 0.dp) * scale,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "gridFadingEdgeBottom",
    )
    fadingEdges(top = topDp, bottom = bottomDp)
}

/**
 * Smooth multi-stop horizontal fading edges for [LazyRow] or horizontal scrolls.
 */
fun Modifier.horizontalFadingEdges(
    left: Dp = 0.dp,
    right: Dp = 0.dp,
): Modifier {
    if (left <= 0.dp && right <= 0.dp) return this
    return composed {
        val holder = remember { FadingBrushHolder() }
        this
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()

                val leftPx = left.toPx().coerceAtLeast(0f)
                val rightPx = right.toPx().coerceAtLeast(0f)
                val width = size.width

                if (width > 0f && (leftPx > 0f || rightPx > 0f)) {
                    val key = Triple(leftPx.toInt() / 4, rightPx.toInt() / 4, width.toInt() / 4)
                    var brush = holder.brush
                    if (holder.key != key || brush == null) {
                        val leftStop = (leftPx / width).coerceIn(0f, 0.49f)
                        val rightStop = ((width - rightPx) / width).coerceIn(0.51f, 1f)

                        val stops = buildList {
                            if (leftStop > 0f) {
                                add(0f to Color.Transparent)
                                add((leftStop * 0.14f) to Color.Black.copy(alpha = 0.04f))
                                add((leftStop * 0.30f) to Color.Black.copy(alpha = 0.16f))
                                add((leftStop * 0.48f) to Color.Black.copy(alpha = 0.38f))
                                add((leftStop * 0.68f) to Color.Black.copy(alpha = 0.66f))
                                add((leftStop * 0.86f) to Color.Black.copy(alpha = 0.89f))
                                add(leftStop to Color.Black)
                            } else {
                                add(0f to Color.Black)
                            }
                            if (rightStop < 1f) {
                                val span = 1f - rightStop
                                add(rightStop to Color.Black)
                                add((rightStop + span * 0.14f) to Color.Black.copy(alpha = 0.89f))
                                add((rightStop + span * 0.32f) to Color.Black.copy(alpha = 0.66f))
                                add((rightStop + span * 0.52f) to Color.Black.copy(alpha = 0.38f))
                                add((rightStop + span * 0.70f) to Color.Black.copy(alpha = 0.16f))
                                add((rightStop + span * 0.86f) to Color.Black.copy(alpha = 0.04f))
                                add(1f to Color.Transparent)
                            } else {
                                add(1f to Color.Black)
                            }
                        }.toTypedArray()

                        brush = Brush.horizontalGradient(*stops)
                        holder.key = key
                        holder.brush = brush
                    }

                    brush?.let { cached ->
                        drawRect(
                            brush = cached,
                            blendMode = BlendMode.DstIn,
                        )
                    }
                }
            }
    }
}

/**
 * Scroll-aware horizontal fading edges for [ScrollState].
 */
fun Modifier.horizontalFadingEdges(
    scrollState: ScrollState,
    left: Dp = 20.dp,
    right: Dp = 20.dp,
    fadeScale: Float = 1f,
): Modifier = composed {
    val scale = fadeScale.coerceAtLeast(0f)
    val leftDp by animateDpAsState(
        targetValue = (if (scrollState.canScrollBackward) left else 0.dp) * scale,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "fadingEdgeLeft",
    )
    val rightDp by animateDpAsState(
        targetValue = (if (scrollState.canScrollForward) right else 0.dp) * scale,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "fadingEdgeRight",
    )
    horizontalFadingEdges(left = leftDp, right = rightDp)
}

/**
 * Scroll-aware horizontal fading edges for [LazyListState] (e.g. chip rows).
 */
fun Modifier.horizontalFadingEdges(
    listState: LazyListState,
    left: Dp = 14.dp,
    right: Dp = 14.dp,
    fadeScale: Float = 1f,
): Modifier = composed {
    val scale = fadeScale.coerceAtLeast(0f)
    val leftDp by animateDpAsState(
        targetValue = (if (listState.canScrollBackward) left else 0.dp) * scale,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "lazyFadingEdgeLeft",
    )
    val rightDp by animateDpAsState(
        targetValue = (if (listState.canScrollForward) right else 0.dp) * scale,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "lazyFadingEdgeRight",
    )
    horizontalFadingEdges(left = leftDp, right = rightDp)
}

/**
 * Original brush-based implementation preserved for compatibility.
 */
fun Modifier.fadingEdge(
    brush: Brush,
    length: Dp,
): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            brush = brush,
            blendMode = BlendMode.DstIn,
        )
    }
