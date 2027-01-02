/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Built on MaterialGlass AGSL shader (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.engine

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassGravityAngle
import com.frerox.toolz.ui.theme.LocalBackgroundGradientEnabled
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Shared low-resolution immutable snapshot of the app's root gradient background.
 *
 * Inline [materialGlassSurface] nodes sample this single ~128–256px bitmap via
 * [SingleGlassShaderSource] + [ShaderBrush] directly on the main Canvas:
 * - **0** per-card `GraphicsLayer` allocations
 * - **0** offscreen FBO render-target switches
 * - **0** per-card Gaussian blur passes
 * - **0** `layer.record(...)` calls during scroll
 * - Exact Compose z-order, `LazyColumn` clipping, scale, alpha, and dialogs.
 *
 * Floating overlays (`ToolzFloatingToolbar`, `ExpressiveNavigationBar`,
 * `ExpressiveFabMenu`, `GlassMediaControls`, `GlassRadialMenu`) keep using
 * [GlassScope] for live content refraction & smooth-union goo merging.
 */
@Stable
class BackgroundGlassSource {
    internal var coordinates: LayoutCoordinates? = null
    internal var rootSize: Size = Size.Zero
    internal var bitmap: Bitmap? = null
        private set
    internal var imageBitmap: androidx.compose.ui.graphics.ImageBitmap? = null
        private set
    internal var bitmapShader: BitmapShader? = null
        private set
    internal var revision by mutableIntStateOf(0)
        private set

    private var lastKey: Int = 0
    private var lastBmpW: Int = 0
    private var lastBmpH: Int = 0

    internal fun notifyUpdated() {
        revision++
    }

    /**
     * Renders the root theme gradient into a tiny (~200px tall) immutable
     * bitmap once per theme/accent/resize change. Bilinear sampling over this
     * smooth radial gradient is visually indistinguishable from full-res blur
     * and eliminates 20+ GPU blur passes per scroll frame.
     */
    internal fun updateGradientBitmap(
        rootWidthPx: Float,
        rootHeightPx: Float,
        baseColor: Color,
        primaryGlow: Color,
        secondaryGlow: Color,
        tertiaryGlow: Color,
        gradientEnabled: Boolean,
    ) {
        if (rootWidthPx <= 1f || rootHeightPx <= 1f) return
        rootSize = Size(rootWidthPx, rootHeightPx)

        val maxDim = 224f
        val scale = (maxDim / max(rootWidthPx, rootHeightPx)).coerceAtMost(1f)
        val bmpW = (rootWidthPx * scale).roundToInt().coerceAtLeast(16)
        val bmpH = (rootHeightPx * scale).roundToInt().coerceAtLeast(16)

        val key = computeKey(
            bmpW, bmpH,
            baseColor.toArgb(), primaryGlow.toArgb(),
            secondaryGlow.toArgb(), tertiaryGlow.toArgb(),
            gradientEnabled,
        )
        if (key == lastKey && bitmap != null && lastBmpW == bmpW && lastBmpH == bmpH) return

        val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(baseColor.toArgb())

        if (gradientEnabled) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
            val maxSide = max(bmpW, bmpH).toFloat()

            paint.shader = RadialGradient(
                bmpW * 0.18f,
                bmpH * 0.14f,
                maxSide * 0.80f,
                primaryGlow.toArgb(),
                android.graphics.Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, bmpW.toFloat(), bmpH.toFloat(), paint)

            paint.shader = RadialGradient(
                bmpW * 0.55f,
                bmpH * 0.48f,
                maxSide * 0.72f,
                secondaryGlow.toArgb(),
                android.graphics.Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, bmpW.toFloat(), bmpH.toFloat(), paint)

            paint.shader = RadialGradient(
                bmpW * 0.85f,
                bmpH * 0.82f,
                maxSide * 0.78f,
                tertiaryGlow.toArgb(),
                android.graphics.Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, bmpW.toFloat(), bmpH.toFloat(), paint)
        }

        val shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            shader.filterMode = BitmapShader.FILTER_MODE_LINEAR
        }

        bitmap = bmp
        imageBitmap = bmp.asImageBitmap()
        bitmapShader = shader
        lastKey = key
        lastBmpW = bmpW
        lastBmpH = bmpH
        revision++
    }

    private fun computeKey(
        w: Int,
        h: Int,
        base: Int,
        p: Int,
        s: Int,
        t: Int,
        grad: Boolean,
    ): Int {
        var r = w
        r = 31 * r + h
        r = 31 * r + base
        r = 31 * r + p
        r = 31 * r + s
        r = 31 * r + t
        r = 31 * r + if (grad) 1 else 0
        return r
    }
}

val LocalBackgroundGlassSource = staticCompositionLocalOf<BackgroundGlassSource?> { null }

@Composable
fun rememberBackgroundGlassSource(): BackgroundGlassSource = remember { BackgroundGlassSource() }

/**
 * Tracks the root background bounds and keeps [source]'s tiny shared gradient
 * bitmap in sync with the active Material 3 color scheme. Zero draw-loop
 * allocations and zero per-frame recording.
 */
@Composable
fun Modifier.recordGlassBackground(
    source: BackgroundGlassSource?,
    enabled: Boolean = true,
    invalidateKey: Any? = null,
): Modifier {
    if (source == null || !enabled) return this
    val scheme = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val gradientEnabled = LocalBackgroundGradientEnabled.current
    val baseColor = scheme.background
    val primaryGlow = scheme.primary.copy(alpha = if (isDark) 0.36f else 0.28f)
    val secondaryGlow = scheme.secondary.copy(alpha = if (isDark) 0.22f else 0.18f)
    val tertiaryGlow = scheme.tertiary.copy(alpha = if (isDark) 0.26f else 0.22f)

    LaunchedEffect(source, invalidateKey, baseColor, primaryGlow, secondaryGlow, tertiaryGlow, gradientEnabled) {
        if (source.rootSize.width > 1f && source.rootSize.height > 1f) {
            source.updateGradientBitmap(
                rootWidthPx = source.rootSize.width,
                rootHeightPx = source.rootSize.height,
                baseColor = baseColor,
                primaryGlow = primaryGlow,
                secondaryGlow = secondaryGlow,
                tertiaryGlow = tertiaryGlow,
                gradientEnabled = gradientEnabled,
            )
        } else {
            source.notifyUpdated()
        }
    }

    return this then RecordGlassBackgroundElement(
        source = source,
        baseColor = baseColor,
        primaryGlow = primaryGlow,
        secondaryGlow = secondaryGlow,
        tertiaryGlow = tertiaryGlow,
        gradientEnabled = gradientEnabled,
    )
}

private data class RecordGlassBackgroundElement(
    val source: BackgroundGlassSource,
    val baseColor: Color,
    val primaryGlow: Color,
    val secondaryGlow: Color,
    val tertiaryGlow: Color,
    val gradientEnabled: Boolean,
) : ModifierNodeElement<RecordGlassBackgroundNode>() {
    override fun create() = RecordGlassBackgroundNode(source, baseColor, primaryGlow, secondaryGlow, tertiaryGlow, gradientEnabled)
    override fun update(node: RecordGlassBackgroundNode) {
        node.update(source, baseColor, primaryGlow, secondaryGlow, tertiaryGlow, gradientEnabled)
    }
}

private class RecordGlassBackgroundNode(
    private var source: BackgroundGlassSource,
    private var baseColor: Color,
    private var primaryGlow: Color,
    private var secondaryGlow: Color,
    private var tertiaryGlow: Color,
    private var gradientEnabled: Boolean,
) : Modifier.Node(), GlobalPositionAwareModifierNode {

    private var lastSize: IntSize = IntSize.Zero

    override fun onDetach() {
        source.coordinates = null
    }

    fun update(
        next: BackgroundGlassSource,
        baseColor: Color,
        primaryGlow: Color,
        secondaryGlow: Color,
        tertiaryGlow: Color,
        gradientEnabled: Boolean,
    ) {
        val changed = next !== source ||
            baseColor != this.baseColor ||
            primaryGlow != this.primaryGlow ||
            secondaryGlow != this.secondaryGlow ||
            tertiaryGlow != this.tertiaryGlow ||
            gradientEnabled != this.gradientEnabled
        if (next !== source) {
            source.coordinates = null
            source = next
        }
        this.baseColor = baseColor
        this.primaryGlow = primaryGlow
        this.secondaryGlow = secondaryGlow
        this.tertiaryGlow = tertiaryGlow
        this.gradientEnabled = gradientEnabled
        if (changed && lastSize.width > 1 && lastSize.height > 1) {
            source.updateGradientBitmap(
                rootWidthPx = lastSize.width.toFloat(),
                rootHeightPx = lastSize.height.toFloat(),
                baseColor = baseColor,
                primaryGlow = primaryGlow,
                secondaryGlow = secondaryGlow,
                tertiaryGlow = tertiaryGlow,
                gradientEnabled = gradientEnabled,
            )
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        source.coordinates = coordinates
        if (coordinates.size != lastSize && coordinates.size.width > 1 && coordinates.size.height > 1) {
            lastSize = coordinates.size
            source.updateGradientBitmap(
                rootWidthPx = lastSize.width.toFloat(),
                rootHeightPx = lastSize.height.toFloat(),
                baseColor = baseColor,
                primaryGlow = primaryGlow,
                secondaryGlow = secondaryGlow,
                tertiaryGlow = tertiaryGlow,
                gradientEnabled = gradientEnabled,
            )
        }
    }
}

/**
 * Renders a genuine MaterialGlass surface **in place** directly via
 * [SingleGlassShaderSource] + [ShaderBrush] with zero offscreen `GraphicsLayer`
 * allocations and zero per-frame blur passes:
 * - Respects `LazyColumn` viewport clipping, scroll, scale, alpha, dialogs,
 *   and exact Compose z-order under top bars & floating toolbars.
 * - [fastMode] skips 4-tap normal sampling & chromatic aberration for dense
 *   list/grid cards (`compactGlass = true`), maintaining locked 60/120 FPS.
 * - API 33+: inline AGSL `RuntimeShader` bevel, refraction, chromatic aberration,
 *   per-shape tint, and directional Fresnel rim lighting.
 * - API 26–32: shared pre-rendered gradient bitmap clip + tint + soft rim.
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
    fastMode: Boolean = false,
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
        fastMode = fastMode,
    )
}

private data class MaterialGlassSurfaceElement(
    val shape: Shape,
    val tint: Color,
    val appearance: GlassAppearance,
    val backgroundSource: BackgroundGlassSource?,
    val bevelScale: Float,
    val fallbackBackingColor: Color,
    val fastMode: Boolean,
) : ModifierNodeElement<MaterialGlassSurfaceNode>() {
    override fun create() = MaterialGlassSurfaceNode(
        shape, tint, appearance, backgroundSource, bevelScale, fallbackBackingColor, fastMode,
    )

    override fun update(node: MaterialGlassSurfaceNode) = node.update(
        shape, tint, appearance, backgroundSource, bevelScale, fallbackBackingColor, fastMode,
    )
}

private class MaterialGlassSurfaceNode(
    private var shape: Shape,
    private var tint: Color,
    private var appearance: GlassAppearance,
    private var backgroundSource: BackgroundGlassSource?,
    private var bevelScale: Float,
    private var fallbackBackingColor: Color,
    private var fastMode: Boolean,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var coordinates: LayoutCoordinates? = null
    private var lastOffset: Offset = Offset.Unspecified
    private var runtimeShader: Any? = null
    private var shaderBrush: ShaderBrush? = null
    private var boundBgShader: Shader? = null
    private var fallbackPath: Path? = null
    private var solidFallbackShader: Shader? = null
    private var solidFallbackColor: Int = 0

    override fun onDetach() {
        coordinates = null
        runtimeShader = null
        shaderBrush = null
        boundBgShader = null
        solidFallbackShader = null
        fallbackPath = null
    }

    fun update(
        shape: Shape,
        tint: Color,
        appearance: GlassAppearance,
        backgroundSource: BackgroundGlassSource?,
        bevelScale: Float,
        fallbackBackingColor: Color,
        fastMode: Boolean,
    ) {
        val changed = shape != this.shape ||
            tint != this.tint ||
            appearance != this.appearance ||
            backgroundSource !== this.backgroundSource ||
            bevelScale != this.bevelScale ||
            fallbackBackingColor != this.fallbackBackingColor ||
            fastMode != this.fastMode
        this.shape = shape
        this.tint = tint
        this.appearance = appearance
        this.backgroundSource = backgroundSource
        this.bevelScale = bevelScale
        this.fallbackBackingColor = fallbackBackingColor
        this.fastMode = fastMode
        if (changed) invalidateDraw()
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
        // Snapshot read ensures theme/resize bitmap updates redraw this node once.
        val revision = source?.revision ?: -1
        @Suppress("UNUSED_VARIABLE")
        val _rev = revision

        val bgCoords = source?.coordinates?.takeIf { it.isAttached }
        val nodeCoords = coordinates?.takeIf { it.isAttached }
        val bgBmp = source?.bitmap
        val bgShader = source?.bitmapShader
        val rootSize = source?.rootSize ?: Size.Zero
        val relativePos = if (bgShader != null && bgBmp != null && bgCoords != null && nodeCoords != null && rootSize.width > 1f) {
            try {
                bgCoords.localPositionOf(nodeCoords, Offset.Zero)
            } catch (_: IllegalArgumentException) {
                Offset.Unspecified
            }
        } else {
            Offset.Unspecified
        }
        val canSampleBg = bgShader != null && bgBmp != null && relativePos != Offset.Unspecified

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val agsl = (runtimeShader as? RuntimeShader)
                ?: RuntimeShader(SingleGlassShaderSource).also {
                    runtimeShader = it
                    shaderBrush = ShaderBrush(it)
                    boundBgShader = null
                }

            val inputShader: Shader = if (canSampleBg) {
                bgShader!!
            } else {
                val backingColor = if (fallbackBackingColor != Color.Unspecified) fallbackBackingColor else tint.copy(alpha = 1f)
                val backingArgb = backingColor.toArgb()
                if (solidFallbackShader == null || solidFallbackColor != backingArgb) {
                    val bmp = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(backingArgb)
                    solidFallbackShader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    solidFallbackColor = backingArgb
                }
                solidFallbackShader!!
            }

            if (boundBgShader !== inputShader) {
                agsl.setInputShader("background", inputShader)
                boundBgShader = inputShader
            }

            if (canSampleBg) {
                val invX = bgBmp!!.width.toFloat() / rootSize.width
                val invY = bgBmp.height.toFloat() / rootSize.height
                agsl.setFloatUniform("bgOrigin", relativePos.x, relativePos.y)
                agsl.setFloatUniform("bgInvScale", invX, invY)
                agsl.setFloatUniform("bgMaxCoord", (bgBmp.width - 1).coerceAtLeast(0).toFloat(), (bgBmp.height - 1).coerceAtLeast(0).toFloat())
            } else {
                agsl.setFloatUniform("bgOrigin", 0f, 0f)
                agsl.setFloatUniform("bgInvScale", 0f, 0f)
                agsl.setFloatUniform("bgMaxCoord", 0f, 0f)
            }

            agsl.setFloatUniform("center", w / 2f, h / 2f)
            agsl.setFloatUniform("halfSize", w / 2f, h / 2f)
            agsl.setFloatUniform("radii", radii.topLeft, radii.topRight, radii.bottomRight, radii.bottomLeft)
            agsl.setFloatUniform("tint", tint.red, tint.green, tint.blue, tint.alpha)

            agsl.setFloatUniform("extrusion", sizedAppearance.extrusion.toPx())
            agsl.setFloatUniform("bevelWidth", sizedAppearance.bevelWidth.toPx().coerceAtLeast(1f))
            agsl.setFloatUniform("strength", sizedAppearance.strength)
            agsl.setFloatUniform("aberration", sizedAppearance.aberration)
            agsl.setFloatUniform("lightAngle", Math.toRadians(sizedAppearance.lightAngleDeg.toDouble()).toFloat())
            agsl.setFloatUniform("fresnelPower", 1.35f)
            agsl.setFloatUniform("rimSharpness", 4.5f)
            agsl.setFloatUniform("rimStrength", sizedAppearance.rimStrength)
            agsl.setFloatUniform("rimFloor", 0.08f)
            val effectiveFastMode = fastMode || !canSampleBg || minOf(w, h) < 18.dp.toPx()
        agsl.setFloatUniform("fastMode", if (effectiveFastMode) 1f else 0f)

            drawRect(brush = shaderBrush!!)
            drawContent()
            return
        }

        // API 26-32 zero-FBO fallback using shared pre-rendered gradient bitmap.
        val maxR = minOf(w / 2f, h / 2f)
        val path = fallbackPath ?: Path().also { fallbackPath = it }
        path.reset()
        path.addRoundRect(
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

        clipPath(path) {
            val img = source?.imageBitmap
            if (img != null && canSampleBg && rootSize.width > 1f) {
                drawImage(
                    image = img,
                    dstOffset = IntOffset((-relativePos.x).roundToInt(), (-relativePos.y).roundToInt()),
                    dstSize = IntSize(rootSize.width.roundToInt(), rootSize.height.roundToInt()),
                )
            }
            val effectiveAlpha = if (canSampleBg) tint.alpha else tint.alpha.coerceAtLeast(0.76f)
            drawRect(color = tint.copy(alpha = effectiveAlpha))
        }
        drawPath(
            path = path,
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
