/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Built on MaterialGlass AGSL shader (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.engine

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassGravityAngle
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlin.math.ceil

/**
 * Shared recording of the app's background layer (placed as a sibling behind
 * foreground content). Inline MaterialGlass surfaces sample this layer in
 * place so they get real AGSL SDF refraction, bevel, chromatic aberration, and
 * Fresnel rim lighting while staying in normal Compose z-order, clipping, and
 * scroll containers — zero overlay bleed and zero self-refraction.
 */
@Stable
class BackgroundGlassSource {
    internal var layer: GraphicsLayer? = null
    internal var coordinates: LayoutCoordinates? = null
    internal var revision by mutableIntStateOf(0)
        private set

    internal fun notifyUpdated() {
        revision++
    }
}

val LocalBackgroundGlassSource = staticCompositionLocalOf<BackgroundGlassSource?> { null }

@Composable
fun rememberBackgroundGlassSource(): BackgroundGlassSource = remember { BackgroundGlassSource() }

/**
 * Records the node's drawing (typically the app's root gradient background)
 * into [source] so in-place [materialGlassSurface] nodes can refract it.
 * Zero-cost when [enabled] is false.
 */
@Composable
fun Modifier.recordGlassBackground(
    source: BackgroundGlassSource?,
    enabled: Boolean = true,
    invalidateKey: Any? = null,
): Modifier {
    if (source == null || !enabled) return this
    LaunchedEffect(source, invalidateKey) {
        source.notifyUpdated()
    }
    return this then RecordGlassBackgroundElement(source)
}

private data class RecordGlassBackgroundElement(
    val source: BackgroundGlassSource,
) : ModifierNodeElement<RecordGlassBackgroundNode>() {
    override fun create() = RecordGlassBackgroundNode(source)
    override fun update(node: RecordGlassBackgroundNode) {
        node.update(source)
    }
}

private class RecordGlassBackgroundNode(
    private var source: BackgroundGlassSource,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    override fun onAttach() {
        source.layer = currentValueOf(LocalGraphicsContext).createGraphicsLayer()
    }

    override fun onDetach() {
        source.coordinates = null
        source.layer?.let { currentValueOf(LocalGraphicsContext).releaseGraphicsLayer(it) }
        source.layer = null
    }

    fun update(next: BackgroundGlassSource) {
        if (next === source) return
        source.coordinates = null
        source.layer?.let { currentValueOf(LocalGraphicsContext).releaseGraphicsLayer(it) }
        source.layer = null
        source = next
        if (isAttached) {
            source.layer = currentValueOf(LocalGraphicsContext).createGraphicsLayer()
        }
        invalidateDraw()
    }

    private var lastSize: IntSize = IntSize.Zero

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        source.coordinates = coordinates
        if (coordinates.size != lastSize) {
            lastSize = coordinates.size
            source.notifyUpdated()
        }
    }

    override fun ContentDrawScope.draw() {
        val layer = source.layer ?: currentValueOf(LocalGraphicsContext).createGraphicsLayer().also {
            source.layer = it
        }
        layer.record { this@draw.drawContent() }
        drawLayer(layer)
    }
}

/**
 * Renders a genuine MaterialGlass surface **in place** using the same AGSL
 * smooth-union SDF shader ([GlassShaderSource]) that powers [GlassScope]:
 * - Respects `LazyColumn` viewport clipping, scrolling, scale, alpha, dialogs,
 *   and exact Compose z-order under top bars and floating toolbars.
 * - API 33+: full AGSL `RuntimeShader` bevel, refraction, chromatic aberration,
 *   per-shape tint, and directional Fresnel rim lighting over [backgroundSource]
 *   (or a clean solid glass backing when inside a separate window like a Dialog).
 * - API 31-32: `RenderEffect.createBlurEffect` over [backgroundSource] + tint + rim.
 * - API 26-30 / performance mode: no-op or clean translucent tint.
 */
@Composable
fun Modifier.materialGlassSurface(
    shape: Shape,
    tint: Color,
    enabled: Boolean = true,
    appearance: GlassAppearance? = null,
    backgroundSource: BackgroundGlassSource? = LocalBackgroundGlassSource.current,
    rimStrength: Float = 0.42f,
    bevelScale: Float = 1f,
    fallbackBackingColor: Color = Color.Unspecified,
): Modifier {
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    if (!enabled || !liquidGlassEnabled || performanceMode) return this

    val gravityAngle = LocalLiquidGlassGravityAngle.current
    val resolvedAppearance = appearance ?: config.toGlassAppearance(lightAngleDeg = gravityAngle)
        .copy(rimStrength = rimStrength)

    return this then MaterialGlassSurfaceElement(
        shape = shape,
        tint = tint,
        appearance = resolvedAppearance,
        backgroundSource = backgroundSource,
        bevelScale = bevelScale,
        fallbackBackingColor = fallbackBackingColor,
    )
}

private data class MaterialGlassSurfaceElement(
    val shape: Shape,
    val tint: Color,
    val appearance: GlassAppearance,
    val backgroundSource: BackgroundGlassSource?,
    val bevelScale: Float,
    val fallbackBackingColor: Color,
) : ModifierNodeElement<MaterialGlassSurfaceNode>() {
    override fun create() = MaterialGlassSurfaceNode(
        shape, tint, appearance, backgroundSource, bevelScale, fallbackBackingColor,
    )

    override fun update(node: MaterialGlassSurfaceNode) = node.update(
        shape, tint, appearance, backgroundSource, bevelScale, fallbackBackingColor,
    )
}

private class MaterialGlassSurfaceNode(
    private var shape: Shape,
    private var tint: Color,
    private var appearance: GlassAppearance,
    private var backgroundSource: BackgroundGlassSource?,
    private var bevelScale: Float,
    private var fallbackBackingColor: Color,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var coordinates: LayoutCoordinates? = null
    private var lastOffset: Offset = Offset.Unspecified
    private var glassLayer: GraphicsLayer? = null
    private var shader: Any? = null
    private var cachedBlurPx: Float = -1f
    private var cachedBlurEffect: androidx.compose.ui.graphics.RenderEffect? = null
    private val fallbackPath = Path()

    // Recording cache: skips redundant layer.record + RenderEffect rebuilds when
    // nothing affecting this surface's pixels changed.
    private var hasValidRecord = false
    private var recRevision = -1
    private var recPos = Offset.Unspecified
    private var recSize = Size.Zero
    private var recRadii = GlassCornerRadii(0f, 0f, 0f, 0f)
    private var recTint = Color.Unspecified
    private var recAppearance: GlassAppearance? = null
    private var recCanSample = false
    private var recBacking = Color.Unspecified
    private var recPadPx = -1

    override fun onDetach() {
        coordinates = null
        hasValidRecord = false
        glassLayer?.let { currentValueOf(LocalGraphicsContext).releaseGraphicsLayer(it) }
        glassLayer = null
        shader = null
        cachedBlurEffect = null
    }

    fun update(
        shape: Shape,
        tint: Color,
        appearance: GlassAppearance,
        backgroundSource: BackgroundGlassSource?,
        bevelScale: Float,
        fallbackBackingColor: Color,
    ) {
        val changed = shape != this.shape ||
            tint != this.tint ||
            appearance != this.appearance ||
            backgroundSource !== this.backgroundSource ||
            bevelScale != this.bevelScale ||
            fallbackBackingColor != this.fallbackBackingColor
        this.shape = shape
        this.tint = tint
        this.appearance = appearance
        this.backgroundSource = backgroundSource
        this.bevelScale = bevelScale
        this.fallbackBackingColor = fallbackBackingColor
        if (changed) {
            hasValidRecord = false
            invalidateDraw()
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        val bgCoords = backgroundSource?.coordinates?.takeIf { it.isAttached }
        if (bgCoords != null && coordinates.isAttached) {
            val pos = try {
                bgCoords.localPositionOf(coordinates, Offset.Zero)
            } catch (_: IllegalArgumentException) {
                Offset.Unspecified
            }
            if (pos != lastOffset) {
                lastOffset = pos
                hasValidRecord = false
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val w = size.width
        val h = size.height
        if (w <= 0.5f || h <= 0.5f) {
            drawContent()
            return
        }

        val layoutDirection = currentValueOf(LocalLayoutDirection)
        val radii = resolveShapeRadii(shape, size, this, layoutDirection)
        val heightDp = h.toDp()
        val sizedAppearance = appearance.sizedFor(heightDp).let {
            if (bevelScale != 1f) {
                it.copy(
                    bevelWidth = (it.bevelWidth * bevelScale).coerceAtLeast(3.dp),
                    extrusion = (it.extrusion * bevelScale).coerceAtLeast(1.dp),
                )
            } else it
        }

        val source = backgroundSource
        val bgLayer = source?.layer
        val bgCoords = source?.coordinates?.takeIf { it.isAttached }
        val nodeCoords = coordinates?.takeIf { it.isAttached }
        val revision = source?.revision ?: -1
        val relativePos = if (bgLayer != null && bgCoords != null && nodeCoords != null) {
            try {
                bgCoords.localPositionOf(nodeCoords, Offset.Zero)
            } catch (_: IllegalArgumentException) {
                Offset.Unspecified
            }
        } else {
            Offset.Unspecified
        }

        val canSampleBg = bgLayer != null && relativePos != Offset.Unspecified

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val graphicsContext = currentValueOf(LocalGraphicsContext)
            val layer = glassLayer ?: graphicsContext.createGraphicsLayer().also {
                glassLayer = it
                hasValidRecord = false
            }

            val blurPx = if (canSampleBg) sizedAppearance.blurRadius.toPx().coerceAtLeast(0f) else 0f
            val padPx = if (canSampleBg) {
                ceil((sizedAppearance.strength * 0.35f) + (sizedAppearance.aberration * 0.45f) + blurPx).toInt()
                    .coerceIn(0, 36)
            } else {
                0
            }
            val backing = when {
                fallbackBackingColor != Color.Unspecified -> fallbackBackingColor
                canSampleBg -> Color.Transparent
                else -> tint.copy(alpha = 1f)
            }

            val needsRecord = !hasValidRecord ||
                recRevision != revision ||
                recPos != relativePos ||
                recSize != size ||
                recRadii != radii ||
                recTint != tint ||
                recAppearance != sizedAppearance ||
                recCanSample != canSampleBg ||
                recBacking != backing ||
                recPadPx != padPx

            if (needsRecord) {
                val runtimeShader = (shader as? RuntimeShader)
                    ?: RuntimeShader(GlassShaderSource).also { shader = it }
                val recW = ceil(w).toInt() + padPx * 2
                val recH = ceil(h).toInt() + padPx * 2

                layer.record(size = IntSize(recW, recH)) {
                    if (canSampleBg) {
                        if (backing != Color.Transparent) {
                            drawRect(color = backing)
                        }
                        translate(-relativePos.x + padPx, -relativePos.y + padPx) {
                            drawLayer(bgLayer)
                        }
                    } else {
                        drawRect(color = backing)
                    }
                }

                val localCenter = Offset(padPx + w / 2f, padPx + h / 2f)
                val bounds = GlassBounds(
                    center = localCenter,
                    halfSize = Size(w / 2f, h / 2f),
                    cornerRadii = radii,
                    tint = tint,
                    mergeRadius = 0f,
                )
                runtimeShader.setGlassAppearanceUniforms(this, sizedAppearance)
                runtimeShader.setGlassGeometryUniforms(listOf(bounds), Offset.Zero)
                layer.renderEffect = glassRenderEffect(runtimeShader, blurPx).asComposeRenderEffect()

                hasValidRecord = true
                recRevision = revision
                recPos = relativePos
                recSize = size
                recRadii = radii
                recTint = tint
                recAppearance = sizedAppearance
                recCanSample = canSampleBg
                recBacking = backing
                recPadPx = padPx
            }

            translate(-padPx.toFloat(), -padPx.toFloat()) {
                drawLayer(layer)
            }
            drawContent()
            return
        }

        // API 31-32 RenderEffect blur fallback / API 26-30 translucent tonal fallback.
        val maxR = minOf(w / 2f, h / 2f)
        fallbackPath.reset()
        fallbackPath.addRoundRect(
            RoundRect(
                left = 0f,
                top = 0f,
                right = w,
                bottom = h,
                topLeftCornerRadius = CornerRadius(radii.topLeft.coerceIn(0f, maxR)),
                topRightCornerRadius = CornerRadius(radii.topRight.coerceIn(0f, maxR)),
                bottomRightCornerRadius = CornerRadius(radii.bottomRight.coerceIn(0f, maxR)),
                bottomLeftCornerRadius = CornerRadius(radii.bottomLeft.coerceIn(0f, maxR)),
            )
        )

        clipPath(fallbackPath) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && canSampleBg) {
                val graphicsContext = currentValueOf(LocalGraphicsContext)
                val layer = glassLayer ?: graphicsContext.createGraphicsLayer().also { glassLayer = it }
                val blurPx = sizedAppearance.blurRadius.toPx().coerceAtLeast(0f)
                val needsBlurRecord = !hasValidRecord ||
                    recRevision != revision ||
                    recPos != relativePos ||
                    recSize != size ||
                    cachedBlurPx != blurPx
                if (needsBlurRecord) {
                    layer.record(size = IntSize(ceil(w).toInt(), ceil(h).toInt())) {
                        translate(-relativePos.x, -relativePos.y) {
                            drawLayer(bgLayer)
                        }
                    }
                    if (blurPx > 0f) {
                        if (cachedBlurPx != blurPx || cachedBlurEffect == null) {
                            cachedBlurPx = blurPx
                            cachedBlurEffect = RenderEffect.createBlurEffect(
                                blurPx,
                                blurPx,
                                Shader.TileMode.CLAMP,
                            ).asComposeRenderEffect()
                        }
                        layer.renderEffect = cachedBlurEffect
                    } else {
                        layer.renderEffect = null
                        cachedBlurPx = blurPx
                    }
                    hasValidRecord = true
                    recRevision = revision
                    recPos = relativePos
                    recSize = size
                }
                drawLayer(layer)
            }
            val effectiveAlpha = if (canSampleBg) tint.alpha else tint.alpha.coerceAtLeast(0.76f)
            drawRect(color = tint.copy(alpha = effectiveAlpha))
        }
        drawPath(
            path = fallbackPath,
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.22f * sizedAppearance.rimStrength.coerceIn(0f, 1f)),
                0.5f to Color.White.copy(alpha = 0.06f * sizedAppearance.rimStrength.coerceIn(0f, 1f)),
                1f to Color.Black.copy(alpha = 0.10f * sizedAppearance.rimStrength.coerceIn(0f, 1f)),
            ),
            style = Stroke(width = 0.6.dp.toPx()),
        )
        drawContent()
    }
}

internal fun resolveShapeRadii(
    shape: Shape,
    size: Size,
    density: Density,
    layoutDirection: LayoutDirection,
): GlassCornerRadii {
    val maxR = minOf(size.width, size.height) / 2f
    if (shape === CircleShape) {
        return GlassCornerRadii(maxR, maxR, maxR, maxR)
    }
    if (shape is CornerBasedShape) {
        val ts = shape.topStart.toPx(size, density).coerceIn(0f, maxR)
        val te = shape.topEnd.toPx(size, density).coerceIn(0f, maxR)
        val be = shape.bottomEnd.toPx(size, density).coerceIn(0f, maxR)
        val bs = shape.bottomStart.toPx(size, density).coerceIn(0f, maxR)
        return if (layoutDirection == LayoutDirection.Ltr) {
            GlassCornerRadii(ts, te, be, bs)
        } else {
            GlassCornerRadii(te, ts, bs, be)
        }
    }
    val fallback = with(density) { 16.dp.toPx() }.coerceIn(0f, maxR)
    return GlassCornerRadii(fallback, fallback, fallback, fallback)
}
