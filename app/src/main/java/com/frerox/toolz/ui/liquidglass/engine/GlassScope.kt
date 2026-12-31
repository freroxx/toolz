/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.engine

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Ambient [GlassScope] provided by the nearest active [GlassScope] host.
 * Null when Liquid Glass is disabled, in performance mode, or outside a scope.
 */
val LocalGlassScope = staticCompositionLocalOf<GlassScope?> { null }

/**
 * Receiver scope of [GlassScope]. Glass declared with [glass] lifts into an
 * overlay that the [GlassScope] draws above the rest of its content, refracting
 * everything else in the scope without ever refracting itself.
 *
 * Important rule: place glass only on the fixed, floating layer (toolbars,
 * FABs, controls, floating bars), never on scrolling content or list cards.
 */
@Stable
sealed interface GlassScope {
    fun Modifier.glass(
        corners: GlassCorners,
        tint: Color = Color.Transparent,
        group: GlassGroup? = null,
        scale: Float = 1f,
        appearance: GlassAppearance? = null,
        mergeRadius: Dp = 0.dp,
    ): Modifier

    fun Modifier.glass(
        cornerRadius: Dp,
        tint: Color = Color.Transparent,
        group: GlassGroup? = null,
        scale: Float = 1f,
        appearance: GlassAppearance? = null,
        mergeRadius: Dp = 0.dp,
    ): Modifier = glass(GlassCorners(cornerRadius), tint, group, scale, appearance, mergeRadius)
}

/**
 * A set of glass elements that render as one merged surface. Capped at
 * [MAX_GLASS_SHAPES] members; extra members draw on their own.
 */
@Stable
class GlassGroup(mergeRadius: Dp = 24.dp) {
    var mergeRadius: Dp by mutableStateOf(mergeRadius)
}

/**
 * Hosts glass: draws [content] as the backdrop, then every glass element
 * declared inside it (via [GlassScope.glass] or [LocalGlassScope]) on top.
 *
 * Automatically degrades across API levels:
 * - API 33+: AGSL smooth-union SDF refraction, aberration, bevel, rim lighting.
 * - API 31-32: RenderEffect blur + translucent tint + rim stroke.
 * - API 26-30: Translucent tint + sheen + rim stroke (zero capture cost).
 */
@Composable
fun GlassScope(
    modifier: Modifier = Modifier,
    appearance: GlassAppearance = GlassAppearance(),
    content: @Composable GlassScope.() -> Unit,
) {
    val scope = remember { GlassScopeImpl() }
    CompositionLocalProvider(LocalGlassScope provides scope) {
        Box(modifier = modifier.then(GlassScopeElement(scope, appearance))) {
            scope.content()
        }
    }
}

/**
 * Applies [GlassScope.glass] when an active [LocalGlassScope] is available, or
 * returns `this` unchanged otherwise (safe for shared components).
 */
fun Modifier.glassInScope(
    scope: GlassScope?,
    corners: GlassCorners,
    tint: Color = Color.Transparent,
    group: GlassGroup? = null,
    scale: Float = 1f,
    appearance: GlassAppearance? = null,
    mergeRadius: Dp = 0.dp,
): Modifier {
    if (scope == null) return this
    return with(scope) {
        glass(
            corners = corners,
            tint = tint,
            group = group,
            scale = scale,
            appearance = appearance,
            mergeRadius = mergeRadius,
        )
    }
}

internal class GlassScopeImpl : GlassScope {
    internal val elements = mutableListOf<GlassElementNode>()
    internal var root: GlassScopeNode? = null

    internal fun register(element: GlassElementNode) {
        if (element !in elements) elements += element
        invalidate()
    }

    internal fun unregister(element: GlassElementNode) {
        if (elements.remove(element)) invalidate()
    }

    internal fun invalidate() {
        root?.takeIf { it.isAttached }?.invalidateDraw()
    }

    override fun Modifier.glass(
        corners: GlassCorners,
        tint: Color,
        group: GlassGroup?,
        scale: Float,
        appearance: GlassAppearance?,
        mergeRadius: Dp,
    ): Modifier =
        this then GlassElement(this@GlassScopeImpl, corners, tint, group, scale, appearance, mergeRadius)
}
