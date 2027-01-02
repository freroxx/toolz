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

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.components.GlassMediaControls
import com.frerox.toolz.ui.liquidglass.components.GlassRadialMenu
import com.frerox.toolz.ui.liquidglass.components.GlassRadialMenuItem
import com.frerox.toolz.ui.liquidglass.components.GlassRadialMenuState
import com.frerox.toolz.ui.liquidglass.engine.materialGlassSurface
import com.frerox.toolz.ui.liquidglass.glassSurfaceTint
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode

/**
 * Dual-mode media transport controls:
 * - Liquid Glass active inside a [GlassScope]: renders MaterialGlass
 *   [GlassMediaControls] with travel-bell merge and actor/reactor press trade.
 * - Standard / performance mode: renders morphing M3 Expressive icon buttons
 *   (pill while paused, rounded rect while playing).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveMediaControls(
    playing: Boolean,
    onPlayingChange: (Boolean) -> Unit,
    onLeadingAction: () -> Unit,
    onTrailingAction: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector = Icons.Filled.Replay10,
    leadingContentDescription: String = "Replay 10 seconds",
    trailingIcon: ImageVector = Icons.Filled.Forward10,
    trailingContentDescription: String = "Forward 10 seconds",
    alwaysShowSideButtons: Boolean = true,
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    val glassScope = LocalLiquidGlassBackdrop.current
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val performanceMode = LocalPerformanceMode.current || LocalLiquidGlassConfig.current.performanceMode

    if (liquidGlass && glassScope != null && !performanceMode) {
        with(glassScope) {
            GlassMediaControls(
                playing = playing,
                onPlayingChange = onPlayingChange,
                onLeadingAction = onLeadingAction,
                onTrailingAction = onTrailingAction,
                modifier = modifier,
                leadingIcon = leadingIcon,
                leadingContentDescription = leadingContentDescription,
                trailingIcon = trailingIcon,
                trailingContentDescription = trailingContentDescription,
                alwaysShowSideButtons = alwaysShowSideButtons,
            )
        }
        return
    }

    val haptic = rememberToolzHapticFeedback()
    val playCorner by animateDpAsState(
        targetValue = if (playing) 24.dp else 44.dp,
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "mediaPlayCorner",
    )
    val playColor by animateColorAsState(
        targetValue = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "mediaPlayColor",
    )
    val playContentColor by animateColorAsState(
        targetValue = if (playing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "mediaPlayContentColor",
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalIconButton(
            onClick = {
                haptic.click()
                onLeadingAction()
            },
            modifier = Modifier.size(width = 56.dp, height = 72.dp),
            shapes = IconButtonDefaults.shapes(),
        ) {
            Icon(leadingIcon, contentDescription = leadingContentDescription, modifier = Modifier.size(28.dp))
        }

        FilledIconButton(
            onClick = {
                haptic.tick()
                onPlayingChange(!playing)
            },
            modifier = Modifier.size(width = 104.dp, height = 72.dp),
            shape = RoundedCornerShape(playCorner),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = playColor,
                contentColor = playContentColor,
            ),
        ) {
            Crossfade(
                targetState = playing,
                animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "mediaPlayPauseIcon",
            ) { isPlaying ->
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        FilledTonalIconButton(
            onClick = {
                haptic.click()
                onTrailingAction()
            },
            modifier = Modifier.size(width = 56.dp, height = 72.dp),
            shapes = IconButtonDefaults.shapes(),
        ) {
            Icon(trailingIcon, contentDescription = trailingContentDescription, modifier = Modifier.size(28.dp))
        }
    }
}

/**
 * Dual-mode contextual radial menu: MaterialGlass fan-out inside a [GlassScope]
 * when glass is enabled, or accessible M3 [DropdownMenu] fallback otherwise.
 */
@Composable
fun ExpressiveRadialActionMenu(
    state: GlassRadialMenuState,
    items: List<GlassRadialMenuItem>,
    modifier: Modifier = Modifier,
    lifted: @Composable (key: Any) -> Unit,
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    val glassScope = LocalLiquidGlassBackdrop.current
    val performanceMode = LocalPerformanceMode.current || LocalLiquidGlassConfig.current.performanceMode

    if (liquidGlass && glassScope != null && !performanceMode) {
        with(glassScope) {
            GlassRadialMenu(
                state = state,
                items = items,
                modifier = modifier,
                lifted = lifted,
            )
        }
    } else if (state.isOpen) {
        DropdownMenu(
            expanded = true,
            onDismissRequest = { state.dismiss() },
        ) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.label) },
                    leadingIcon = { Icon(item.icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
                    onClick = {
                        state.dismiss()
                        item.onClick()
                    },
                )
            }
        }
    }
}

/**
 * Material 3 Expressive PullToRefreshBox mirroring meticha/material-3-expressive-catalog
 * using [PullToRefreshDefaults.LoadingIndicator].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressivePullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            if (noMotion) {
                PullToRefreshDefaults.Indicator(
                    state = state,
                    isRefreshing = isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            } else {
                PullToRefreshDefaults.LoadingIndicator(
                    state = state,
                    isRefreshing = isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        },
        content = content,
    )
}

/**
 * Shape-morphing M3 Expressive filter chip (rounds to pill when unselected,
 * squishes to expressive rounded rect when selected).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveShapeMorphChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val haptic = rememberToolzHapticFeedback()
    val corner by animateDpAsState(
        targetValue = if (selected) 10.dp else 20.dp,
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "shapeMorphChipCorner",
    )
    val chipShape = RoundedCornerShape(corner)
    val tier = currentToolzVisualTier()
    val glassActive = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current
    FilterChip(
        selected = selected,
        onClick = {
            haptic.tick()
            onClick()
        },
        label = { Text(label) },
        modifier = modifier.then(
            if (glassActive) {
                Modifier.materialGlassSurface(
                    shape = chipShape,
                    tint = if (selected) {
                        glassSurfaceTint(MaterialTheme.colorScheme.secondaryContainer, 0.72f, 0.88f, 2.15f)
                    } else {
                        glassSurfaceTint(MaterialTheme.colorScheme.surfaceContainerHigh, 0.52f, 0.78f, 1.65f)
                    },
                    rimStrength = if (selected) 0.34f else 0.24f,
                    bevelScale = 0.65f,
                    fallbackBackingColor = MaterialTheme.colorScheme.surface,
                    fastMode = true,
                )
            } else Modifier
        ),
        enabled = enabled,
        leadingIcon = leadingIcon,
        shape = chipShape,
        border = if (glassActive || selected) null else ToolzSurfaceTokens.performanceCardBorder(),
        colors = if (glassActive) {
            androidx.compose.material3.FilterChipDefaults.filterChipColors(
                containerColor = Color.Transparent,
                selectedContainerColor = Color.Transparent,
            )
        } else {
            androidx.compose.material3.FilterChipDefaults.filterChipColors()
        },
    )
}

/**
 * Unified Empty / Loading / Error state surface naming cause and next action.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveStateSurface(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isLoading: Boolean = false,
    isError: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val containerColor: Color = if (isError) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor: Color = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val tier = currentToolzVisualTier()
    val glassActive = tier == ToolzVisualTier.InlineGlass && !LocalInsideGlassSurface.current

    Surface(
        modifier = modifier.fillMaxWidth().then(
            if (glassActive) {
                Modifier.materialGlassSurface(
                    shape = MaterialTheme.shapes.large,
                    tint = glassSurfaceTint(containerColor, 0.58f, 0.84f, 1.85f),
                    rimStrength = 0.28f,
                    bevelScale = 0.72f,
                    fallbackBackingColor = MaterialTheme.colorScheme.surface,
                    fastMode = true,
                )
            } else Modifier
        ),
        shape = MaterialTheme.shapes.large,
        color = if (glassActive) Color.Transparent else containerColor,
        contentColor = contentColor,
        border = if (glassActive) null else ToolzSurfaceTokens.performanceCardBorder(),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalInsideGlassSurface provides true) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isLoading) {
                    if (noMotion) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                    } else {
                        ExpressiveContainedLoadingIndicator(modifier = Modifier.size(44.dp))
                    }
                } else if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                )
                if (actionLabel != null && onAction != null && !isLoading) {
                    Spacer(Modifier.height(4.dp))
                    ToolzExpressiveButton(onClick = onAction) {
                        Text(actionLabel)
                    }
                }
            }
        }
    }
}
