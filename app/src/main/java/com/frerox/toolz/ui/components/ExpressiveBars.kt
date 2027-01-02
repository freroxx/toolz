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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.frerox.toolz.ui.liquidglass.engine.materialGlassSurface
import com.frerox.toolz.ui.liquidglass.glassSurfaceTint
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
        scrolledContainerColor = Color.Transparent,
    ),
    scrollBehavior: TopAppBarScrollBehavior? = null,
    largeFlexible: Boolean = false,
    titleHorizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
) {
    // No liquid glass on the top app bar, by design: it is a full-width,
    // always-on surface that re-records its backdrop layer on every scroll
    // frame, and the refraction band smears scrolling content under the
    // title. The bar stays transparent against the Toolz background with a
    // subtle hairline divider when scrolled, while glass remains on the
    // floating/interactive elements where it reads as an accent.
    val performanceMode = LocalPerformanceMode.current
    val collapsedFraction = scrollBehavior?.state?.collapsedFraction?.coerceIn(0f, 1f) ?: 0f
    val overlappedFraction = scrollBehavior?.state?.overlappedFraction?.coerceIn(0f, 1f) ?: 0f
    val scrollIntensity = maxOf(collapsedFraction, overlappedFraction)
    val smoothScrollAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = (0.42f * scrollIntensity).coerceIn(0f, 0.42f),
        animationSpec = if (performanceMode) androidx.compose.animation.core.snap()
        else androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow),
        label = "topAppBarDividerAlpha",
    )

    if (largeFlexible) {
        Box(modifier = Modifier.fillMaxWidth()) {
            LargeFlexibleTopAppBar(
                title = title,
                modifier = modifier,
                subtitle = if (LocalShowTopAppBarDescriptions.current) subtitle else null,
                navigationIcon = navigationIcon,
                actions = actions,
                titleHorizontalAlignment = titleHorizontalAlignment,
                colors = colors,
                scrollBehavior = scrollBehavior,
            )
            if (smoothScrollAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = smoothScrollAlpha),
                        ),
                )
            }
        }
        return
    }

    val titleScale = if (performanceMode) 1f else 1.05f - 0.05f * collapsedFraction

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
                modifier = modifier,
                title = titleContent,
                navigationIcon = navigationIcon,
                actions = actions,
                colors = colors,
                scrollBehavior = scrollBehavior,
            )
        } else {
            TopAppBar(
                modifier = modifier,
                title = titleContent,
                navigationIcon = navigationIcon,
                actions = actions,
                colors = colors,
                scrollBehavior = scrollBehavior,
            )
        }
        if (smoothScrollAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = smoothScrollAlpha),
                    ),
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
        scrolledContainerColor = Color.Transparent,
    ),
    scrollBehavior: TopAppBarScrollBehavior? = null,
    largeFlexible: Boolean = false,
    titleHorizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
) {
    ExpressiveTopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLargeEmphasized,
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val isDark = com.frerox.toolz.ui.theme.LocalIsDarkTheme.current
    val resolvedGlassTint = if (containerColor == Color.Transparent || containerColor.alpha < 0.05f) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        containerColor
    }
    val toolbarShape = RoundedCornerShape(32.dp)

    val toolbarModifier = if (liquidGlassEnabled) {
        modifier
            .materialGlassSurface(
                shape = toolbarShape,
                tint = glassSurfaceTint(resolvedGlassTint, minAlpha = 0.68f, maxAlpha = 0.88f, multiplier = 2.0f),
                rimStrength = if (isDark) 0.30f else 0.38f,
                bevelScale = 0.72f,
                fallbackBackingColor = resolvedGlassTint,
                fastMode = true,
            )
    } else {
        modifier
    }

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
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val isDark = com.frerox.toolz.ui.theme.LocalIsDarkTheme.current
    val resolvedGlassTint = if (containerColor == Color.Transparent || containerColor.alpha < 0.05f) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        containerColor
    }
    val toolbarShape = RoundedCornerShape(32.dp)

    val toolbarModifier = if (liquidGlassEnabled) {
        modifier
            .materialGlassSurface(
                shape = toolbarShape,
                tint = glassSurfaceTint(resolvedGlassTint, minAlpha = 0.68f, maxAlpha = 0.88f, multiplier = 2.0f),
                rimStrength = if (isDark) 0.30f else 0.38f,
                bevelScale = 0.72f,
                fallbackBackingColor = resolvedGlassTint,
                fastMode = true,
            )
    } else {
        modifier
    }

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
    val liquidGlass = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current &&
        !LocalPerformanceMode.current &&
        !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val isDark = com.frerox.toolz.ui.theme.LocalIsDarkTheme.current
    FlexibleBottomAppBar(
        modifier = modifier.then(
            if (liquidGlass) {
                Modifier.materialGlassSurface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    tint = glassSurfaceTint(containerColor, minAlpha = 0.62f, maxAlpha = 0.86f, multiplier = 1.9f),
                    rimStrength = if (isDark) 0.28f else 0.36f,
                    bevelScale = 0.72f,
                    fallbackBackingColor = MaterialTheme.colorScheme.surface,
                    fastMode = true,
                )
            } else Modifier
        ),
        containerColor = if (liquidGlass) Color.Transparent else containerColor,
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
