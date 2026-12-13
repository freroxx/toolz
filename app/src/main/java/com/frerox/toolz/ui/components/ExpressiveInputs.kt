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
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.ToolzTheme

/**
 * Custom switch with expressive animations and physics.
 */
@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val performanceMode = LocalPerformanceMode.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current
    val isDark = isSystemInDarkTheme()
    val switchSurfaceArgb = if (isDark) 0xFF1C1B1F.toInt() else 0xFFFFFBFE.toInt()
    val effectiveBackdrop = if (liquidGlassEnabled && !performanceMode) {
        backdrop ?: com.kyant.backdrop.backdrops.rememberCanvasBackdrop {
            drawRect(Color(switchSurfaceArgb))
        }
    } else null

    if (liquidGlassEnabled && !performanceMode && effectiveBackdrop != null) {
        com.kyant.backdrop.catalog.components.LiquidToggle(
            selected = { checked },
            onSelect = onCheckedChange,
            backdrop = effectiveBackdrop,
            modifier = modifier
        )
        return
    }

    val haptic = rememberToolzHapticFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    
    val isPressed by interactionSource.collectIsPressedAsState()
    val isDragged by interactionSource.collectIsDraggedAsState()
    val isActivelyInteracting = isPressed || isDragged

    // Symmetrical offset calculation: inner width is 44.dp (52 - 8), thumb is 24.dp.
    // Travel distance = 44 - 24 = 20.dp.
    val targetOffset = if (checked) 20.dp else 0.dp
    
    val thumbOffset by animateDpAsState(
        targetValue = targetOffset,
        animationSpec = if (performanceMode) {
            tween(120)
        } else {
            spring(
                dampingRatio = 0.6f,
                stiffness = Spring.StiffnessMediumLow
            )
        },
        label = "ExpressiveSwitchThumbOffset"
    )

    // Dynamic width stretching when interacting (M3/iOS style physics)
    val thumbWidthMultiplier = if (isActivelyInteracting) 1.25f else 1.0f
    val thumbWidth by animateDpAsState(
        targetValue = 24.dp * thumbWidthMultiplier,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "ExpressiveSwitchThumbWidth"
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
            checked -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(durationMillis = 200),
        label = "ExpressiveSwitchContainerColor"
    )

    val thumbColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            checked -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 200),
        label = "ExpressiveSwitchThumbColor"
    )

    Surface(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            onCheckedChange(it)
        },
        enabled = enabled,
        modifier = modifier
            .size(52.dp, 32.dp),
        color = containerColor,
        shape = CircleShape,
        interactionSource = interactionSource,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(width = thumbWidth, height = 24.dp)
                    .background(thumbColor, CircleShape)
            )
        }
    }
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
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(),
    isPlaying: Boolean = false,
) {
    ExpressiveSlider(
        value = { value },
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        valueRange = valueRange,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        isPlaying = isPlaying,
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
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        thumbColor = MaterialTheme.colorScheme.primary,
    ),
    isPlaying: Boolean = false,
) {
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val performanceMode = LocalPerformanceMode.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current

    // Use theme-aware surface color for the canvas backdrop fallback
    val isDark = isSystemInDarkTheme()
    val surfaceArgb = if (isDark) 0xFF1C1B1F.toInt() else 0xFFFFFBFE.toInt()
    val effectiveBackdrop = if (liquidGlassEnabled && !performanceMode) {
        backdrop ?: com.kyant.backdrop.backdrops.rememberCanvasBackdrop {
            drawRect(Color(surfaceArgb))
        }
    } else null

    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    if (liquidGlassEnabled && !performanceMode && effectiveBackdrop != null) {
        // LiquidSlider needs 20dp horizontal padding so the 40dp-wide thumb doesn't clip at edges.
        // We also ensure a minimum height of 44dp so touch targets are always reachable.
        Box(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp),
            contentAlignment = Alignment.Center
        ) {
            com.kyant.backdrop.catalog.components.LiquidSlider(
                value = value,
                onValueChange = currentOnValueChange,
                onValueChangeFinished = currentOnValueChangeFinished,
                valueRange = valueRange,
                visibilityThreshold = (valueRange.endInclusive - valueRange.start) / 1000f,
                backdrop = effectiveBackdrop,
                // The glass path used to ignore `enabled`, leaving disabled
                // sliders draggable. Forward it (and keep the edge padding so
                // the scaled thumb never clips into the parent card).
                enabled = enabled,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        return
    }

    val haptic = rememberToolzHapticFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()

    LaunchedEffect(isDragged) {
        if (isDragged) haptic.tick()
    }

    val sliderState = remember(valueRange) {
        SliderState(
            value = value(),
            trackRange = valueRange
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
        interactionSource = interactionSource,
        thumb = { _ ->
            val isPressed by interactionSource.collectIsPressedAsState()
            val scale by animateFloatAsState(
                targetValue = if (isPressed) 1.4f else 1f,
                animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
                label = "slider_thumb_scale"
            )

            Surface(
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
                shape = CircleShape,
                color = colors.thumbColor,
                shadowElevation = 4.dp,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.9f))
            ) {}
        }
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

    val effectiveColors = if (liquidGlassEnabled) {
        TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent,
        )
    } else colors

    val fieldModifier = if (liquidGlassEnabled) {
        modifier.liquidGlassEffect(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        )
    } else modifier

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
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            var checked by remember { mutableStateOf(true) }
            ExpressiveSwitch(checked = checked, onCheckedChange = { checked = it })
            
            var sliderValue by remember { mutableFloatStateOf(0.5f) }
            ExpressiveSlider(value = sliderValue, onValueChange = { sliderValue = it })
            
            ExpressiveSearchField(
                query = "",
                onQueryChange = {},
                placeholder = { Text("Search...") }
            )
        }
    }
}
