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

package com.frerox.toolz.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode

/**
 * Tracks whether the current composable subtree sits inside an already-glassed
 * container (e.g. `ExpressiveCard`, `GlassCard`, bottom sheet, dialog, menu).
 *
 * Enforces MaterialGlass's core rule ("never stack glass on glass"): nested
 * surfaces inside a glass container render as crisp flat tonal M3 Expressive
 * containers instead of adding redundant glowing bevels.
 */
val LocalInsideGlassSurface = compositionLocalOf { false }

/**
 * Unified rendering tier shared by every component in `ui/components/`.
 *
 * - [FloatingGlass]: True `GlassScope` overlay with smooth-union SDF refraction
 *   (matches `Rahkeen/MaterialGlass` 1:1). Reserved for floating controls & chrome.
 * - [InlineGlass]: Crisp architectural in-place AGSL glass for scrolling cards,
 *   buttons, and toolbars — razor-thin Fresnel edge catch, balanced tint, zero FBOs.
 * - [Performance]: Dedicated zero-shader, zero-blur, zero-capture Material 3
 *   Expressive native tier with crisp tonal contrast, structural hairline borders,
 *   and instant/minimal motion.
 */
enum class ToolzVisualTier {
    FloatingGlass,
    InlineGlass,
    Performance,
}

@Composable
fun currentToolzVisualTier(preferFloatingGlass: Boolean = false): ToolzVisualTier {
    val perf = LocalPerformanceMode.current || LocalLiquidGlassConfig.current.performanceMode
    if (perf) return ToolzVisualTier.Performance
    if (!LocalLiquidGlassEnabled.current) return ToolzVisualTier.Performance
    if (preferFloatingGlass && LocalLiquidGlassBackdrop.current != null) {
        return ToolzVisualTier.FloatingGlass
    }
    return ToolzVisualTier.InlineGlass
}

/**
 * True when running in the dedicated zero-overhead Performance Mode tier
 * (either global Performance Mode or Glass Performance Mode).
 */
@Composable
fun isToolzPerformanceMode(): Boolean =
    LocalPerformanceMode.current || LocalLiquidGlassConfig.current.performanceMode

/**
 * True when motion should collapse to instant snaps (Performance Mode or system
 * `ANIMATOR_DURATION_SCALE == 0`).
 */
@Composable
fun isToolzReducedMotion(): Boolean =
    LocalPerformanceMode.current || rememberReducedMotionEnabled()

/**
 * Design tokens for the dedicated crisp Performance Mode variants and the
 * nested tonal surfaces inside glass containers.
 */
object ToolzSurfaceTokens {
    /** Hairline structural border separating opaque cards in Performance Mode. */
    @Composable
    fun performanceCardBorder(
        emphasized: Boolean = false,
        color: Color = MaterialTheme.colorScheme.outlineVariant,
    ): BorderStroke {
        val isDark = LocalIsDarkTheme.current
        val alpha = when {
            emphasized && isDark -> 0.42f
            emphasized -> 0.50f
            isDark -> 0.22f
            else -> 0.34f
        }
        return BorderStroke(if (emphasized) 1.dp else 0.75.dp, color.copy(alpha = alpha))
    }

    /** Crisp hairline border for subtle glass edges in light/dark mode. */
    @Composable
    fun glassEdgeBorder(
        emphasized: Boolean = false,
    ): BorderStroke {
        val isDark = LocalIsDarkTheme.current
        val color = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface
        val alpha = when {
            emphasized && isDark -> 0.22f
            emphasized -> 0.16f
            isDark -> 0.10f
            else -> 0.08f
        }
        return BorderStroke(0.75.dp, color.copy(alpha = alpha))
    }

    /** Crisp M3E color transition spec (snaps under reduced motion/performance). */
    @Composable
    fun <T> colorSpec(): AnimationSpec<T> =
        if (isToolzReducedMotion()) snap() else tween(durationMillis = 180)

    /** Calm spatial spring for shape morphing & layout geometry. */
    @Composable
    fun <T> morphSpec(): AnimationSpec<T> =
        if (isToolzReducedMotion()) snap() else spring(
            dampingRatio = 0.80f,
            stiffness = Spring.StiffnessMediumLow,
        )

    /** Tactile spring for button/card press scale. */
    @Composable
    fun <T> pressSpec(): AnimationSpec<T> =
        if (isToolzReducedMotion()) snap() else spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium,
        )

    /** Bouncy spring reserved for small selection glyphs (checkbox, radio). */
    @Composable
    fun <T> popSpec(): AnimationSpec<T> =
        if (isToolzReducedMotion()) snap() else spring(
            dampingRatio = 0.50f,
            stiffness = Spring.StiffnessMedium,
        )
}
