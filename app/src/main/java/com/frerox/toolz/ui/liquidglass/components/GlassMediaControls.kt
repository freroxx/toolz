/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.engine.GlassAppearance
import com.frerox.toolz.ui.liquidglass.engine.GlassCorners
import com.frerox.toolz.ui.liquidglass.engine.GlassGroup
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.liquidglass.engine.sizedFor
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlin.math.roundToInt

object GlassMediaControlsDefaults {
    val Height = 96.dp
    val SideWidth = 64.dp
    val PlayWidth = 128.dp
    val Spacing = 8.dp
    val PausedCorner = Height / 2
    val PlayingCorner = 24.dp
    val SideCorner = Height / 2
    val SideIconSize = 32.dp
    val PlayIconSize = 40.dp
    const val ShoveStiffness = 60f
    const val ShoveDamping = 0.45f
    val TravelMergeRadius = 60.dp
    const val ShrinkDelay = 0.35f
    const val IconFadeEnd = 0.2f
    const val TintAlpha = 0.75f
    val Appearance = GlassAppearance().sizedFor(Height)

    @Composable
    fun colors(
        sideContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
        sideContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
        pausedContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
        pausedContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
        playingContainerColor: Color = MaterialTheme.colorScheme.primary,
        playingContentColor: Color = MaterialTheme.colorScheme.onPrimary,
    ) = GlassMediaControlsColors(
        sideContainerColor,
        sideContentColor,
        pausedContainerColor,
        pausedContentColor,
        playingContainerColor,
        playingContentColor,
    )
}

@Immutable
data class GlassMediaControlsColors(
    val sideContainerColor: Color,
    val sideContentColor: Color,
    val pausedContainerColor: Color,
    val pausedContentColor: Color,
    val playingContainerColor: Color,
    val playingContentColor: Color,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GlassScope.GlassMediaControls(
    playing: Boolean,
    onPlayingChange: (Boolean) -> Unit,
    onLeadingAction: () -> Unit,
    onTrailingAction: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector = Icons.Filled.Replay10,
    leadingContentDescription: String = "Replay 10 seconds",
    trailingIcon: ImageVector = Icons.Filled.Forward10,
    trailingContentDescription: String = "Forward 10 seconds",
    alwaysShowSideButtons: Boolean = false,
    colors: GlassMediaControlsColors = GlassMediaControlsDefaults.colors(),
    appearance: GlassAppearance = GlassMediaControlsDefaults.Appearance,
    travelMergeRadius: Dp = GlassMediaControlsDefaults.TravelMergeRadius,
    tintAlpha: Float = GlassMediaControlsDefaults.TintAlpha,
    expansionStiffness: Float = Spring.StiffnessVeryLow,
) {
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val haptic = rememberToolzHapticFeedback()
    val spatialSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val sidePressGrowth = PressShape.growth(GlassMediaControlsDefaults.SideWidth)
    val playPressGrowth = PressShape.growth(GlassMediaControlsDefaults.PlayWidth)
    val pressedCorner = PressShape.corner(GlassMediaControlsDefaults.Height)
    val group = remember { GlassGroup(mergeRadius = 0.dp) }

    val replayPress = remember { Animatable(0f) }
    val playPress = remember { Animatable(0f) }
    val forwardPress = remember { Animatable(0f) }
    val replayShove = remember { Animatable(0f) }
    val playShove = remember { Animatable(0f) }
    val forwardShove = remember { Animatable(0f) }
    val shoveSpec = spring<Float>(
        dampingRatio = GlassMediaControlsDefaults.ShoveDamping,
        stiffness = GlassMediaControlsDefaults.ShoveStiffness,
    )

    val sidesOut = playing || alwaysShowSideButtons
    val expansion by animateFloatAsState(
        targetValue = if (sidesOut) 1f else 0f,
        animationSpec = if (noMotion) {
            snap()
        } else {
            spring(
                dampingRatio = if (sidesOut) Spring.DampingRatioLowBouncy else Spring.DampingRatioNoBouncy,
                stiffness = expansionStiffness,
                visibilityThreshold = 0.0001f,
            )
        },
        label = "glassMediaExpansion",
    )
    val collapse = 1f - expansion
    val shrink = ((collapse - GlassMediaControlsDefaults.ShrinkDelay) /
        (1f - GlassMediaControlsDefaults.ShrinkDelay)).coerceIn(0f, 1f)
    val sideIconAlpha = (1f - collapse / GlassMediaControlsDefaults.IconFadeEnd).coerceIn(0f, 1f)
    val travel = (4f * expansion * collapse).coerceIn(0f, 1f)
    SideEffect { group.mergeRadius = if (noMotion) 0.dp else travelMergeRadius * travel }

    val sideTint = colors.sideContainerColor.copy(alpha = tintAlpha)
    val effectsSpec = if (noMotion) snap<Color>() else MaterialTheme.motionScheme.defaultEffectsSpec()
    val playTint by animateColorAsState(
        targetValue = if (playing) {
            colors.playingContainerColor.copy(alpha = tintAlpha)
        } else {
            colors.pausedContainerColor.copy(alpha = tintAlpha)
        },
        animationSpec = effectsSpec,
        label = "glassMediaPlayTint",
    )
    val playIconColor by animateColorAsState(
        targetValue = if (playing) colors.playingContentColor else colors.pausedContentColor,
        animationSpec = effectsSpec,
        label = "glassMediaPlayIcon",
    )

    Layout(
        modifier = modifier,
        content = {
            MediaButton(
                press = replayPress,
                shove = replayShove,
                spatialSpec = spatialSpec,
                shoveSpec = shoveSpec,
                restCorner = GlassMediaControlsDefaults.SideCorner,
                pressedCorner = pressedCorner,
                enabled = sidesOut,
                scale = 1f - shrink,
                contentAlpha = sideIconAlpha,
                tint = sideTint,
                group = group,
                appearance = appearance,
                onClick = {
                    haptic.click()
                    onLeadingAction()
                },
            ) {
                MediaIcon(leadingIcon, leadingContentDescription, GlassMediaControlsDefaults.SideIconSize, colors.sideContentColor)
            }
            MediaButton(
                press = playPress,
                shove = playPress,
                spatialSpec = spatialSpec,
                shoveSpec = shoveSpec,
                restCorner = if (playing) GlassMediaControlsDefaults.PlayingCorner else GlassMediaControlsDefaults.PausedCorner,
                pressedCorner = pressedCorner,
                tint = playTint,
                group = group,
                appearance = appearance,
                onClick = {
                    haptic.tick()
                    onPlayingChange(!playing)
                },
            ) {
                Crossfade(
                    targetState = playing,
                    animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.fastEffectsSpec(),
                    label = "glassMediaPlayPause",
                ) { isPlaying ->
                    MediaIcon(
                        icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        size = GlassMediaControlsDefaults.PlayIconSize,
                        tint = playIconColor,
                    )
                }
            }
            MediaButton(
                press = forwardPress,
                shove = forwardShove,
                spatialSpec = spatialSpec,
                shoveSpec = shoveSpec,
                restCorner = GlassMediaControlsDefaults.SideCorner,
                pressedCorner = pressedCorner,
                enabled = sidesOut,
                scale = 1f - shrink,
                contentAlpha = sideIconAlpha,
                tint = sideTint,
                group = group,
                appearance = appearance,
                onClick = {
                    haptic.click()
                    onTrailingAction()
                },
            ) {
                MediaIcon(trailingIcon, trailingContentDescription, GlassMediaControlsDefaults.SideIconSize, colors.sideContentColor)
            }
        },
    ) { measurables, constraints ->
        val height = GlassMediaControlsDefaults.Height.roundToPx()
        val spacing = GlassMediaControlsDefaults.Spacing.roundToPx()
        val side = GlassMediaControlsDefaults.SideWidth.toPx()
        val growth = sidePressGrowth.toPx()
        val playGrowth = playPressGrowth.toPx()

        val r = replayPress.value.coerceAtLeast(0f)
        val p = playPress.value.coerceAtLeast(0f)
        val f = forwardPress.value.coerceAtLeast(0f)
        val rs = replayShove.value
        val ps = playShove.value
        val fs = forwardShove.value
        val playBase = GlassMediaControlsDefaults.PlayWidth.toPx()
        val replayWidth = (side + r * growth - ps * playGrowth / 2f).roundToInt().coerceAtLeast(0)
        val forwardWidth = (side + f * growth - ps * playGrowth / 2f).roundToInt().coerceAtLeast(0)
        val playWidth = (playBase + p * playGrowth - (rs + fs) * growth).roundToInt().coerceAtLeast(0)
        val leftGap = spacing - ((r - rs) * growth + (p - ps) * playGrowth / 2f).roundToInt()
        val rightGap = spacing - ((f - fs) * growth + (p - ps) * playGrowth / 2f).roundToInt()

        val widths = intArrayOf(replayWidth, playWidth, forwardWidth)
        val ownScale = floatArrayOf(PressShape.scale(r), PressShape.scale(p), PressShape.scale(f))
        val tops = IntArray(3)
        val (replay, play, forward) = measurables.mapIndexed { i, measurable ->
            val h = height * ownScale[i]
            tops[i] = ((height - h) / 2f).roundToInt()
            val bottom = ((height + h) / 2f).roundToInt()
            measurable.measure(
                constraints.copy(
                    minWidth = widths[i],
                    maxWidth = widths[i],
                    minHeight = (bottom - tops[i]).coerceAtLeast(0),
                    maxHeight = (bottom - tops[i]).coerceAtLeast(0),
                ),
            )
        }

        val e = expansion.coerceAtLeast(0f)
        val playX = (e * (replay.width + leftGap)).roundToInt()
        val forwardX = playX + play.width - forward.width + (e * (forward.width + rightGap)).roundToInt()
        val width = maxOf(playX + play.width, forwardX + forward.width)
        layout(width, height) {
            replay.placeRelative(0, tops[0])
            forward.placeRelative(forwardX, tops[2])
            play.placeRelative(playX, tops[1])
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GlassScope.MediaButton(
    press: Animatable<Float, *>,
    shove: Animatable<Float, *>,
    spatialSpec: AnimationSpec<Float>,
    shoveSpec: AnimationSpec<Float>,
    restCorner: Dp,
    pressedCorner: Dp,
    tint: Color,
    group: GlassGroup,
    appearance: GlassAppearance,
    onClick: () -> Unit,
    enabled: Boolean = true,
    scale: Float = 1f,
    contentAlpha: Float = 1f,
    content: @Composable () -> Unit,
) {
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressSpring(
        interactionSource = interactionSource,
        press = press,
        spatialSpec = spatialSpec,
        shove = if (shove === press) null else shove,
        shoveSpec = shoveSpec,
    )

    val corner by animateDpAsState(
        targetValue = if (pressed) pressedCorner else restCorner,
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "glassMediaCorner",
    )

    Box(
        modifier = Modifier
            .glass(
                corners = GlassCorners(corner),
                tint = tint,
                group = group,
                scale = scale,
                appearance = appearance,
            )
            .glassFocusRing(interactionSource, RoundedCornerShape(corner.coerceAtLeast(0.dp)))
            .graphicsLayer { alpha = contentAlpha }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun MediaIcon(
    icon: ImageVector,
    contentDescription: String,
    size: Dp,
    tint: Color,
) {
    Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(size), tint = tint)
}
