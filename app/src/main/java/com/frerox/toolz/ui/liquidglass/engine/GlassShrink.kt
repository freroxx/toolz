/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.engine

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.traverseAncestors

/**
 * Shrinks every glass element under this node (its glass, and the content on
 * the glass) away by [scale], without touching layout: 1 is as laid out, 0 is
 * gone. Ancestor transforms don't reach overlay glass, so this is how to scale
 * a component from outside (e.g. during a screen transition).
 */
fun Modifier.glassShrink(aboutEachCenter: Boolean = false, scale: () -> Float): Modifier =
    this then GlassShrinkElement(aboutEachCenter, scale)

private data class GlassShrinkElement(
    val aboutEachCenter: Boolean,
    val scale: () -> Float,
) : ModifierNodeElement<GlassShrinkNode>() {
    override fun create() = GlassShrinkNode(aboutEachCenter, scale)

    override fun update(node: GlassShrinkNode) {
        node.aboutEachCenter = aboutEachCenter
        node.scale = scale
    }
}

private object GlassShrinkKey

internal class GlassShrinkNode(
    var aboutEachCenter: Boolean,
    var scale: () -> Float,
) : Modifier.Node(), TraversableNode, LayoutAwareModifierNode {
    override val traverseKey: Any = GlassShrinkKey

    var coordinates: LayoutCoordinates? = null
        private set

    override fun onPlaced(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
    }
}

internal class GlassShrink(val scale: Float, val offset: Offset) {
    fun apply(point: Offset) = point * scale + offset

    companion object {
        val None = GlassShrink(1f, Offset.Zero)
    }
}

internal fun DelegatableNode.glassShrink(root: LayoutCoordinates, center: Offset): GlassShrink {
    var scale = 1f
    var offset = Offset.Zero
    traverseAncestors(GlassShrinkKey) { node ->
        node as GlassShrinkNode
        val s = node.scale()
        val pivot = if (node.aboutEachCenter) {
            center * scale + offset
        } else {
            val coords = node.coordinates?.takeIf { it.isAttached }
            if (coords == null) {
                center
            } else {
                val size = coords.size
                root.localPositionOf(coords, Offset(size.width / 2f, size.height / 2f))
            }
        }
        scale *= s
        offset = offset * s + pivot * (1f - s)
        true
    }
    return if (scale == 1f && offset == Offset.Zero) GlassShrink.None else GlassShrink(scale, offset)
}
