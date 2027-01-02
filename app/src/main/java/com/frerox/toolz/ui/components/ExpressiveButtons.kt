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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ElevatedToggleButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedIconToggleButton
import androidx.compose.material3.OutlinedToggleButton
import androidx.compose.material3.OutlinedToggleButtonDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SelectableChipElevation
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.frerox.toolz.ui.liquidglass.LiquidGlassChip
import com.frerox.toolz.ui.liquidglass.LiquidGlassIconButton
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.components.GlassButton
import com.frerox.toolz.ui.liquidglass.components.GlassButtonSize
import com.frerox.toolz.ui.liquidglass.components.GlassSplitButton
import com.frerox.toolz.ui.liquidglass.components.PressShape
import com.frerox.toolz.ui.liquidglass.engine.materialGlassSurface
import com.frerox.toolz.ui.liquidglass.glassSurfaceTint
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.ToolzTheme

/**
 * Shared corner-squish helper matching `Rahkeen/MaterialGlass`'s `PressShape`:
 * pill at rest (`restCorner`) squishes smoothly toward `PressShape.corner(height)`.
 */
@Composable
private fun rememberPressMorphShape(
    interactionSource: MutableInteractionSource,
    restCorner: Dp,
    height: Dp = 44.dp,
    enabled: Boolean = true,
): RoundedCornerShape {
    val noMotion = isToolzReducedMotion()
    val isPressed by interactionSource.collectIsPressedAsState()
    val squish by animateFloatAsState(
        targetValue = if (isPressed && enabled && !noMotion) 1f else 0f,
        animationSpec = ToolzSurfaceTokens.pressSpec(),
        label = "buttonPressSquish",
    )
    return RoundedCornerShape(
        lerp(restCorner, PressShape.corner(height), squish).coerceAtLeast(4.dp),
    )
}

@Composable
private fun shouldUseInlineGlassForButton(floatingGlass: Boolean): Boolean {
    val tier = currentToolzVisualTier(preferFloatingGlass = floatingGlass)
    return tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
}

// ─────────────────────────────────────────────────────────────────────────────
// Primary / Filled Button
// ─────────────────────────────────────────────────────────────────────────────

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
    elevation: ButtonElevation? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    floatingGlass: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }
    val tier = currentToolzVisualTier(preferFloatingGlass = floatingGlass)
    val backdrop = LocalLiquidGlassBackdrop.current
    val isDark = LocalIsDarkTheme.current
    val resolvedShape = shape ?: rememberPressMorphShape(interactionSource, 22.dp, 44.dp, enabled)

    if (tier == ToolzVisualTier.FloatingGlass && backdrop != null) {
        with(backdrop) {
            GlassButton(
                onClick = { currentOnClick() },
                modifier = modifier,
                enabled = enabled,
                shape = shape ?: shapes.shape,
                contentPadding = contentPadding,
                tint = colors.containerColor,
                contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
                content = content,
            )
        }
        return
    }

    val useInlineGlass = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
    val effectiveColors = if (useInlineGlass) {
        colors.copy(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val glassMod = if (useInlineGlass) {
        Modifier.materialGlassSurface(
            shape = resolvedShape,
            tint = if (enabled) {
                glassSurfaceTint(colors.containerColor, minAlpha = 0.80f, maxAlpha = 0.92f, multiplier = 2.4f)
            } else {
                colors.disabledContainerColor.copy(alpha = 0.36f)
            },
            rimStrength = if (isDark) 0.30f else 0.38f,
            bevelScale = 0.68f,
            fallbackBackingColor = colors.containerColor,
            fastMode = true,
        )
    } else Modifier

    Button(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier
            .expressivePressScale(interactionSource, enabled, scaleDown = 0.97f)
            .then(glassMod),
        enabled = enabled,
        colors = effectiveColors,
        shapes = ButtonShapes(resolvedShape, shapes.pressedShape),
        elevation = if (useInlineGlass || tier == ToolzVisualTier.Performance) null else elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Outlined Button
// ─────────────────────────────────────────────────────────────────────────────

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
    val tier = currentToolzVisualTier(preferFloatingGlass = floatingGlass)
    val backdrop = LocalLiquidGlassBackdrop.current
    val isDark = LocalIsDarkTheme.current
    val resolvedShape = shape ?: rememberPressMorphShape(interactionSource, 22.dp, 44.dp, enabled)

    if (tier == ToolzVisualTier.FloatingGlass && backdrop != null) {
        with(backdrop) {
            GlassButton(
                onClick = { currentOnClick() },
                modifier = modifier,
                enabled = enabled,
                shape = shape ?: shapes.shape,
                contentPadding = contentPadding,
                tint = colors.contentColor.copy(alpha = 0.12f),
                contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
                content = content,
            )
        }
        return
    }

    val useInlineGlass = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
    val effectiveColors = if (useInlineGlass) {
        colors.copy(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val resolvedBorder = border ?: if (tier == ToolzVisualTier.Performance) {
        ToolzSurfaceTokens.performanceCardBorder(emphasized = true)
    } else null
    val glassMod = if (useInlineGlass) {
        Modifier.materialGlassSurface(
            shape = resolvedShape,
            tint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.42f else 0.50f),
            rimStrength = if (isDark) 0.24f else 0.30f,
            bevelScale = 0.65f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
            fastMode = true,
        )
    } else Modifier

    OutlinedButton(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier
            .expressivePressScale(interactionSource, enabled, scaleDown = 0.97f)
            .then(glassMod),
        enabled = enabled,
        colors = effectiveColors,
        shapes = ButtonShapes(resolvedShape, shapes.pressedShape),
        border = resolvedBorder,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Elevated Button
// ─────────────────────────────────────────────────────────────────────────────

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
    elevation: ButtonElevation? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    floatingGlass: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }
    val tier = currentToolzVisualTier(preferFloatingGlass = floatingGlass)
    val backdrop = LocalLiquidGlassBackdrop.current
    val isDark = LocalIsDarkTheme.current
    val resolvedShape = shape ?: rememberPressMorphShape(interactionSource, 22.dp, 44.dp, enabled)

    if (tier == ToolzVisualTier.FloatingGlass && backdrop != null) {
        with(backdrop) {
            GlassButton(
                onClick = { currentOnClick() },
                modifier = modifier,
                enabled = enabled,
                shape = shape ?: shapes.shape,
                contentPadding = contentPadding,
                tint = colors.containerColor.copy(alpha = 0.65f),
                contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
                content = content,
            )
        }
        return
    }

    val useInlineGlass = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
    val effectiveColors = if (useInlineGlass) {
        colors.copy(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val perfBorder = if (tier == ToolzVisualTier.Performance && border == null) {
        ToolzSurfaceTokens.performanceCardBorder()
    } else border
    val glassMod = if (useInlineGlass) {
        Modifier.materialGlassSurface(
            shape = resolvedShape,
            tint = glassSurfaceTint(colors.containerColor, minAlpha = 0.62f, maxAlpha = 0.84f, multiplier = 1.9f),
            rimStrength = if (isDark) 0.28f else 0.36f,
            bevelScale = 0.68f,
            fallbackBackingColor = colors.containerColor,
            fastMode = true,
        )
    } else Modifier

    ElevatedButton(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier
            .expressivePressScale(interactionSource, enabled, scaleDown = 0.97f)
            .then(glassMod),
        enabled = enabled,
        colors = effectiveColors,
        shapes = ButtonShapes(resolvedShape, shapes.pressedShape),
        border = perfBorder,
        elevation = if (useInlineGlass || tier == ToolzVisualTier.Performance) null else elevation,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Tonal Button
// ─────────────────────────────────────────────────────────────────────────────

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
    elevation: ButtonElevation? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    floatingGlass: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }
    val tier = currentToolzVisualTier(preferFloatingGlass = floatingGlass)
    val backdrop = LocalLiquidGlassBackdrop.current
    val isDark = LocalIsDarkTheme.current
    val resolvedShape = shape ?: rememberPressMorphShape(interactionSource, 22.dp, 44.dp, enabled)

    if (tier == ToolzVisualTier.FloatingGlass && backdrop != null) {
        with(backdrop) {
            GlassButton(
                onClick = { currentOnClick() },
                modifier = modifier,
                enabled = enabled,
                shape = shape ?: shapes.shape,
                contentPadding = contentPadding,
                tint = colors.containerColor,
                contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
                content = content,
            )
        }
        return
    }

    val useInlineGlass = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
    val effectiveColors = if (useInlineGlass) {
        colors.copy(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val glassMod = if (useInlineGlass) {
        Modifier.materialGlassSurface(
            shape = resolvedShape,
            tint = if (enabled) {
                glassSurfaceTint(colors.containerColor, minAlpha = 0.66f, maxAlpha = 0.86f, multiplier = 2.0f)
            } else {
                colors.disabledContainerColor.copy(alpha = 0.36f)
            },
            rimStrength = if (isDark) 0.26f else 0.34f,
            bevelScale = 0.68f,
            fallbackBackingColor = colors.containerColor,
            fastMode = true,
        )
    } else Modifier

    FilledTonalButton(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier
            .expressivePressScale(interactionSource, enabled, scaleDown = 0.97f)
            .then(glassMod),
        enabled = enabled,
        colors = effectiveColors,
        shapes = ButtonShapes(resolvedShape, shapes.pressedShape),
        elevation = if (useInlineGlass || tier == ToolzVisualTier.Performance) null else elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Large Extended FAB
// ─────────────────────────────────────────────────────────────────────────────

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
    val tier = currentToolzVisualTier(preferFloatingGlass = floatingGlass)
    val backdrop = LocalLiquidGlassBackdrop.current

    if (tier == ToolzVisualTier.FloatingGlass && backdrop != null) {
        with(backdrop) {
            GlassButton(
                onClick = { if (enabled) currentOnClick() },
                modifier = modifier,
                enabled = enabled,
                cornerRadius = 28.dp,
                tint = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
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
        modifier = modifier.expressivePressScale(interactionSource, enabled, scaleDown = 0.97f),
        icon = icon,
        text = text,
        interactionSource = interactionSource,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// State-is-shape Toggle Buttons (MaterialGlass + M3E)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun rememberToggleShape(
    checked: Boolean,
    interactionSource: MutableInteractionSource,
    enabled: Boolean,
    uncheckedCorner: Dp = 14.dp,
    checkedCorner: Dp = 24.dp,
    height: Dp = 40.dp,
): RoundedCornerShape {
    val noMotion = isToolzReducedMotion()
    val isPressed by interactionSource.collectIsPressedAsState()
    val target = when {
        isPressed && enabled -> PressShape.corner(height)
        checked -> checkedCorner
        else -> uncheckedCorner
    }
    val corner by androidx.compose.animation.core.animateDpAsState(
        targetValue = target,
        animationSpec = if (noMotion) snap() else spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "toggleCornerMorph",
    )
    return RoundedCornerShape(corner.coerceAtLeast(4.dp))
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
    val tier = currentToolzVisualTier()
    val isDark = LocalIsDarkTheme.current
    val useInlineGlass = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
    val resolvedShape = shape ?: rememberToggleShape(checked, interactionSource, enabled)

    val baseColors = ToggleButtonDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.primary,
        checkedContainerColor = MaterialTheme.colorScheme.primary,
        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
    )
    val animTint by animateColorAsState(
        targetValue = if (checked) {
            glassSurfaceTint(baseColors.checkedContainerColor, 0.80f, 0.92f, 2.35f)
        } else {
            glassSurfaceTint(baseColors.containerColor, 0.56f, 0.78f, 1.70f)
        },
        animationSpec = ToolzSurfaceTokens.colorSpec(),
        label = "elevatedToggleTint",
    )
    val effectiveColors = if (useInlineGlass) {
        baseColors.copy(
            containerColor = Color.Transparent,
            checkedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
        )
    } else baseColors
    val glassMod = if (useInlineGlass) {
        Modifier.materialGlassSurface(
            shape = resolvedShape,
            tint = animTint,
            rimStrength = if (checked) 0.34f else if (isDark) 0.24f else 0.32f,
            bevelScale = 0.68f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
            fastMode = true,
        )
    } else Modifier

    ElevatedToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier
            .expressivePressScale(interactionSource, enabled, scaleDown = 0.97f)
            .then(glassMod),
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
    val tier = currentToolzVisualTier()
    val isDark = LocalIsDarkTheme.current
    val useInlineGlass = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
    val morphedShape = rememberToggleShape(checked, interactionSource, enabled)

    val animTint by animateColorAsState(
        targetValue = if (checked) {
            glassSurfaceTint(colors.checkedContainerColor, 0.80f, 0.92f, 2.35f)
        } else {
            glassSurfaceTint(colors.containerColor, 0.54f, 0.76f, 1.65f)
        },
        animationSpec = ToolzSurfaceTokens.colorSpec(),
        label = "toggleBtnTint",
    )
    val effectiveColors = if (useInlineGlass) {
        colors.copy(containerColor = Color.Transparent, checkedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val glassMod = if (useInlineGlass) {
        Modifier.materialGlassSurface(
            shape = morphedShape,
            tint = animTint,
            rimStrength = if (checked) 0.34f else if (isDark) 0.24f else 0.32f,
            bevelScale = 0.68f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
            fastMode = true,
        )
    } else Modifier

    ToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier
            .expressivePressScale(interactionSource, enabled, scaleDown = 0.97f)
            .then(glassMod),
        enabled = enabled,
        shapes = ToggleButtonShapes(morphedShape, morphedShape, morphedShape),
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
    val tier = currentToolzVisualTier()
    val isDark = LocalIsDarkTheme.current
    val useInlineGlass = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
    val morphedShape = rememberToggleShape(checked, interactionSource, enabled)

    val animTint by animateColorAsState(
        targetValue = if (checked) {
            glassSurfaceTint(colors.checkedContainerColor, 0.80f, 0.92f, 2.3f)
        } else {
            glassSurfaceTint(colors.containerColor, 0.56f, 0.78f, 1.7f)
        },
        animationSpec = ToolzSurfaceTokens.colorSpec(),
        label = "tonalToggleTint",
    )
    val effectiveColors = if (useInlineGlass) {
        colors.copy(containerColor = Color.Transparent, checkedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val glassMod = if (useInlineGlass) {
        Modifier.materialGlassSurface(
            shape = morphedShape,
            tint = animTint,
            rimStrength = if (checked) 0.34f else if (isDark) 0.24f else 0.32f,
            bevelScale = 0.68f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
            fastMode = true,
        )
    } else Modifier

    FilledTonalToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier
            .expressivePressScale(interactionSource, enabled, scaleDown = 0.97f)
            .then(glassMod),
        enabled = enabled,
        shapes = ToggleButtonShapes(morphedShape, morphedShape, morphedShape),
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
    val tier = currentToolzVisualTier()
    val isDark = LocalIsDarkTheme.current
    val useInlineGlass = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
    val morphedShape = rememberToggleShape(checked, interactionSource, enabled)

    val animTint by animateColorAsState(
        targetValue = if (checked) {
            glassSurfaceTint(colors.checkedContainerColor, 0.78f, 0.92f, 2.25f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.36f else 0.46f)
        },
        animationSpec = ToolzSurfaceTokens.colorSpec(),
        label = "outlinedToggleTint",
    )
    val effectiveColors = if (useInlineGlass) {
        colors.copy(containerColor = Color.Transparent, checkedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val glassMod = if (useInlineGlass) {
        Modifier.materialGlassSurface(
            shape = morphedShape,
            tint = animTint,
            rimStrength = if (checked) 0.32f else if (isDark) 0.22f else 0.28f,
            bevelScale = 0.65f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
            fastMode = true,
        )
    } else Modifier

    OutlinedToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier
            .expressivePressScale(interactionSource, enabled, scaleDown = 0.97f)
            .then(glassMod),
        enabled = enabled,
        shapes = ToggleButtonShapes(morphedShape, morphedShape, morphedShape),
        colors = effectiveColors,
        border = if (checked && useInlineGlass) null else border,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Icon Buttons & Icon Toggle Buttons
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzTonalExpressiveIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.filledTonalIconButtonColors(),
    shapes: IconButtonShapes = IconButtonDefaults.shapes(),
    shape: Shape? = null,
    floatingGlass: Boolean = false,
    content: @Composable () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val tier = currentToolzVisualTier(preferFloatingGlass = floatingGlass)
    val backdrop = LocalLiquidGlassBackdrop.current

    if (tier == ToolzVisualTier.FloatingGlass && backdrop != null) {
        LiquidGlassIconButton(
            onClick = currentOnClick,
            backdrop = backdrop,
            modifier = modifier,
            enabled = enabled,
            shape = shape ?: shapes.shape,
            floating = true,
            containerColor = colors.containerColor,
            contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
            content = content,
        )
        return
    }

    if (tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current) {
        LiquidGlassIconButton(
            onClick = currentOnClick,
            backdrop = backdrop,
            modifier = modifier,
            enabled = enabled,
            shape = shape ?: shapes.shape,
            floating = false,
            containerColor = colors.containerColor,
            contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
            content = content,
        )
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val resolvedShape = shape ?: rememberPressMorphShape(interactionSource, 20.dp, 40.dp, enabled)
    FilledTonalIconButton(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier.expressivePressScale(interactionSource, enabled, scaleDown = 0.94f),
        enabled = enabled,
        colors = colors,
        shapes = IconButtonShapes(resolvedShape, resolvedShape),
        interactionSource = interactionSource,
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
    floatingGlass: Boolean = false,
    content: @Composable () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val tier = currentToolzVisualTier(preferFloatingGlass = floatingGlass)
    val backdrop = LocalLiquidGlassBackdrop.current

    if (tier == ToolzVisualTier.FloatingGlass && backdrop != null) {
        LiquidGlassIconButton(
            onClick = currentOnClick,
            backdrop = backdrop,
            modifier = modifier,
            enabled = enabled,
            shape = shape ?: shapes.shape,
            floating = true,
            containerColor = colors.containerColor,
            contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
            content = content,
        )
        return
    }

    if (tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current) {
        LiquidGlassIconButton(
            onClick = currentOnClick,
            backdrop = backdrop,
            modifier = modifier,
            enabled = enabled,
            shape = shape ?: shapes.shape,
            floating = false,
            containerColor = colors.containerColor,
            contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
            content = content,
        )
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val resolvedShape = shape ?: rememberPressMorphShape(interactionSource, 20.dp, 40.dp, enabled)
    FilledIconButton(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier.expressivePressScale(interactionSource, enabled, scaleDown = 0.94f),
        enabled = enabled,
        colors = colors,
        shapes = IconButtonShapes(resolvedShape, resolvedShape),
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
    floatingGlass: Boolean = false,
    content: @Composable () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val tier = currentToolzVisualTier(preferFloatingGlass = floatingGlass)
    val backdrop = LocalLiquidGlassBackdrop.current

    if (tier == ToolzVisualTier.FloatingGlass && backdrop != null) {
        LiquidGlassIconButton(
            onClick = currentOnClick,
            backdrop = backdrop,
            modifier = modifier,
            enabled = enabled,
            shape = shape ?: shapes.shape,
            floating = true,
            containerColor = colors.contentColor.copy(alpha = 0.12f),
            contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
            content = content,
        )
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val resolvedShape = shape ?: rememberPressMorphShape(interactionSource, 20.dp, 40.dp, enabled)
    OutlinedIconButton(
        onClick = {
            haptic.click()
            currentOnClick()
        },
        modifier = modifier.expressivePressScale(interactionSource, enabled, scaleDown = 0.94f),
        enabled = enabled,
        colors = colors,
        border = border,
        shapes = IconButtonShapes(resolvedShape, resolvedShape),
        interactionSource = interactionSource,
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
    val interactionSource = remember { MutableInteractionSource() }
    val tier = currentToolzVisualTier()
    val isDark = LocalIsDarkTheme.current
    val useInlineGlass = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
    val morphedShape = rememberToggleShape(checked, interactionSource, enabled, uncheckedCorner = 20.dp, checkedCorner = 12.dp, height = 40.dp)

    val animTint by animateColorAsState(
        targetValue = if (checked) {
            glassSurfaceTint(colors.checkedContainerColor, 0.78f, 0.92f, 2.25f)
        } else {
            glassSurfaceTint(colors.containerColor, 0.50f, 0.72f, 1.55f)
        },
        animationSpec = ToolzSurfaceTokens.colorSpec(),
        label = "tonalIconToggleTint",
    )
    val effectiveColors = if (useInlineGlass) {
        colors.copy(containerColor = Color.Transparent, checkedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val toggleGlassMod = if (useInlineGlass) {
        Modifier.materialGlassSurface(
            shape = morphedShape,
            tint = animTint,
            rimStrength = if (checked) 0.34f else if (isDark) 0.24f else 0.30f,
            bevelScale = 0.66f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
            fastMode = true,
        )
    } else Modifier

    FilledTonalIconToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier
            .expressivePressScale(interactionSource, enabled, scaleDown = 0.94f)
            .then(toggleGlassMod),
        enabled = enabled,
        colors = effectiveColors,
        shapes = IconToggleButtonShapes(morphedShape, morphedShape, morphedShape),
        interactionSource = interactionSource,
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
    val interactionSource = remember { MutableInteractionSource() }
    val tier = currentToolzVisualTier()
    val isDark = LocalIsDarkTheme.current
    val useInlineGlass = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
    val morphedShape = rememberToggleShape(checked, interactionSource, enabled, uncheckedCorner = 20.dp, checkedCorner = 12.dp, height = 40.dp)

    val animTint by animateColorAsState(
        targetValue = if (checked) {
            glassSurfaceTint(colors.checkedContainerColor, 0.78f, 0.92f, 2.25f)
        } else {
            glassSurfaceTint(colors.containerColor, 0.50f, 0.72f, 1.55f)
        },
        animationSpec = ToolzSurfaceTokens.colorSpec(),
        label = "filledIconToggleTint",
    )
    val effectiveColors = if (useInlineGlass) {
        colors.copy(containerColor = Color.Transparent, checkedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val toggleGlassMod = if (useInlineGlass) {
        Modifier.materialGlassSurface(
            shape = morphedShape,
            tint = animTint,
            rimStrength = if (checked) 0.34f else if (isDark) 0.24f else 0.30f,
            bevelScale = 0.66f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
            fastMode = true,
        )
    } else Modifier

    FilledIconToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier
            .expressivePressScale(interactionSource, enabled, scaleDown = 0.94f)
            .then(toggleGlassMod),
        enabled = enabled,
        colors = effectiveColors,
        shapes = IconToggleButtonShapes(morphedShape, morphedShape, morphedShape),
        interactionSource = interactionSource,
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
    val tier = currentToolzVisualTier()
    val isDark = LocalIsDarkTheme.current
    val useInlineGlass = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
    val morphedShape = rememberToggleShape(checked, interactionSource, enabled, uncheckedCorner = 20.dp, checkedCorner = 12.dp, height = 40.dp)

    val animTint by animateColorAsState(
        targetValue = if (checked) {
            glassSurfaceTint(colors.checkedContainerColor, 0.78f, 0.92f, 2.25f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.36f else 0.46f)
        },
        animationSpec = ToolzSurfaceTokens.colorSpec(),
        label = "outlinedIconToggleTint",
    )
    val effectiveColors = if (useInlineGlass) {
        colors.copy(containerColor = Color.Transparent, checkedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
    } else colors
    val toggleGlassMod = if (useInlineGlass) {
        Modifier.materialGlassSurface(
            shape = morphedShape,
            tint = animTint,
            rimStrength = if (checked) 0.32f else if (isDark) 0.22f else 0.28f,
            bevelScale = 0.65f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
            fastMode = true,
        )
    } else Modifier

    OutlinedIconToggleButton(
        checked = checked,
        onCheckedChange = {
            haptic.tick()
            currentOnCheckedChange(it)
        },
        modifier = modifier
            .expressivePressScale(interactionSource, enabled, scaleDown = 0.94f)
            .then(toggleGlassMod),
        enabled = enabled,
        colors = effectiveColors,
        shapes = IconToggleButtonShapes(morphedShape, morphedShape, morphedShape),
        border = if (checked && useInlineGlass) null else border,
        interactionSource = interactionSource,
        content = content,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Filter Chip / Split Button / Text Button / Press Scale
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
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
    val tier = currentToolzVisualTier()
    val backdrop = LocalLiquidGlassBackdrop.current

    if (tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current) {
        val haptic = rememberToolzHapticFeedback()
        val currentOnClick by rememberUpdatedState(onClick)
        LiquidGlassChip(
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

    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val resolvedInteractionSource = interactionSource ?: remember { MutableInteractionSource() }
    val scale by animateFloatAsState(
        targetValue = if (resolvedInteractionSource.collectIsPressedAsState().value && !isToolzReducedMotion()) 0.96f else 1f,
        animationSpec = ToolzSurfaceTokens.pressSpec(),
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
        elevation = if (tier == ToolzVisualTier.Performance) null else elevation,
        border = border ?: if (!selected && tier == ToolzVisualTier.Performance) ToolzSurfaceTokens.performanceCardBorder() else null,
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

    val tier = currentToolzVisualTier(preferFloatingGlass = floatingGlass)
    val backdrop = LocalLiquidGlassBackdrop.current
    if (tier == ToolzVisualTier.FloatingGlass && backdrop != null) {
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

    val useInlineGlass = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
    val isDark = LocalIsDarkTheme.current
    val baseButtonColors = ButtonDefaults.buttonColors()
    val leadingShapes = SplitButtonDefaults.leadingButtonShapesFor(SplitButtonDefaults.SmallContainerHeight)
    val trailingShapes = SplitButtonDefaults.trailingButtonShapesFor(SplitButtonDefaults.SmallContainerHeight)
    val splitColors = if (useInlineGlass) {
        baseButtonColors.copy(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
        )
    } else baseButtonColors

    SplitButtonLayout(
        modifier = modifier,
        leadingButton = {
            val leadingGlass = if (useInlineGlass) {
                Modifier.materialGlassSurface(
                    shape = leadingShapes.shape,
                    tint = if (enabled) glassSurfaceTint(baseButtonColors.containerColor, minAlpha = 0.78f, maxAlpha = 0.92f, multiplier = 2.3f)
                    else baseButtonColors.disabledContainerColor.copy(alpha = 0.35f),
                    rimStrength = if (isDark) 0.30f else 0.38f,
                    bevelScale = 0.68f,
                    fallbackBackingColor = baseButtonColors.containerColor,
                    fastMode = true,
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
                        fontWeight = FontWeight.SemiBold,
                    ),
                ) {
                    label()
                }
            }
        },
        trailingButton = {
            val trailingShape = if (expanded) (trailingShapes.checkedShape ?: trailingShapes.shape) else trailingShapes.shape
            val trailingGlass = if (useInlineGlass) {
                Modifier.materialGlassSurface(
                    shape = trailingShape,
                    tint = if (enabled) glassSurfaceTint(baseButtonColors.containerColor, minAlpha = 0.78f, maxAlpha = 0.92f, multiplier = 2.3f)
                    else baseButtonColors.disabledContainerColor.copy(alpha = 0.35f),
                    rimStrength = if (isDark) 0.30f else 0.38f,
                    bevelScale = 0.68f,
                    fallbackBackingColor = baseButtonColors.containerColor,
                    fastMode = true,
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
                    animationSpec = ToolzSurfaceTokens.morphSpec(),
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
    scaleDown: Float = 0.96f,
): Modifier {
    val noMotion = isToolzReducedMotion()
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed && !noMotion) scaleDown else 1f,
        animationSpec = ToolzSurfaceTokens.pressSpec(),
        label = "expressivePressScale",
    )

    return graphicsLayer {
        scaleX = scale
        scaleY = scale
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
        modifier = modifier.expressivePressScale(interactionSource, enabled, scaleDown = 0.96f),
        enabled = enabled,
        colors = colors,
        shapes = if (shape != null) ButtonShapes(shape, shape) else shapes,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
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
            ToolzExpressiveButton(onClick = {}) { Text("Expressive Button") }
            ToolzOutlinedExpressiveButton(onClick = {}) { Text("Outlined Expressive") }
            ToolzTonalExpressiveButton(onClick = {}) { Text("Tonal Expressive") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolzExpressiveIconButton(onClick = {}) { Icon(Icons.Rounded.Save, null) }
                var checked by remember { mutableStateOf(true) }
                ToolzExpressiveIconToggleButton(checked = checked, onCheckedChange = { checked = it }) {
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
                label = { Text("Save") },
            )
        }
    }
}
