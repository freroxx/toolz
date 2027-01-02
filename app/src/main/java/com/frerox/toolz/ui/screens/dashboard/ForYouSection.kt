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

package com.frerox.toolz.ui.screens.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frerox.toolz.R
import com.frerox.toolz.data.dashboard.FeaturedSuggestion
import com.frerox.toolz.data.dashboard.ReasonText
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.screens.developer.components.SpoofSandboxStar
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveSurface

/** Resolves an engine reason at the display layer; plural reasons carry their count in [ReasonText.args]. */
@Composable
internal fun ReasonText.resolve(): String =
    if (pluralResId != 0) {
        pluralStringResource(pluralResId, pluralCount, *args.toTypedArray())
    } else {
        stringResource(resId, *args.toTypedArray())
    }

/**
 * "For you" — one primary pick, then the rest as quiet list rows.
 *
 * No pager, no indicators, no scores. The recommendation score is never
 * shown; all a pick gets is its tool name and the reason the engine
 * already produced for it. Exploration picks render exactly like the
 * others — only their reason text differs.
 *
 * Full-width form is natural-height. When a bounded parent (a grid cell)
 * cannot fit the primary pick plus every row, the rows are dropped and
 * the primary pick renders alone rather than clipping mid-list.
 */
@Composable
fun FeaturedForYouSection(
    suggestions: List<FeaturedSuggestion>,
    showReasons: Boolean,
    compact: Boolean = false,
    onNavigate: (String) -> Unit,
) {
    val items = suggestions.take(4)
    if (items.isEmpty()) return

    if (compact) {
        val primary = items.first()
        ForYouPrimaryCard(
            tool = primary.tool,
            reason = primary.reason.resolve(),
            showReason = showReasons,
            compact = true,
            onNavigate = onNavigate,
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val secondaries = items.drop(1)
        // Primary card (~112dp) + a gap, plus ~68dp per secondary row.
        val requiredHeight = 124.dp + 68.dp * secondaries.size
        val showSecondaries =
            secondaries.isNotEmpty() && (maxHeight == Dp.Infinity || maxHeight >= requiredHeight)

        Column(modifier = Modifier.fillMaxWidth()) {
            val primary = items.first()
            ForYouPrimaryCard(
                tool = primary.tool,
                reason = primary.reason.resolve(),
                showReason = showReasons,
                compact = false,
                onNavigate = onNavigate,
            )

            if (showSecondaries) {
                Column(modifier = Modifier.padding(top = DashSpace.M)) {
                    secondaries.forEachIndexed { index, suggestion ->
                        ForYouSecondaryRow(
                            suggestion = suggestion,
                            showReasons = showReasons,
                            onNavigate = onNavigate,
                        )
                        if (index < secondaries.lastIndex) {
                            // Hairline ends where the row text starts:
                            // row padding (S) + icon well (44dp) + gap (M).
                            ExpressiveDivider(
                                modifier = Modifier.padding(start = 64.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Single-pick hero replacing `SpotlightSection` in DashboardScreen.kt.
 *
 * Same shape as the old call site — pass the tool (nullable, renders
 * nothing when null), navigate on tap, optional long-press — with two
 * additions: [reason] overrides the tool description shown under the
 * title, and [showHeader] drops the "For you" heading when the host
 * section already provides one.
 */
@Composable
fun ForYouSpotlight(
    tool: ToolItem?,
    onNavigate: (String) -> Unit,
    onLongClick: (() -> Unit)? = null,
    reason: String? = null,
    showHeader: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (tool == null) return

    val body = reason ?: stringResource(tool.descriptionRes)

    Column(modifier = modifier.fillMaxWidth().padding(bottom = DashSpace.Xxl)) {
        if (showHeader) {
            Text(
                text = stringResource(R.string.st_Dashboard_ForYouTitle),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = DashSpace.Section, bottom = DashSpace.M),
            )
        }
        ForYouPrimaryCard(
            tool = tool,
            reason = body,
            showReason = true,
            compact = false,
            onNavigate = onNavigate,
            onLongClick = onLongClick,
        )
    }
}

/** The one surface in the section: the top pick, nothing else competing with it. */
@Composable
private fun ForYouPrimaryCard(
    tool: ToolItem,
    reason: String?,
    showReason: Boolean,
    compact: Boolean,
    onNavigate: (String) -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val glassEnabled = LocalLiquidGlassEnabled.current
    val performanceMode = LocalPerformanceMode.current
    val useGlass = glassEnabled && !performanceMode

    val accent = if (tool.color.isSpecified) tool.color else cs.primary
    val title = stringResource(tool.titleRes)
    val body = if (showReason) reason?.takeIf { it.isNotBlank() } else null
    val sandboxed = isRouteSandboxed(tool.route)
    val cardLabel = forYouLabel(title, body, sandboxed)

    val cardModifier = Modifier
        .fillMaxWidth()
        .then(if (compact) Modifier.heightIn(min = 76.dp) else Modifier)
        .semantics(mergeDescendants = true) {
            contentDescription = cardLabel
        }
        .bouncyClick(
            scaleDown = if (compact) 0.98f else 0.97f,
            onLongClick = onLongClick,
            onClick = { onNavigate(tool.route) },
        )

    val content: @Composable () -> Unit = {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxSize().padding(if (compact) DashSpace.L else DashSpace.Xl),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ForYouIconWell(
                    tool = tool,
                    accent = accent,
                    wellSize = if (compact) 48.dp else 68.dp,
                    iconSize = if (compact) 30.dp else 42.dp,
                )
                Spacer(Modifier.width(if (compact) DashSpace.M else DashSpace.L))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(DashSpace.Xs),
                ) {
                    Text(
                        text = title,
                        style = if (compact) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            MaterialTheme.typography.headlineSmall.copy(letterSpacing = (-0.3).sp)
                        },
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (body != null) {
                        Text(
                            text = body,
                            style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (sandboxed) {
                SpoofSandboxStar(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(DashSpace.S)
                        .clearAndSetSemantics {},
                )
            }
        }
    }

    if (useGlass) {
        GlassCard(
            modifier = cardModifier,
            shape = DashShape.Card,
            tint = accent.copy(alpha = 0.08f),
        ) {
            content()
        }
    } else {
        ExpressiveSurface(
            modifier = cardModifier,
            shape = DashShape.Card,
            color = lerp(cs.surfaceContainerLow, accent, 0.07f),
        ) {
            content()
        }
    }
}

/** A secondary pick: plain row on the background, separated by hairlines, never a card. */
@Composable
private fun ForYouSecondaryRow(
    suggestion: FeaturedSuggestion,
    showReasons: Boolean,
    onNavigate: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tool = suggestion.tool
    val accent = if (tool.color.isSpecified) tool.color else cs.primary
    val title = stringResource(tool.titleRes)
    val resolvedReason = suggestion.reason.resolve()
    val body = if (showReasons) resolvedReason.takeIf { it.isNotBlank() } else null
    val sandboxed = isRouteSandboxed(tool.route)
    val rowLabel = forYouLabel(title, body, sandboxed)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = rowLabel
            }
            .bouncyClick(scaleDown = 0.98f) { onNavigate(tool.route) }
            .padding(horizontal = DashSpace.S, vertical = DashSpace.M),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ForYouIconWell(
            tool = tool,
            accent = accent,
            wellSize = 44.dp,
            iconSize = 27.dp,
        )
        Spacer(Modifier.width(DashSpace.M))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (body != null) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (sandboxed) {
            Spacer(Modifier.width(DashSpace.S))
            SpoofSandboxStar(Modifier.clearAndSetSemantics {})
        }
        Spacer(Modifier.width(DashSpace.S))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = cs.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Bare tool-colour glyph, no fill at any size: the glyph sits directly on
 * the card/row surface. [wellSize] is kept as the layout footprint so text
 * spacing is unchanged; the glyph box is ~62% of it at every size (Material
 * icons pad their viewport, so the visible strokes land near half) — the
 * icon reads as the object itself, not a mark in a box.
 */
@Composable
private fun ForYouIconWell(
    tool: ToolItem,
    accent: Color,
    wellSize: Dp,
    iconSize: Dp,
) {
    Box(modifier = Modifier.size(wellSize), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = tool.icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun forYouLabel(title: String, reason: String?, sandboxed: Boolean): String {
    val base = if (!reason.isNullOrBlank()) {
        stringResource(R.string.st_Grid_TitleSubtitleCd, title, reason)
    } else {
        title
    }
    return if (sandboxed) {
        stringResource(
            R.string.st_Grid_TitleSubtitleCd,
            base,
            stringResource(R.string.st_Grid_ForYouSandboxSuffix),
        )
    } else {
        base
    }
}
