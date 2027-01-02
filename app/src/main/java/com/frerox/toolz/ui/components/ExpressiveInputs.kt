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

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.frerox.toolz.ui.liquidglass.components.GlassSlider
import com.frerox.toolz.ui.liquidglass.components.GlassToggle
import com.frerox.toolz.ui.liquidglass.engine.materialGlassSurface
import com.frerox.toolz.ui.liquidglass.glassSurfaceTint
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.ToolzTheme

/**
 * Custom switch blending Material 3 Expressive state morphing with MaterialGlass:
 * - Single clean glass track (never nested glass-on-glass).
 * - Crisp solid high-contrast thumb with subtle shadow & check glyph when ON.
 * - Exact non-overflowing stretch geometry inside 56x32dp matching [GlassToggle].
 */
@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    floatingGlass: Boolean = false,
) = ExpressiveSwitchInternal(
    checked = checked,
    onCheckedChange = onCheckedChange,
    modifier = modifier,
    enabled = enabled,
    floatingGlass = floatingGlass,
)

@Composable
private fun ExpressiveSwitchInternal(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    floatingGlass: Boolean = false,
) {
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val performanceMode = LocalPerformanceMode.current
    val reducedMotion = rememberReducedMotionEnabled()
    val noMotion = performanceMode || reducedMotion
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current

    if (onCheckedChange != null && floatingGlass && liquidGlassEnabled && !noMotion && backdrop != null) {
        with(backdrop) {
            GlassToggle(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = modifier,
                enabled = enabled,
            )
        }
        return
    }

    val haptic = rememberToolzHapticFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isDragged by interactionSource.collectIsDraggedAsState()
    val isActivelyInteracting = (isPressed || isDragged) && enabled

    val scheme = MaterialTheme.colorScheme
    val trackWidth = 56.dp
    val trackHeight = 32.dp
    val horizontalPadding = 4.dp
    val innerWidth = trackWidth - horizontalPadding * 2 // 48.dp

    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (noMotion) snap() else spring(
            dampingRatio = 0.74f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "ExpressiveSwitchProgress",
    )
    val clampedProgress = progress.coerceIn(0f, 1f)

    val thumbHeight by animateDpAsState(
        targetValue = when {
            isActivelyInteracting -> 24.dp
            checked -> 24.dp
            else -> 18.dp
        },
        animationSpec = if (noMotion) snap() else spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "ExpressiveSwitchThumbHeight",
    )
    val thumbWidth by animateDpAsState(
        targetValue = when {
            isActivelyInteracting -> 28.dp
            checked -> 24.dp
            else -> 18.dp
        },
        animationSpec = if (noMotion) snap() else spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "ExpressiveSwitchThumbWidth",
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled -> scheme.surfaceContainerHighest.copy(alpha = 0.45f)
            checked -> scheme.primary
            else -> scheme.surfaceContainerHighest
        },
        animationSpec = if (noMotion) snap() else tween(durationMillis = 180),
        label = "ExpressiveSwitchContainerColor",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> scheme.outline.copy(alpha = 0.22f)
            checked -> Color.Transparent
            else -> scheme.outline.copy(alpha = 0.45f)
        },
        animationSpec = if (noMotion) snap() else tween(durationMillis = 180),
        label = "ExpressiveSwitchBorderColor",
    )
    val thumbColor by animateColorAsState(
        targetValue = when {
            !enabled -> scheme.onSurface.copy(alpha = 0.38f)
            checked -> scheme.onPrimary
            else -> scheme.outline
        },
        animationSpec = if (noMotion) snap() else tween(durationMillis = 180),
        label = "ExpressiveSwitchThumbColor",
    )
    val checkAlpha by animateFloatAsState(
        targetValue = if (checked && !isActivelyInteracting) 1f else 0f,
        animationSpec = if (noMotion) snap() else tween(durationMillis = 140),
        label = "ExpressiveSwitchCheckAlpha",
    )

    val useInlineGlass = liquidGlassEnabled && !performanceMode && !LocalInsideGlassSurface.current
    val trackTint = if (checked) {
        containerColor.copy(alpha = if (enabled) 0.92f else 0.45f)
    } else {
        containerColor.copy(alpha = if (enabled) 0.78f else 0.42f)
    }
    val trackBorder = if (!checked || !enabled) BorderStroke(1.dp, borderColor) else null

    val uncheckedStart = if (isActivelyInteracting) 0.dp else 3.dp
    val maxOffset = (innerWidth - thumbWidth).coerceAtLeast(0.dp)
    val thumbOffset = lerp(uncheckedStart, maxOffset, clampedProgress).coerceIn(0.dp, maxOffset)

    val trackModifier = modifier
        .size(trackWidth, trackHeight)
        .then(
            if (useInlineGlass) {
                Modifier.materialGlassSurface(
                    shape = CircleShape,
                    tint = trackTint,
                    rimStrength = if (checked) 0.32f else 0.24f,
                    bevelScale = 0.64f,
                    fallbackBackingColor = scheme.surface,
                    fastMode = true,
                )
            } else Modifier,
        )

    val thumbBox: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPadding),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(width = thumbWidth, height = thumbHeight)
                    .shadow(
                        elevation = if (enabled) 2.dp else 0.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.16f),
                        spotColor = Color.Black.copy(alpha = 0.18f),
                    )
                    .background(thumbColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (checkAlpha > 0.01f) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (enabled) scheme.primary else scheme.onSurface.copy(alpha = 0.38f),
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer { alpha = checkAlpha },
                    )
                }
            }
        }
    }

    if (onCheckedChange != null) {
        Surface(
            checked = checked,
            onCheckedChange = {
                haptic.tick()
                onCheckedChange(it)
            },
            enabled = enabled,
            modifier = trackModifier,
            color = if (useInlineGlass) Color.Transparent else containerColor,
            border = trackBorder,
            shape = CircleShape,
            interactionSource = interactionSource,
            content = thumbBox,
        )
    } else {
        Surface(
            modifier = trackModifier,
            color = if (useInlineGlass) Color.Transparent else containerColor,
            border = trackBorder,
            shape = CircleShape,
            content = thumbBox,
        )
    }
}

/**
 * Display-only overload for rows that own their own `toggleable` hit target.
 */
@Composable
fun ExpressiveSwitchDisplay(
    checked: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    ExpressiveSwitchInternal(
        checked = checked,
        onCheckedChange = null,
        modifier = modifier,
        enabled = enabled,
        floatingGlass = false,
    )
}

/**
 * Expressive slider with physics-based thumb and active track.
 */
@Composable
fun ExpressiveSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(),
    isPlaying: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
) {
    ExpressiveSlider(
        value = { value },
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        isPlaying = isPlaying,
        interactionSource = interactionSource,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        thumbColor = MaterialTheme.colorScheme.primary,
    ),
    isPlaying: Boolean = false,
    floatingGlass: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
) {
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val performanceMode = LocalPerformanceMode.current
    val reducedMotion = rememberReducedMotionEnabled()
    val noMotion = performanceMode || reducedMotion
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current

    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    if (floatingGlass && liquidGlassEnabled && !noMotion && backdrop != null) {
        with(backdrop) {
            GlassSlider(
                value = value,
                onValueChange = currentOnValueChange,
                onValueChangeFinished = currentOnValueChangeFinished,
                valueRange = valueRange,
                enabled = enabled,
                modifier = modifier.padding(horizontal = 4.dp),
            )
        }
        return
    }

    val haptic = rememberToolzHapticFeedback()
    val resolvedInteractionSource = interactionSource ?: remember { MutableInteractionSource() }
    val isDragged by resolvedInteractionSource.collectIsDraggedAsState()

    LaunchedEffect(isDragged) {
        if (isDragged) haptic.tick()
    }

    val sliderState = remember(valueRange, steps) {
        SliderState(
            value = value(),
            steps = steps,
            trackRange = valueRange,
        )
    }
    sliderState.value = value()

    Slider(
        state = sliderState,
        onValueChange = currentOnValueChange,
        onValueChangeFinished = {
            haptic.click()
            currentOnValueChangeFinished?.invoke()
        },
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        interactionSource = resolvedInteractionSource,
        thumb = { _ ->
            val isPressed by resolvedInteractionSource.collectIsPressedAsState()
            val interacting = isPressed || isDragged
            val scale by animateFloatAsState(
                targetValue = if (interacting && !noMotion) 1.18f else 1f,
                animationSpec = if (noMotion) snap() else spring(
                    dampingRatio = 0.65f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "slider_thumb_scale",
            )
            val thumbAlpha by animateFloatAsState(
                targetValue = if (interacting) 0.28f else 0.86f,
                animationSpec = if (noMotion) snap() else tween(durationMillis = 120),
                label = "slider_thumb_alpha",
            )

            val useInlineGlass = liquidGlassEnabled && !performanceMode && !LocalInsideGlassSurface.current
            val isDark = com.frerox.toolz.ui.theme.LocalIsDarkTheme.current
            val restThumbBase = lerp(Color.White, colors.thumbColor, 0.22f)
            Box(
                modifier = Modifier
                    .size(
                        width = if (useInlineGlass) 32.dp else 24.dp,
                        height = if (useInlineGlass) 22.dp else 24.dp,
                    )
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .then(
                        if (useInlineGlass) {
                            Modifier
                                .materialGlassSurface(
                                    shape = CircleShape,
                                    tint = restThumbBase.copy(alpha = if (interacting) 0.50f else 0.92f),
                                    rimStrength = if (interacting) 0.44f else if (isDark) 0.28f else 0.36f,
                                    bevelScale = 0.65f,
                                    fallbackBackingColor = restThumbBase,
                                    fastMode = true,
                                )
                                .border(
                                    width = 0.5.dp,
                                    color = colors.thumbColor.copy(alpha = if (interacting) 0.35f else 0.22f),
                                    shape = CircleShape,
                                )
                        } else {
                            Modifier
                                .shadow(if (performanceMode) 0.dp else 3.dp, CircleShape)
                                .background(colors.thumbColor, CircleShape)
                                .border(
                                    BorderStroke(2.dp, MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.95f)),
                                    CircleShape,
                                )
                        }
                    ),
            )
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    colors: TextFieldColors = TextFieldDefaults.colors(),
    onSearch: (String) -> Unit = {},
    interactionSource: MutableInteractionSource? = null,
) {
    val defaultSource = remember { MutableInteractionSource() }
    var expanded by remember { mutableStateOf(false) }
    val currentOnSearch by rememberUpdatedState(onSearch)
    val haptic = rememberToolzHapticFeedback()
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current

    val performanceMode = LocalPerformanceMode.current
    val useInlineGlass = liquidGlassEnabled && !performanceMode && !LocalInsideGlassSurface.current
    val isFocused by (interactionSource ?: defaultSource).collectIsFocusedAsState()
    val noMotion = performanceMode || rememberReducedMotionEnabled()
    val effectiveColors = if (useInlineGlass) {
        TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        )
    } else {
        TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        )
    }
    val fieldModifier = if (useInlineGlass) {
        modifier.materialGlassSurface(
            shape = RoundedCornerShape(28.dp),
            tint = glassSurfaceTint(MaterialTheme.colorScheme.surfaceContainerHigh, minAlpha = 0.54f, maxAlpha = 0.80f, multiplier = 1.75f),
            rimStrength = if (isFocused) 0.40f else 0.26f,
            bevelScale = 0.70f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
            fastMode = true,
        )
    } else {
        modifier.border(
            border = ToolzSurfaceTokens.performanceCardBorder(emphasized = isFocused, color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(28.dp),
        )
    }

    SearchBarDefaults.InputField(
        query = query,
        onQueryChange = onQueryChange,
        onSearch = {
            expanded = false
            haptic.click()
            currentOnSearch(it)
        },
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = fieldModifier,
        enabled = enabled,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        colors = effectiveColors,
        interactionSource = interactionSource ?: defaultSource,
    )
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExpressiveInputsPreview() {
    ToolzTheme(dynamicColor = false) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            var checked by remember { mutableStateOf(true) }
            ExpressiveSwitch(checked = checked, onCheckedChange = { checked = it })
            ExpressiveSwitch(checked = !checked, onCheckedChange = { checked = !it })

            var sliderValue by remember { mutableFloatStateOf(0.5f) }
            ExpressiveSlider(value = sliderValue, onValueChange = { sliderValue = it })

            ExpressiveSearchField(
                query = "",
                onQueryChange = {},
                placeholder = { Text("Search...") },
            )
        }
    }
}
