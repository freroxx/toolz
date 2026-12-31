/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import com.frerox.toolz.ui.components.ToolzHapticFeedback
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.engine.GlassAppearance
import com.frerox.toolz.ui.liquidglass.engine.GlassCorners
import com.frerox.toolz.ui.liquidglass.engine.GlassGroup
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.liquidglass.engine.sizedFor
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

@Immutable
data class GlassRadialMenuItem(
    val icon: Painter,
    val label: String,
    val onClick: () -> Unit,
)

@Composable
fun glassRadialMenuItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
): GlassRadialMenuItem = GlassRadialMenuItem(
    icon = rememberVectorPainter(icon),
    label = label,
    onClick = onClick,
)

@Immutable
data class GlassRadialMenuColors(
    val containerColor: Color,
    val contentColor: Color,
    val selectedContainerColor: Color,
    val selectedContentColor: Color,
    val anchorColor: Color,
    val scrimColor: Color,
)

object GlassRadialMenuDefaults {
    val ItemSize = 56.dp
    val IconSize = 24.dp
    val AnchorSize = 44.dp
    val Radius = 88.dp
    const val AngleStep = 42f
    const val EdgeTilt = 55f
    val EdgeMargin = 12.dp
    val SelectRadius = 40.dp
    val ReleaseRadius = 58.dp
    const val SelectedScale = 1.2f
    val TravelMergeRadius = 60.dp
    const val ShoveAngle = 6f
    const val ShoveSquish = 0.1f
    val ShoveSpec: AnimationSpec<Float> = spring(dampingRatio = 0.45f, stiffness = 180f)
    const val ShrinkDelay = 0.35f
    const val ContentFadeEnd = 0.2f
    const val StaggerDelayMillis = 30L
    const val DismissContentFadeEnd = 0.6f
    const val TintAlpha = 0.75f
    const val AnchorTintAlpha = 0.3f
    const val LiftScale = 1.18f

    val Appearance = GlassAppearance().sizedFor(AnchorSize)

    fun expansionSpec(expanding: Boolean): AnimationSpec<Float> = spring(
        dampingRatio = if (expanding) Spring.DampingRatioLowBouncy else Spring.DampingRatioNoBouncy,
        stiffness = if (expanding) Spring.StiffnessLow else 700f,
        visibilityThreshold = 0.0001f,
    )

    val DismissSpec: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 600f,
        visibilityThreshold = 0.0001f,
    )

    fun progressSpec(opening: Boolean): AnimationSpec<Float> = spring(
        dampingRatio = if (opening) 0.65f else Spring.DampingRatioNoBouncy,
        stiffness = if (opening) 400f else Spring.StiffnessMediumLow,
        visibilityThreshold = 0.0001f,
    )

    val SelectionSpec: AnimationSpec<Float> = spring(dampingRatio = 0.55f, stiffness = 500f)

    @Composable
    fun colors(
        containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
        contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
        selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary,
        anchorColor: Color = containerColor,
        scrimColor: Color = Color.Black.copy(alpha = 0.85f),
    ) = GlassRadialMenuColors(
        containerColor = containerColor,
        contentColor = contentColor,
        selectedContainerColor = selectedContainerColor,
        selectedContentColor = selectedContentColor,
        anchorColor = anchorColor,
        scrimColor = scrimColor,
    )
}

private const val MaxItems = 6

internal class RadialMetrics(
    val radius: Float,
    val itemSize: Float,
    val edgeMargin: Float,
    val topLimit: Float,
    val selectRadius: Float,
    val releaseRadius: Float,
)

@Stable
class GlassRadialMenuState {
    var isOpen by mutableStateOf(false)
        private set
    var sourceKey by mutableStateOf<Any?>(null)
        private set
    var sourceBounds by mutableStateOf(Rect.Zero)
        private set
    var anchor by mutableStateOf(Offset.Zero)
        private set
    var selected by mutableIntStateOf(-1)
        private set

    val progress = Animatable(0f)
    internal val anchorScale = Animatable(0f)
    internal val expansions = List(MaxItems) { Animatable(0f) }
    internal val dismissal = Animatable(0f)
    internal var restCenters by mutableStateOf<List<Offset>>(emptyList())
    internal var arcCenter = Offset.Zero
    internal var arcDirection = 1f
    internal val selections = List(MaxItems) { Animatable(0f) }
    internal val shoves = List(MaxItems) { Animatable(0f) }

    internal var containerCoordinates: LayoutCoordinates? = null
    internal var itemCount = 0
    internal var haptics: ToolzHapticFeedback? = null
    internal var onSelect: (Int) -> Unit = {}
    internal var metrics: RadialMetrics? = null

    internal fun open(key: Any, bounds: Rect, anchor: Offset) {
        val m = metrics ?: return
        val width = containerCoordinates?.size?.width?.toFloat() ?: return
        sourceKey = key
        sourceBounds = bounds
        this.anchor = anchor
        selected = -1
        restCenters = arc(anchor, width, m)
        isOpen = true
        haptics?.longClick()
    }

    private fun arc(anchor: Offset, width: Float, m: RadialMetrics): List<Offset> {
        val n = itemCount
        if (n == 0) return emptyList()
        val f = (anchor.x / width).coerceIn(0f, 1f)
        val tilt = (0.5f - f) * 2f * GlassRadialMenuDefaults.EdgeTilt
        val reach = m.radius + m.itemSize / 2f + m.edgeMargin
        val up = anchor.y - reach >= m.topLimit
        val center = if (up) -90f + tilt else 90f - tilt
        val direction = if (up) 1f else -1f
        val centers = List(n) { i ->
            val degrees = center + direction * (i - (n - 1) / 2f) * GlassRadialMenuDefaults.AngleStep
            val radians = Math.toRadians(degrees.toDouble())
            anchor + Offset(cos(radians).toFloat() * m.radius, sin(radians).toFloat() * m.radius)
        }
        val minX = m.edgeMargin + m.itemSize / 2f
        val maxX = width - minX
        val left = centers.minOf { it.x }
        val right = centers.maxOf { it.x }
        val shift = when {
            left < minX -> minX - left
            right > maxX -> maxX - right
            else -> 0f
        }
        arcCenter = anchor + Offset(shift, 0f)
        arcDirection = direction
        return centers.map { it + Offset(shift, 0f) }
    }

    internal fun moveTo(finger: Offset) {
        if (!isOpen) return
        val m = metrics ?: return
        val rests = restCenters
        var sel = selected
        if (sel in rests.indices && (finger - rests[sel]).getDistance() > m.releaseRadius) sel = -1
        var best = -1
        var bestDistance = m.selectRadius
        rests.forEachIndexed { i, rest ->
            val d = (finger - rest).getDistance()
            if (d < bestDistance) {
                best = i
                bestDistance = d
            }
        }
        if (best >= 0 && best != sel && (sel < 0 || bestDistance < (finger - rests[sel]).getDistance())) sel = best
        if (sel != selected) {
            selected = sel
            if (sel >= 0) haptics?.tick()
        }
    }

    internal fun release() {
        if (!isOpen) return
        val sel = selected
        close()
        if (sel >= 0) {
            haptics?.success()
            onSelect(sel)
        }
    }

    fun dismiss() {
        if (isOpen) close()
    }

    private fun close() {
        isOpen = false
    }

    internal fun finishClosing() {
        sourceKey = null
        selected = -1
    }
}

@Composable
fun Modifier.glassRadialMenuSource(state: GlassRadialMenuState, key: Any): Modifier {
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return this
        .onGloballyPositioned { coordinates[0] = it }
        .pointerInput(state, key) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                if (state.isOpen) return@awaitEachGesture
                val source = coordinates[0]?.takeIf { it.isAttached } ?: return@awaitEachGesture
                val container = state.containerCoordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                state.open(
                    key = key,
                    bounds = container.localBoundingBoxOf(source, clipBounds = false),
                    anchor = container.localPositionOf(source, longPress.position),
                )
                longPress.consume()
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == longPress.id }
                        if (change == null) {
                            state.dismiss()
                            break
                        }
                        change.consume()
                        if (!change.pressed) {
                            state.release()
                            break
                        }
                        if (source.isAttached) state.moveTo(container.localPositionOf(source, change.position))
                    }
                } catch (e: CancellationException) {
                    state.dismiss()
                    throw e
                }
            }
        }
}

@Composable
fun GlassScope.GlassRadialMenu(
    state: GlassRadialMenuState,
    items: List<GlassRadialMenuItem>,
    modifier: Modifier = Modifier,
    colors: GlassRadialMenuColors = GlassRadialMenuDefaults.colors(),
    appearance: GlassAppearance = GlassRadialMenuDefaults.Appearance,
    tintAlpha: Float = GlassRadialMenuDefaults.TintAlpha,
    lifted: @Composable (key: Any) -> Unit,
) {
    val d = GlassRadialMenuDefaults
    val density = LocalDensity.current
    val haptics = rememberToolzHapticFeedback()
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val topInset = WindowInsets.statusBars.getTop(density)
    val currentItems by rememberUpdatedState(items)
    SideEffect {
        state.haptics = haptics
        state.itemCount = items.size.coerceAtMost(MaxItems)
        state.onSelect = { i -> currentItems.getOrNull(i)?.onClick?.invoke() }
        state.metrics = with(density) {
            RadialMetrics(
                radius = d.Radius.toPx(),
                itemSize = d.ItemSize.toPx(),
                edgeMargin = d.EdgeMargin.toPx(),
                topLimit = topInset.toFloat(),
                selectRadius = d.SelectRadius.toPx(),
                releaseRadius = d.ReleaseRadius.toPx(),
            )
        }
    }
    val group = remember { GlassGroup(mergeRadius = 0.dp) }

    BackHandler(enabled = state.isOpen) { state.dismiss() }

    LaunchedEffect(state, state.isOpen, noMotion) {
        val open = state.isOpen
        if (open) {
            state.expansions.forEach { it.snapTo(if (noMotion) 1f else 0f) }
            state.selections.forEach { it.snapTo(0f) }
            state.shoves.forEach { it.snapTo(0f) }
            state.anchorScale.snapTo(if (noMotion) 1f else 0f)
            state.dismissal.snapTo(0f)
            if (noMotion) {
                state.progress.snapTo(1f)
                return@LaunchedEffect
            }
        } else if (state.sourceKey == null) {
            return@LaunchedEffect
        }
        if (open) {
            launch { state.progress.animateTo(1f, d.progressSpec(true)) }
            launch { state.anchorScale.animateTo(1f, d.progressSpec(true)) }
            for (i in 0 until state.itemCount) {
                launch {
                    delay(i * d.StaggerDelayMillis)
                    state.expansions[i].animateTo(1f, d.expansionSpec(true))
                }
            }
        } else {
            if (noMotion) {
                state.dismissal.snapTo(1f)
                state.anchorScale.snapTo(0f)
                state.progress.snapTo(0f)
                state.finishClosing()
                return@LaunchedEffect
            }
            listOf(
                launch { state.dismissal.animateTo(1f, d.DismissSpec) },
                launch { state.anchorScale.animateTo(0f, d.DismissSpec) },
                launch { state.progress.animateTo(0f, d.progressSpec(false)) },
            ).joinAll()
            state.finishClosing()
        }
    }

    LaunchedEffect(state, noMotion) {
        snapshotFlow { state.selected }.collect { selected ->
            for (i in 0 until MaxItems) {
                val target = if (i == selected) 1f else 0f
                if (noMotion) {
                    state.selections[i].snapTo(target)
                    state.shoves[i].snapTo(target)
                } else {
                    launch { state.selections[i].animateTo(target, d.SelectionSpec) }
                    launch { state.shoves[i].animateTo(target, d.ShoveSpec) }
                }
            }
        }
    }

    Box(modifier.fillMaxSize().onPlaced { state.containerCoordinates = it }) {
        val key = state.sourceKey ?: return@Box
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { drawRect(colors.scrimColor, alpha = state.progress.value.coerceIn(0f, 1f)) },
        )
        val bounds = state.sourceBounds
        with(density) {
            Box(
                Modifier
                    .offset { IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()) }
                    .size(bounds.width.toDp(), bounds.height.toDp())
                    .graphicsLayer {
                        val s = lerp(1f, d.LiftScale, state.progress.value)
                        scaleX = s
                        scaleY = s
                    },
            ) {
                lifted(key)
            }
        }
        RadialAnchor(state, colors, group, appearance)
        items.take(MaxItems).forEachIndexed { i, item ->
            RadialItem(state, i, item, colors, tintAlpha, group, appearance)
        }
    }
}

@Composable
private fun GlassScope.RadialAnchor(
    state: GlassRadialMenuState,
    colors: GlassRadialMenuColors,
    group: GlassGroup,
    appearance: GlassAppearance,
) {
    val d = GlassRadialMenuDefaults
    Box(
        Modifier
            .offset {
                val half = d.AnchorSize.toPx() / 2f
                IntOffset((state.anchor.x - half).roundToInt(), (state.anchor.y - half).roundToInt())
            }
            .size(d.AnchorSize)
            .glass(
                cornerRadius = d.AnchorSize / 2,
                tint = colors.anchorColor.copy(alpha = d.AnchorTintAlpha),
                group = group,
                scale = state.anchorScale.value.coerceAtLeast(0f),
                appearance = appearance,
            ),
    )
}

@Composable
private fun GlassScope.RadialItem(
    state: GlassRadialMenuState,
    index: Int,
    item: GlassRadialMenuItem,
    colors: GlassRadialMenuColors,
    tintAlpha: Float,
    group: GlassGroup,
    appearance: GlassAppearance,
) {
    val d = GlassRadialMenuDefaults
    val rest = state.restCenters.getOrNull(index) ?: return
    val selection = state.selections[index].value
    val s = selection.coerceIn(0f, 1f)

    var turn = 0f
    var squish = 0f
    for (k in 0 until state.itemCount) {
        val apart = index - k
        val falloff = when (abs(apart)) {
            1 -> 1f
            2 -> 0.5f
            else -> 0f
        }
        if (falloff == 0f) continue
        val shove = state.shoves[k].value * falloff
        turn += sign(apart.toFloat()) * shove
        squish += shove
    }
    val turnRadians = Math.toRadians((state.arcDirection * turn * d.ShoveAngle).toDouble())
    val fromCenter = rest - state.arcCenter
    val turned = state.arcCenter + Offset(
        (fromCenter.x * cos(turnRadians) - fromCenter.y * sin(turnRadians)).toFloat(),
        (fromCenter.x * sin(turnRadians) + fromCenter.y * cos(turnRadians)).toFloat(),
    )

    val e = state.expansions[index].value
    val collapse = 1f - e
    val shrink = ((collapse - d.ShrinkDelay) / (1f - d.ShrinkDelay)).coerceIn(0f, 1f)
    val dismiss = state.dismissal.value.coerceIn(0f, 1f)
    val itemScale = (1f - shrink) * (1f - dismiss)
    val contentAlpha = (1f - collapse / d.ContentFadeEnd).coerceIn(0f, 1f) *
        (1f - dismiss / d.DismissContentFadeEnd).coerceIn(0f, 1f)
    val travel = (4f * e * collapse).coerceIn(0f, 1f)
    val merge = d.TravelMergeRadius * travel * (1f - dismiss)

    val size: Dp = d.ItemSize *
        lerp(1f, d.SelectedScale, selection.coerceAtLeast(0f)) *
        (1f - d.ShoveSquish * squish).coerceIn(0.5f, 1.2f)
    val corner = lerp(size / 2, PressShape.corner(size), s)

    Box(
        modifier = Modifier
            .offset {
                val t = state.expansions[index].value
                val center = state.anchor + (turned - state.anchor) * t
                val half = size.toPx() / 2f
                IntOffset((center.x - half).roundToInt(), (center.y - half).roundToInt())
            }
            .size(size)
            .glass(
                corners = GlassCorners(corner),
                tint = lerp(colors.containerColor, colors.selectedContainerColor, s).copy(alpha = tintAlpha),
                group = group,
                scale = itemScale,
                appearance = appearance,
                mergeRadius = merge,
            )
            .graphicsLayer { alpha = contentAlpha }
            .semantics { contentDescription = item.label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = item.icon,
            contentDescription = null,
            tint = lerp(colors.contentColor, colors.selectedContentColor, s),
            modifier = Modifier
                .size(d.IconSize)
                .graphicsLayer {
                    scaleX = itemScale
                    scaleY = itemScale
                },
        )
    }
}
