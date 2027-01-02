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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ChipColors
import androidx.compose.material3.ChipElevation
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonColors
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SelectableChipElevation
import androidx.compose.material3.SheetState
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.engine.materialGlassSurface
import com.frerox.toolz.ui.liquidglass.glassSurfaceTint
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode

@Composable
private fun isGlassActive(): Boolean =
    LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !LocalLiquidGlassConfig.current.performanceMode &&
        !LocalInsideGlassSurface.current

@Composable
private fun isRawGlassEnabled(): Boolean =
    LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !LocalLiquidGlassConfig.current.performanceMode

@Composable
private fun isNoMotion(): Boolean =
    LocalPerformanceMode.current || rememberReducedMotionEnabled()

// ─────────────────────────────────────────────────────────────────────────────
// ExpressiveSurface — drop-in glass-compatible animated Surface
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ExpressiveSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    border: BorderStroke? = null,
    compactGlass: Boolean = false,
    content: @Composable () -> Unit,
) {
    val glassActive = isGlassActive()
    val noMotion = isNoMotion()
    val shouldGlass = glassActive && color != Color.Transparent && color.alpha > 0.08f
    val animatedColor by animateColorAsState(
        targetValue = color,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "expressiveSurfaceColor",
    )
    val animatedContent by animateColorAsState(
        targetValue = contentColor,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "expressiveSurfaceContent",
    )

    if (shouldGlass) {
        val tint = if (animatedColor.alpha < 0.85f) {
            animatedColor
        } else {
            glassSurfaceTint(
                containerColor = animatedColor,
                minAlpha = if (compactGlass) 0.24f else 0.28f,
                maxAlpha = 0.56f,
                multiplier = if (compactGlass) 1.0f else 1.15f,
            )
        }
        Surface(
            modifier = modifier
                .materialGlassSurface(
                    shape = shape,
                    tint = tint,
                    rimStrength = if (compactGlass) 0.78f else 0.88f,
                    bevelScale = if (compactGlass) 0.85f else 1.0f,
                    fallbackBackingColor = MaterialTheme.colorScheme.surface,
                    fastMode = true,
                ),
            shape = shape,
            color = Color.Transparent,
            contentColor = animatedContent,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = border,
            content = {
                CompositionLocalProvider(LocalInsideGlassSurface provides true) {
                    content()
                }
            },
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = animatedColor,
            contentColor = animatedContent,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = border,
            content = content,
        )
    }
}

@Composable
fun ExpressiveSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RectangleShape,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    border: BorderStroke? = null,
    interactionSource: MutableInteractionSource? = null,
    compactGlass: Boolean = false,
    content: @Composable () -> Unit,
) {
    val glassActive = isGlassActive()
    val noMotion = isNoMotion()
    val haptic = rememberToolzHapticFeedback()
    val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by resolvedInteraction.collectIsPressedAsState()
    val currentOnClick by rememberUpdatedState(onClick)
    val shouldGlass = glassActive && color != Color.Transparent && color.alpha > 0.08f
    val animatedColor by animateColorAsState(
        targetValue = color,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "expressiveClickSurfaceColor",
    )
    val animatedContent by animateColorAsState(
        targetValue = contentColor,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "expressiveClickSurfaceContent",
    )
    val baseRim = if (compactGlass) 0.30f else 0.40f
    val rim by animateFloatAsState(
        targetValue = if (isPressed && enabled && !noMotion) (baseRim + 0.16f).coerceAtMost(0.66f) else baseRim,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMedium),
        label = "expressiveClickSurfaceRim",
    )

    val glassMod = if (shouldGlass) {
        val tint = if (animatedColor.alpha < 0.85f) {
            animatedColor
        } else {
            glassSurfaceTint(
                containerColor = animatedColor,
                minAlpha = if (compactGlass) 0.24f else 0.28f,
                maxAlpha = 0.56f,
                multiplier = if (compactGlass) 1.0f else 1.15f,
            )
        }
        Modifier.materialGlassSurface(
            shape = shape,
            tint = tint,
            rimStrength = if (compactGlass) 0.78f else 0.88f,
            bevelScale = if (compactGlass) 0.85f else 1.0f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
            fastMode = true,
        )
    } else Modifier

    Surface(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier
            .expressivePressScale(resolvedInteraction, enabled, scaleDown = 0.97f)
            .then(glassMod),
        enabled = enabled,
        shape = shape,
        color = if (shouldGlass) Color.Transparent else animatedColor,
        contentColor = animatedContent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = border,
        interactionSource = resolvedInteraction,
        content = if (shouldGlass) {
            { CompositionLocalProvider(LocalInsideGlassSurface provides true) { content() } }
        } else content,
    )
}

@Composable
fun ExpressiveSurface(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RectangleShape,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    border: BorderStroke? = null,
    interactionSource: MutableInteractionSource? = null,
    compactGlass: Boolean = false,
    content: @Composable () -> Unit,
) {
    val glassActive = isGlassActive()
    val noMotion = isNoMotion()
    val haptic = rememberToolzHapticFeedback()
    val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by resolvedInteraction.collectIsPressedAsState()
    val currentOnClick by rememberUpdatedState(onClick)
    val shouldGlass = glassActive && color != Color.Transparent && color.alpha > 0.08f
    val animatedColor by animateColorAsState(
        targetValue = color,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "expressiveSelSurfaceColor",
    )
    val animatedContent by animateColorAsState(
        targetValue = contentColor,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "expressiveSelSurfaceContent",
    )
    val baseRim = if (selected) 0.48f else if (compactGlass) 0.28f else 0.36f
    val rim by animateFloatAsState(
        targetValue = if (isPressed && enabled && !noMotion) (baseRim + 0.14f).coerceAtMost(0.68f) else baseRim,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMedium),
        label = "expressiveSelSurfaceRim",
    )

    val glassMod = if (shouldGlass) {
        val tint = if (animatedColor.alpha < 0.85f) {
            animatedColor
        } else {
            glassSurfaceTint(
                containerColor = animatedColor,
                minAlpha = if (selected) 0.40f else 0.24f,
                maxAlpha = 0.70f,
                multiplier = if (selected) 1.55f else 1.05f,
            )
        }
        Modifier.materialGlassSurface(
            shape = shape,
            tint = tint,
            rimStrength = if (selected) 0.96f else 0.82f,
            bevelScale = if (compactGlass) 0.85f else 1.0f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
            fastMode = true,
        )
    } else Modifier

    Surface(
        selected = selected,
        onClick = {
            haptic.tick()
            currentOnClick()
        },
        modifier = modifier
            .expressivePressScale(resolvedInteraction, enabled, scaleDown = 0.97f)
            .then(glassMod),
        enabled = enabled,
        shape = shape,
        color = if (shouldGlass) Color.Transparent else animatedColor,
        contentColor = animatedContent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = border,
        interactionSource = resolvedInteraction,
        content = if (shouldGlass) {
            { CompositionLocalProvider(LocalInsideGlassSurface provides true) { content() } }
        } else content,
    )
}

@Composable
fun ExpressiveSurface(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RectangleShape,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    border: BorderStroke? = null,
    interactionSource: MutableInteractionSource? = null,
    compactGlass: Boolean = false,
    content: @Composable () -> Unit,
) {
    val glassActive = isGlassActive()
    val noMotion = isNoMotion()
    val haptic = rememberToolzHapticFeedback()
    val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
    val shouldGlass = glassActive && color != Color.Transparent && color.alpha > 0.08f
    val animatedColor by animateColorAsState(
        targetValue = color,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "expressiveCheckedSurfaceColor",
    )
    val animatedContent by animateColorAsState(
        targetValue = contentColor,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "expressiveCheckedSurfaceContent",
    )
    val glassMod = if (shouldGlass) {
        val tint = if (animatedColor.alpha < 0.85f) {
            animatedColor
        } else {
            glassSurfaceTint(animatedColor, minAlpha = if (checked) 0.40f else 0.24f, maxAlpha = 0.70f, multiplier = if (checked) 1.55f else 1.05f)
        }
        Modifier.materialGlassSurface(
            shape = shape,
            tint = tint,
            rimStrength = if (checked) 0.96f else 0.82f,
            bevelScale = if (compactGlass) 0.85f else 1.0f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
            fastMode = true,
        )
    } else Modifier

    Surface(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            onCheckedChange(it)
        },
        modifier = modifier
            .expressivePressScale(resolvedInteraction, enabled, scaleDown = 0.97f)
            .then(glassMod),
        enabled = enabled,
        shape = shape,
        color = if (shouldGlass) Color.Transparent else animatedColor,
        contentColor = animatedContent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = border,
        interactionSource = resolvedInteraction,
        content = if (shouldGlass) {
            { CompositionLocalProvider(LocalInsideGlassSurface provides true) { content() } }
        } else content,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// ExpressiveIconButton — crisp spring press + haptic feedback
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ExpressiveIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    shape: Shape = CircleShape,
    content: @Composable () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by resolvedInteraction.collectIsPressedAsState()
    val noMotion = isNoMotion()
    val glassActive = isGlassActive()
    val pressAlpha by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.14f else 0f,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMedium),
        label = "expressiveIconPressAlpha",
    )

    IconButton(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier
            .expressivePressScale(resolvedInteraction, enabled)
            .then(
                if (pressAlpha > 0.01f && glassActive) {
                    Modifier.materialGlassSurface(
                        shape = shape,
                        tint = colors.contentColor.copy(alpha = pressAlpha),
                        rimStrength = 0.88f,
                        bevelScale = 1.0f,
                        fallbackBackingColor = MaterialTheme.colorScheme.surface,
                        fastMode = true,
                    )
                } else Modifier,
            ),
        enabled = enabled,
        colors = colors,
        interactionSource = resolvedInteraction,
        content = content,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// ExpressiveOutlinedTextField / ExpressiveTextField — glass input with animated focus rim
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ExpressiveOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    prefix: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    interactionSource: MutableInteractionSource? = null,
    shape: Shape = RoundedCornerShape(18.dp),
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
) {
    val glassActive = isGlassActive()
    val noMotion = isNoMotion()
    val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
    val isFocused by resolvedInteraction.collectIsFocusedAsState()
    val focusRim by animateFloatAsState(
        targetValue = if (isFocused) 0.56f else 0.30f,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "outlinedFieldFocusRim",
    )
    val effectiveColors = if (glassActive) {
        colors.copy(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.56f),
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.36f),
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.20f),
            errorContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.16f),
            unfocusedIndicatorColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        )
    } else colors

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        interactionSource = resolvedInteraction,
        shape = shape,
        colors = effectiveColors,
    )
}

@Composable
fun ExpressiveTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    prefix: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    interactionSource: MutableInteractionSource? = null,
    shape: Shape = RoundedCornerShape(18.dp),
    colors: TextFieldColors = TextFieldDefaults.colors(
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
    ),
) {
    val glassActive = isGlassActive()
    val noMotion = isNoMotion()
    val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
    val isFocused by resolvedInteraction.collectIsFocusedAsState()
    val focusRim by animateFloatAsState(
        targetValue = if (isFocused) 0.56f else 0.32f,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "textFieldFocusRim",
    )
    val effectiveColors = if (glassActive) {
        colors.copy(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f),
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.42f),
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.22f),
            errorContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.18f),
        )
    } else colors

    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        interactionSource = resolvedInteraction,
        shape = shape,
        colors = effectiveColors,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// ExpressiveModalBottomSheet — translucent glass sheet with smooth handle
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    shape: Shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = contentColorFor(containerColor),
    tonalElevation: Dp = 0.dp,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    dragHandle: @Composable (() -> Unit)? = {
        Box(
            modifier = Modifier
                .padding(vertical = 12.dp)
                .width(40.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f)),
        )
    },
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    properties: ModalBottomSheetProperties = ModalBottomSheetDefaults.properties,
    blurBehind: Boolean = isRawGlassEnabled() && containerColor != Color.Transparent,
    content: @Composable ColumnScope.() -> Unit,
) {
    val effectiveBg = when {
        containerColor == Color.Transparent -> Color.Transparent
        containerColor.alpha < 1f -> containerColor.copy(alpha = 1f)
        else -> containerColor
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        sheetMaxWidth = sheetMaxWidth,
        shape = shape,
        containerColor = effectiveBg,
        contentColor = contentColor,
        tonalElevation = 0.dp,
        scrimColor = scrimColor,
        dragHandle = dragHandle,
        contentWindowInsets = contentWindowInsets,
        properties = properties,
        content = {
            if (blurBehind) {
                ApplyWindowBlurBehind()
            }
            content()
        },
    )
}

@Composable
internal fun ApplyWindowBlurBehind(radiusDp: Float = 18f) {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            var parent: android.view.ViewParent? = view.parent
            while (parent != null) {
                val window = (parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
                if (window != null) {
                    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.attributes = window.attributes.apply {
                        blurBehindRadius = (radiusDp * view.resources.displayMetrics.density).toInt()
                    }
                    break
                }
                parent = parent.parent
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ExpressiveDropdownMenu — rounded glass menu container
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ExpressiveDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 4.dp),
    scrollState: ScrollState = rememberScrollState(),
    properties: PopupProperties = PopupProperties(focusable = true),
    shape: Shape = RoundedCornerShape(20.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    tonalElevation: Dp = MenuDefaults.TonalElevation,
    shadowElevation: Dp = MenuDefaults.ShadowElevation,
    border: BorderStroke? = if (isGlassActive()) {
        BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    } else null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glassActive = isRawGlassEnabled()
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = offset,
        scrollState = scrollState,
        properties = properties,
        shape = shape,
        containerColor = if (containerColor == Color.Transparent) Color.Transparent else containerColor.copy(alpha = 1f),
        tonalElevation = 0.dp,
        shadowElevation = if (glassActive) shadowElevation else 2.dp,
        border = border ?: ToolzSurfaceTokens.performanceCardBorder(),
        content = content,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// ExpressiveDivider — subtle glass-aware hairline
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ExpressiveDivider(
    modifier: Modifier = Modifier,
    thickness: Dp = DividerDefaults.Thickness,
    color: Color = MaterialTheme.colorScheme.outlineVariant.copy(
        alpha = if (isRawGlassEnabled()) 0.36f else 0.48f,
    ),
) {
    HorizontalDivider(
        modifier = modifier,
        thickness = thickness,
        color = color,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// ExpressiveListItem — glass-compatible transparent list item
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ExpressiveListItem(
    headlineContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    overlineContent: @Composable (() -> Unit)? = null,
    supportingContent: @Composable (() -> Unit)? = null,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    colors: ListItemColors = ListItemDefaults.colors(containerColor = Color.Transparent),
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
) {
    ListItem(
        headlineContent = headlineContent,
        modifier = modifier,
        overlineContent = overlineContent,
        supportingContent = supportingContent,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        colors = colors,
        tonalElevation = tonalElevation,
        shadowElevation = shadowElevation,
    )
}

@Composable
fun ExpressiveListItem(
    modifier: Modifier = Modifier,
    overlineContent: @Composable (() -> Unit)? = null,
    supportingContent: @Composable (() -> Unit)? = null,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    colors: ListItemColors = ListItemDefaults.colors(containerColor = Color.Transparent),
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    ListItem(
        headlineContent = content,
        modifier = modifier,
        overlineContent = overlineContent,
        supportingContent = supportingContent,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        colors = colors,
        tonalElevation = tonalElevation,
        shadowElevation = shadowElevation,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// ExpressiveCheckbox / ExpressiveRadioButton — spring scale bounce + haptics
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ExpressiveCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: CheckboxColors = CheckboxDefaults.colors(),
    interactionSource: MutableInteractionSource? = null,
) {
    val haptic = rememberToolzHapticFeedback()
    val noMotion = isNoMotion()
    val scale by animateFloatAsState(
        targetValue = if (checked) 1.04f else 1f,
        animationSpec = if (noMotion) snap() else spring(
            dampingRatio = 0.45f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "expressiveCheckboxScale",
    )
    Checkbox(
        checked = checked,
        onCheckedChange = onCheckedChange?.let { cb ->
            { next ->
                haptic.tick()
                cb(next)
            }
        },
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        enabled = enabled,
        colors = colors,
        interactionSource = interactionSource,
    )
}

@Composable
fun ExpressiveRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: RadioButtonColors = RadioButtonDefaults.colors(),
    interactionSource: MutableInteractionSource? = null,
) {
    val haptic = rememberToolzHapticFeedback()
    val noMotion = isNoMotion()
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 1f,
        animationSpec = if (noMotion) snap() else spring(
            dampingRatio = 0.45f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "expressiveRadioScale",
    )
    RadioButton(
        selected = selected,
        onClick = onClick?.let { cb ->
            {
                haptic.tick()
                cb()
            }
        },
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        enabled = enabled,
        colors = colors,
        interactionSource = interactionSource,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Expressive Assist / Input / Suggestion Chips — inline glass + spring morph
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ExpressiveAssistChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    shape: Shape = CircleShape,
    colors: ChipColors = AssistChipDefaults.assistChipColors(),
    elevation: ChipElevation? = AssistChipDefaults.assistChipElevation(),
    border: BorderStroke? = AssistChipDefaults.assistChipBorder(enabled),
    interactionSource: MutableInteractionSource? = null,
) {
    val haptic = rememberToolzHapticFeedback()
    val glassActive = isGlassActive()
    val isDark = LocalIsDarkTheme.current
    val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
    val effectiveColors = if (glassActive) {
        colors.copy(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors

    AssistChip(
        onClick = { haptic.click(); onClick() },
        label = label,
        modifier = modifier
            .expressivePressScale(resolvedInteraction, enabled, scaleDown = 0.96f)
            .then(
                if (glassActive) {
                    Modifier.materialGlassSurface(
                        shape = shape,
                        tint = glassSurfaceTint(MaterialTheme.colorScheme.surfaceContainerHigh, 0.24f, 0.52f, 1.05f),
                        rimStrength = 0.82f,
                        bevelScale = 1.0f,
                        fallbackBackingColor = MaterialTheme.colorScheme.surface,
                        fastMode = true,
                    )
                } else Modifier,
            ),
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = shape,
        colors = effectiveColors,
        elevation = null,
        border = if (glassActive) null else (border ?: ToolzSurfaceTokens.performanceCardBorder()),
        interactionSource = resolvedInteraction,
    )
}

@Composable
fun ExpressiveInputChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    avatar: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    shape: Shape = CircleShape,
    colors: SelectableChipColors = InputChipDefaults.inputChipColors(),
    elevation: SelectableChipElevation? = InputChipDefaults.inputChipElevation(),
    border: BorderStroke? = InputChipDefaults.inputChipBorder(enabled, selected),
    interactionSource: MutableInteractionSource? = null,
) {
    val haptic = rememberToolzHapticFeedback()
    val noMotion = isNoMotion()
    val glassActive = isGlassActive()
    val isDark = LocalIsDarkTheme.current
    val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
    val tint by animateColorAsState(
        targetValue = if (selected) {
            glassSurfaceTint(MaterialTheme.colorScheme.secondaryContainer, 0.40f, 0.70f, 1.55f)
        } else {
            glassSurfaceTint(MaterialTheme.colorScheme.surfaceContainerHigh, 0.24f, 0.52f, 1.05f)
        },
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "inputChipTint",
    )
    val effectiveColors = if (glassActive) {
        colors.copy(
            containerColor = Color.Transparent,
            selectedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
        )
    } else colors

    InputChip(
        selected = selected,
        onClick = { haptic.tick(); onClick() },
        label = label,
        modifier = modifier
            .expressivePressScale(resolvedInteraction, enabled, scaleDown = 0.96f)
            .then(
                if (glassActive) {
                    Modifier.materialGlassSurface(
                        shape = shape,
                        tint = tint,
                        rimStrength = if (selected) 0.96f else 0.82f,
                        bevelScale = 1.0f,
                        fallbackBackingColor = MaterialTheme.colorScheme.surface,
                        fastMode = true,
                    )
                } else Modifier,
            ),
        enabled = enabled,
        leadingIcon = leadingIcon,
        avatar = avatar,
        trailingIcon = trailingIcon,
        shape = shape,
        colors = effectiveColors,
        elevation = null,
        border = if (glassActive || selected) null else (border ?: ToolzSurfaceTokens.performanceCardBorder()),
        interactionSource = resolvedInteraction,
    )
}

@Composable
fun ExpressiveSuggestionChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: @Composable (() -> Unit)? = null,
    shape: Shape = CircleShape,
    colors: ChipColors = SuggestionChipDefaults.suggestionChipColors(),
    elevation: ChipElevation? = SuggestionChipDefaults.suggestionChipElevation(),
    border: BorderStroke? = SuggestionChipDefaults.suggestionChipBorder(enabled),
    interactionSource: MutableInteractionSource? = null,
) {
    val haptic = rememberToolzHapticFeedback()
    val glassActive = isGlassActive()
    val isDark = LocalIsDarkTheme.current
    val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
    val effectiveColors = if (glassActive) {
        colors.copy(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors

    SuggestionChip(
        onClick = { haptic.click(); onClick() },
        label = label,
        modifier = modifier
            .expressivePressScale(resolvedInteraction, enabled, scaleDown = 0.96f)
            .then(
                if (glassActive) {
                    Modifier.materialGlassSurface(
                        shape = shape,
                        tint = glassSurfaceTint(MaterialTheme.colorScheme.surfaceContainerHigh, 0.24f, 0.52f, 1.05f),
                        rimStrength = 0.82f,
                        bevelScale = 1.0f,
                        fallbackBackingColor = MaterialTheme.colorScheme.surface,
                        fastMode = true,
                    )
                } else Modifier,
            ),
        enabled = enabled,
        icon = icon,
        shape = shape,
        colors = effectiveColors,
        elevation = null,
        border = if (glassActive) null else (border ?: ToolzSurfaceTokens.performanceCardBorder()),
        interactionSource = resolvedInteraction,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// ExpressiveRangeSlider — crystal glass pill thumbs matching ExpressiveSlider
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveRangeSlider(
    value: ClosedFloatingPointRange<Float>,
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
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
) {
    val glassActive = isGlassActive()
    val noMotion = isNoMotion()
    val haptic = rememberToolzHapticFeedback()
    val startInteraction = remember { MutableInteractionSource() }
    val endInteraction = remember { MutableInteractionSource() }
    val startDragged by startInteraction.collectIsDraggedAsState()
    val endDragged by endInteraction.collectIsDraggedAsState()
    LaunchedEffect(startDragged, endDragged) {
        if (startDragged || endDragged) haptic.tick()
    }
    val sliderState = remember(valueRange, steps) {
        RangeSliderState(
            startValue = value.start,
            endValue = value.endInclusive,
            steps = steps,
            trackRange = valueRange,
        )
    }
    sliderState.startValue = value.start
    sliderState.endValue = value.endInclusive
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    RangeSlider(
        state = sliderState,
        onValueChange = { currentOnValueChange(it) },
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = {
            haptic.click()
            onValueChangeFinished?.invoke()
        },
        colors = colors,
        startThumbInteractionSource = startInteraction,
        endThumbInteractionSource = endInteraction,
        startThumb = {
            val pressed by startInteraction.collectIsPressedAsState()
            val interacting = pressed || startDragged
            val scale by animateFloatAsState(
                if (interacting && !noMotion) 1.18f else 1f,
                if (noMotion) snap() else spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
                label = "rangeStartScale",
            )
            val isDark = LocalIsDarkTheme.current
            val restBase = lerp(Color.White, colors.thumbColor, 0.22f)
            Box(
                modifier = Modifier
                    .size(width = if (glassActive) 28.dp else 22.dp, height = 22.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .then(
                        if (glassActive) {
                            Modifier.materialGlassSurface(
                                shape = CircleShape,
                                tint = restBase.copy(alpha = if (interacting) 0.26f else 0.78f),
                                rimStrength = if (interacting) 1.0f else 0.85f,
                                bevelScale = 1.0f,
                                fallbackBackingColor = restBase,
                                fastMode = true,
                            )
                        } else {
                            Modifier
                                .background(colors.thumbColor, CircleShape)
                                .border(BorderStroke(2.dp, MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.95f)), CircleShape)
                        },
                    ),
            )
        },
        endThumb = {
            val pressed by endInteraction.collectIsPressedAsState()
            val interacting = pressed || endDragged
            val scale by animateFloatAsState(
                if (interacting && !noMotion) 1.18f else 1f,
                if (noMotion) snap() else spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
                label = "rangeEndScale",
            )
            val isDark = LocalIsDarkTheme.current
            val restBase = lerp(Color.White, colors.thumbColor, 0.22f)
            Box(
                modifier = Modifier
                    .size(width = if (glassActive) 28.dp else 22.dp, height = 22.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .then(
                        if (glassActive) {
                            Modifier.materialGlassSurface(
                                shape = CircleShape,
                                tint = restBase.copy(alpha = if (interacting) 0.26f else 0.78f),
                                rimStrength = if (interacting) 1.0f else 0.85f,
                                bevelScale = 1.0f,
                                fallbackBackingColor = restBase,
                                fastMode = true,
                            )
                        } else {
                            Modifier
                                .background(colors.thumbColor, CircleShape)
                                .border(BorderStroke(2.dp, MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.95f)), CircleShape)
                        },
                    ),
            )
        },
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// ExpressiveSmallFab / ExpressivePrimaryTabRow / ExpressiveModalDrawerSheet
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ExpressiveSmallFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = contentColorFor(containerColor),
    elevation: androidx.compose.material3.FloatingActionButtonElevation? = null,
    content: @Composable () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val glassActive = isGlassActive()
    val isDark = LocalIsDarkTheme.current
    val interaction = remember { MutableInteractionSource() }
    SmallFloatingActionButton(
        onClick = { haptic.click(); onClick() },
        modifier = modifier
            .expressivePressScale(interaction, scaleDown = 0.94f)
            .then(
                if (glassActive) {
                    Modifier.materialGlassSurface(
                        shape = shape,
                        tint = glassSurfaceTint(containerColor, 0.34f, 0.66f, 1.45f),
                        rimStrength = 0.95f,
                        bevelScale = 1.0f,
                        fallbackBackingColor = containerColor,
                        fastMode = true,
                    )
                } else Modifier,
            ),
        shape = shape,
        containerColor = if (glassActive) Color.Transparent else containerColor,
        contentColor = contentColor,
        elevation = if (glassActive || isNoMotion()) {
            FloatingActionButtonDefaults.elevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
                focusedElevation = 0.dp,
                hoveredElevation = 0.dp,
            )
        } else {
            elevation ?: FloatingActionButtonDefaults.elevation(
                defaultElevation = 4.dp,
                pressedElevation = 0.dp,
            )
        },
        interactionSource = interaction,
        content = content,
    )
}

@Composable
fun ExpressivePrimaryTabRow(
    selectedTabIndex: Int,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.primary,
    divider: @Composable () -> Unit = { ExpressiveDivider() },
    tabs: @Composable () -> Unit,
) {
    val glassActive = isGlassActive()
    val isDark = LocalIsDarkTheme.current
    val applyGlass = glassActive && containerColor != Color.Transparent && containerColor.alpha > 0.08f
    PrimaryTabRow(
        selectedTabIndex = selectedTabIndex,
        modifier = modifier.then(
            if (applyGlass) {
                Modifier.materialGlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    tint = glassSurfaceTint(containerColor, 0.26f, 0.54f, 1.15f),
                    rimStrength = 0.84f,
                    bevelScale = 1.0f,
                    fallbackBackingColor = MaterialTheme.colorScheme.surface,
                    fastMode = true,
                )
            } else Modifier,
        ),
        containerColor = if (applyGlass) Color.Transparent else containerColor,
        contentColor = contentColor,
        divider = divider,
        tabs = tabs,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveBasicAlertDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    properties: androidx.compose.ui.window.DialogProperties = androidx.compose.ui.window.DialogProperties(),
    content: @Composable () -> Unit,
) {
    val noMotion = isNoMotion()
    var visible by remember { androidx.compose.runtime.mutableStateOf(noMotion) }
    LaunchedEffect(Unit) { visible = true }
    val scale by animateFloatAsState(
        targetValue = if (visible || noMotion) 1f else 0.90f,
        animationSpec = if (noMotion) snap() else spring(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "expressiveBasicDialogScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible || noMotion) 1f else 0f,
        animationSpec = if (noMotion) snap() else tween(160),
        label = "expressiveBasicDialogAlpha",
    )
    androidx.compose.material3.BasicAlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
        },
        properties = properties,
        content = content,
    )
}

@Composable
fun ExpressiveModalDrawerSheet(
    modifier: Modifier = Modifier,
    drawerShape: Shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
    drawerContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    drawerContentColor: Color = contentColorFor(drawerContainerColor),
    drawerTonalElevation: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glassActive = isRawGlassEnabled()
    ModalDrawerSheet(
        modifier = modifier,
        drawerShape = drawerShape,
        drawerContainerColor = if (drawerContainerColor == Color.Transparent) Color.Transparent else drawerContainerColor.copy(alpha = 1f),
        drawerContentColor = drawerContentColor,
        drawerTonalElevation = 0.dp,
        content = content,
    )
}
