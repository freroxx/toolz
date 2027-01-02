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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ElevatedToggleButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.OutlinedToggleButton
import androidx.compose.material3.OutlinedToggleButtonDefaults
import androidx.compose.material3.ToggleButtonDefaults
import com.frerox.toolz.ui.liquidglass.components.GlassButton
import com.frerox.toolz.ui.liquidglass.components.GlassButtonSize
import com.frerox.toolz.ui.liquidglass.components.GlassSplitButton
import com.frerox.toolz.ui.liquidglass.engine.materialGlassSurface
import com.frerox.toolz.ui.liquidglass.glassSurfaceTint
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.IconToggleButtonColors
import androidx.compose.material3.IconToggleButtonShapes
import androidx.compose.material3.LargeExtendedFloatingActionButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SelectableChipElevation
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Text
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedIconToggleButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.ToolzTheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzExpressiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    shapes: ButtonShapes = ButtonDefaults.shapes(),
    shape: Shape? = null,
    border: BorderStroke? = null,
    elevation: androidx.compose.material3.ButtonElevation? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    floatingGlass: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }

    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current
    val glassActive = liquidGlassEnabled && !LocalPerformanceMode.current && !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val resolvedShape = shape ?: shapes.shape

    if (floatingGlass && glassActive && backdrop != null) {
        with(backdrop) {
            GlassButton(
                onClick = { currentOnClick() },
                modifier = modifier,
                enabled = enabled,
                shape = resolvedShape,
                contentPadding = contentPadding,
                tint = colors.containerColor,
                contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
                content = content,
            )
        }
    } else {
        val effectiveColors = if (glassActive) {
            colors.copy(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
        } else colors
        val glassMod = if (glassActive) {
            Modifier.materialGlassSurface(
                shape = resolvedShape,
                tint = if (enabled) glassSurfaceTint(colors.containerColor, minAlpha = 0.70f, maxAlpha = 0.86f, multiplier = 2.1f)
                else colors.disabledContainerColor.copy(alpha = 0.35f),
                rimStrength = 0.44f,
                bevelScale = 0.85f,
                fallbackBackingColor = MaterialTheme.colorScheme.surface,
            )
        } else Modifier
        Button(
            onClick = {
                haptic.click()
                currentOnClick()
            },
            modifier = modifier.expressivePressScale(interactionSource, enabled).then(glassMod),
            enabled = enabled,
            colors = effectiveColors,
            shapes = if (shape != null) ButtonShapes(shape, shapes.pressedShape) else shapes,
            elevation = elevation,
            border = border,
            contentPadding = contentPadding,
            interactionSource = interactionSource,
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzOutlinedExpressiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    shapes: ButtonShapes = ButtonDefaults.shapes(),
    shape: Shape? = null,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    floatingGlass: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)

    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current
    val glassActive = liquidGlassEnabled && !LocalPerformanceMode.current && !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val resolvedShape = shape ?: shapes.shape

    if (floatingGlass && glassActive && backdrop != null) {
        with(backdrop) {
            GlassButton(
                onClick = { currentOnClick() },
                modifier = modifier,
                enabled = enabled,
                shape = resolvedShape,
                contentPadding = contentPadding,
                tint = colors.contentColor.copy(alpha = 0.08f),
                contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
                content = content,
            )
        }
        return
    }

    val effectiveColors = if (glassActive) {
        colors.copy(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val glassMod = if (glassActive) {
        Modifier.materialGlassSurface(
            shape = resolvedShape,
            tint = colors.contentColor.copy(alpha = 0.08f),
            rimStrength = 0.40f,
            bevelScale = 0.82f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
        )
    } else Modifier

    OutlinedButton(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier.expressivePressScale(interactionSource, enabled).then(glassMod),
        enabled = enabled,
        colors = effectiveColors,
        shapes = if (shape != null) ButtonShapes(shape, shapes.pressedShape) else shapes,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzElevatedExpressiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.elevatedButtonColors(),
    shapes: ButtonShapes = ButtonDefaults.shapes(),
    shape: Shape? = null,
    border: BorderStroke? = null,
    elevation: androidx.compose.material3.ButtonElevation? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    floatingGlass: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }

    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current
    val glassActive = liquidGlassEnabled && !LocalPerformanceMode.current && !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val resolvedShape = shape ?: shapes.shape

    if (floatingGlass && glassActive && backdrop != null) {
        with(backdrop) {
            GlassButton(
                onClick = { currentOnClick() },
                modifier = modifier,
                enabled = enabled,
                shape = resolvedShape,
                contentPadding = contentPadding,
                tint = colors.containerColor.copy(alpha = 0.35f),
                contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
                content = content,
            )
        }
    } else {
        val effectiveColors = if (glassActive) {
            colors.copy(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
        } else colors
        val glassMod = if (glassActive) {
            Modifier.materialGlassSurface(
                shape = resolvedShape,
                tint = glassSurfaceTint(colors.containerColor, minAlpha = 0.50f, maxAlpha = 0.76f, multiplier = 1.70f),
                rimStrength = 0.44f,
                bevelScale = 0.85f,
                fallbackBackingColor = MaterialTheme.colorScheme.surface,
            )
        } else Modifier
        ElevatedButton(
            onClick = {
                haptic.click()
                currentOnClick()
            },
            modifier = modifier.expressivePressScale(interactionSource, enabled).then(glassMod),
            enabled = enabled,
            colors = effectiveColors,
            shapes = if (shape != null) ButtonShapes(shape, shapes.pressedShape) else shapes,
            contentPadding = contentPadding,
            interactionSource = interactionSource,
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzLargeExtendedFloatingActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
    text: @Composable () -> Unit,
    enabled: Boolean = true,
    floatingGlass: Boolean = true,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }

    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current

    if (floatingGlass && liquidGlassEnabled && backdrop != null && !LocalPerformanceMode.current && !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode) {
        with(backdrop) {
            GlassButton(
                onClick = {
                    if (enabled) {
                        currentOnClick()
                    }
                },
                modifier = modifier,
                enabled = enabled,
                cornerRadius = 28.dp,
                tint = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
            ) {
                Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    icon()
                    text()
                }
            }
        }
        return
    }

    LargeExtendedFloatingActionButton(
        onClick = {
            if (enabled) {
                haptic.click()
                currentOnClick()
            }
        },
        modifier = modifier.expressivePressScale(interactionSource, enabled),
        icon = icon,
        text = text,
        interactionSource = interactionSource,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzElevatedExpressiveToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val interactionSource = remember { MutableInteractionSource() }
    val noMotion = LocalPerformanceMode.current || com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled()
    val glassActive = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val resolvedShape = shape ?: ButtonDefaults.shape
    val baseColors = ToggleButtonDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.primary,
    )
    val effectiveColors = if (glassActive) {
        baseColors.copy(
            containerColor = Color.Transparent,
            checkedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
        )
    } else baseColors
    val animTint by animateColorAsState(
        targetValue = if (checked) glassSurfaceTint(MaterialTheme.colorScheme.primary, 0.58f, 0.86f, 1.9f)
        else glassSurfaceTint(MaterialTheme.colorScheme.surfaceContainerLow, 0.34f, 0.62f, 1.35f),
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "elevatedToggleTint",
    )
    val animRim by animateFloatAsState(
        targetValue = if (checked) 0.50f else 0.34f,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "elevatedToggleRim",
    )
    val glassMod = if (glassActive) {
        Modifier.materialGlassSurface(
            shape = resolvedShape,
            tint = animTint,
            rimStrength = animRim,
            bevelScale = 0.82f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
        )
    } else Modifier

    ElevatedToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier.expressivePressScale(interactionSource, enabled).then(glassMod),
        enabled = enabled,
        shapes = ToggleButtonShapes(resolvedShape, resolvedShape, resolvedShape),
        colors = effectiveColors,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzTonalExpressiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    shapes: ButtonShapes = ButtonDefaults.shapes(),
    shape: Shape? = null,
    border: BorderStroke? = null,
    elevation: androidx.compose.material3.ButtonElevation? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    floatingGlass: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }

    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current
    val glassActive = liquidGlassEnabled && !LocalPerformanceMode.current && !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val resolvedShape = shape ?: shapes.shape

    if (floatingGlass && glassActive && backdrop != null) {
        with(backdrop) {
            GlassButton(
                onClick = { currentOnClick() },
                modifier = modifier,
                enabled = enabled,
                shape = resolvedShape,
                contentPadding = contentPadding,
                tint = colors.containerColor,
                contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
                content = content,
            )
        }
    } else {
        val effectiveColors = if (glassActive) {
            colors.copy(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
        } else colors
        val glassMod = if (glassActive) {
            Modifier.materialGlassSurface(
                shape = resolvedShape,
                tint = if (enabled) glassSurfaceTint(colors.containerColor, minAlpha = 0.58f, maxAlpha = 0.80f, multiplier = 1.85f)
                else colors.disabledContainerColor.copy(alpha = 0.35f),
                rimStrength = 0.42f,
                bevelScale = 0.85f,
                fallbackBackingColor = MaterialTheme.colorScheme.surface,
            )
        } else Modifier
        FilledTonalButton(
            onClick = {
                haptic.click()
                currentOnClick()
            },
            modifier = modifier.expressivePressScale(interactionSource, enabled).then(glassMod),
            enabled = enabled,
            colors = effectiveColors,
            shapes = if (shape != null) ButtonShapes(shape, shapes.pressedShape) else shapes,
            elevation = elevation,
            border = border,
            contentPadding = contentPadding,
            interactionSource = interactionSource,
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzTonalExpressiveIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.filledTonalIconButtonColors(),
    shapes: IconButtonShapes = IconButtonDefaults.shapes(),
    shape: Shape? = null,
    content: @Composable () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)

    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current

    if (liquidGlassEnabled && backdrop != null && !LocalPerformanceMode.current && !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode) {
        val resolvedShape = shape ?: shapes.shape
        com.frerox.toolz.ui.liquidglass.LiquidGlassIconButton(
            // Handled inside the glass button itself.
            onClick = currentOnClick,
            backdrop = backdrop,
            modifier = modifier,
            enabled = enabled,
            shape = resolvedShape,
            content = content
        )
        return
    }

    FilledTonalIconButton(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        shapes = if (shape != null) IconButtonShapes(shape, shape) else shapes,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzTonalExpressiveIconToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconToggleButtonColors = IconButtonDefaults.filledTonalIconToggleButtonColors(),
    shapes: IconToggleButtonShapes = IconButtonDefaults.toggleableShapes(),
    content: @Composable () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)

    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val glassActive = liquidGlassEnabled && !LocalPerformanceMode.current && !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val noMotion = LocalPerformanceMode.current || com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled()

    val effectiveColors = if (glassActive) {
        colors.copy(
            containerColor = Color.Transparent,
            checkedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
        )
    } else colors
    val targetTint = if (checked) {
        glassSurfaceTint(colors.checkedContainerColor, minAlpha = 0.58f, maxAlpha = 0.85f, multiplier = 1.9f)
    } else {
        glassSurfaceTint(colors.containerColor, minAlpha = 0.34f, maxAlpha = 0.62f, multiplier = 1.35f)
    }
    val animTint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "tonalIconToggleTint",
    )
    val animRim by animateFloatAsState(
        targetValue = if (checked) 0.50f else 0.34f,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "tonalIconToggleRim",
    )
    val toggleGlassMod = if (glassActive) {
        Modifier.materialGlassSurface(
            shape = if (checked) shapes.checkedShape else shapes.shape,
            tint = animTint,
            rimStrength = animRim,
            bevelScale = 0.82f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
        )
    } else Modifier

    FilledTonalIconToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier.then(toggleGlassMod),
        enabled = enabled,
        colors = effectiveColors,
        shapes = shapes,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzExpressiveIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.filledIconButtonColors(),
    shapes: IconButtonShapes = IconButtonDefaults.shapes(),
    shape: Shape? = null,
    content: @Composable () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)

    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current

    if (liquidGlassEnabled && backdrop != null && !LocalPerformanceMode.current && !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode) {
        val resolvedShape = shape ?: shapes.shape
        com.frerox.toolz.ui.liquidglass.LiquidGlassIconButton(
            // LiquidGlassIconButton fires its own haptic, so wrapping it here would
            // double-vibrate every glass icon button tap.
            onClick = currentOnClick,
            backdrop = backdrop,
            modifier = modifier,
            enabled = enabled,
            shape = resolvedShape,
            content = content
        )
        return
    }

    FilledIconButton(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        shapes = if (shape != null) IconButtonShapes(shape, shape) else shapes,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzExpressiveIconToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconToggleButtonColors = IconButtonDefaults.filledIconToggleButtonColors(
        checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ),
    shapes: IconToggleButtonShapes = IconButtonDefaults.toggleableShapes(),
    content: @Composable () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)

    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val glassActive = liquidGlassEnabled && !LocalPerformanceMode.current && !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val noMotion = LocalPerformanceMode.current || com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled()

    val effectiveColors = if (glassActive) {
        colors.copy(
            containerColor = Color.Transparent,
            checkedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
        )
    } else colors
    val targetTint = if (checked) {
        glassSurfaceTint(colors.checkedContainerColor, minAlpha = 0.60f, maxAlpha = 0.86f, multiplier = 1.9f)
    } else {
        glassSurfaceTint(colors.containerColor, minAlpha = 0.34f, maxAlpha = 0.62f, multiplier = 1.35f)
    }
    val animTint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "filledIconToggleTint",
    )
    val animRim by animateFloatAsState(
        targetValue = if (checked) 0.50f else 0.34f,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "filledIconToggleRim",
    )
    val toggleGlassMod = if (glassActive) {
        Modifier.materialGlassSurface(
            shape = if (checked) shapes.checkedShape else shapes.shape,
            tint = animTint,
            rimStrength = animRim,
            bevelScale = 0.82f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
        )
    } else Modifier

    FilledIconToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier.then(toggleGlassMod),
        enabled = enabled,
        colors = effectiveColors,
        shapes = shapes,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)@Composable
fun ExpressiveFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = SmallExpressiveShape,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    colors: SelectableChipColors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
        selectedTrailingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ),
    elevation: SelectableChipElevation? = FilterChipDefaults.filterChipElevation(),
    border: BorderStroke? = FilterChipDefaults.filterChipBorder(enabled = enabled, selected = selected),
    interactionSource: MutableInteractionSource? = null,
) {
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current

    if (liquidGlassEnabled && backdrop != null && !LocalPerformanceMode.current && !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode) {
        val haptic = rememberToolzHapticFeedback()
        val currentOnClick by rememberUpdatedState(onClick)
        com.frerox.toolz.ui.liquidglass.LiquidGlassChip(
            selected = selected,
            onClick = {
                haptic.click()
                currentOnClick()
            },
            backdrop = backdrop,
            modifier = modifier,
            enabled = enabled,
        ) {
            if (leadingIcon != null) {
                leadingIcon.invoke()
            } else if (selected) {
                // M3 FilterChip: selected state shows a check when there is
                // no leading icon of its own.
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            label()
            trailingIcon?.invoke()
        }
        return
    }

    val performanceMode = LocalPerformanceMode.current
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val resolvedInteractionSource = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by resolvedInteractionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            performanceMode -> 1f
            isPressed -> 0.94f
            selected -> 1.0f
            else -> 1f
        },
        animationSpec = if (performanceMode) tween(durationMillis = 90) else spring(
            dampingRatio = 0.6f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "expressiveChipScale",
    )

    FilterChip(
        selected = selected,
        onClick = {
            haptic.tick()
            currentOnClick()
        },
        label = label,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = shape,
        colors = colors,
        elevation = elevation,
        border = border,
        interactionSource = resolvedInteractionSource,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveSplitButton(
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingContentDescription: String? = "Expand",
    floatingGlass: Boolean = false,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnMenuClick by rememberUpdatedState(onMenuClick)
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    var internalChecked by remember { mutableStateOf(false) }
    val expanded = checked ?: internalChecked

    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current
    if (floatingGlass && liquidGlassEnabled && backdrop != null && !LocalPerformanceMode.current && !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode) {
        with(backdrop) {
            GlassSplitButton(
                onLeadingClick = currentOnClick,
                checked = expanded,
                onCheckedChange = { next ->
                    if (checked == null) internalChecked = next
                    currentOnCheckedChange?.invoke(next)
                    currentOnMenuClick()
                },
                modifier = modifier,
                enabled = enabled,
                size = GlassButtonSize.Small,
                trailingContentDescription = trailingContentDescription,
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                }
                label()
            }
        }
        return
    }

    val glassActive = liquidGlassEnabled && !LocalPerformanceMode.current && !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val baseButtonColors = ButtonDefaults.buttonColors()
    val leadingShapes = SplitButtonDefaults.leadingButtonShapesFor(SplitButtonDefaults.SmallContainerHeight)
    val trailingShapes = SplitButtonDefaults.trailingButtonShapesFor(SplitButtonDefaults.SmallContainerHeight)
    val splitColors = if (glassActive) {
        baseButtonColors.copy(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
        )
    } else baseButtonColors

    SplitButtonLayout(
        modifier = modifier,
        leadingButton = {
            val leadingGlass = if (glassActive) {
                Modifier.materialGlassSurface(
                    shape = leadingShapes.shape,
                    tint = if (enabled) glassSurfaceTint(baseButtonColors.containerColor, minAlpha = 0.56f, maxAlpha = 0.84f, multiplier = 1.9f)
                    else baseButtonColors.disabledContainerColor.copy(alpha = 0.35f),
                    rimStrength = 0.46f,
                    bevelScale = 0.82f,
                    fallbackBackingColor = MaterialTheme.colorScheme.surface,
                )
            } else Modifier
            SplitButtonDefaults.LeadingButton(
                onClick = {
                    haptic.click()
                    currentOnClick()
                },
                modifier = leadingGlass,
                enabled = enabled,
                shapes = leadingShapes,
                colors = splitColors,
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                }
                CompositionLocalProvider(
                    LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Black,
                    ),
                ) {
                    label()
                }
            }
        },
        trailingButton = {
            val trailingShape = if (expanded) (trailingShapes.checkedShape ?: trailingShapes.shape) else trailingShapes.shape
            val trailingGlass = if (glassActive) {
                Modifier.materialGlassSurface(
                    shape = trailingShape,
                    tint = if (enabled) glassSurfaceTint(baseButtonColors.containerColor, minAlpha = 0.56f, maxAlpha = 0.84f, multiplier = 1.9f)
                    else baseButtonColors.disabledContainerColor.copy(alpha = 0.35f),
                    rimStrength = 0.46f,
                    bevelScale = 0.82f,
                    fallbackBackingColor = MaterialTheme.colorScheme.surface,
                )
            } else Modifier
            SplitButtonDefaults.TrailingButton(
                checked = expanded,
                onCheckedChange = { next ->
                    haptic.tick()
                    if (checked == null) internalChecked = next
                    currentOnCheckedChange?.invoke(next)
                    currentOnMenuClick()
                },
                enabled = enabled,
                shapes = trailingShapes,
                colors = splitColors,
                modifier = trailingGlass.semantics {
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                },
            ) {
                val rotation by animateFloatAsState(
                    targetValue = if (expanded) 180f else 0f,
                    label = "splitButtonTrailingIconRotation",
                )
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = trailingContentDescription,
                    modifier = Modifier
                        .size(SplitButtonDefaults.TrailingIconSize)
                        .graphicsLayer { rotationZ = rotation },
                )
            }
        },
    )
}

@Composable
fun Modifier.expressivePressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
): Modifier {
    val performanceMode = LocalPerformanceMode.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed && !performanceMode) 0.94f else 1f,
        animationSpec = if (performanceMode) tween(durationMillis = 90) else spring(
            dampingRatio = 0.6f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "expressivePressScale",
    )

    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExpressiveButtonsPreview() {
    ToolzTheme(dynamicColor = false) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ToolzExpressiveButton(onClick = {}) {
                Text("Expressive Button")
            }

            ToolzOutlinedExpressiveButton(onClick = {}) {
                Text("Outlined Expressive")
            }

            ToolzLargeExtendedFloatingActionButton(
                onClick = {},
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text("Large FAB") },
            )

            var checked by remember { mutableStateOf(true) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolzExpressiveIconButton(onClick = {}) {
                    Icon(Icons.Rounded.Save, null)
                }
                ToolzExpressiveIconToggleButton(
                    checked = checked,
                    onCheckedChange = { checked = it },
                ) {
                    Icon(if (checked) Icons.Rounded.Check else Icons.Rounded.Lock, null)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpressiveFilterChip(selected = true, onClick = {}, label = { Text("Selected") })
                ExpressiveFilterChip(selected = false, onClick = {}, label = { Text("Unselected") })
            }

            ExpressiveSplitButton(
                onClick = {},
                onMenuClick = {},
                leadingIcon = { Icon(Icons.Rounded.Save, null, Modifier.size(SplitButtonDefaults.LeadingIconSize)) },
                label = { Text("SPLIT BUTTON") },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzExpressiveTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    shapes: ButtonShapes = ButtonDefaults.shapes(),
    shape: Shape? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }

    TextButton(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier.expressivePressScale(interactionSource, enabled),
        enabled = enabled,
        colors = colors,
        shapes = if (shape != null) ButtonShapes(shape, shape) else shapes,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzOutlinedExpressiveIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.outlinedIconButtonColors(),
    shapes: IconButtonShapes = IconButtonDefaults.shapes(),
    shape: Shape? = null,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    content: @Composable () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)

    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current

    if (liquidGlassEnabled && backdrop != null && !LocalPerformanceMode.current && !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode) {
        val resolvedShape = shape ?: shapes.shape
        com.frerox.toolz.ui.liquidglass.LiquidGlassIconButton(
            // LiquidGlassIconButton fires its own haptic, so wrapping it here would
            // double-vibrate every glass icon button tap.
            onClick = currentOnClick,
            backdrop = backdrop,
            modifier = modifier,
            enabled = enabled,
            shape = resolvedShape,
            content = content
        )
        return
    }

    OutlinedIconButton(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        border = border,
        shapes = if (shape != null) IconButtonShapes(shape, shape) else shapes,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzOutlinedExpressiveIconToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconToggleButtonColors = IconButtonDefaults.outlinedIconToggleButtonColors(),
    shapes: IconToggleButtonShapes = IconButtonDefaults.toggleableShapes(),
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    content: @Composable () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val interactionSource = remember { MutableInteractionSource() }

    val noMotion = LocalPerformanceMode.current || com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled()
    val glassActive = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val effectiveColors = if (glassActive) {
        colors.copy(
            containerColor = Color.Transparent,
            checkedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
        )
    } else colors
    val animTint by animateColorAsState(
        targetValue = if (checked) {
            glassSurfaceTint(colors.checkedContainerColor, minAlpha = 0.58f, maxAlpha = 0.85f, multiplier = 1.8f)
        } else {
            colors.contentColor.copy(alpha = 0.08f)
        },
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "outlinedIconToggleTint",
    )
    val animRim by animateFloatAsState(
        targetValue = if (checked) 0.48f else 0.34f,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "outlinedIconToggleRim",
    )
    val toggleGlassMod = if (glassActive) {
        Modifier.materialGlassSurface(
            shape = if (checked) shapes.checkedShape else shapes.shape,
            tint = animTint,
            rimStrength = animRim,
            bevelScale = 0.82f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
        )
    } else Modifier

    OutlinedIconToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier.expressivePressScale(interactionSource, enabled).then(toggleGlassMod),
        enabled = enabled,
        colors = effectiveColors,
        shapes = shapes,
        border = border,
        interactionSource = interactionSource,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzExpressiveToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shapes: ToggleButtonShapes = ToggleButtonDefaults.shapesFor(ButtonDefaults.MinHeight),
    colors: ToggleButtonColors = ToggleButtonDefaults.colors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val interactionSource = remember { MutableInteractionSource() }
    val noMotion = LocalPerformanceMode.current || com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled()
    val glassActive = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val effectiveColors = if (glassActive) {
        colors.copy(containerColor = Color.Transparent, checkedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val animTint by animateColorAsState(
        targetValue = if (checked) glassSurfaceTint(colors.checkedContainerColor, 0.58f, 0.86f, 1.9f)
        else glassSurfaceTint(colors.containerColor, 0.34f, 0.62f, 1.35f),
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "toggleBtnTint",
    )
    val animRim by animateFloatAsState(
        targetValue = if (checked) 0.50f else 0.34f,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "toggleBtnRim",
    )
    val glassMod = if (glassActive) {
        Modifier.materialGlassSurface(
            shape = if (checked) shapes.checkedShape else shapes.shape,
            tint = animTint,
            rimStrength = animRim,
            bevelScale = 0.82f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
        )
    } else Modifier
    ToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier.expressivePressScale(interactionSource, enabled).then(glassMod),
        enabled = enabled,
        shapes = shapes,
        colors = effectiveColors,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzFilledTonalToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shapes: ToggleButtonShapes = FilledTonalToggleButtonDefaults.shapesFor(ButtonDefaults.MinHeight),
    colors: ToggleButtonColors = FilledTonalToggleButtonDefaults.colors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val interactionSource = remember { MutableInteractionSource() }
    val noMotion = LocalPerformanceMode.current || com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled()
    val glassActive = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val effectiveColors = if (glassActive) {
        colors.copy(containerColor = Color.Transparent, checkedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val animTint by animateColorAsState(
        targetValue = if (checked) glassSurfaceTint(colors.checkedContainerColor, 0.58f, 0.86f, 1.9f)
        else glassSurfaceTint(colors.containerColor, 0.34f, 0.62f, 1.35f),
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "toggleBtnTint",
    )
    val animRim by animateFloatAsState(
        targetValue = if (checked) 0.50f else 0.34f,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "toggleBtnRim",
    )
    val glassMod = if (glassActive) {
        Modifier.materialGlassSurface(
            shape = if (checked) shapes.checkedShape else shapes.shape,
            tint = animTint,
            rimStrength = animRim,
            bevelScale = 0.82f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
        )
    } else Modifier
    FilledTonalToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier.expressivePressScale(interactionSource, enabled).then(glassMod),
        enabled = enabled,
        shapes = shapes,
        colors = effectiveColors,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzOutlinedToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shapes: ToggleButtonShapes = OutlinedToggleButtonDefaults.shapesFor(ButtonDefaults.MinHeight),
    colors: ToggleButtonColors = OutlinedToggleButtonDefaults.colors(),
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val interactionSource = remember { MutableInteractionSource() }
    val noMotion = LocalPerformanceMode.current || com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled()
    val glassActive = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val effectiveColors = if (glassActive) {
        colors.copy(containerColor = Color.Transparent, checkedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val animTint by animateColorAsState(
        targetValue = if (checked) glassSurfaceTint(colors.checkedContainerColor, 0.58f, 0.85f, 1.8f)
        else colors.contentColor.copy(alpha = 0.08f),
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "outlinedToggleTint",
    )
    val animRim by animateFloatAsState(
        targetValue = if (checked) 0.48f else 0.34f,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "outlinedToggleRim",
    )
    val glassMod = if (glassActive) {
        Modifier.materialGlassSurface(
            shape = if (checked) shapes.checkedShape else shapes.shape,
            tint = animTint,
            rimStrength = animRim,
            bevelScale = 0.82f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
        )
    } else Modifier
    OutlinedToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier.expressivePressScale(interactionSource, enabled).then(glassMod),
        enabled = enabled,
        shapes = shapes,
        colors = effectiveColors,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}
