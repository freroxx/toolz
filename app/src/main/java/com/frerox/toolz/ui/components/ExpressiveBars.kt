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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalShowTopAppBarDescriptions
import com.frerox.toolz.ui.theme.ToolzTheme

/**
 * Premium top app bar with dynamic scaling and expressive typography.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: (@Composable () -> Unit)? = null,
    navigationIcon: @Composable (() -> Unit) = {},
    actions: @Composable RowScope.() -> Unit = {},
    colors: TopAppBarColors = TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent,
        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(0.95f),
    ),
    scrollBehavior: TopAppBarScrollBehavior? = null,
    largeFlexible: Boolean = false,
    titleHorizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
) {
    val liquidGlass = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current
    val performanceMode = LocalPerformanceMode.current
    val collapsedFraction = scrollBehavior?.state?.collapsedFraction?.coerceIn(0f, 1f) ?: 0f
    val overlappedFraction = scrollBehavior?.state?.overlappedFraction?.coerceIn(0f, 1f) ?: 0f
    val scrollIntensity = maxOf(collapsedFraction, overlappedFraction)

    val effectiveColors = if (liquidGlass) {
        colors.copy(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
        )
    } else colors

    val glassModifier = if (liquidGlass && backdrop != null) {
        val barTint = MaterialTheme.colorScheme.surface.copy(
            alpha = 0.18f + 0.24f * scrollIntensity,
        )
        modifier.liquidGlassEffect(
            backdrop = backdrop,
            shape = RoundedCornerShape(0.dp),
            tint = barTint,
            refractionFactor = 0.55f,
            shadowRadius = 0.dp,
            innerGlow = false,
        )
    } else if (liquidGlass) {
        val barTint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
            alpha = 0.52f + 0.26f * scrollIntensity,
        )
        modifier.background(barTint)
    } else {
        modifier
    }

    if (largeFlexible) {
        Box(modifier = Modifier.fillMaxWidth()) {
            LargeFlexibleTopAppBar(
                title = title,
                modifier = glassModifier,
                subtitle = if (LocalShowTopAppBarDescriptions.current) subtitle else null,
                navigationIcon = navigationIcon,
                actions = actions,
                titleHorizontalAlignment = titleHorizontalAlignment,
                colors = effectiveColors,
                scrollBehavior = scrollBehavior,
            )
            if (liquidGlass && scrollIntensity > 0.02f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(Color.White.copy(alpha = 0.16f * scrollIntensity)),
                )
            }
        }
        return
    }

    val scaleTarget = if (performanceMode) {
        1f
    } else {
        1.05f + (1.0f - 1.05f) * collapsedFraction
    }
    val titleScale by animateFloatAsState(
        targetValue = scaleTarget,
        animationSpec = if (performanceMode) tween(120) else spring(
            dampingRatio = 0.85f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "expressiveTopBarScale",
    )

    val titleContent = @Composable {
        Column(
            horizontalAlignment = titleHorizontalAlignment,
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = titleScale
                        scaleY = titleScale
                        transformOrigin = if (titleHorizontalAlignment == Alignment.Start)
                            androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                        else
                            androidx.compose.ui.graphics.TransformOrigin.Center
                    },
            ) {
                title()
            }
            if (LocalShowTopAppBarDescriptions.current) {
                subtitle?.invoke()
            }
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        if (titleHorizontalAlignment == Alignment.CenterHorizontally) {
            CenterAlignedTopAppBar(
                modifier = glassModifier,
                title = titleContent,
                navigationIcon = navigationIcon,
                actions = actions,
                colors = effectiveColors,
                scrollBehavior = scrollBehavior,
            )
        } else {
            TopAppBar(
                modifier = glassModifier,
                title = titleContent,
                navigationIcon = navigationIcon,
                actions = actions,
                colors = effectiveColors,
                scrollBehavior = scrollBehavior,
            )
        }
        if (scrollIntensity > 0.02f) {
            val hairlineColor = if (liquidGlass) {
                Color.White.copy(alpha = 0.16f * scrollIntensity)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f * scrollIntensity)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(hairlineColor),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigationIcon: @Composable (() -> Unit) = {},
    actions: @Composable RowScope.() -> Unit = {},
    colors: TopAppBarColors = TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent,
        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(0.95f),
    ),
    scrollBehavior: TopAppBarScrollBehavior? = null,
    largeFlexible: Boolean = false,
    titleHorizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
) {
    ExpressiveTopAppBar(
        title = {
            Text(
                text = title,
                style = LocalTextStyle.current.copy(fontWeight = FontWeight.Black),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier,
        subtitle = subtitle?.let {
            {
                Text(
                    text = it,
                    style = LocalTextStyle.current.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        navigationIcon = navigationIcon,
        actions = actions,
        colors = colors,
        scrollBehavior = scrollBehavior,
        largeFlexible = largeFlexible,
        titleHorizontalAlignment = titleHorizontalAlignment,
    )
}

/**
 * Premium Horizontal Floating Toolbar using official Material 3 Expressive APIs.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzHorizontalFloatingToolbar(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    leadingContent: (@Composable RowScope.() -> Unit)? = null,
    trailingContent: (AppBarRowScope.() -> Unit)? = null,
    scrollBehavior: FloatingToolbarScrollBehavior? = null,
    onOverflowClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current

    val toolbarModifier = if (liquidGlassEnabled) {
        modifier.liquidGlassEffect(
            shape = RoundedCornerShape(32.dp),
        )
    } else modifier

    HorizontalFloatingToolbar(
        modifier = toolbarModifier,
        expanded = expanded,
        colors = FloatingToolbarColors(
            toolbarContainerColor = if (liquidGlassEnabled) Color.Transparent else containerColor,
            toolbarContentColor = contentColor,
            fabContainerColor = MaterialTheme.colorScheme.primaryContainer,
            fabContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        leadingContent = leadingContent,
        trailingContent = trailingContent?.let {
            {
                AppBarRow(
                    overflowIndicator = {
                        IconButton(onClick = { 
                            haptic.tick()
                            onOverflowClick?.invoke()
                        }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More")
                        }
                    }
                ) {
                    it()
                }
            }
        },
        scrollBehavior = scrollBehavior,
        content = content
    )
}

/**
 * Premium Vertical Floating Toolbar using official Material 3 Expressive APIs.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolzVerticalFloatingToolbar(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    leadingContent: (@Composable ColumnScope.() -> Unit)? = null,
    trailingContent: (AppBarColumnScope.() -> Unit)? = null,
    scrollBehavior: FloatingToolbarScrollBehavior? = null,
    onOverflowClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current

    val toolbarModifier = if (liquidGlassEnabled) {
        modifier.liquidGlassEffect(
            shape = RoundedCornerShape(32.dp),
        )
    } else modifier

    VerticalFloatingToolbar(
        modifier = toolbarModifier,
        expanded = expanded,
        colors = FloatingToolbarColors(
            toolbarContainerColor = if (liquidGlassEnabled) Color.Transparent else containerColor,
            toolbarContentColor = contentColor,
            fabContainerColor = MaterialTheme.colorScheme.primaryContainer,
            fabContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        leadingContent = leadingContent,
        trailingContent = trailingContent?.let {
            {
                AppBarColumn(
                    overflowIndicator = {
                        IconButton(onClick = { 
                            haptic.tick()
                            onOverflowClick?.invoke()
                        }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More")
                        }
                    }
                ) {
                    it()
                }
            }
        },
        scrollBehavior = scrollBehavior,
        content = content
    )
}

/**
 * Premium Flexible Bottom App Bar with expressive actions.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveFlexibleBottomAppBar(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    actions: AppBarRowScope.() -> Unit
) {
    val haptic = rememberToolzHapticFeedback()
    FlexibleBottomAppBar(
        modifier = modifier,
        containerColor = containerColor,
        contentColor = contentColor,
        contentPadding = contentPadding,
        horizontalArrangement = BottomAppBarDefaults.FlexibleFixedHorizontalArrangement,
    ) {
        AppBarRow(
            overflowIndicator = {
                IconButton(
                    onClick = { haptic.tick() },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More",
                    )
                }
            },
            content = actions
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExpressiveBarsPreview() {
    ToolzTheme(dynamicColor = false) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ExpressiveTopAppBar(
                title = "Toolz",
                subtitle = "Expressive Design",
                navigationIcon = {
                    IconButton(onClick = {}) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                }
            )
            
            ToolzHorizontalFloatingToolbar(
                expanded = true,
                content = {
                    FilledIconButton(onClick = {}, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                    }
                },
                trailingContent = {
                    clickableItem(onClick = {}, icon = { Icon(Icons.Rounded.Favorite, null) }, label = "Fav")
                    clickableItem(onClick = {}, icon = { Icon(Icons.Rounded.Person, null) }, label = "Profile")
                }
            )
            
            ToolzVerticalFloatingToolbar(
                expanded = true,
                content = {
                    FilledIconButton(onClick = {}, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                    }
                },
                trailingContent = {
                    clickableItem(onClick = {}, icon = { Icon(Icons.Rounded.MoreVert, null) }, label = "More")
                }
            )
        }
    }
}
