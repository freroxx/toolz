/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.engine

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.Dp

internal data class GlassElement(
    val scope: GlassScopeImpl,
    val corners: GlassCorners,
    val tint: Color,
    val group: GlassGroup?,
    val scale: Float,
    val appearance: GlassAppearance?,
    val mergeRadius: Dp,
) : ModifierNodeElement<GlassElementNode>() {
    override fun create() = GlassElementNode(scope, corners, tint, group, scale, appearance, mergeRadius)

    override fun update(node: GlassElementNode) =
        node.update(scope, corners, tint, group, scale, appearance, mergeRadius)
}

/**
 * One glass element. Draws nothing in place: it records its content into
 * [contentLayer] and tracks its [coordinates], and the scope's [GlassScopeNode]
 * draws the glass and then that layer in its overlay. Because nothing draws in
 * place, the scope's backdrop capture never contains this element.
 */
internal class GlassElementNode(
    scope: GlassScopeImpl,
    corners: GlassCorners,
    tint: Color,
    group: GlassGroup?,
    scale: Float,
    appearance: GlassAppearance?,
    mergeRadius: Dp,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    var scope: GlassScopeImpl = scope
        private set
    var corners: GlassCorners = corners
        private set
    var tint: Color = tint
        private set
    var group: GlassGroup? = group
        private set
    var scale: Float = scale
        private set
    var appearance: GlassAppearance? = appearance
        private set
    var mergeRadius: Dp = mergeRadius
        private set

    var coordinates: LayoutCoordinates? = null
        private set
    var contentLayer: GraphicsLayer? = null
        private set

    override fun onAttach() {
        scope.register(this)
    }

    override fun onDetach() {
        scope.unregister(this)
        coordinates = null
        contentLayer?.let { currentValueOf(LocalGraphicsContext).releaseGraphicsLayer(it) }
        contentLayer = null
    }

    fun update(
        scope: GlassScopeImpl,
        corners: GlassCorners,
        tint: Color,
        group: GlassGroup?,
        scale: Float,
        appearance: GlassAppearance?,
        mergeRadius: Dp,
    ) {
        val scopeChanged = scope !== this.scope
        val changed = scopeChanged ||
            corners != this.corners ||
            tint != this.tint ||
            group !== this.group ||
            scale != this.scale ||
            appearance != this.appearance ||
            mergeRadius != this.mergeRadius

        if (scopeChanged) {
            this.scope.unregister(this)
            this.scope = scope
            scope.register(this)
        }
        this.corners = corners
        this.tint = tint
        this.group = group
        this.scale = scale
        this.appearance = appearance
        this.mergeRadius = mergeRadius
        if (changed) {
            scope.invalidate()
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        scope.invalidate()
    }

    override fun ContentDrawScope.draw() {
        val layer = contentLayer
            ?: currentValueOf(LocalGraphicsContext).createGraphicsLayer().also { contentLayer = it }
        layer.record { this@draw.drawContent() }
    }
}
