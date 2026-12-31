/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp

/**
 * Shared press geometry across glass components: squishes to a height-stepped
 * even rounded rect and scales up uniformly by [Scale].
 */
internal object PressShape {
    const val Scale = 1.12f

    fun growth(length: Float): Float = length * (Scale - 1f)

    fun growth(length: Dp): Dp = length * (Scale - 1f)

    fun scale(press: Float): Float = 1f + press.coerceAtLeast(0f) * (Scale - 1f)

    private val Steps = listOf(
        32.dp to 8.dp,
        40.dp to 12.dp,
        56.dp to 16.dp,
        64.dp to 16.dp,
        96.dp to 20.dp,
        136.dp to 24.dp,
    )

    fun corner(height: Dp): Dp {
        if (height <= Steps.first().first) return Steps.first().second
        for (i in 1 until Steps.size) {
            val (h1, c1) = Steps[i]
            if (height <= h1) {
                val (h0, c0) = Steps[i - 1]
                return lerp(c0, c1, (height - h0) / (h1 - h0))
            }
        }
        return Steps.last().second
    }
}
