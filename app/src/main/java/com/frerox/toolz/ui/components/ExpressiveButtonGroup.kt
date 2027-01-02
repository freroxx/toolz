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

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupScope
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.components.GlassButtonGroup
import com.frerox.toolz.ui.liquidglass.components.GlassButtonGroupDefaults
import com.frerox.toolz.ui.liquidglass.components.GlassButtonSize
import com.frerox.toolz.ui.liquidglass.components.GlassSplitButtonDefaults
import com.frerox.toolz.ui.liquidglass.components.PressShape
import com.frerox.toolz.ui.liquidglass.components.PressSpring
import com.frerox.toolz.ui.liquidglass.engine.materialGlassSurface
import com.frerox.toolz.ui.liquidglass.glassSurfaceTint
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.ToolzTheme
import kotlin.math.roundToInt

/**
 * Expressive Button Group with overflow support.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzExpressiveButtonGroup(
    modifier: Modifier = Modifier,
    content: ButtonGroupScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    ButtonGroup(
        modifier = modifier,
        overflowIndicator = { menuState ->
            FilledIconButton(
                onClick = {
                    haptic.tick()
                    menuState.show()
                },
                shapes = IconButtonDefaults.shapes(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More",
                )
            }
        },
        content = content,
    )
}

/**
 * Connected Button Group built 1:1 on `Rahkeen/MaterialGlass`'s `GlassButtonGroup`
 * geometry & physics across all three rendering tiers:
 *
 * - **FloatingGlass** (`floatingGlass = true` inside `GlassScope`): exact
 *   MaterialGlass `GlassButtonGroup` with smooth-union SDF refraction.
 * - **InlineGlass**: crisp architectural glass segments sharing the exact
 *   connected pill geometry — 4dp gap, full-pill outer corners, soft inner corners
 *   that morph to a **full pill when checked**, `PressShape` squish + neighbor
 *   width trade (total group width never changes!).
 * - **Performance**: exact same gorgeous M3 Expressive connected geometry and
 *   pill morphing, pure opaque tonal fills + subtle `0.5dp` hairline on unchecked
 *   segments, zero shaders, zero blurs, instant/snappy response.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzConnectedButtonGroup(
    selectedIndex: Int,
    options: List<String>,
    onOptionSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    unCheckedIcons: List<ImageVector> = emptyList(),
    checkedIcons: List<ImageVector> = emptyList(),
    floatingGlass: Boolean = false,
    size: GlassButtonSize = GlassButtonSize.Small,
) {
    val tier = currentToolzVisualTier(preferFloatingGlass = floatingGlass)
    val backdrop = LocalLiquidGlassBackdrop.current

    if (tier == ToolzVisualTier.FloatingGlass && backdrop != null && unCheckedIcons.isEmpty()) {
        with(backdrop) {
            GlassButtonGroup(
                selectedIndex = selectedIndex,
                options = options,
                onOptionSelected = onOptionSelected,
                modifier = modifier,
                enabled = enabled,
                size = size,
            )
        }
        return
    }

    val checked = remember(selectedIndex, options.size) {
        List(options.size) { it == selectedIndex }
    }
    ConnectedExpressiveGroupLayout(
        checked = checked,
        onCheckedChange = { index, _ -> onOptionSelected(index) },
        modifier = modifier,
        enabled = enabled,
        size = size,
        role = Role.RadioButton,
        tier = tier,
    ) { index ->
        val hasIcons = unCheckedIcons.size > index && checkedIcons.size > index
        if (hasIcons) {
            Icon(
                imageVector = if (selectedIndex == index) checkedIcons[index] else unCheckedIcons[index],
                contentDescription = options[index],
                modifier = Modifier.size(size.leadingIconSize),
            )
            Spacer(Modifier.size(size.iconLabelSpacing))
        }
        Text(
            text = options[index],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Multi-select connected button group matching `Rahkeen/MaterialGlass`'s
 * `GlassButtonGroup` pill-morphing geometry and spring width trade.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzMultiSelectButtonGroup(
    checked: List<Boolean>,
    options: List<String>,
    onCheckedChange: (index: Int, checked: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    floatingGlass: Boolean = false,
    size: GlassButtonSize = GlassButtonSize.Small,
) {
    val tier = currentToolzVisualTier(preferFloatingGlass = floatingGlass)
    val backdrop = LocalLiquidGlassBackdrop.current

    if (tier == ToolzVisualTier.FloatingGlass && backdrop != null) {
        with(backdrop) {
            GlassButtonGroup(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = modifier,
                enabled = enabled,
                size = size,
                role = Role.Checkbox,
            ) { idx ->
                Text(
                    text = options[idx],
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }

    ConnectedExpressiveGroupLayout(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        size = size,
        role = Role.Checkbox,
        tier = tier,
    ) { idx ->
        Text(
            text = options[idx],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectedExpressiveGroupLayout(
    checked: List<Boolean>,
    onCheckedChange: (index: Int, checked: Boolean) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    size: GlassButtonSize,
    role: Role,
    tier: ToolzVisualTier,
    gap: Dp = GlassButtonGroupDefaults.Gap,
    item: @Composable RowScope.(index: Int) -> Unit,
) {
    val count = checked.size
    if (count == 0) return

    val noMotion = isToolzReducedMotion()
    val spatialSpec = if (noMotion) snap() else MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val presses = remember(count) { List(count) { Animatable(0f) } }
    val insideGlass = LocalInsideGlassSurface.current
    val useInlineGlass = tier == ToolzVisualTier.InlineGlass && !insideGlass

    Layout(
        modifier = modifier.graphicsLayer { alpha = if (enabled) 1f else 0.38f },
        content = {
            for (index in 0 until count) {
                ConnectedExpressiveSegment(
                    index = index,
                    count = count,
                    checked = checked[index],
                    enabled = enabled,
                    onCheckedChange = { onCheckedChange(index, it) },
                    size = size,
                    role = role,
                    useInlineGlass = useInlineGlass,
                    noMotion = noMotion,
                    press = presses[index],
                    spatialSpec = spatialSpec,
                    content = { item(index) },
                )
            }
        },
    ) { measurables, constraints ->
        val spacingPx = gap.roundToPx()
        val totalSpacing = spacingPx * (count - 1).coerceAtLeast(0)
        val height = size.height.roundToPx()
        val intrinsic = IntArray(count) { measurables[it].maxIntrinsicWidth(height) }

        val hasFixedWidth = constraints.hasBoundedWidth && constraints.minWidth == constraints.maxWidth
        val availableWidth = (constraints.maxWidth - totalSpacing).coerceAtLeast(0)
        val base = when {
            count > 0 && hasFixedWidth -> {
                val share = availableWidth / count
                IntArray(count) { share }
            }
            count > 0 && constraints.minWidth - totalSpacing > intrinsic.sum() -> {
                val fillWidth = constraints.minWidth - totalSpacing
                IntArray(count) { maxOf(fillWidth / count, intrinsic[it]) }
            }
            else -> intrinsic
        }

        // MaterialGlass actor/reactor width trade: pressed segment grows and
        // borrows from its neighbors so total width stays completely locked.
        val widths = base.copyOf()
        if (count > 1 && !noMotion) {
            val pressFactor = 0.65f
            for (i in 0 until count) {
                val t = presses[i].value.coerceAtLeast(0f) * pressFactor
                if (t <= 0.0001f) continue
                val prev = i - 1
                val next = i + 1
                when (i) {
                    0, count - 1 -> {
                        val neighbor = if (i == 0) next else prev
                        val growth = (t * PressShape.growth(base[i].toFloat())).roundToInt()
                            .coerceAtMost((base[neighbor] * 0.25f).roundToInt())
                        widths[neighbor] -= growth
                        widths[i] += growth
                    }
                    else -> {
                        val maxSide = minOf((base[prev] * 0.25f).roundToInt(), (base[next] * 0.25f).roundToInt())
                        val growth = (t * PressShape.growth(base[i].toFloat()) / 2f).roundToInt()
                            .coerceAtMost(maxSide)
                        widths[prev] -= growth
                        widths[next] -= growth
                        widths[i] += growth * 2
                    }
                }
            }
        }

        val placeables = measurables.mapIndexed { i, measurable ->
            val w = widths[i].coerceAtLeast(0)
            measurable.measure(Constraints.fixed(w, height))
        }
        val width = (placeables.sumOf { it.width } + totalSpacing)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        layout(width, height) {
            var x = 0
            placeables.forEach { placeable ->
                placeable.placeRelative(x, 0)
                x += placeable.width + spacingPx
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectedExpressiveSegment(
    index: Int,
    count: Int,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    size: GlassButtonSize,
    role: Role,
    useInlineGlass: Boolean,
    noMotion: Boolean,
    press: Animatable<Float, *>,
    spatialSpec: androidx.compose.animation.core.AnimationSpec<Float>,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val isDark = LocalIsDarkTheme.current
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressSpring(interactionSource, press, spatialSpec)

    val squish by animateFloatAsState(
        targetValue = if (pressed && !noMotion) 1f else 0f,
        animationSpec = if (noMotion) snap() else GlassSplitButtonDefaults.MotionScheme.fastSpatialSpec(),
        label = "connectedSegSquish",
    )

    val checkedProgress = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked, noMotion) {
        val target = if (checked) 1f else 0f
        if (noMotion) {
            checkedProgress.snapTo(target)
        } else {
            checkedProgress.animateTo(target, GlassSplitButtonDefaults.checkedSpec())
        }
    }
    val c = checkedProgress.value
    val cc = c.coerceIn(0f, 1f)

    // MaterialGlass single-family color rule:
    // Resting segments = calm container, Active segment = crisp primary accent.
    val restingBg = if (useInlineGlass) {
        scheme.surfaceContainerHigh
    } else {
        scheme.surfaceContainerHigh
    }
    val activeBg = scheme.primary
    val bgColor = lerp(restingBg, activeBg, cc)
    val contentColor = lerp(scheme.onSurface, scheme.onPrimary, cc)

    // Exact MaterialGlass corner morphing:
    // Outer ends = full pill; inner corners = small rest -> full pill when checked -> PressShape on press.
    val full = size.height / 2
    val inner = lerp(size.innerCorner, full, c).coerceAtLeast(0.dp)
    val pressCorner = PressShape.corner(size.height)
    val leading = index == 0
    val trailing = index == count - 1
    val shape = RoundedCornerShape(
        topStart = lerp(if (leading) full else inner, pressCorner, squish).coerceAtLeast(0.dp),
        topEnd = lerp(if (trailing) full else inner, pressCorner, squish).coerceAtLeast(0.dp),
        bottomEnd = lerp(if (trailing) full else inner, pressCorner, squish).coerceAtLeast(0.dp),
        bottomStart = lerp(if (leading) full else inner, pressCorner, squish).coerceAtLeast(0.dp),
    )

    val surfaceModifier = if (useInlineGlass) {
        val glassTint = glassSurfaceTint(
            containerColor = bgColor,
            minAlpha = if (checked) 0.80f else 0.54f,
            maxAlpha = 0.92f,
            multiplier = if (checked) 2.25f else 1.55f,
        )
        Modifier.materialGlassSurface(
            shape = shape,
            tint = glassTint,
            rimStrength = if (checked) 0.36f else if (isDark) 0.24f else 0.32f,
            bevelScale = 0.70f,
            fallbackBackingColor = scheme.surface,
            fastMode = true,
        )
    } else {
        // Dedicated crisp Performance Mode / nested tonal segment.
        val border: BorderStroke? = if (cc < 0.75f) {
            ToolzSurfaceTokens.performanceCardBorder(
                color = scheme.outlineVariant.copy(alpha = 1f - cc),
            )
        } else null
        Modifier
            .clip(shape)
            .background(bgColor, shape)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
    }

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .then(surfaceModifier)
            .clip(shape)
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
                .padding(horizontal = size.leadingStartPadding.coerceAtLeast(12.dp)),
            horizontalArrangement = Arrangement.spacedBy(size.iconLabelSpacing, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides contentColor,
                LocalTextStyle provides GlassSplitButtonDefaults.labelStyle(size).copy(
                    fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                ),
            ) {
                content()
            }
        }
    }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExpressiveButtonGroupPreview() {
    ToolzTheme(dynamicColor = false) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            var selectedIndex by remember { mutableIntStateOf(0) }
            val options = listOf("Work", "Rest", "Focus")
            val unCheckedIcons = listOf(Icons.Outlined.Home, Icons.Outlined.Search, Icons.Outlined.Settings)
            val checkedIcons = listOf(Icons.Filled.Home, Icons.Filled.Search, Icons.Filled.Settings)

            ToolzConnectedButtonGroup(
                selectedIndex = selectedIndex,
                options = options,
                onOptionSelected = { selectedIndex = it },
                unCheckedIcons = unCheckedIcons,
                checkedIcons = checkedIcons,
            )
        }
    }
}
