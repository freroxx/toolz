/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.engine.GlassAppearance
import com.frerox.toolz.ui.liquidglass.engine.GlassCorners
import com.frerox.toolz.ui.liquidglass.engine.GlassGroup
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.liquidglass.engine.sizedFor
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlin.math.round
import kotlin.math.roundToInt

enum class GlassButtonSize(
    val height: Dp,
    val leadingStartPadding: Dp,
    val leadingEndPadding: Dp,
    val trailingPadding: Dp,
    val leadingIconSize: Dp,
    val trailingIconSize: Dp,
    val iconLabelSpacing: Dp,
    val innerCorner: Dp,
) {
    ExtraSmall(32.dp, 12.dp, 10.dp, 13.dp, 20.dp, 22.dp, 4.dp, 6.dp),
    Small(40.dp, 16.dp, 12.dp, 13.dp, 20.dp, 22.dp, 8.dp, 6.dp),
    Medium(56.dp, 24.dp, 24.dp, 15.dp, 24.dp, 26.dp, 8.dp, 8.dp),
    Large(96.dp, 48.dp, 48.dp, 29.dp, 32.dp, 38.dp, 12.dp, 12.dp),
    ExtraLarge(136.dp, 64.dp, 64.dp, 43.dp, 40.dp, 50.dp, 16.dp, 16.dp),
}

@Immutable
data class GlassSplitButtonColors(
    val leadingContainerColor: Color,
    val leadingContentColor: Color,
    val trailingContainerColor: Color,
    val trailingContentColor: Color,
    val checkedTrailingContainerColor: Color,
    val checkedTrailingContentColor: Color,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object GlassSplitButtonDefaults {
    val Gap = 4.dp
    const val ShoveStiffness = 150f
    const val ShoveDamping = 0.9f
    val MotionScheme: MotionScheme = androidx.compose.material3.MotionScheme.standard()
    const val CheckedDamping = 0.9f
    const val TintAlpha = 0.75f
    const val CheckedStateLayerAlpha = 0.12f

    val Appearance = GlassAppearance(
        bevelWidth = 12.dp,
        extrusion = 4.dp,
        strength = 80f,
        aberration = 16f,
        blurRadius = 2.dp,
    )

    fun appearance(size: GlassButtonSize): GlassAppearance = Appearance.sizedFor(size.height)

    fun checkedSpec(stiffness: Float = Spring.StiffnessMediumLow) = spring<Float>(
        dampingRatio = CheckedDamping,
        stiffness = stiffness,
        visibilityThreshold = 0.0001f,
    )

    fun leadingContentPadding(size: GlassButtonSize) =
        PaddingValues(start = size.leadingStartPadding, end = size.leadingEndPadding)

    val CollapseMergeRadius = 12.dp

    fun trailingContentPadding(size: GlassButtonSize) = PaddingValues(horizontal = size.trailingPadding)

    fun chevron(size: GlassButtonSize): @Composable RowScope.(progress: () -> Float) -> Unit = { progress ->
        Box(Modifier.size(size.trailingIconSize), contentAlignment = Alignment.Center) {
            ChevronIcon(progress)
        }
    }

    @Composable
    fun labelStyle(size: GlassButtonSize): TextStyle = with(MaterialTheme.typography) {
        when (size) {
            GlassButtonSize.ExtraSmall, GlassButtonSize.Small -> labelLarge
            GlassButtonSize.Medium -> titleMedium
            GlassButtonSize.Large -> headlineSmall
            GlassButtonSize.ExtraLarge -> headlineLarge
        }
    }

    val ChevronIcon: @Composable (progress: () -> Float) -> Unit = { progress ->
        Icon(
            Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            modifier = Modifier.graphicsLayer { rotationZ = 180f * progress() },
        )
    }

    private fun checked(container: Color, content: Color) =
        content.copy(alpha = CheckedStateLayerAlpha).compositeOver(container)

    @Composable
    fun primaryColors() = with(MaterialTheme.colorScheme) {
        GlassSplitButtonColors(
            leadingContainerColor = primaryContainer,
            leadingContentColor = onPrimaryContainer,
            trailingContainerColor = primaryContainer,
            trailingContentColor = onPrimaryContainer,
            checkedTrailingContainerColor = primary,
            checkedTrailingContentColor = onPrimary,
        )
    }

    @Composable
    fun elevatedColors(
        containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor: Color = MaterialTheme.colorScheme.primary,
        checkedContainerColor: Color = checked(containerColor, contentColor),
        checkedContentColor: Color = contentColor,
    ) = GlassSplitButtonColors(containerColor, contentColor, containerColor, contentColor, checkedContainerColor, checkedContentColor)

    @Composable
    fun filledColors(
        containerColor: Color = MaterialTheme.colorScheme.primary,
        contentColor: Color = MaterialTheme.colorScheme.onPrimary,
        checkedContainerColor: Color = checked(containerColor, contentColor),
        checkedContentColor: Color = contentColor,
    ) = GlassSplitButtonColors(containerColor, contentColor, containerColor, contentColor, checkedContainerColor, checkedContentColor)

    @Composable
    fun tonalColors(
        containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
        checkedContainerColor: Color = checked(containerColor, contentColor),
        checkedContentColor: Color = contentColor,
    ) = GlassSplitButtonColors(containerColor, contentColor, containerColor, contentColor, checkedContainerColor, checkedContentColor)

    @Composable
    fun outlinedColors(
        contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
        checkedContainerColor: Color = checked(Color.Transparent, contentColor),
        checkedContentColor: Color = contentColor,
    ) = GlassSplitButtonColors(Color.Transparent, contentColor, Color.Transparent, contentColor, checkedContainerColor, checkedContentColor)

    @Composable
    fun outlinedBorder() = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
}

internal class PressTrade(val sizes: FloatArray, val gaps: FloatArray)

internal fun pressTrade(press: FloatArray, shove: FloatArray, growth: FloatArray): PressTrade {
    val n = press.size
    val p = FloatArray(n) { press[it].coerceAtLeast(0f) }
    val share = FloatArray(n) { i ->
        val neighbors = (if (i > 0) 1 else 0) + (if (i < n - 1) 1 else 0)
        if (neighbors == 0) 0f else growth[i] / neighbors
    }
    val sizes = FloatArray(n) { i ->
        var s = p[i] * growth[i]
        if (i > 0) s -= shove[i - 1] * share[i - 1]
        if (i < n - 1) s -= shove[i + 1] * share[i + 1]
        s
    }
    val gaps = FloatArray((n - 1).coerceAtLeast(0)) { k ->
        -(p[k] - shove[k]) * share[k] - (p[k + 1] - shove[k + 1]) * share[k + 1]
    }
    return PressTrade(sizes, gaps)
}

@Stable
internal class GlassSplitButtonState {
    val checked = Animatable(0f)
    val leadingPress = Animatable(0f)
    val leadingShove = Animatable(0f)
    val trailingPress = Animatable(0f)
    val trailingShove = Animatable(0f)
    val restWidths = FloatArray(2)

    fun trade() = pressTrade(
        press = floatArrayOf(leadingPress.value, trailingPress.value),
        shove = floatArrayOf(leadingShove.value, trailingShove.value),
        growth = FloatArray(2) { PressShape.growth(restWidths[it]) },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GlassScope.GlassSplitButton(
    onLeadingClick: () -> Unit,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: GlassButtonSize = GlassButtonSize.Medium,
    colors: GlassSplitButtonColors = GlassSplitButtonDefaults.primaryColors(),
    border: BorderStroke? = null,
    appearance: GlassAppearance = GlassSplitButtonDefaults.appearance(size),
    gap: Dp = GlassSplitButtonDefaults.Gap,
    tintAlpha: Float = GlassSplitButtonDefaults.TintAlpha,
    checkedStiffness: Float = Spring.StiffnessMediumLow,
    leadingContentPadding: PaddingValues = GlassSplitButtonDefaults.leadingContentPadding(size),
    trailingContentPadding: PaddingValues = GlassSplitButtonDefaults.trailingContentPadding(size),
    trailingContentDescription: String? = "More options",
    trailingStateDescription: (checked: Boolean) -> String = { if (it) "Expanded" else "Collapsed" },
    trailingContent: @Composable RowScope.(progress: () -> Float) -> Unit = GlassSplitButtonDefaults.chevron(size),
    collapse: () -> Float = { 0f },
    leadingContent: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val group = remember { GlassGroup(mergeRadius = 0.dp) }
    val state = remember { GlassSplitButtonState() }

    LaunchedEffect(checked, noMotion) {
        val target = if (checked) 1f else 0f
        if (noMotion) {
            state.checked.snapTo(target)
        } else {
            state.checked.animateTo(target, GlassSplitButtonDefaults.checkedSpec(checkedStiffness))
        }
    }

    val gapPx = with(LocalDensity.current) { gap.toPx() }
    val full = size.height / 2
    val c = state.checked.value
    val cc = c.coerceIn(0f, 1f)
    val trailingTint = lerp(colors.trailingContainerColor, colors.checkedTrailingContainerColor, cc)
    val trailingContent = lerp(colors.trailingContentColor, colors.checkedTrailingContentColor, cc)
    val k = collapse().coerceIn(0f, 1f)
    val trailingInner = lerp(lerp(size.innerCorner, full, c), full, k)
    val collapsedWidthPx = with(LocalDensity.current) { size.iconButtonWidth(GlassIconButtonWidth.Wide).toPx() }

    Layout(
        modifier = modifier.graphicsLayer { alpha = if (enabled) 1f else 0.38f },
        content = {
            SplitSide(
                press = state.leadingPress,
                shove = state.leadingShove,
                widthDelta = { state.trade().sizes[0] },
                size = size,
                restCorners = GlassCorners(topStart = full, topEnd = size.innerCorner, bottomEnd = size.innerCorner, bottomStart = full),
                tint = colors.leadingContainerColor.withTint(tintAlpha),
                contentColor = colors.leadingContentColor,
                border = border,
                mergeRadius = GlassSplitButtonDefaults.CollapseMergeRadius * k,
                group = group,
                appearance = appearance,
                onClick = {
                    haptic.click()
                    onLeadingClick()
                },
                enabled = enabled && k < 0.5f,
                glassScale = 1f - k,
                contentModifier = Modifier
                    .graphicsLayer {
                        alpha = (1f - k * 2f).coerceIn(0f, 1f)
                        scaleX = 1f - k
                        scaleY = 1f - k
                    }
                    .padding(leadingContentPadding),
                horizontalArrangement = Arrangement.spacedBy(size.iconLabelSpacing),
                content = leadingContent,
            )
            SplitSide(
                press = state.trailingPress,
                shove = state.trailingShove,
                widthDelta = { state.trade().sizes[1] },
                size = size,
                restCorners = GlassCorners(topStart = trailingInner, topEnd = full, bottomEnd = full, bottomStart = trailingInner),
                tint = trailingTint.withTint(tintAlpha),
                contentColor = trailingContent,
                border = border,
                mergeRadius = 0.dp,
                group = group,
                appearance = appearance,
                enabled = enabled,
                onClick = {
                    haptic.tick()
                    onCheckedChange(!checked)
                },
                collapsedWidth = collapsedWidthPx,
                collapse = k,
                contentModifier = Modifier
                    .padding(trailingContentPadding)
                    .semantics {
                        trailingContentDescription?.let { contentDescription = it }
                        stateDescription = trailingStateDescription(checked)
                    },
                horizontalArrangement = Arrangement.spacedBy(size.iconLabelSpacing, Alignment.CenterHorizontally),
            ) {
                trailingContent { state.checked.value }
            }
        },
    ) { measurables, _ ->
        val leading = measurables[0].measure(Constraints())
        val trailing = measurables[1].measure(Constraints())
        val trade = state.trade()
        val leadingRest = leading.width - trade.sizes[0]
        val trailingRest = trailing.width - trade.sizes[1]
        state.restWidths[0] = leadingRest
        state.restWidths[1] = trailingRest
        val leadingSlot = leading.width * (1f - k)
        val gapSlot = gapPx * (1f - k)
        val restWidth = leadingRest * (1f - k) + gapSlot + trailingRest
        val height = size.height.toPx()
        val centerY = height / 2f
        layout(restWidth.roundToInt(), height.roundToInt()) {
            leading.placeRelative(round(leadingSlot - leading.width).toInt(), round(centerY - leading.height / 2f).toInt())
            val trailingX = leadingSlot + gapSlot + trade.gaps[0]
            trailing.placeRelative(round(trailingX).toInt(), round(centerY - trailing.height / 2f).toInt())
        }
    }
}

internal fun Color.withTint(tintAlpha: Float) = copy(alpha = alpha * tintAlpha)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GlassScope.SplitSide(
    press: Animatable<Float, *>,
    shove: Animatable<Float, *>,
    widthDelta: () -> Float,
    size: GlassButtonSize,
    restCorners: GlassCorners,
    tint: Color,
    contentColor: Color,
    border: BorderStroke?,
    mergeRadius: Dp,
    group: GlassGroup,
    appearance: GlassAppearance,
    onClick: () -> Unit,
    contentModifier: Modifier,
    horizontalArrangement: Arrangement.Horizontal,
    enabled: Boolean = true,
    glassScale: Float = 1f,
    collapsedWidth: Float = Float.NaN,
    collapse: Float = 0f,
    content: @Composable RowScope.() -> Unit,
) {
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressSpring(
        interactionSource = interactionSource,
        press = press,
        spatialSpec = GlassSplitButtonDefaults.MotionScheme.slowSpatialSpec(),
        shove = shove,
        shoveSpec = spring(GlassSplitButtonDefaults.ShoveDamping, GlassSplitButtonDefaults.ShoveStiffness),
    )
    val squish by animateFloatAsState(
        targetValue = if (pressed && !noMotion) 1f else 0f,
        animationSpec = if (noMotion) snap() else GlassSplitButtonDefaults.MotionScheme.fastSpatialSpec(),
        label = "splitSideSquish",
    )
    val corners = restCorners.lerpTo(GlassCorners(PressShape.corner(size.height)), squish)
    val focusShape = RoundedCornerShape(
        corners.topStart.coerceAtLeast(0.dp),
        corners.topEnd.coerceAtLeast(0.dp),
        corners.bottomEnd.coerceAtLeast(0.dp),
        corners.bottomStart.coerceAtLeast(0.dp),
    )

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .glass(
                corners = corners,
                tint = tint,
                group = group,
                scale = glassScale,
                appearance = appearance,
                mergeRadius = mergeRadius,
            )
            .then(if (border != null) Modifier.border(border, focusShape) else Modifier)
            .glassFocusRing(interactionSource, focusShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalTextStyle provides GlassSplitButtonDefaults.labelStyle(size),
        ) {
            Row(
                modifier = Modifier
                    .layout { measurable, _ ->
                        val placeable = measurable.measure(Constraints())
                        var natural = placeable.width.toFloat().coerceAtLeast(1f)
                        if (!collapsedWidth.isNaN()) natural += (collapsedWidth - natural) * collapse
                        val w = (natural + widthDelta()).coerceAtLeast(0f)
                        val h = size.height.toPx() * PressShape.scale(press.value)
                        layout(w.roundToInt(), h.roundToInt()) {
                            placeable.place(((w - placeable.width) / 2f).roundToInt(), ((h - placeable.height) / 2f).roundToInt())
                        }
                    }
                    .then(contentModifier),
                horizontalArrangement = horizontalArrangement,
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

internal fun GlassCorners.lerpTo(other: GlassCorners, t: Float) = GlassCorners(
    topStart = lerp(topStart, other.topStart, t),
    topEnd = lerp(topEnd, other.topEnd, t),
    bottomEnd = lerp(bottomEnd, other.bottomEnd, t),
    bottomStart = lerp(bottomStart, other.bottomStart, t),
)
