/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Uses backdrop library © Kyant, Apache License 2.0
 * https://github.com/Kyant0/AndroidLiquidGlass
 */

package com.frerox.toolz.ui.liquidglass

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.frerox.toolz.R
import com.frerox.toolz.data.skin.IconShape
import com.frerox.toolz.data.skin.IconSpec
import com.frerox.toolz.ui.liquidglass.engine.GlassScope

/**
 * Renders the official Liquid Glass mark drawable for every preset.
 *
 * [spec], [backdrop] and [isDark] are retained for call-site compatibility;
 * the drawable is final art, so rendering is a single cheap [Image] — no
 * Canvas layers, shaders or backdrop sampling.
 */
@Composable
fun ToolzMarkGlass(
    spec: IconSpec,
    backdrop: GlassScope?,
    modifier: Modifier = Modifier,
    frame: IconShape = IconShape.OCTAGON,
    isDark: Boolean = false,
) {
    // Liquid Glass mode uses only the official Liquid Glass Toolz mark.
    Image(
        painter = painterResource(R.drawable.ic_liquid_glass_mark),
        contentDescription = null,
        modifier = if (frame == IconShape.CIRCLE) {
            modifier.clip(androidx.compose.foundation.shape.CircleShape)
        } else {
            modifier
        },
    )
}

/**
 * Full icon tile (matching the official Liquid Glass app launcher icon):
 * Obsidian squircle/circle background + floating 3D glass mark.
 */
@Composable
fun ToolzIconTileGlass(
    spec: IconSpec,
    modifier: Modifier = Modifier,
    frame: IconShape = IconShape.OCTAGON,
    isDark: Boolean = true,
) {
    Image(
        painter = painterResource(R.drawable.ic_liquid_glass_reference),
        contentDescription = null,
        modifier = if (frame == IconShape.CIRCLE) {
            modifier.clip(androidx.compose.foundation.shape.CircleShape)
        } else {
            modifier.clip(RoundedCornerShape(26.dp))
        },
    )
}

/**
 * Returns whether a given icon spec should render with the glass variant
 * when liquid glass mode is enabled.
 */
fun IconSpec.isGlassEnabled(glassDisabledIconIds: Set<String>): Boolean =
    id !in glassDisabledIconIds
