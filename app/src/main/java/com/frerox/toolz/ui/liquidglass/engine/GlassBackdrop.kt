/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.engine

import android.graphics.RenderEffect
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntRect

/**
 * Runtime rendering tier for [GlassScope].
 * - [ShaderSdf]: API 33+ full AGSL smooth-union SDF refraction, aberration, bevel, rim.
 * - [BlurFallback]: API 31-32 RenderEffect blur + translucent tint + rim stroke.
 * - [TonalFallback]: API 26-30 (or performance mode) translucent tint + sheen + rim stroke.
 */
enum class GlassRenderTier {
    ShaderSdf,
    BlurFallback,
    TonalFallback,
}

fun currentGlassRenderTier(performanceMode: Boolean = false): GlassRenderTier = when {
    performanceMode -> GlassRenderTier.TonalFallback
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> GlassRenderTier.ShaderSdf
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> GlassRenderTier.BlurFallback
    else -> GlassRenderTier.TonalFallback
}

/**
 * Seam between backdrop pixels and glass shaders.
 *
 * Today [CapturedGlassBackdrop] records the scope's content into a layer and
 * samples that on API 31+. Android 17's `RenderNode.setBackdropRenderEffect`
 * (SDK 37.2+) can slot in here later as a zero-capture implementation.
 */
internal interface GlassBackdrop {
    val supportsCapture: Boolean

    fun ContentDrawScope.drawScopeContent()

    fun createSurface(): Surface

    fun release()

    interface Surface {
        @RequiresApi(Build.VERSION_CODES.S)
        fun DrawScope.draw(bounds: IntRect, effect: RenderEffect)

        fun DrawScope.drawCapturedRegion(bounds: IntRect, blurRadiusPx: Float)

        fun release()
    }
}

internal fun createGlassBackdrop(graphicsContext: GraphicsContext): GlassBackdrop =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        CapturedGlassBackdrop(graphicsContext)
    } else {
        NoOpGlassBackdrop
    }

private object NoOpGlassBackdrop : GlassBackdrop {
    override val supportsCapture: Boolean = false

    override fun ContentDrawScope.drawScopeContent() {
        drawContent()
    }

    override fun createSurface(): GlassBackdrop.Surface = NoOpSurface

    override fun release() {}

    private object NoOpSurface : GlassBackdrop.Surface {
        override fun DrawScope.draw(bounds: IntRect, effect: RenderEffect) {}
        override fun DrawScope.drawCapturedRegion(bounds: IntRect, blurRadiusPx: Float) {}
        override fun release() {}
    }
}

@RequiresApi(Build.VERSION_CODES.S)
private class CapturedGlassBackdrop(
    private val graphicsContext: GraphicsContext,
) : GlassBackdrop {
    override val supportsCapture: Boolean = true
    private val contentLayer = graphicsContext.createGraphicsLayer()

    override fun ContentDrawScope.drawScopeContent() {
        contentLayer.record { this@drawScopeContent.drawContent() }
        drawLayer(contentLayer)
    }

    override fun createSurface(): GlassBackdrop.Surface = object : GlassBackdrop.Surface {
        private val layer = graphicsContext.createGraphicsLayer()
        private var cachedBlurPx = -1f
        private var cachedBlurEffect: androidx.compose.ui.graphics.RenderEffect? = null

        override fun DrawScope.draw(bounds: IntRect, effect: RenderEffect) {
            val left = bounds.left.toFloat()
            val top = bounds.top.toFloat()
            layer.record(size = bounds.size) {
                translate(-left, -top) { drawLayer(contentLayer) }
            }
            layer.renderEffect = effect.asComposeRenderEffect()
            translate(left, top) { drawLayer(layer) }
        }

        override fun DrawScope.drawCapturedRegion(bounds: IntRect, blurRadiusPx: Float) {
            val left = bounds.left.toFloat()
            val top = bounds.top.toFloat()
            layer.record(size = bounds.size) {
                translate(-left, -top) { drawLayer(contentLayer) }
            }
            if (blurRadiusPx > 0f) {
                if (cachedBlurPx != blurRadiusPx || cachedBlurEffect == null) {
                    cachedBlurPx = blurRadiusPx
                    cachedBlurEffect = RenderEffect.createBlurEffect(
                        blurRadiusPx,
                        blurRadiusPx,
                        android.graphics.Shader.TileMode.CLAMP,
                    ).asComposeRenderEffect()
                }
                layer.renderEffect = cachedBlurEffect
            } else {
                layer.renderEffect = null
            }
            translate(left, top) { drawLayer(layer) }
        }

        override fun release() = graphicsContext.releaseGraphicsLayer(layer)
    }

    override fun release() = graphicsContext.releaseGraphicsLayer(contentLayer)
}
