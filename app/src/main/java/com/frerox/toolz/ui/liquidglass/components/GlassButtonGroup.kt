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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.engine.GlassAppearance
import com.frerox.toolz.ui.liquidglass.engine.GlassCorners
import com.frerox.toolz.ui.liquidglass.engine.GlassGroup
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlin.math.roundToInt

@Immutable
data class GlassButtonGroupColors(
    val containerColor: Color,
    val contentColor: Color,
    val checkedContainerColor: Color,
    val checkedContentColor: Color,
)

object GlassButtonGroupDefaults {
    val Gap = GlassSplitButtonDefaults.Gap
    const val TintAlpha = GlassSplitButtonDefaults.TintAlpha
    val Appearance: GlassAppearance = GlassSplitButtonDefaults.Appearance

    fun appearance(size: GlassButtonSize): GlassAppearance = GlassSplitButtonDefaults.appearance(size)

    fun contentPadding(size: GlassButtonSize) = PaddingValues(horizontal = size.leadingStartPadding)

    @Composable
    fun primaryColors() = with(MaterialTheme.colorScheme) {
        GlassButtonGroupColors(
            containerColor = primaryContainer,
            contentColor = onPrimaryContainer,
            checkedContainerColor = primary,
            checkedContentColor = onPrimary,
        )
    }
}

/**
 * Single-select convenience overload matching ToolzConnectedButtonGroup.
 */
@Composable
fun GlassScope.GlassButtonGroup(
    selectedIndex: Int,
    options: List<String>,
    onOptionSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: GlassButtonSize = GlassButtonSize.Small,
    colors: GlassButtonGroupColors = GlassButtonGroupDefaults.primaryColors(),
    appearance: GlassAppearance = GlassButtonGroupDefaults.appearance(size),
) {
    val checked = remember(selectedIndex, options.size) {
        List(options.size) { it == selectedIndex }
    }
    GlassButtonGroup(
        checked = checked,
        onCheckedChange = { index, isChecked ->
            if (isChecked || index == selectedIndex) {
                onOptionSelected(index)
            }
        },
        modifier = modifier,
        enabled = enabled,
        size = size,
        role = Role.RadioButton,
        colors = colors,
        appearance = appearance,
    ) { index ->
        Text(
            text = options[index],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GlassScope.GlassButtonGroup(
    checked: List<Boolean>,
    onCheckedChange: (index: Int, checked: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: GlassButtonSize = GlassButtonSize.Medium,
    role: Role = Role.Checkbox,
    colors: GlassButtonGroupColors = GlassButtonGroupDefaults.primaryColors(),
    appearance: GlassAppearance = GlassButtonGroupDefaults.appearance(size),
    gap: Dp = GlassButtonGroupDefaults.Gap,
    tintAlpha: Float = GlassButtonGroupDefaults.TintAlpha,
    checkedStiffness: Float = Spring.StiffnessMediumLow,
    contentPadding: PaddingValues = GlassButtonGroupDefaults.contentPadding(size),
    item: @Composable RowScope.(index: Int) -> Unit,
) {
    val count = checked.size
    val spatialSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val group = remember { GlassGroup(mergeRadius = 0.dp) }
    val presses = remember(count) { List(count) { Animatable(0f) } }

    Layout(
        modifier = modifier.graphicsLayer { alpha = if (enabled) 1f else 0.38f },
        content = {
            for (index in 0 until count) {
                GlassGroupButton(
                    index = index,
                    count = count,
                    checked = checked[index],
                    enabled = enabled,
                    onCheckedChange = { onCheckedChange(index, it) },
                    size = size,
                    role = role,
                    colors = colors,
                    tintAlpha = tintAlpha,
                    checkedStiffness = checkedStiffness,
                    appearance = appearance,
                    group = group,
                    press = presses[index],
                    spatialSpec = spatialSpec,
                    contentPadding = contentPadding,
                    content = { item(index) },
                )
            }
        },
    ) { measurables, constraints ->
        val spacingPx = gap.roundToPx()
        val totalSpacing = spacingPx * (count - 1).coerceAtLeast(0)
        val height = size.height.roundToPx()
        val intrinsic = IntArray(count) { measurables[it].maxIntrinsicWidth(height) }

        val fillWidth = constraints.minWidth - totalSpacing
        val base = if (count > 0 && fillWidth > intrinsic.sum()) {
            IntArray(count) { maxOf(fillWidth / count, intrinsic[it]) }
        } else {
            intrinsic
        }

        val widths = base.copyOf()
        if (count > 1) {
            for (i in 0 until count) {
                val t = presses[i].value.coerceAtLeast(0f)
                if (t == 0f) continue
                val prev = i - 1
                val next = i + 1
                when (i) {
                    0, count - 1 -> {
                        val neighbor = if (i == 0) next else prev
                        val growth = (t * PressShape.growth(base[i].toFloat())).roundToInt()
                        widths[neighbor] -= growth
                        widths[i] += growth
                    }
                    else -> {
                        val growth = (t * PressShape.growth(base[i].toFloat()) / 2f).roundToInt()
                        widths[prev] -= growth
                        widths[next] -= growth
                        widths[i] += growth * 2
                    }
                }
            }
        }

        val tops = IntArray(count)
        val placeables = measurables.mapIndexed { i, measurable ->
            val w = widths[i].coerceAtLeast(0)
            val h = height * PressShape.scale(presses[i].value)
            tops[i] = ((height - h) / 2f).roundToInt()
            val bottom = ((height + h) / 2f).roundToInt()
            measurable.measure(Constraints.fixed(w, bottom - tops[i]))
        }
        val width = (placeables.sumOf { it.width } + totalSpacing)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        layout(width, height) {
            var x = 0
            placeables.forEachIndexed { i, placeable ->
                placeable.placeRelative(x, tops[i])
                x += placeable.width + spacingPx
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GlassScope.GlassGroupButton(
    index: Int,
    count: Int,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    size: GlassButtonSize,
    role: Role,
    colors: GlassButtonGroupColors,
    tintAlpha: Float,
    checkedStiffness: Float,
    appearance: GlassAppearance,
    group: GlassGroup,
    press: Animatable<Float, *>,
    spatialSpec: AnimationSpec<Float>,
    contentPadding: PaddingValues,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressSpring(interactionSource, press, spatialSpec)
    val squish by animateFloatAsState(
        targetValue = if (pressed && !noMotion) 1f else 0f,
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "groupButtonSquish",
    )

    val checkedProgress = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked, noMotion) {
        val target = if (checked) 1f else 0f
        if (noMotion) {
            checkedProgress.snapTo(target)
        } else {
            checkedProgress.animateTo(target, GlassSplitButtonDefaults.checkedSpec(checkedStiffness))
        }
    }
    val c = checkedProgress.value
    val cc = c.coerceIn(0f, 1f)

    val full = size.height / 2
    val inner = lerp(size.innerCorner, full, c)
    val leading = index == 0
    val trailing = index == count - 1
    val restCorners = GlassCorners(
        topStart = if (leading) full else inner,
        topEnd = if (trailing) full else inner,
        bottomEnd = if (trailing) full else inner,
        bottomStart = if (leading) full else inner,
    )
    val corners = restCorners.lerpTo(GlassCorners(PressShape.corner(size.height)), squish)
    val focusShape = RoundedCornerShape(
        corners.topStart.coerceAtLeast(0.dp),
        corners.topEnd.coerceAtLeast(0.dp),
        corners.bottomEnd.coerceAtLeast(0.dp),
        corners.bottomStart.coerceAtLeast(0.dp),
    )
    val tint = lerp(colors.containerColor, colors.checkedContainerColor, cc).withTint(tintAlpha)
    val contentColor = lerp(colors.contentColor, colors.checkedContentColor, cc)

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .glass(
                corners = corners,
                tint = tint,
                group = group,
                appearance = appearance,
            )
            .glassFocusRing(interactionSource, focusShape)
            .toggleable(
                value = checked,
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = role,
                onValueChange = {
                    haptic.tick()
                    onCheckedChange(it)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .wrapContentWidth(unbounded = true)
                .padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(size.iconLabelSpacing, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides contentColor,
                LocalTextStyle provides GlassSplitButtonDefaults.labelStyle(size),
            ) {
                content()
            }
        }
    }
}
