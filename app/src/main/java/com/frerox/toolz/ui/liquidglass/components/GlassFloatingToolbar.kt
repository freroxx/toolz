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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarColors
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.frerox.toolz.ui.components.ToolzHapticFeedback
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.engine.GlassAppearance
import com.frerox.toolz.ui.liquidglass.engine.GlassCorners
import com.frerox.toolz.ui.liquidglass.engine.GlassGroup
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.liquidglass.engine.sizedFor
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlin.math.round

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object GlassFloatingToolbarDefaults {
    val ContainerHeight = 80.dp
    val PillHeight = FloatingToolbarDefaults.ContainerSize
    val PillContentPadding = 4.dp
    val ItemHeight = 56.dp
    val ItemWidth = 48.dp
    val SelectedItemWidth = 72.dp
    val ItemWidthSpec: AnimationSpec<Dp> = spring(dampingRatio = 0.8f, stiffness = 380f)
    val SelectionLeadingSpec: AnimationSpec<Float> = spring(dampingRatio = 0.7f, stiffness = 700f)
    val SelectionTrailingSpec: AnimationSpec<Float> = spring(dampingRatio = 0.8f, stiffness = 300f)
    val FabGap = 8.dp
    const val ShoveStiffness = 60f
    const val ShoveDamping = 0.45f
    val TravelMergeRadius = 60.dp
    const val ShrinkDelay = 0.35f
    const val ContentFadeEnd = 0.2f
    const val TintAlpha = 0.75f
    const val ExpansionStiffness = Spring.StiffnessVeryLow

    fun appearance(fabSize: GlassFabSize): GlassAppearance =
        GlassAppearance().sizedFor(minOf(PillHeight, fabSize.containerSize))

    fun expansionSpec(expanding: Boolean, stiffness: Float = ExpansionStiffness): AnimationSpec<Float> = spring(
        dampingRatio = if (expanding) Spring.DampingRatioLowBouncy else Spring.DampingRatioNoBouncy,
        stiffness = stiffness,
        visibilityThreshold = 0.0001f,
    )

    @Composable
    fun colors(
        toolbarContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
        toolbarContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
        fabContainerColor: Color = MaterialTheme.colorScheme.primary,
        fabContentColor: Color = MaterialTheme.colorScheme.onPrimary,
    ) = FloatingToolbarColors(
        toolbarContainerColor = toolbarContainerColor,
        toolbarContentColor = toolbarContentColor,
        fabContainerColor = fabContainerColor,
        fabContentColor = fabContentColor,
    )

    val FabIcon: @Composable () -> Unit = {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "Add",
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GlassScope.GlassHorizontalFloatingToolbar(
    showFab: Boolean = false,
    onFabClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    colors: FloatingToolbarColors = GlassFloatingToolbarDefaults.colors(),
    fabSize: GlassFabSize = GlassFabSize.Baseline,
    appearance: GlassAppearance = GlassFloatingToolbarDefaults.appearance(fabSize),
    tintAlpha: Float = GlassFloatingToolbarDefaults.TintAlpha,
    travelMergeRadius: Dp = GlassFloatingToolbarDefaults.TravelMergeRadius,
    expansionStiffness: Float = GlassFloatingToolbarDefaults.ExpansionStiffness,
    recenter: Boolean = true,
    fabIcon: @Composable () -> Unit = GlassFloatingToolbarDefaults.FabIcon,
    content: @Composable RowScope.() -> Unit,
) {
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val group = remember { GlassGroup(mergeRadius = 0.dp) }
    val expansion = remember { Animatable(if (showFab) 1f else 0f) }
    val press = remember { Animatable(0f) }
    val shove = remember { Animatable(0f) }

    LaunchedEffect(showFab, noMotion) {
        val target = if (showFab) 1f else 0f
        if (noMotion) {
            expansion.snapTo(target)
        } else {
            expansion.animateTo(target, GlassFloatingToolbarDefaults.expansionSpec(showFab, expansionStiffness))
        }
    }

    Layout(
        modifier = modifier,
        content = {
            GlassToolbarFab(
                enabled = showFab,
                onClick = onFabClick,
                expansion = expansion,
                press = press,
                shove = shove,
                fabSize = fabSize,
                colors = colors,
                tintAlpha = tintAlpha,
                travelMergeRadius = travelMergeRadius,
                group = group,
                appearance = appearance,
                icon = fabIcon,
            )
            GlassToolbarPill(
                colors = colors,
                tintAlpha = tintAlpha,
                group = group,
                appearance = appearance,
                content = content,
            )
        },
    ) { measurables, _ ->
        val (fab, pill) = measurables
        val d = GlassFloatingToolbarDefaults
        val e = expansion.value
        val p = press.value.coerceAtLeast(0f)
        val s = shove.value
        val height = maxOf(d.ContainerHeight, fabSize.containerSize).roundToPx()
        val pillHeight = d.PillHeight.roundToPx()
        val fabPx = fabSize.containerSize.toPx()
        val gap = d.FabGap.toPx()
        val pillWidth = pill.maxIntrinsicWidth(pillHeight)
        val fabHalfGrowth = PressShape.growth(fabPx) / 2f
        val pillRight = pillWidth - s * fabHalfGrowth
        val pt = (height - pillHeight) / 2
        val pillPlaceable = pill.measure(Constraints.fixed(round(pillRight).toInt().coerceAtLeast(0), pillHeight))

        val restRight = pillWidth + e * (gap + fabPx)
        val fabRight = restRight + p * fabHalfGrowth
        val fabLeft = restRight - fabPx - p * fabHalfGrowth
        val fabHeight = fabPx + p * 2f * fabHalfGrowth
        val fabTop = (height - fabHeight) / 2f
        val l = round(fabLeft).toInt()
        val t = round(fabTop).toInt()
        val fabPlaceable = fab.measure(
            Constraints.fixed(
                (round(fabRight).toInt() - l).coerceAtLeast(0),
                (round(fabTop + fabHeight).toInt() - t).coerceAtLeast(0),
            ),
        )

        val width = if (recenter) {
            round(restRight).toInt().coerceAtLeast(pillWidth)
        } else {
            round(pillWidth + gap + fabPx).toInt()
        }
        layout(width, height) {
            fabPlaceable.placeRelative(l, t)
            pillPlaceable.placeRelative(0, pt)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GlassScope.GlassToolbarPill(
    colors: FloatingToolbarColors,
    tintAlpha: Float,
    group: GlassGroup,
    appearance: GlassAppearance,
    content: @Composable RowScope.() -> Unit,
) {
    val d = GlassFloatingToolbarDefaults
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val selection = remember { ToolbarSelection() }
    val haptics = rememberToolzHapticFeedback()
    LaunchedEffect(selection, noMotion) {
        snapshotFlow { selection.target }.filterNotNull().collect { target ->
            if (!selection.shown || noMotion) {
                selection.left.snapTo(target.left)
                selection.right.snapTo(target.right)
                selection.shown = true
                return@collect
            }
            val rightward = selection.rightward
            launch {
                selection.left.animateTo(
                    target.left,
                    if (rightward) d.SelectionTrailingSpec else d.SelectionLeadingSpec,
                )
            }
            launch {
                selection.right.animateTo(
                    target.right,
                    if (rightward) d.SelectionLeadingSpec else d.SelectionTrailingSpec,
                )
            }
        }
    }
    Box(
        modifier = Modifier
            .glass(
                cornerRadius = d.PillHeight / 2,
                tint = colors.toolbarContainerColor.copy(alpha = tintAlpha),
                group = group,
                appearance = appearance,
            )
            .graphicsLayer {
                shape = RoundedCornerShape(d.PillHeight / 2)
                clip = true
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides colors.toolbarContentColor,
            LocalToolbarSelection provides selection,
        ) {
            Row(
                modifier = Modifier
                    .wrapContentWidth(Alignment.CenterHorizontally, unbounded = true)
                    .padding(horizontal = d.PillContentPadding)
                    .onPlaced { selection.rowCoordinates = it }
                    .pointerInput(selection) { sweepSelect(selection, haptics) }
                    .drawBehind {
                        val target = selection.target
                        if (!selection.shown || target == null) return@drawBehind
                        val left = selection.left.value
                        val width = selection.right.value - left
                        if (width <= 0f) return@drawBehind
                        drawRoundRect(
                            color = selection.color,
                            topLeft = Offset(left, target.top),
                            size = Size(width, target.height),
                            cornerRadius = CornerRadius(target.height / 2),
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

@Stable
private class ToolbarSelection {
    var rowCoordinates: LayoutCoordinates? = null
    var target by mutableStateOf<Rect?>(null)
    var color by mutableStateOf(Color.Transparent)
    var shown by mutableStateOf(false)
    var rightward = true
    val left = Animatable(0f)
    val right = Animatable(0f)
    val items = mutableListOf<ToolbarItemEntry>()

    fun itemAt(x: Float, current: ToolbarItemEntry?): ToolbarItemEntry? =
        items.firstOrNull { item -> item.bounds?.let { x >= it.left && x < it.right } == true } ?: current

    fun boundsOf(item: LayoutCoordinates): Rect? {
        val row = rowCoordinates ?: return null
        if (!row.isAttached || !item.isAttached) return null
        return row.localBoundingBoxOf(item, clipBounds = false)
    }
}

private class ToolbarItemEntry {
    var bounds: Rect? = null
    var onClick: () -> Unit = {}
}

private suspend fun PointerInputScope.sweepSelect(selection: ToolbarSelection, haptics: ToolzHapticFeedback) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var current = selection.itemAt(down.position.x, null) ?: return@awaitEachGesture
        var sweeping = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                if (sweeping) change.consume()
                break
            }
            val hit = selection.itemAt(change.position.x, current)
            if (hit != null && hit !== current) {
                sweeping = true
                current = hit
                hit.onClick()
                haptics.tick()
            }
            if (sweeping) change.consume()
        }
    }
}

private val LocalToolbarSelection = staticCompositionLocalOf<ToolbarSelection?> { null }

@Composable
fun GlassToolbarItem(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary,
    contentColor: Color = LocalContentColor.current,
    content: @Composable () -> Unit,
) {
    val d = GlassFloatingToolbarDefaults
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val selection = LocalToolbarSelection.current
    val haptics = rememberToolzHapticFeedback()
    val width by animateDpAsState(
        targetValue = if (selected) d.SelectedItemWidth else d.ItemWidth,
        animationSpec = if (noMotion) snap() else d.ItemWidthSpec,
        label = "glassToolbarItemWidth",
    )
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val entry = remember { ToolbarItemEntry() }
    val currentOnClick by rememberUpdatedState(onClick)
    DisposableEffect(selection) {
        entry.onClick = { currentOnClick() }
        selection?.items?.add(entry)
        onDispose { selection?.items?.remove(entry) }
    }
    val wasSelected = remember { booleanArrayOf(false) }
    SideEffect {
        if (selected && selection != null) {
            selection.color = selectedContainerColor
            val current = coordinates[0]?.let { selection.boundsOf(it) }
            if (!wasSelected[0] && current != null) {
                selection.rightward = current.center.x > (selection.left.value + selection.right.value) / 2f
            }
            current?.let { selection.target = it }
        }
        wasSelected[0] = selected
    }
    val coverage = if (selection == null || !selection.shown) {
        if (selected) 1f else 0f
    } else {
        bounds?.let { b ->
            val overlap = minOf(b.right, selection.right.value) - maxOf(b.left, selection.left.value)
            (overlap / b.width).coerceIn(0f, 1f)
        } ?: 0f
    }
    Box(
        modifier = modifier
            .size(width, d.ItemHeight)
            .onGloballyPositioned { item ->
                coordinates[0] = item
                val b = selection?.boundsOf(item) ?: return@onGloballyPositioned
                bounds = b
                entry.bounds = b
                if (selected) selection.target = b
            }
            .clip(CircleShape)
            .selectable(
                selected = selected,
                onClick = {
                    haptics.tick()
                    onClick()
                },
                role = Role.Tab,
                interactionSource = null,
                indication = ripple(),
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides lerp(contentColor, selectedContentColor, coverage),
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GlassScope.GlassToolbarFab(
    enabled: Boolean,
    onClick: () -> Unit,
    expansion: Animatable<Float, *>,
    press: Animatable<Float, *>,
    shove: Animatable<Float, *>,
    fabSize: GlassFabSize,
    colors: FloatingToolbarColors,
    tintAlpha: Float,
    travelMergeRadius: Dp,
    group: GlassGroup,
    appearance: GlassAppearance,
    icon: @Composable () -> Unit,
) {
    val d = GlassFloatingToolbarDefaults
    val haptics = rememberToolzHapticFeedback()
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressSpring(
        interactionSource = interactionSource,
        press = press,
        spatialSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        shove = shove,
        shoveSpec = spring(d.ShoveDamping, d.ShoveStiffness),
    )
    val squish by animateFloatAsState(
        targetValue = if (pressed && !noMotion) 1f else 0f,
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "glassToolbarFabSquish",
    )

    val e = expansion.value
    val collapse = 1f - e
    val shrink = ((collapse - d.ShrinkDelay) / (1f - d.ShrinkDelay)).coerceIn(0f, 1f)
    val travel = (4f * e * collapse).coerceIn(0f, 1f)
    val corner = lerp(fabSize.corner, PressShape.corner(fabSize.containerSize), squish)

    Box(
        modifier = Modifier
            .glass(
                corners = GlassCorners(corner),
                tint = colors.fabContainerColor.copy(alpha = tintAlpha),
                group = group,
                scale = 1f - shrink,
                appearance = appearance,
                mergeRadius = travelMergeRadius * travel,
            )
            .glassFocusRing(interactionSource, RoundedCornerShape(corner.coerceAtLeast(0.dp)))
            .graphicsLayer {
                alpha = (1f - (1f - expansion.value) / d.ContentFadeEnd).coerceIn(0f, 1f)
            }
            .then(if (enabled) Modifier else Modifier.clearAndSetSemantics {})
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    haptics.click()
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.fabContentColor) {
            Box(Modifier.size(fabSize.iconSize), contentAlignment = Alignment.Center) {
                icon()
            }
        }
    }
}
