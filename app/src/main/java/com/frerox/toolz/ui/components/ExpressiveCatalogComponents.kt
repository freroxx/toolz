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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.BottomAppBarDefaults
import androidx.compose.material3.BottomAppBarScrollBehavior
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FlexibleBottomAppBar
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeExtendedFloatingActionButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFloatingActionButton
import androidx.compose.material3.ModalWideNavigationRail
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailState
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.components.GlassButtonSize
import com.frerox.toolz.ui.liquidglass.components.GlassHorizontalFloatingToolbar
import com.frerox.toolz.ui.liquidglass.components.GlassSplitButton
import com.frerox.toolz.ui.liquidglass.components.GlassSplitButtonDefaults
import com.frerox.toolz.ui.liquidglass.engine.materialGlassSurface
import com.frerox.toolz.ui.liquidglass.glassSurfaceTint
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────────────────────
// Bottom App Bars (m3-expressive-catalog: BottomAppBarExpressiveFAB + V1–V4)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Tracks whether a [LazyListState] is scrolling toward the start of the list.
 * Matches `m3-expressive-catalog`'s scroll-hide bottom bar behavior cleanly.
 */
@Composable
fun LazyListState.rememberIsScrollingUp(): Boolean {
    var previousIndex by remember(this) { mutableIntStateOf(firstVisibleItemIndex) }
    var previousScrollOffset by remember(this) { mutableIntStateOf(firstVisibleItemScrollOffset) }
    return remember(this) {
        derivedStateOf {
            val scrollingUp = if (previousIndex != firstVisibleItemIndex) {
                firstVisibleItemIndex < previousIndex
            } else {
                firstVisibleItemScrollOffset <= previousScrollOffset
            }
            previousIndex = firstVisibleItemIndex
            previousScrollOffset = firstVisibleItemScrollOffset
            scrollingUp
        }
    }.value
}

@Composable
fun ExpressiveBottomAppBarWithFab(
    visible: Boolean,
    actions: @Composable RowScope.() -> Unit,
    fabIcon: ImageVector,
    fabContentDescription: String,
    onFabClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    fabShape: Shape = RoundedCornerShape(18.dp),
) {
    val haptic = rememberToolzHapticFeedback()
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val glassActive = LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !LocalLiquidGlassConfig.current.performanceMode
    val interactionSource = remember { MutableInteractionSource() }

    AnimatedVisibility(
        visible = visible,
        enter = if (noMotion) androidx.compose.animation.fadeIn(tween(1)) else slideInVertically(initialOffsetY = { it }, animationSpec = tween(260)),
        exit = if (noMotion) androidx.compose.animation.fadeOut(tween(1)) else slideOutVertically(targetOffsetY = { it }, animationSpec = tween(220)),
        modifier = modifier,
    ) {
        BottomAppBar(
            actions = actions,
            containerColor = if (glassActive) Color.Transparent else containerColor,
            contentColor = contentColor,
            modifier = if (glassActive) {
                Modifier.materialGlassSurface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    tint = glassSurfaceTint(containerColor, minAlpha = 0.62f, maxAlpha = 0.86f, multiplier = 1.9f),
                    rimStrength = 0.30f,
                    bevelScale = 0.72f,
                    fallbackBackingColor = MaterialTheme.colorScheme.surface,
                    fastMode = true,
                )
            } else Modifier,
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        haptic.click()
                        onFabClick()
                    },
                    shape = fabShape,
                    interactionSource = interactionSource,
                    modifier = Modifier.expressivePressScale(interactionSource),
                ) {
                    Icon(imageVector = fabIcon, contentDescription = fabContentDescription)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveFlexibleBottomAppBarVariant(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = BottomAppBarDefaults.FlexibleFixedHorizontalArrangement,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    scrollBehavior: BottomAppBarScrollBehavior? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable RowScope.() -> Unit,
) {
    val glassActive = LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !LocalLiquidGlassConfig.current.performanceMode
    FlexibleBottomAppBar(
        modifier = modifier.then(
            if (glassActive) {
                Modifier.materialGlassSurface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    tint = glassSurfaceTint(containerColor, minAlpha = 0.62f, maxAlpha = 0.86f, multiplier = 1.9f),
                    rimStrength = 0.30f,
                    bevelScale = 0.72f,
                    fallbackBackingColor = MaterialTheme.colorScheme.surface,
                    fastMode = true,
                )
            } else Modifier,
        ),
        containerColor = if (glassActive) Color.Transparent else containerColor,
        contentColor = contentColor,
        horizontalArrangement = horizontalArrangement,
        contentPadding = contentPadding,
        scrollBehavior = scrollBehavior,
        content = content,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// FAB Family (m3-expressive-catalog: LargeFabVariant1 & V2 + Medium/Large FAB)
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzMediumFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = contentColorFor(containerColor),
    content: @Composable () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    val glassActive = LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !LocalLiquidGlassConfig.current.performanceMode &&
        !LocalInsideGlassSurface.current
    val fabShape = RoundedCornerShape(20.dp)
    MediumFloatingActionButton(
        onClick = {
            if (enabled) {
                haptic.click()
                onClick()
            }
        },
        modifier = modifier
            .expressivePressScale(interactionSource, enabled, scaleDown = 0.95f)
            .then(
                if (glassActive) {
                    Modifier.materialGlassSurface(
                        shape = fabShape,
                        tint = glassSurfaceTint(containerColor, 0.80f, 0.92f, 2.25f),
                        rimStrength = 0.34f,
                        bevelScale = 0.74f,
                        fallbackBackingColor = containerColor,
                        fastMode = true,
                    )
                } else Modifier,
            ),
        shape = fabShape,
        containerColor = if (glassActive) Color.Transparent else containerColor,
        contentColor = contentColor,
        interactionSource = interactionSource,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzLargeFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = contentColorFor(containerColor),
    content: @Composable () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    val glassActive = LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !LocalLiquidGlassConfig.current.performanceMode &&
        !LocalInsideGlassSurface.current
    val fabShape = RoundedCornerShape(28.dp)
    LargeFloatingActionButton(
        onClick = {
            if (enabled) {
                haptic.click()
                onClick()
            }
        },
        modifier = modifier
            .expressivePressScale(interactionSource, enabled, scaleDown = 0.95f)
            .then(
                if (glassActive) {
                    Modifier.materialGlassSurface(
                        shape = fabShape,
                        tint = glassSurfaceTint(containerColor, 0.80f, 0.92f, 2.25f),
                        rimStrength = 0.36f,
                        bevelScale = 0.78f,
                        fallbackBackingColor = containerColor,
                        fastMode = true,
                    )
                } else Modifier,
            ),
        shape = fabShape,
        containerColor = if (glassActive) Color.Transparent else containerColor,
        contentColor = contentColor,
        interactionSource = interactionSource,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzCollapsibleLargeExtendedFab(
    expanded: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    text: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = contentColorFor(containerColor),
) {
    val haptic = rememberToolzHapticFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    LargeExtendedFloatingActionButton(
        text = text,
        icon = icon,
        onClick = {
            if (enabled) {
                haptic.click()
                onClick()
            }
        },
        expanded = expanded,
        modifier = modifier.expressivePressScale(interactionSource, enabled),
        containerColor = containerColor,
        contentColor = contentColor,
        interactionSource = interactionSource,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Wide Navigation Rails (m3-expressive-catalog: WideNavigationRail + Modal)
// ─────────────────────────────────────────────────────────────────────────────

@Immutable
data class ExpressiveRailDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzWideNavigationRail(
    destinations: List<ExpressiveRailDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    state: WideNavigationRailState = rememberWideNavigationRailState(),
    windowInsets: WindowInsets = WideNavigationRailDefaults.windowInsets,
) {
    val scope = rememberCoroutineScope()
    val haptic = rememberToolzHapticFeedback()
    val glassActive = LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !LocalLiquidGlassConfig.current.performanceMode

    WideNavigationRail(
        state = state,
        windowInsets = windowInsets,
        colors = if (glassActive) {
            WideNavigationRailDefaults.colors(containerColor = Color.Transparent)
        } else {
            WideNavigationRailDefaults.colors()
        },
        modifier = modifier.then(
            if (glassActive) {
                Modifier.materialGlassSurface(
                    shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
                    tint = glassSurfaceTint(MaterialTheme.colorScheme.surfaceContainer, minAlpha = 0.62f, maxAlpha = 0.86f, multiplier = 1.9f),
                    rimStrength = 0.28f,
                    bevelScale = 0.72f,
                    fallbackBackingColor = MaterialTheme.colorScheme.surface,
                    fastMode = true,
                )
            } else Modifier,
        ),
        header = {
            IconButton(
                modifier = Modifier
                    .padding(start = 24.dp)
                    .semantics {
                        stateDescription = if (state.currentValue == WideNavigationRailValue.Expanded) {
                            "Expanded"
                        } else {
                            "Collapsed"
                        }
                    },
                onClick = {
                    haptic.tick()
                    scope.launch {
                        if (state.targetValue == WideNavigationRailValue.Expanded) {
                            state.collapse()
                        } else {
                            state.expand()
                        }
                    }
                },
            ) {
                Icon(
                    imageVector = if (state.targetValue == WideNavigationRailValue.Expanded) {
                        Icons.AutoMirrored.Rounded.MenuOpen
                    } else {
                        Icons.Rounded.Menu
                    },
                    contentDescription = if (state.targetValue == WideNavigationRailValue.Expanded) {
                        "Collapse rail"
                    } else {
                        "Expand rail"
                    },
                )
            }
        },
    ) {
        val railExpanded = state.targetValue == WideNavigationRailValue.Expanded
        destinations.forEachIndexed { index, dest ->
            val selected = selectedIndex == index
            WideNavigationRailItem(
                railExpanded = railExpanded,
                selected = selected,
                onClick = {
                    haptic.tick()
                    onSelect(index)
                },
                icon = {
                    Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = dest.label,
                    )
                },
                label = { Text(dest.label) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzModalWideNavigationRail(
    destinations: List<ExpressiveRailDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    state: WideNavigationRailState = rememberWideNavigationRailState(),
    hideOnCollapse: Boolean = false,
    expandedHeaderTopPadding: Dp = 64.dp,
    windowInsets: WindowInsets = WideNavigationRailDefaults.windowInsets,
) {
    val scope = rememberCoroutineScope()
    val haptic = rememberToolzHapticFeedback()
    ModalWideNavigationRail(
        modifier = modifier,
        state = state,
        hideOnCollapse = hideOnCollapse,
        expandedHeaderTopPadding = expandedHeaderTopPadding,
        windowInsets = windowInsets,
        header = {
            if (!hideOnCollapse) {
                IconButton(
                    modifier = Modifier
                        .padding(start = 24.dp)
                        .semantics {
                            stateDescription = if (state.currentValue == WideNavigationRailValue.Expanded) {
                                "Expanded"
                            } else {
                                "Collapsed"
                            }
                        },
                    onClick = {
                        haptic.tick()
                        scope.launch {
                            if (state.targetValue == WideNavigationRailValue.Expanded) {
                                state.collapse()
                            } else {
                                state.expand()
                            }
                        }
                    },
                ) {
                    Icon(
                        imageVector = if (state.targetValue == WideNavigationRailValue.Expanded) {
                            Icons.AutoMirrored.Rounded.MenuOpen
                        } else {
                            Icons.Rounded.Menu
                        },
                        contentDescription = if (state.targetValue == WideNavigationRailValue.Expanded) {
                            "Collapse rail"
                        } else {
                            "Expand rail"
                        },
                    )
                }
            }
        },
    ) {
        val railExpanded = hideOnCollapse || state.targetValue == WideNavigationRailValue.Expanded
        destinations.forEachIndexed { index, dest ->
            val selected = selectedIndex == index
            WideNavigationRailItem(
                railExpanded = railExpanded,
                selected = selected,
                onClick = {
                    haptic.tick()
                    onSelect(index)
                    if (hideOnCollapse) {
                        scope.launch { state.collapse() }
                    }
                },
                icon = {
                    Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = dest.label,
                    )
                },
                label = { Text(dest.label) },
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Split Button Variants (m3-expressive-catalog: SplitButtonVariant1–V3)
// ─────────────────────────────────────────────────────────────────────────────

enum class ExpressiveSplitButtonStyle { Filled, Tonal, Outlined, Elevated }

@Immutable
data class ExpressiveSplitMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val trailingText: String? = null,
    val dividerAbove: Boolean = false,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveSplitButtonStyled(
    onClick: () -> Unit,
    menuItems: List<ExpressiveSplitMenuItem>,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    style: ExpressiveSplitButtonStyle = ExpressiveSplitButtonStyle.Filled,
    containerHeight: Dp = SplitButtonDefaults.SmallContainerHeight,
    enabled: Boolean = true,
    floatingGlass: Boolean = false,
) {
    val haptic = rememberToolzHapticFeedback()
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    var expanded by remember { mutableStateOf(false) }

    val liquidGlass = LocalLiquidGlassEnabled.current
    val backdrop = LocalLiquidGlassBackdrop.current
    val glassActive = liquidGlass && !LocalPerformanceMode.current && !LocalLiquidGlassConfig.current.performanceMode

    Box(modifier = modifier) {
        if (floatingGlass && glassActive && backdrop != null) {
            val glassSize = when {
                containerHeight <= 34.dp -> GlassButtonSize.ExtraSmall
                containerHeight <= 44.dp -> GlassButtonSize.Small
                containerHeight <= 64.dp -> GlassButtonSize.Medium
                containerHeight <= 104.dp -> GlassButtonSize.Large
                else -> GlassButtonSize.ExtraLarge
            }
            val colors = when (style) {
                ExpressiveSplitButtonStyle.Elevated -> GlassSplitButtonDefaults.elevatedColors()
                else -> GlassSplitButtonDefaults.primaryColors()
            }
            with(backdrop) {
                GlassSplitButton(
                    onLeadingClick = {
                        haptic.click()
                        onClick()
                    },
                    checked = expanded,
                    onCheckedChange = { expanded = it },
                    enabled = enabled,
                    size = glassSize,
                    colors = colors,
                ) {
                    if (leadingIcon != null) {
                        Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(glassSize.leadingIconSize))
                    }
                    Text(label)
                }
            }
        } else {
            val leadingShapes = SplitButtonDefaults.leadingButtonShapesFor(containerHeight)
            val trailingShapes = SplitButtonDefaults.trailingButtonShapesFor(containerHeight)
            val leadingPadding = SplitButtonDefaults.leadingButtonContentPaddingFor(containerHeight)
            val trailingPadding = SplitButtonDefaults.trailingButtonContentPaddingFor(containerHeight)
            val leadingIconSize = SplitButtonDefaults.leadingButtonIconSizeFor(containerHeight)
            val trailingIconSize = SplitButtonDefaults.trailingButtonIconSizeFor(containerHeight)
            val rotation by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                label = "styledSplitChevron",
            )
            val leadingContent: @Composable RowScope.() -> Unit = {
                if (leadingIcon != null) {
                    Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(leadingIconSize))
                    if (label.isNotEmpty()) Spacer(Modifier.size(ButtonDefaults.iconSpacingFor(containerHeight)))
                }
                if (label.isNotEmpty()) {
                    Text(label, style = ButtonDefaults.textStyleFor(containerHeight))
                }
            }
            val trailingContent: @Composable RowScope.() -> Unit = {
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse menu" else "Expand menu",
                    modifier = Modifier
                        .size(trailingIconSize)
                        .graphicsLayer { rotationZ = rotation },
                )
            }
            val trailingMod = Modifier
                .heightIn(containerHeight)
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            val leadingMod = Modifier.heightIn(containerHeight)

            SplitButtonLayout(
                leadingButton = {
                    when (style) {
                        ExpressiveSplitButtonStyle.Filled -> SplitButtonDefaults.LeadingButton(
                            onClick = { haptic.click(); onClick() },
                            modifier = leadingMod,
                            enabled = enabled,
                            shapes = leadingShapes,
                            contentPadding = leadingPadding,
                            content = leadingContent,
                        )
                        ExpressiveSplitButtonStyle.Tonal -> SplitButtonDefaults.TonalLeadingButton(
                            onClick = { haptic.click(); onClick() },
                            modifier = leadingMod,
                            enabled = enabled,
                            shapes = leadingShapes,
                            contentPadding = leadingPadding,
                            content = leadingContent,
                        )
                        ExpressiveSplitButtonStyle.Outlined -> SplitButtonDefaults.OutlinedLeadingButton(
                            onClick = { haptic.click(); onClick() },
                            modifier = leadingMod,
                            enabled = enabled,
                            shapes = leadingShapes,
                            contentPadding = leadingPadding,
                            content = leadingContent,
                        )
                        ExpressiveSplitButtonStyle.Elevated -> SplitButtonDefaults.ElevatedLeadingButton(
                            onClick = { haptic.click(); onClick() },
                            modifier = leadingMod,
                            enabled = enabled,
                            shapes = leadingShapes,
                            contentPadding = leadingPadding,
                            content = leadingContent,
                        )
                    }
                },
                trailingButton = {
                    when (style) {
                        ExpressiveSplitButtonStyle.Filled -> SplitButtonDefaults.TrailingButton(
                            checked = expanded,
                            onCheckedChange = { haptic.tick(); expanded = it },
                            modifier = trailingMod,
                            enabled = enabled,
                            shapes = trailingShapes,
                            contentPadding = trailingPadding,
                            content = trailingContent,
                        )
                        ExpressiveSplitButtonStyle.Tonal -> SplitButtonDefaults.TonalTrailingButton(
                            checked = expanded,
                            onCheckedChange = { haptic.tick(); expanded = it },
                            modifier = trailingMod,
                            enabled = enabled,
                            shapes = trailingShapes,
                            contentPadding = trailingPadding,
                            content = trailingContent,
                        )
                        ExpressiveSplitButtonStyle.Outlined -> SplitButtonDefaults.OutlinedTrailingButton(
                            checked = expanded,
                            onCheckedChange = { haptic.tick(); expanded = it },
                            modifier = trailingMod,
                            enabled = enabled,
                            shapes = trailingShapes,
                            contentPadding = trailingPadding,
                            content = trailingContent,
                        )
                        ExpressiveSplitButtonStyle.Elevated -> SplitButtonDefaults.ElevatedTrailingButton(
                            checked = expanded,
                            onCheckedChange = { haptic.tick(); expanded = it },
                            modifier = trailingMod,
                            enabled = enabled,
                            shapes = trailingShapes,
                            contentPadding = trailingPadding,
                            content = trailingContent,
                        )
                    }
                },
            )
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            menuItems.forEach { item ->
                if (item.dividerAbove) HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(item.label) },
                    leadingIcon = item.icon?.let { icon -> { Icon(icon, contentDescription = null) } },
                    trailingIcon = item.trailingText?.let { txt -> { Text(txt, style = MaterialTheme.typography.labelSmall) } },
                    onClick = {
                        haptic.click()
                        expanded = false
                        item.onClick()
                    },
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Progress Indicators (m3-expressive-catalog: thick circular wavy + determinate)
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveThickWavyCircularProgressIndicator(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    strokeWidth: Dp = 8.dp,
    size: Dp = 52.dp,
) {
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val strokePx = with(LocalDensity.current) { strokeWidth.toPx() }
    val stroke = remember(strokePx) { Stroke(width = strokePx, cap = StrokeCap.Round) }
    if (noMotion) {
        CircularProgressIndicator(
            progress = progress,
            modifier = modifier.size(size),
            color = color,
            trackColor = trackColor,
            strokeWidth = strokeWidth,
            strokeCap = StrokeCap.Round,
        )
    } else {
        CircularWavyProgressIndicator(
            progress = progress,
            modifier = modifier.size(size),
            color = color,
            trackColor = trackColor,
            stroke = stroke,
            trackStroke = stroke,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzDeterminateLoadingIndicator(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    contained: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    if (noMotion) {
        CircularProgressIndicator(
            progress = progress,
            modifier = modifier,
            color = color,
            trackColor = containerColor,
            strokeCap = StrokeCap.Round,
        )
    } else if (contained) {
        ContainedLoadingIndicator(
            progress = progress,
            modifier = modifier,
            indicatorColor = color,
            containerColor = containerColor,
        )
    } else {
        LoadingIndicator(
            progress = progress,
            modifier = modifier,
            color = color,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Glass Floating Toolbar Bridge (MaterialGlass: GlassHorizontalFloatingToolbar)
// ─────────────────────────────────────────────────────────────────────────────

@Immutable
data class ExpressiveToolbarItem(
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val contentDescription: String,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzGlassFloatingToolbarBridge(
    items: List<ExpressiveToolbarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    fabIcon: ImageVector,
    fabContentDescription: String,
    onFabClick: () -> Unit,
    modifier: Modifier = Modifier,
    fabVisible: Boolean = true,
) {
    val backdrop = LocalLiquidGlassBackdrop.current
    val glassActive = LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !LocalLiquidGlassConfig.current.performanceMode &&
        backdrop != null

    if (glassActive) {
        with(backdrop) {
            GlassHorizontalFloatingToolbar(
                showFab = fabVisible,
                onFabClick = onFabClick,
                fabIcon = { Icon(fabIcon, contentDescription = fabContentDescription) },
                modifier = modifier,
            ) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    androidx.compose.material3.IconToggleButton(
                        checked = selected,
                        onCheckedChange = { onSelect(index) },
                    ) {
                        Icon(
                            imageVector = if (selected) item.selectedIcon else item.icon,
                            contentDescription = item.contentDescription,
                        )
                    }
                }
            }
        }
    } else {
        ToolzHorizontalFloatingToolbar(
            expanded = true,
            modifier = modifier,
            content = {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    androidx.compose.material3.IconToggleButton(
                        checked = selected,
                        onCheckedChange = { onSelect(index) },
                    ) {
                        Icon(
                            imageVector = if (selected) item.selectedIcon else item.icon,
                            contentDescription = item.contentDescription,
                        )
                    }
                }
                if (fabVisible) {
                    FloatingActionButton(
                        onClick = onFabClick,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(fabIcon, contentDescription = fabContentDescription)
                    }
                }
            },
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Expressive Color Role Preview (m3-expressive-catalog: ColorComposables)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ExpressiveColorRoleCard(
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            Triple("Primary", scheme.primaryContainer, scheme.onPrimaryContainer),
            Triple("Secondary", scheme.secondaryContainer, scheme.onSecondaryContainer),
            Triple("Tertiary", scheme.tertiaryContainer, scheme.onTertiaryContainer),
        ).forEach { (label, bg, fg) ->
            ExpressiveSurface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                color = bg,
                contentColor = fg,
                compactGlass = true,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .background(fg, RoundedCornerShape(5.dp)),
                    )
                    Text(label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
