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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.theme.ToolzTheme
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.frerox.toolz.ui.liquidglass.components.GlassButtonGroup
import com.frerox.toolz.ui.liquidglass.engine.materialGlassSurface
import com.frerox.toolz.ui.liquidglass.glassSurfaceTint

/**
 * Expressive Button Group with overflow support.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzExpressiveButtonGroup(
    modifier: Modifier = Modifier,
    content: ButtonGroupScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    ButtonGroup(
        modifier = modifier,
        overflowIndicator = { menuState ->
            FilledIconButton(
                onClick = {
                    haptic.tick()
                    menuState.show()
                },
                shapes = IconButtonDefaults.shapes(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More",
                )
            }
        },
        content = content
    )
}

/**
 * Connected Button Group for segmented controls with expressive shapes.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzConnectedButtonGroup(
    selectedIndex: Int,
    options: List<String>,
    onOptionSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    unCheckedIcons: List<ImageVector> = emptyList(),
    checkedIcons: List<ImageVector> = emptyList(),
    floatingGlass: Boolean = false,
) {
    val haptic = rememberToolzHapticFeedback()
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current
    val performanceMode = com.frerox.toolz.ui.theme.LocalPerformanceMode.current

    if (floatingGlass && liquidGlassEnabled && backdrop != null && !performanceMode && unCheckedIcons.isEmpty()) {
        with(backdrop) {
            GlassButtonGroup(
                selectedIndex = selectedIndex,
                options = options,
                onOptionSelected = onOptionSelected,
                modifier = modifier,
                enabled = enabled,
            )
        }
        return
    }
    
    Row(
        modifier = modifier.padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        options.forEachIndexed { index, label ->
            val interactionSource = remember { MutableInteractionSource() }
            val shapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            val checked = selectedIndex == index
            val scheme = MaterialTheme.colorScheme
            val useInlineGlass = liquidGlassEnabled && !performanceMode
            val noMotion = performanceMode || com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled()
            val targetTint = if (checked) {
                glassSurfaceTint(scheme.secondaryContainer, minAlpha = 0.68f, maxAlpha = 0.86f, multiplier = 2.0f)
            } else {
                glassSurfaceTint(scheme.surfaceContainerHigh, minAlpha = 0.38f, maxAlpha = 0.64f, multiplier = 1.35f)
            }
            val segmentTint by animateColorAsState(
                targetValue = targetTint,
                animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                label = "connectedSegTint",
            )
            val segmentRim by animateFloatAsState(
                targetValue = if (checked) 0.50f else 0.32f,
                animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                label = "connectedSegRim",
            )

            ToggleButton(
                checked = checked,
                onCheckedChange = {
                    if (it) {
                        haptic.tick()
                        onOptionSelected(index)
                    }
                },
                modifier = Modifier.weight(1f)
                    .expressivePressScale(interactionSource, enabled)
                    .then(
                        if (useInlineGlass) {
                            Modifier.materialGlassSurface(
                                shape = if (checked) shapes.checkedShape else shapes.shape,
                                tint = segmentTint,
                                rimStrength = segmentRim,
                                bevelScale = 0.82f,
                                fallbackBackingColor = scheme.surface,
                            )
                        } else Modifier
                    )
                    .semantics { role = Role.RadioButton },
                enabled = enabled,
                interactionSource = interactionSource,
                shapes = shapes,
                colors = if (useInlineGlass) {
                    ToggleButtonDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = scheme.onSurfaceVariant,
                        disabledContainerColor = Color.Transparent,
                        disabledContentColor = scheme.onSurfaceVariant.copy(alpha = 0.38f),
                        checkedContainerColor = Color.Transparent,
                        checkedContentColor = scheme.onSecondaryContainer,
                    )
                } else {
                    ToggleButtonDefaults.colors()
                },
            ) {
                val hasIcons = unCheckedIcons.size > index && checkedIcons.size > index
                if (hasIcons) {
                    Icon(
                        if (selectedIndex == index) checkedIcons[index] else unCheckedIcons[index],
                        contentDescription = label,
                    )
                    Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
                }
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Multi-select connected button group mirroring M3 Expressive toggle semantics.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzMultiSelectButtonGroup(
    checked: List<Boolean>,
    options: List<String>,
    onCheckedChange: (index: Int, checked: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    floatingGlass: Boolean = false,
) {
    val haptic = rememberToolzHapticFeedback()
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current
    val performanceMode = com.frerox.toolz.ui.theme.LocalPerformanceMode.current

    if (floatingGlass && liquidGlassEnabled && backdrop != null && !performanceMode) {
        with(backdrop) {
            GlassButtonGroup(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = modifier,
                enabled = enabled,
                role = Role.Checkbox,
            ) { idx ->
                Text(
                    text = options[idx],
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
        return
    }

    Row(
        modifier = modifier.padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, label ->
            val interactionSource = remember { MutableInteractionSource() }
            val shapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            val isChecked = checked.getOrElse(index) { false }
            val scheme = MaterialTheme.colorScheme
            val useInlineGlass = liquidGlassEnabled && !performanceMode
            val noMotion = performanceMode || com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled()
            val targetTint = if (isChecked) {
                glassSurfaceTint(scheme.secondaryContainer, minAlpha = 0.68f, maxAlpha = 0.86f, multiplier = 2.0f)
            } else {
                glassSurfaceTint(scheme.surfaceContainerHigh, minAlpha = 0.38f, maxAlpha = 0.64f, multiplier = 1.35f)
            }
            val segmentTint by animateColorAsState(
                targetValue = targetTint,
                animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                label = "multiSegTint",
            )
            val segmentRim by animateFloatAsState(
                targetValue = if (isChecked) 0.50f else 0.32f,
                animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                label = "multiSegRim",
            )
            ToggleButton(
                checked = isChecked,
                onCheckedChange = {
                    haptic.tick()
                    onCheckedChange(index, it)
                },
                modifier = Modifier
                    .weight(1f)
                    .expressivePressScale(interactionSource, enabled)
                    .then(
                        if (useInlineGlass) {
                            Modifier.materialGlassSurface(
                                shape = if (isChecked) shapes.checkedShape else shapes.shape,
                                tint = segmentTint,
                                rimStrength = segmentRim,
                                bevelScale = 0.82f,
                                fallbackBackingColor = scheme.surface,
                            )
                        } else Modifier
                    )
                    .semantics { role = Role.Checkbox },
                enabled = enabled,
                interactionSource = interactionSource,
                shapes = shapes,
                colors = if (useInlineGlass) {
                    ToggleButtonDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = scheme.onSurfaceVariant,
                        disabledContainerColor = Color.Transparent,
                        disabledContentColor = scheme.onSurfaceVariant.copy(alpha = 0.38f),
                        checkedContainerColor = Color.Transparent,
                        checkedContentColor = scheme.onSecondaryContainer,
                    )
                } else {
                    ToggleButtonDefaults.colors()
                },
            ) {
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExpressiveButtonGroupPreview() {
    ToolzTheme(dynamicColor = false) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ToolzExpressiveButtonGroup {
                clickableItem(onClick = {}, label = "Option 1")
                clickableItem(onClick = {}, label = "Option 2")
                clickableItem(onClick = {}, label = "Option 3")
            }

            var selectedIndex by remember { mutableIntStateOf(0) }
            ToolzConnectedButtonGroup(
                selectedIndex = selectedIndex,
                options = listOf("Search", "Settings", "Home"),
                unCheckedIcons = listOf(
                    Icons.Outlined.Search,
                    Icons.Outlined.Settings,
                    Icons.Outlined.Home
                ),
                checkedIcons = listOf(
                    Icons.Filled.Search,
                    Icons.Filled.Settings,
                    Icons.Filled.Home
                ),
                onOptionSelected = { selectedIndex = it }
            )
        }
    }
}
