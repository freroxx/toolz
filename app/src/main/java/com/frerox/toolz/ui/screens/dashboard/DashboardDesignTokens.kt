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

package com.frerox.toolz.ui.screens.dashboard

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

// ─────────────────────────────────────────────────────────────────────────────
// UNIFIED DASHBOARD DESIGN TOKENS
//
// SHAPE  — concentric scale. A child's radius ≈ parent radius − padding:
//            Tile 16  → icon tiles, thumbnails, chips, 1×1 compact tiles
//            Card 28  → cards, grid tiles, rows, dropdowns, search field
//            Pill 32  → universal pill + floating toolbar
//            Sheet 32 → modal bottom sheets
// SPACE  — strict 4dp grid.
// MOTION — M3 Expressive springs: spatial for position/scale, settled for size,
//          critically damped effects for color/alpha.
// ─────────────────────────────────────────────────────────────────────────────

object DashShape {
    val Tile = RoundedCornerShape(16.dp)
    val TilePressed = RoundedCornerShape(12.dp)
    val Card = RoundedCornerShape(28.dp)
    val CardPressed = RoundedCornerShape(18.dp)
    val Pill = RoundedCornerShape(32.dp)
    val Sheet = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
}

object DashSpace {
    val Xs = 4.dp
    val S = 8.dp
    val M = 12.dp
    val L = 16.dp
    val Xl = 20.dp
    val Xxl = 24.dp
    val Section = 32.dp
}

object DashMotion {
    fun <T> spatial(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)

    fun <T> fastSpatial(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.65f, stiffness = 800f)

    fun <T> settled(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 1f, stiffness = 380f)

    fun <T> effects(durationMs: Int = 220): FiniteAnimationSpec<T> =
        tween(durationMs, easing = FastOutSlowInEasing)

    fun <T> effectsSpring(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 1f, stiffness = 1600f)

    val expandIn = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(200))
    val shrinkOut = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(tween(150))
}

/**
 * Ink colour for text/icons sitting on an accent fill. Keeps light accents
 * (yellow, lime, mint) readable instead of forcing white everywhere.
 *
 * Threshold is the white/dark crossover (~0.20 relative luminance): above
 * it white ink drops below ~4.2:1 while the dark ink stays above it, so
 * saturated mid-tones (orange, teal, lime) get dark ink instead of white.
 */
fun onAccent(color: Color): Color =
    if (color.luminance() > 0.20f) Color(0xFF1B1408) else Color.White

/**
 * Glyph ink for an accent drawn on its own tinted well (accent at 16% over
 * [wellSurface]). Theme-aware: the decision uses the *blended* well color
 * the glyph actually sits on, not the raw accent. Bright accents take the
 * dark [onAccent] ink only on a light well — on a dark-theme well that ink
 * would nearly vanish, so they are lightened toward white instead. Dark
 * accents on a light well are darkened toward black (lightening would wash
 * them out), and dark accents on a dark well are lightened toward white.
 */
fun tintedWellGlyph(accent: Color, wellSurface: Color): Color {
    val blendedWell = Color(
        red = accent.red * 0.16f + wellSurface.red * 0.84f,
        green = accent.green * 0.16f + wellSurface.green * 0.84f,
        blue = accent.blue * 0.16f + wellSurface.blue * 0.84f,
        alpha = 1f,
    )
    return when {
        accent.luminance() > 0.20f ->
            if (blendedWell.luminance() > 0.35f) onAccent(accent)
            else lerp(accent, Color.White, 0.35f)
        blendedWell.luminance() > 0.50f -> lerp(accent, Color.Black, 0.45f)
        else -> lerp(accent, Color.White, 0.45f)
    }
}

/**
 * Resolves a persisted accent hex to a usable opaque [Color]. `0L` means
 * "no accent chosen" in stored actions and must never render transparent
 * (Color(0) is fully transparent) — it falls back to the M3 purple used as
 * the default action accent elsewhere. A hex whose alpha byte was lost
 * (e.g. a 24-bit RGB value) is forced opaque instead of disappearing.
 */
fun resolvedAccent(colorHex: Long): Color {
    val masked = colorHex and 0xFFFFFFFFL
    if (masked == 0L) return Color(0xFF6750A4)
    val color = Color(masked)
    return if (color.alpha <= 0f) color.copy(alpha = 1f) else color
}

