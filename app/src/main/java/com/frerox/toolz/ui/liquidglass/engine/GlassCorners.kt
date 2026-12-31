/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.engine

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * Per-corner radii of a glass rounded rect, relative to layout direction like
 * [androidx.compose.foundation.shape.RoundedCornerShape]: start/end flip in
 * RTL. A radius past half the shape's shortest side clamps, so a large value
 * gives a stadium edge.
 */
@Immutable
data class GlassCorners(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomEnd: Dp,
    val bottomStart: Dp,
) {
    constructor(all: Dp) : this(all, all, all, all)
}

/**
 * [GlassCorners] resolved to physical corners in px, in the order the shader
 * takes them: top-left, top-right, bottom-right, bottom-left.
 */
internal data class GlassCornerRadii(
    val topLeft: Float,
    val topRight: Float,
    val bottomRight: Float,
    val bottomLeft: Float,
) {
    operator fun times(scale: Float) =
        GlassCornerRadii(topLeft * scale, topRight * scale, bottomRight * scale, bottomLeft * scale)
}

internal fun GlassCorners.resolve(layoutDirection: LayoutDirection, toPx: (Dp) -> Float): GlassCornerRadii {
    val ltr = layoutDirection == LayoutDirection.Ltr
    return GlassCornerRadii(
        topLeft = toPx(if (ltr) topStart else topEnd),
        topRight = toPx(if (ltr) topEnd else topStart),
        bottomRight = toPx(if (ltr) bottomEnd else bottomStart),
        bottomLeft = toPx(if (ltr) bottomStart else bottomEnd),
    )
}
