/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.engine

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor

internal data class GlassBounds(
    val center: Offset,
    val halfSize: Size,
    val cornerRadii: GlassCornerRadii,
    val tint: Color = Color.Transparent,
    val mergeRadius: Float = 0f,
)

internal data class GlassScopeElement(
    val scope: GlassScopeImpl,
    val appearance: GlassAppearance,
) : ModifierNodeElement<GlassScopeNode>() {
    override fun create() = GlassScopeNode(scope, appearance)

    override fun update(node: GlassScopeNode) = node.update(scope, appearance)
}

/**
 * The [GlassScope]'s root node. Draws:
 * 1. The scope's content (captured as backdrop on API 31+).
 * 2. Each batch (a [GlassGroup], or a lone element): the glass pass (AGSL SDF
 *    on API 33+, RenderEffect blur on API 31-32, tonal sheen on API 26-30),
 *    then each member's recorded content layer on top.
 */
internal class GlassScopeNode(
    private var scope: GlassScopeImpl,
    private var appearance: GlassAppearance,
) : Modifier.Node(),
    DrawModifierNode,
    LayoutAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var coordinates: LayoutCoordinates? = null
    private var backdrop: GlassBackdrop? = null
    private val renderers = mutableMapOf<Any, GlassBatchRenderer>()

    override fun onAttach() {
        scope.root = this
    }

    override fun onDetach() {
        if (scope.root === this) scope.root = null
        coordinates = null
        renderers.values.forEach { it.release() }
        renderers.clear()
        backdrop?.release()
        backdrop = null
    }

    fun update(scope: GlassScopeImpl, appearance: GlassAppearance) {
        val scopeChanged = scope !== this.scope
        val appearanceChanged = appearance != this.appearance
        if (scopeChanged) {
            if (this.scope.root === this) this.scope.root = null
            this.scope = scope
            scope.root = this
        }
        this.appearance = appearance
        if (scopeChanged || appearanceChanged) {
            invalidateDraw()
        }
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
    }

    override fun ContentDrawScope.draw() {
        val backdrop = backdrop
            ?: createGlassBackdrop(currentValueOf(LocalGraphicsContext)).also { backdrop = it }
        with(backdrop) { drawScopeContent() }

        val root = coordinates?.takeIf { it.isAttached } ?: return
        val batches = batchElements(root)
        val scopeBounds = IntRect(0, 0, ceil(size.width).toInt(), ceil(size.height).toInt())

        for (batch in batches) {
            val renderer = renderers.getOrPut(batch.key) { GlassBatchRenderer(backdrop.createSurface()) }
            val batchAppearance = batch.members.first().node.appearance ?: appearance
            with(renderer) { draw(batch, batchAppearance, scopeBounds, backdrop.supportsCapture) }
            for (member in batch.members) {
                val content = member.node.contentLayer ?: continue
                content.alpha = member.shrink.coerceIn(0f, 1f)
                translate(member.topLeft.x, member.topLeft.y) {
                    scale(member.shrink, pivot = Offset.Zero) { drawLayer(content) }
                }
            }
        }

        val live = batches.mapTo(HashSet()) { it.key }
        renderers.entries.removeAll { (key, renderer) ->
            (key !in live).also { stale -> if (stale) renderer.release() }
        }
    }

    private fun DrawScope.batchElements(root: LayoutCoordinates): List<GlassBatch> {
        val grouped = LinkedHashMap<Any, MutableList<GlassMember>>()
        for (node in scope.elements) {
            val member = node.memberIn(root, this) ?: continue
            grouped.getOrPut(node.group ?: node) { mutableListOf() } += member
        }
        return buildList {
            for ((key, members) in grouped) {
                val mergeRadius = (key as? GlassGroup)?.mergeRadius ?: 0.dp
                add(GlassBatch(key, mergeRadius, members.take(MAX_GLASS_SHAPES)))
                members.drop(MAX_GLASS_SHAPES).forEach { add(GlassBatch(it.node, 0.dp, listOf(it))) }
            }
        }
    }
}

private class GlassMember(
    val node: GlassElementNode,
    val topLeft: Offset,
    val shrink: Float,
    val bounds: GlassBounds,
)

private class GlassBatch(
    val key: Any,
    val mergeRadius: Dp,
    val members: List<GlassMember>,
)

private fun GlassElementNode.memberIn(root: LayoutCoordinates, density: Density): GlassMember? {
    val coords = coordinates?.takeIf { it.isAttached } ?: return null
    val topLeft = root.localPositionOf(coords, Offset.Zero)
    val width = coords.size.width.toFloat()
    val height = coords.size.height.toFloat()
    val center = topLeft + Offset(width / 2f, height / 2f)
    val shrink = glassShrink(root, center)
    if (shrink.scale <= 0f) return null
    val glassScale = scale * shrink.scale
    val radii = corners.resolve(currentValueOf(LocalLayoutDirection)) { with(density) { it.toPx() } }
    return GlassMember(
        node = this,
        topLeft = shrink.apply(topLeft),
        shrink = shrink.scale,
        bounds = GlassBounds(
            center = shrink.apply(center),
            halfSize = Size(width / 2f * glassScale, height / 2f * glassScale),
            cornerRadii = radii * glassScale,
            tint = tint,
            mergeRadius = with(density) { mergeRadius.toPx() },
        ),
    )
}

/**
 * Draws one batch's glass using the best runtime backend available:
 * - API 33+: AGSL smooth-union SDF shader.
 * - API 31-32: RenderEffect blur + translucent tint + rim stroke.
 * - API 26-30: Translucent tint + vertical sheen + rim stroke.
 */
private class GlassBatchRenderer(private val surface: GlassBackdrop.Surface) {
    private val shader: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        RuntimeShader(GlassShaderSource)
    } else {
        null
    }

    fun DrawScope.draw(
        batch: GlassBatch,
        appearance: GlassAppearance,
        scopeBounds: IntRect,
        supportsCapture: Boolean,
    ) {
        val groupMergePx = batch.mergeRadius.toPx()
        val shapes = batch.members.map { it.bounds.copy(mergeRadius = maxOf(it.bounds.mergeRadius, groupMergePx)) }
        val blurRadiusPx = appearance.blurRadius.toPx()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && supportsCapture) {
            val runtimeShader = shader as RuntimeShader
            val reach = glassSampleReach(appearance, shapes.maxOf { it.mergeRadius }, blurRadiusPx)
            val bounds = shapes
                .map { Rect(it.center - Offset(it.halfSize.width, it.halfSize.height), it.halfSize * 2f) }
                .reduce(Rect::union)
                .inflate(reach)
                .roundOut()
                .intersect(scopeBounds)
            if (bounds.isEmpty) return

            runtimeShader.setGlassAppearanceUniforms(this, appearance)
            runtimeShader.setGlassGeometryUniforms(shapes, Offset(bounds.left.toFloat(), bounds.top.toFloat()))
            with(surface) { draw(bounds, glassRenderEffect(runtimeShader, blurRadiusPx)) }
            return
        }

        // API 31-32 blur fallback or API 26-30 tonal fallback.
        val strokePx = 1.dp.toPx()
        for (shape in shapes) {
            val left = shape.center.x - shape.halfSize.width
            val top = shape.center.y - shape.halfSize.height
            val width = shape.halfSize.width * 2f
            val height = shape.halfSize.height * 2f
            if (width <= 0f || height <= 0f) continue

            val maxR = minOf(shape.halfSize.width, shape.halfSize.height)
            val roundRect = RoundRect(
                left = left,
                top = top,
                right = left + width,
                bottom = top + height,
                topLeftCornerRadius = CornerRadius(shape.cornerRadii.topLeft.coerceIn(0f, maxR)),
                topRightCornerRadius = CornerRadius(shape.cornerRadii.topRight.coerceIn(0f, maxR)),
                bottomRightCornerRadius = CornerRadius(shape.cornerRadii.bottomRight.coerceIn(0f, maxR)),
                bottomLeftCornerRadius = CornerRadius(shape.cornerRadii.bottomLeft.coerceIn(0f, maxR)),
            )
            val clip = Path().apply { addRoundRect(roundRect) }

            clipPath(clip) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && supportsCapture) {
                    val regionBounds = Rect(left, top, left + width, top + height)
                        .inflate(blurRadiusPx)
                        .roundOut()
                        .intersect(scopeBounds)
                    if (!regionBounds.isEmpty) {
                        with(surface) { drawCapturedRegion(regionBounds, blurRadiusPx) }
                    }
                }
                val fallbackTint = shape.tint.copy(
                    alpha = shape.tint.alpha.coerceAtLeast(if (supportsCapture) 0.25f else 0.72f),
                )
                drawRect(
                    color = fallbackTint,
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.22f),
                        0.45f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.10f),
                    ),
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                )
            }
            drawPath(
                path = clip,
                brush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.45f),
                    0.5f to Color.White.copy(alpha = 0.12f),
                    1f to Color.Black.copy(alpha = 0.16f),
                ),
                style = Stroke(width = strokePx),
            )
        }
    }

    fun release() = surface.release()
}

private fun Rect.union(other: Rect) = Rect(
    left = minOf(left, other.left),
    top = minOf(top, other.top),
    right = maxOf(right, other.right),
    bottom = maxOf(bottom, other.bottom),
)

private fun Rect.roundOut() = IntRect(
    left = floor(left).toInt(),
    top = floor(top).toInt(),
    right = ceil(right).toInt(),
    bottom = ceil(bottom).toInt(),
)
