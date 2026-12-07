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

import android.graphics.Matrix
import android.graphics.Paint as FrameworkPaint
import android.graphics.SweepGradient
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.palette.graphics.Palette
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val pillPaletteCache = object : LinkedHashMap<String, List<Color>>(24, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Color>>?): Boolean {
        return size > 24
    }
}

/**
 * Extracts and caches 3 expressive accent colors from the active track's artwork.
 * Never recomputes per frame; falls back to theme colors if artwork is absent.
 */
@Composable
fun rememberTrackArtworkColors(
    trackKey: String?,
    artworkUri: String?,
    fallbackPrimary: Color,
    fallbackSecondary: Color,
    fallbackTertiary: Color,
): List<Color> {
    val context = LocalContext.current
    val fallback = remember(fallbackPrimary, fallbackSecondary, fallbackTertiary) {
        listOf(fallbackPrimary, fallbackSecondary, fallbackTertiary)
    }
    var extracted by remember(trackKey) {
        mutableStateOf(
            if (trackKey != null) pillPaletteCache[trackKey] ?: fallback else fallback
        )
    }

    LaunchedEffect(trackKey, artworkUri) {
        if (trackKey.isNullOrBlank() || artworkUri.isNullOrBlank()) {
            extracted = fallback
            return@LaunchedEffect
        }
        pillPaletteCache[trackKey]?.let { cached ->
            extracted = cached
            return@LaunchedEffect
        }
        val colors = withContext(Dispatchers.IO) {
            runCatching {
                val loader = ImageLoader(context)
                val req = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(96)
                    .allowHardware(false)
                    .build()
                val res = loader.execute(req) as? SuccessResult ?: return@runCatching null
                val bmp = res.image.toBitmap()
                val palette = Palette.from(bmp).generate()
                val c1 = palette.vibrantSwatch?.rgb
                    ?: palette.lightVibrantSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb
                val c2 = palette.lightVibrantSwatch?.rgb
                    ?: palette.mutedSwatch?.rgb
                    ?: palette.darkVibrantSwatch?.rgb
                val c3 = palette.darkVibrantSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb
                    ?: c1
                if (c1 != null) {
                    listOf(
                        Color(c1),
                        Color(c2 ?: c1),
                        Color(c3 ?: c1),
                    )
                } else null
            }.getOrNull()
        }
        if (colors != null) {
            pillPaletteCache[trackKey] = colors
            extracted = colors
        } else {
            extracted = fallback
        }
    }

    return extracted
}

/**
 * Expressive animated gradient border for the Universal Dashboard Pill.
 * Rotates only the sweep-gradient shader matrix around the pill center while keeping
 * the outline path stationary, reads the angle in draw phase only (zero recompositions),
 * pauses when not resumed, and respects [performanceMode] and Liquid Glass.
 */
fun Modifier.expressivePillBorder(
    shape: Shape,
    accentColors: List<Color>,
    isActive: Boolean,
    performanceMode: Boolean,
    activeWidth: Dp = 2.8.dp,
    idleWidth: Dp = 1.2.dp,
    isPaused: Boolean = false,
): Modifier = composed {
    val cs = MaterialTheme.colorScheme
    val liquidGlass = LocalLiquidGlassEnabled.current
    val effectiveWidth = when {
        isActive -> activeWidth
        isPaused -> (activeWidth.value * 0.72f).dp
        else -> idleWidth
    }
    if ((!isActive && !isPaused) || performanceMode) {
        val staticColor = when {
            isActive -> (accentColors.firstOrNull() ?: cs.primary).copy(
                alpha = if (liquidGlass) 0.90f else 1f
            )
            isPaused -> (accentColors.firstOrNull() ?: cs.secondary).copy(
                alpha = if (liquidGlass) 0.56f else 0.65f
            )
            liquidGlass -> cs.outlineVariant.copy(alpha = 0.45f)
            else -> cs.outlineVariant.copy(alpha = 0.28f)
        }
        return@composed this.border(
            width = effectiveWidth,
            color = staticColor,
            shape = shape,
        )
    }

    val c0 by animateColorAsState(
        targetValue = accentColors.getOrElse(0) { cs.primary }.let {
            if (isPaused) androidx.compose.ui.graphics.lerp(it, cs.surfaceVariant, 0.32f) else it
        },
        animationSpec = tween(460),
        label = "pillBorderC0",
    )
    val c1 by animateColorAsState(
        targetValue = accentColors.getOrElse(1) { cs.secondary }.let {
            if (isPaused) androidx.compose.ui.graphics.lerp(it, cs.surfaceVariant, 0.36f) else it
        },
        animationSpec = tween(460),
        label = "pillBorderC1",
    )
    val c2 by animateColorAsState(
        targetValue = accentColors.getOrElse(2) { cs.tertiary }.let {
            if (isPaused) androidx.compose.ui.graphics.lerp(it, cs.surfaceVariant, 0.36f) else it
        },
        animationSpec = tween(460),
        label = "pillBorderC2",
    )
    val c3 by animateColorAsState(
        targetValue = accentColors.getOrElse(3) {
            androidx.compose.ui.graphics.lerp(accentColors.getOrElse(0) { cs.primary }, cs.tertiary, 0.5f)
        }.let {
            if (isPaused) androidx.compose.ui.graphics.lerp(it, cs.surfaceVariant, 0.38f) else it
        },
        animationSpec = tween(460),
        label = "pillBorderC3",
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(true) }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            isResumed = true
            try {
                kotlinx.coroutines.awaitCancellation()
            } finally {
                isResumed = false
            }
        }
    }

    val spinDuration = if (isPaused) 10800 else 6100
    val angleState = if (isResumed) {
        val inf = rememberInfiniteTransition(label = "pillBorderSpin")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = spinDuration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pillBorderAngle",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val pulseState = if (isResumed) {
        val pulseInf = rememberInfiniteTransition(label = "pillBorderPulse")
        pulseInf.animateFloat(
            initialValue = if (isPaused) 0.18f else 0.34f,
            targetValue = if (isPaused) 0.42f else 0.78f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isPaused) 3400 else 2300, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pillBorderGlowAlpha",
        )
    } else {
        remember { mutableFloatStateOf(0.45f) }
    }

    // Incommensurate secondary harmonic so gradient stops never look like a rigid loop.
    val driftState = if (isResumed) {
        val driftInf = rememberInfiniteTransition(label = "pillBorderDrift")
        driftInf.animateFloat(
            initialValue = -0.18f,
            targetValue = 0.18f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3700, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pillBorderDriftVal",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val shaderMatrix = remember { Matrix() }

    this.drawWithCache {
        val strokePx = effectiveWidth.toPx()
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val outline = shape.createOutline(size, layoutDirection, this)
        val androidPath = Path().apply { addOutline(outline) }.asAndroidPath()
        val specular = androidx.compose.ui.graphics.lerp(
            c0,
            Color.White,
            when {
                isPaused -> 0.25f
                liquidGlass -> 0.65f
                else -> 0.48f
            },
        )
        val baseColors = intArrayOf(
            c0.toArgb(),
            c1.toArgb(),
            specular.toArgb(),
            c2.toArgb(),
            c3.toArgb(),
            c0.toArgb(),
        )
        val shader = SweepGradient(
            cx,
            cy,
            baseColors,
            floatArrayOf(0f, 0.20f, 0.42f, 0.64f, 0.84f, 1f),
        )
        val haloPaint = FrameworkPaint(FrameworkPaint.ANTI_ALIAS_FLAG).apply {
            style = FrameworkPaint.Style.STROKE
            strokeWidth = strokePx * (if (isPaused) 1.7f else 2.4f)
            this.shader = shader
        }
        val strokePaint = FrameworkPaint(FrameworkPaint.ANTI_ALIAS_FLAG).apply {
            style = FrameworkPaint.Style.STROKE
            strokeWidth = strokePx
            alpha = if (isPaused) 175 else 255
            this.shader = shader
        }
        onDrawWithContent {
            drawContent()
            val drift = driftState.value
            shaderMatrix.setRotate(angleState.value + drift * 28f, cx, cy)
            shaderMatrix.postScale(1f + drift * 0.22f, 1f - drift * 0.16f, cx, cy)
            shader.setLocalMatrix(shaderMatrix)
            haloPaint.alpha = (pulseState.value * (if (isPaused) 0.28f else 0.48f) * 255f).toInt().coerceIn(0, 255)
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawPath(androidPath, haloPaint)
                canvas.nativeCanvas.drawPath(androidPath, strokePaint)
            }
        }
    }
}
