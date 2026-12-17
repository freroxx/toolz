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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import com.frerox.toolz.ui.theme.LocalPerformanceMode

@Composable
fun StaggeredEntrance(
    index: Int,
    modifier: Modifier = Modifier,
    delayMillis: Long = 0,
    started: Boolean = true,
    spatialOffset: IntOffset = IntOffset(0, 20),
    enter: EnterTransition = fadeIn(
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
            visibilityThreshold = 0.01f
        ),
    ) + slideInVertically(
        initialOffsetY = { spatialOffset.y },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
    ),
    exit: ExitTransition = fadeOut(
        animationSpec = tween(120, easing = FastOutSlowInEasing)
    ),
    content: @Composable () -> Unit,
) {
    val performanceMode = LocalPerformanceMode.current
    val reducedMotion = com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled()
    val noMotion = performanceMode || reducedMotion
    var entered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(started) {
        if (!started) return@LaunchedEffect
        if (delayMillis > 0 && !noMotion) delay(delayMillis)
        entered = true
    }
    AnimatedVisibility(
        visible = noMotion || (entered && started),
        enter = if (noMotion) EnterTransition.None else enter,
        exit = if (noMotion) ExitTransition.None else exit,
        modifier = modifier,
    ) {
        content()
    }
}
