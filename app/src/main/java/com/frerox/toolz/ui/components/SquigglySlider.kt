package com.frerox.toolz.ui.components

import android.content.res.Configuration
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.ToolzTheme
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun SquigglySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: () -> Unit = {},
    valueRange: ClosedFloatingPointRange<Float>,
    isPlaying: Boolean = true,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh
) {
    SquigglySlider(
        value = { value },
        onValueChange = onValueChange,
        modifier = modifier,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        isPlaying = isPlaying,
        activeColor = activeColor,
        inactiveColor = inactiveColor,
    )
}

@Composable
fun SquigglySlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: () -> Unit = {},
    valueRange: ClosedFloatingPointRange<Float>,
    isPlaying: Boolean = true,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    val haptic = rememberToolzHapticFeedback()
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    val livePlaying by rememberUpdatedState(isPlaying)
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val performanceMode = LocalPerformanceMode.current
    val livePerf by rememberUpdatedState(performanceMode)

    LaunchedEffect(isDragged) {
        if (isDragged) haptic.tick()
    }

    // Continuous phase accumulator: pauses/resumes smoothly without snapping back to 0.
    val phaseState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var lastNanos = withFrameNanos { it }
        while (isActive) {
            val now = withFrameNanos { it }
            val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = now
            if (!livePerf && livePlaying) {
                phaseState.floatValue = (phaseState.floatValue + dt * 4.4f) % (2f * PI.toFloat())
            }
        }
    }

    // Expressive amplitude smoothly relaxes to a flat line when paused.
    val waveAmplitude by animateFloatAsState(
        targetValue = when {
            performanceMode -> 0f
            isDragged -> 6.5f
            isPlaying -> 4.8f
            else -> 0f
        },
        animationSpec = if (isDragged) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
        } else {
            tween(durationMillis = 320)
        },
        label = "squigglyAmp"
    )

    // Expressive vertical capsule thumb morphs taller/slimmer when dragging.
    val thumbHeightDp by animateFloatAsState(
        targetValue = if (isDragged) 26f else 20f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "thumbH"
    )
    val thumbWidthDp by animateFloatAsState(
        targetValue = if (isDragged) 5f else 6f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "thumbW"
    )

    val wavePath = remember { Path() }

    Box(
        modifier = modifier.height(52.dp).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .drawBehind {
                    val hPad = 14.dp.toPx()
                    val trackW = (size.width - hPad * 2f).coerceAtLeast(1f)
                    val centerY = size.height / 2f
                    val range = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-6f)
                    val progress = ((value() - valueRange.start) / range).coerceIn(0f, 1f)
                    val thumbX = hPad + trackW * progress
                    val strokeW = 3.8.dp.toPx()
                    val thumbGap = 8.dp.toPx()

                    // 1. Inactive track with clean breathing gap after thumb
                    val inactiveStart = (thumbX + thumbGap).coerceAtMost(size.width - hPad)
                    if (inactiveStart < size.width - hPad) {
                        drawLine(
                            color = inactiveColor.copy(alpha = if (liquidGlassEnabled) 0.38f else 0.28f),
                            start = Offset(inactiveStart, centerY),
                            end = Offset(size.width - hPad, centerY),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                    }

                    // 2. Active track (smooth squiggly wave with breathing gap before thumb)
                    val activeEnd = (thumbX - thumbGap).coerceAtLeast(hPad)
                    val activeW = activeEnd - hPad
                    val ampPx = waveAmplitude.dp.toPx()

                    if (activeW > 1f) {
                        if (ampPx < 0.25f) {
                            if (liquidGlassEnabled && !performanceMode) {
                                drawLine(
                                    color = activeColor.copy(alpha = 0.24f),
                                    start = Offset(hPad, centerY),
                                    end = Offset(activeEnd, centerY),
                                    strokeWidth = strokeW * 2.1f,
                                    cap = StrokeCap.Round
                                )
                            }
                            drawLine(
                                color = activeColor,
                                start = Offset(hPad, centerY),
                                end = Offset(activeEnd, centerY),
                                strokeWidth = strokeW,
                                cap = StrokeCap.Round
                            )
                        } else {
                            val wavelength = 34.dp.toPx()
                            val taper = 20.dp.toPx()
                            val phase = phaseState.floatValue
                            val step = 3.dp.toPx()

                            wavePath.reset()
                            wavePath.moveTo(hPad, centerY)
                            var x = step
                            val twoPiOverWave = (2.0 * PI / wavelength).toFloat()
                            while (x < activeW) {
                                val startT = (x / taper).coerceIn(0f, 1f)
                                val endT = ((activeW - x) / taper).coerceIn(0f, 1f)
                                val envelope = startT * endT
                                val y = centerY + (ampPx * envelope) * sin(x * twoPiOverWave - phase)
                                wavePath.lineTo(hPad + x, y)
                                x += step
                            }
                            wavePath.lineTo(activeEnd, centerY)

                            if (liquidGlassEnabled && !performanceMode) {
                                drawPath(
                                    path = wavePath,
                                    color = activeColor.copy(alpha = 0.24f),
                                    style = Stroke(
                                        width = strokeW * 2.2f,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                            drawPath(
                                path = wavePath,
                                color = activeColor,
                                style = Stroke(
                                    width = strokeW,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }

                    // 3. M3 Expressive vertical capsule thumb
                    val tw = thumbWidthDp.dp.toPx()
                    val th = thumbHeightDp.dp.toPx()
                    val topLeft = Offset(thumbX - tw / 2f, centerY - th / 2f)
                    if (liquidGlassEnabled && !performanceMode) {
                        drawRoundRect(
                            color = activeColor.copy(alpha = 0.25f),
                            topLeft = Offset(topLeft.x - 2.dp.toPx(), topLeft.y - 2.dp.toPx()),
                            size = Size(tw + 4.dp.toPx(), th + 4.dp.toPx()),
                            cornerRadius = CornerRadius(tw, tw)
                        )
                    }
                    drawRoundRect(
                        color = activeColor,
                        topLeft = topLeft,
                        size = Size(tw, th),
                        cornerRadius = CornerRadius(tw / 2f, tw / 2f)
                    )
                }
        )

        Slider(
            value = value(),
            onValueChange = currentOnValueChange,
            onValueChangeFinished = {
                haptic.click()
                currentOnValueChangeFinished()
            },
            enabled = enabled,
            valueRange = valueRange,
            interactionSource = interactionSource,
            colors = SliderDefaults.colors(
                thumbColor = Color.Transparent,
                activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent,
                disabledThumbColor = Color.Transparent,
                disabledActiveTrackColor = Color.Transparent,
                disabledInactiveTrackColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SquigglySliderPreview() {
    var value by remember { mutableFloatStateOf(0.45f) }
    ToolzTheme {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            SquigglySlider(
                value = value,
                onValueChange = { value = it },
                valueRange = 0f..1f,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
