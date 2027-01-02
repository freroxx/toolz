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

package com.frerox.toolz.ui.screens.utils.periodic

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassTile
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.components.ExpressiveSurface

/**
 * Shared Material 3 Expressive spring physics and morph helpers for the
 * Periodic Table feature. Every motion helper automatically collapses when
 * Toolz Performance Mode or Android Remove Animations is active.
 */
object PeriodicMotion {
    fun <T> spatialSpring(dampingRatio: Float = 0.72f, stiffness: Float = 380f) =
        spring<T>(dampingRatio = dampingRatio, stiffness = stiffness)

    fun <T> bouncySpatialSpring() =
        spring<T>(dampingRatio = 0.58f, stiffness = 420f)

    fun <T> effectsSpring() =
        spring<T>(dampingRatio = 0.90f, stiffness = 520f)

    fun intOffsetSpring() =
        spring<IntOffset>(dampingRatio = 0.78f, stiffness = 400f)

    fun fastColorTween() = tween<Color>(durationMillis = 220)
}

/**
 * Applies viewport-pinned vertical fading edges BEFORE [verticalScroll] so the
 * top and bottom dissolve masks never scroll away with document content.
 */
fun Modifier.periodicSheetScroll(
    scrollState: ScrollState,
    top: Dp = 26.dp,
    bottom: Dp = 44.dp,
): Modifier = this
    .fadingEdges(scrollState = scrollState, top = top, bottom = bottom)
    .verticalScroll(scrollState)

fun Modifier.periodicVerticalFade(
    scrollState: ScrollState,
    top: Dp = 24.dp,
    bottom: Dp = 84.dp,
): Modifier = this.fadingEdges(scrollState = scrollState, top = top, bottom = bottom)

fun Modifier.periodicLazyFade(
    listState: LazyListState,
    top: Dp = 24.dp,
    bottom: Dp = 88.dp,
): Modifier = this.fadingEdges(listState = listState, top = top, bottom = bottom)

fun Modifier.periodicGridFade(
    gridState: LazyGridState,
    top: Dp = 24.dp,
    bottom: Dp = 88.dp,
): Modifier = this.fadingEdges(gridState = gridState, top = top, bottom = bottom)

fun Modifier.periodicRowFade(
    listState: LazyListState,
    left: Dp = 26.dp,
    right: Dp = 26.dp,
): Modifier = this.horizontalFadingEdges(listState = listState, left = left, right = right)

@Composable
fun rememberPeriodicNoMotion(): Boolean {
    val performanceMode = LocalPerformanceMode.current
    val reducedMotion = rememberReducedMotionEnabled()
    return performanceMode || reducedMotion
}

/**
 * Reusable Material 3 Expressive morphing pill/squircle chip:
 * - Corner radius smoothly morphs between rounded rectangle and full pill.
 * - Container, border, and content colors animate smoothly.
 * - Optional leading icon or animated checkmark slides in horizontally.
 * - Tactile press scale and haptic click fire on every tap.
 */
@Composable
fun ExpressiveMorphChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    showCheckWhenSelected: Boolean = false,
    accentContainer: Color? = null,
    accentContent: Color? = null,
    restCorner: Dp = 14.dp,
    selectedCorner: Dp = 24.dp,
    pressedCorner: Dp = 10.dp,
    minHeight: Dp = 44.dp,
) {
    val noMotion = rememberPeriodicNoMotion()
    val haptic = rememberToolzHapticFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val targetCorner = when {
        isPressed -> pressedCorner
        selected -> selectedCorner
        else -> restCorner
    }
    val corner by animateDpAsState(
        targetValue = targetCorner,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "chipCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !noMotion) 0.93f else 1f,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "chipScale",
    )
    val targetBg = when {
        selected -> accentContainer ?: MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val targetFg = when {
        selected -> accentContent ?: MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val targetBorder = when {
        selected -> (accentContent ?: MaterialTheme.colorScheme.secondary).copy(alpha = 0.24f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
    }
    val bg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.effectsSpring(),
        label = "chipBg",
    )
    val fg by animateColorAsState(
        targetValue = targetFg,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.effectsSpring(),
        label = "chipFg",
    )
    val border by animateColorAsState(
        targetValue = targetBorder,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.effectsSpring(),
        label = "chipBorder",
    )

    val liquidGlass = LocalLiquidGlassEnabled.current
    val isDark = LocalIsDarkTheme.current
    val shape = RoundedCornerShape(corner)
    val glassMod = if (liquidGlass) {
        Modifier.liquidGlassTile(
            shape = shape,
            tint = bg.copy(alpha = if (selected) (if (isDark) 0.56f else 0.72f) else (if (isDark) 0.34f else 0.58f)),
            rimColor = if (selected) fg.copy(alpha = 0.28f) else Color.White.copy(alpha = if (isDark) 0.24f else 0.55f),
            shadowRadius = null,
        )
    } else {
        Modifier
    }
    ExpressiveSurface(
        shape = shape,
        color = if (liquidGlass) Color.Transparent else bg,
        border = if (liquidGlass) null else BorderStroke(1.dp, border),
        modifier = modifier
            .heightIn(min = minHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .then(glassMod)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.tick()
                    onClick()
                },
            )
            .semantics(mergeDescendants = true) {
                this.selected = selected
            },
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = minHeight)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (showCheckWhenSelected && selected) {
                AnimatedVisibility(
                    visible = selected,
                    enter = if (noMotion) fadeIn(tween(0)) else fadeIn() + expandHorizontally(PeriodicMotion.spatialSpring()) + scaleIn(),
                    exit = if (noMotion) fadeOut(tween(0)) else fadeOut() + shrinkHorizontally() + scaleOut(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(16.dp),
                    )
                }
            } else if (leadingIcon != null) {
                AnimatedContent(
                    targetState = leadingIcon,
                    transitionSpec = {
                        if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        else (fadeIn() + scaleIn(initialScale = 0.8f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.8f))
                    },
                    label = "chipIcon",
                ) { icon ->
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) fg else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (trailingIcon != null) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = if (selected) fg else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
