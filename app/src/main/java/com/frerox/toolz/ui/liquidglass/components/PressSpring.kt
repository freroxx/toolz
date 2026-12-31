/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.launch

internal const val PressReleaseThreshold = 0.75f

/**
 * Drives [press] toward 1 while pressed and back to 0 on release, and [shove]
 * on its own softer spring. Collapses to instant snap under reduced motion or
 * performance mode.
 */
@Composable
internal fun PressSpring(
    interactionSource: MutableInteractionSource,
    press: Animatable<Float, *>,
    spatialSpec: AnimationSpec<Float>,
    shove: Animatable<Float, *>? = null,
    shoveSpec: AnimationSpec<Float> = spatialSpec,
) {
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    LaunchedEffect(interactionSource, press, noMotion) {
        interactionSource.interactions
            .scan(emptySet<PressInteraction.Press>()) { presses, interaction ->
                when (interaction) {
                    is PressInteraction.Press -> presses + interaction
                    is PressInteraction.Release -> presses - interaction.press
                    is PressInteraction.Cancel -> presses - interaction.press
                    else -> presses
                }
            }
            .map { it.isNotEmpty() }
            .distinctUntilChanged()
            .collectLatest { isPressed ->
                if (noMotion) {
                    press.snapTo(if (isPressed) 1f else 0f)
                    shove?.snapTo(if (isPressed) 1f else 0f)
                    return@collectLatest
                }
                if (isPressed) {
                    launch { press.animateTo(1f, spatialSpec) }
                    if (shove != null) launch { shove.animateTo(1f, shoveSpec) }
                } else {
                    snapshotFlow { press.value }.first { it > PressReleaseThreshold }
                    if (shove != null) launch { shove.animateTo(0f, shoveSpec) }
                    press.animateTo(0f, spatialSpec)
                }
            }
    }
}

/**
 * Visible keyboard/D-pad focus ring for glass controls that disable default
 * ripple indication.
 */
@Composable
internal fun Modifier.glassFocusRing(
    interactionSource: MutableInteractionSource,
    shape: Shape = RoundedCornerShape(16.dp),
): Modifier {
    val focused by interactionSource.collectIsFocusedAsState()
    return if (focused) {
        this
            .focusable(interactionSource = interactionSource)
            .border(2.dp, MaterialTheme.colorScheme.primary, shape)
    } else {
        this.focusable(interactionSource = interactionSource)
    }
}
