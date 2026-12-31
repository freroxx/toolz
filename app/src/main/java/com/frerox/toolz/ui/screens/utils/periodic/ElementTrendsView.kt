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

package com.frerox.toolz.ui.screens.utils.periodic

import com.frerox.toolz.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frerox.toolz.data.periodic.ChemicalElement
import com.frerox.toolz.data.periodic.PeriodicElementPalette
import com.frerox.toolz.data.periodic.PeriodicTableRepository
import com.frerox.toolz.data.periodic.TrendProperty
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow

/**
 * Interactive periodic trends chart answering a specific chemistry question per
 * selected property, filterable by Period or Group with tap-to-inspect points.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ElementTrendsView(
    allElements: List<ChemicalElement>,
    property: TrendProperty,
    periodFilter: Int?,
    groupFilter: Int?,
    logScale: Boolean,
    selectedZ: Int?,
    onSelectProperty: (TrendProperty) -> Unit,
    onSelectPeriod: (Int?) -> Unit,
    onSelectGroup: (Int?) -> Unit,
    onToggleLogScale: () -> Unit,
    onSelectElementPoint: (Int?) -> Unit,
    onOpenElementDetail: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val performanceMode = LocalPerformanceMode.current
    val noMotion = rememberPeriodicNoMotion()
    val scroll = rememberScrollState()
    val propertyRowState = rememberLazyListState()
    val scopeRowState = rememberLazyListState()
    val chartSweep = remember { Animatable(if (noMotion) 1f else 0f) }

    LaunchedEffect(property, periodFilter, groupFilter, logScale, noMotion) {
        if (noMotion) {
            chartSweep.snapTo(1f)
        } else {
            chartSweep.snapTo(0f)
            chartSweep.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
            )
        }
    }

    val plotted = remember(allElements, property, periodFilter, groupFilter, logScale) {
        allElements
            .filter { el ->
                when {
                    periodFilter != null -> el.period == periodFilter
                    groupFilter != null -> el.group == groupFilter
                    else -> true
                }
            }
            .mapNotNull { el ->
                val raw = PeriodicTableRepository.trendValue(el, property) ?: return@mapNotNull null
                if (logScale && raw <= 0.0) return@mapNotNull null
                Triple(el, raw, if (logScale) log10(raw) else raw)
            }
            // The line path assumes atomic-number order regardless of caller order.
            .sortedBy { it.first.atomicNumber }
    }

    val yMin = remember(plotted) { plotted.minOfOrNull { it.third } ?: 0.0 }
    val yMax = remember(plotted) { plotted.maxOfOrNull { it.third } ?: 1.0 }
    val xMin = remember(plotted) { plotted.minOfOrNull { it.first.atomicNumber.toDouble() } ?: 1.0 }
    val xMax = remember(plotted) { plotted.maxOfOrNull { it.first.atomicNumber.toDouble() } ?: 118.0 }

    val selectedPoint = remember(plotted, selectedZ) {
        plotted.firstOrNull { it.first.atomicNumber == selectedZ }
    }

    val peakPoint = remember(plotted) { plotted.maxByOrNull { it.second } }
    val lowPoint = remember(plotted) { plotted.minByOrNull { it.second } }

    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .then(
                if (performanceMode) Modifier
                else Modifier.fadingEdges(scroll, top = 12.dp, bottom = 48.dp),
            )
            .padding(bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LazyRow(
            state = propertyRowState,
            modifier = Modifier.then(
                if (performanceMode) Modifier
                else Modifier.horizontalFadingEdges(propertyRowState, left = 24.dp, right = 24.dp),
            ),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(TrendProperty.entries) { prop ->
                ExpressiveMorphChip(
                    label = prop.labelRes(),
                    selected = property == prop,
                    showCheckWhenSelected = true,
                    onClick = { onSelectProperty(prop) },
                )
            }
        }

        // Animated question header
        AnimatedContent(
            targetState = property,
            transitionSpec = {
                if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                else fadeIn(PeriodicMotion.effectsSpring()) togetherWith fadeOut(PeriodicMotion.effectsSpring())
            },
            label = "trendQuestionHeader",
        ) { prop ->
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = prop.questionRes(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = prop.explanationRes(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Scope filter chips: All, Periods 1..7, main groups.
        LazyRow(
            state = scopeRowState,
            modifier = Modifier.then(
                if (performanceMode) Modifier
                else Modifier.horizontalFadingEdges(scopeRowState, left = 24.dp, right = 24.dp),
            ),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                ExpressiveMorphChip(
                    label = stringResource(R.string.ps_all_118),
                    selected = periodFilter == null && groupFilter == null,
                    minHeight = 40.dp,
                    onClick = { onSelectPeriod(null) },
                )
            }
            items((1..7).toList()) { period ->
                ExpressiveMorphChip(
                    label = stringResource(R.string.ps_period_fmt, period),
                    selected = periodFilter == period,
                    minHeight = 40.dp,
                    onClick = { onSelectPeriod(if (periodFilter == period) null else period) },
                )
            }
            items(listOf(1, 2, 13, 14, 15, 16, 17, 18)) { group ->
                ExpressiveMorphChip(
                    label = stringResource(R.string.ps_group_fmt, group),
                    selected = groupFilter == group,
                    minHeight = 40.dp,
                    onClick = { onSelectGroup(if (groupFilter == group) null else group) },
                )
            }
        }

        // Main interactive chart card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = surfaceColor,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (logScale) stringResource(R.string.ps_chart_title_log, property.labelRes(), property.unit) else stringResource(R.string.ps_chart_title, property.labelRes(), property.unit),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (property.supportsLog) {
                        ExpressiveFilterChip(
                            selected = logScale,
                            onClick = onToggleLogScale,
                            label = { Text(stringResource(R.string.ps_log_scale)) },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                if (plotted.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.ps_no_values_fmt, property.labelRes().lowercase()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    fun formatY(v: Double): String {
                        val real = if (logScale) 10.0.pow(v) else v
                        return String.format(Locale.US, "%.3g", real)
                    }
                    val chartDesc = buildString {
                        append(stringResource(R.string.ps_chart_desc_fmt, property.labelRes(), plotted.size))
                        peakPoint?.let { append(stringResource(R.string.ps_chart_highest_fmt, it.first.name, formatY(it.third), property.unit)) }
                        lowPoint?.let { append(stringResource(R.string.ps_chart_lowest_fmt, it.first.name, formatY(it.third), property.unit)) }
                        append(stringResource(R.string.ps_chart_desc_tail))
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .width(52.dp)
                                .height(240.dp)
                                .padding(end = 6.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.End,
                        ) {
                            listOf(yMax, (yMin + yMax) / 2.0, yMin).forEach { v ->
                                Text(
                                    text = formatY(v),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(240.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .pointerInput(plotted, yMin, yMax, xMin, xMax) {
                                detectTapGestures { tap ->
                                    val pad = 16.dp.toPx()
                                    val plotW = size.width - pad * 2
                                    val plotH = size.height - pad * 2
                                    val xSpan = (xMax - xMin).coerceAtLeast(1.0)
                                    val ySpan = (yMax - yMin).coerceAtLeast(1e-6)
                                    var bestZ: Int? = null
                                    var bestDist = Float.MAX_VALUE
                                    plotted.forEach { (el, _, yv) ->
                                        val px = pad + ((el.atomicNumber - xMin) / xSpan).toFloat() * plotW
                                        val py = pad + (1f - ((yv - yMin) / ySpan).toFloat()) * plotH
                                        val dist = hypot(tap.x - px, tap.y - py)
                                        if (dist < bestDist) {
                                            bestDist = dist
                                            bestZ = el.atomicNumber
                                        }
                                    }
                                    // Only a tap near a point selects it; a tap in
                                    // empty space clears the selection instead of
                                    // snapping to a far-away element.
                                    val threshold = 30.dp.toPx()
                                    onSelectElementPoint(if (bestDist <= threshold) bestZ else null)
                                }
                            }
                            .semantics { contentDescription = chartDesc },
                    ) {
                        val pad = 16.dp.toPx()
                        val plotW = size.width - pad * 2
                        val plotH = size.height - pad * 2
                        val xSpan = (xMax - xMin).coerceAtLeast(1.0)
                        val ySpan = (yMax - yMin).coerceAtLeast(1e-6)

                        // Horizontal guide lines
                        for (i in 0..3) {
                            val gy = pad + plotH * (i / 3f)
                            drawLine(gridColor, Offset(pad, gy), Offset(size.width - pad, gy), strokeWidth = 1.dp.toPx())
                        }

                        val sweep = chartSweep.value
                        val visibleCount = (plotted.size * sweep).toInt().coerceIn(0, plotted.size)
                        val path = Path()
                        plotted.forEachIndexed { idx, (el, _, yv) ->
                            if (idx >= visibleCount) return@forEachIndexed
                            val px = pad + ((el.atomicNumber - xMin) / xSpan).toFloat() * plotW
                            val py = pad + (1f - ((yv - yMin) / ySpan).toFloat()) * plotH
                            // Break the line where data is missing instead of
                            // drawing a segment across the gap.
                            val gapBefore = idx > 0 && el.atomicNumber - plotted[idx - 1].first.atomicNumber > 1
                            if (idx == 0 || gapBefore) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        drawPath(
                            path = path,
                            color = lineColor.copy(alpha = 0.72f),
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )

                        plotted.forEachIndexed { idx, (el, _, yv) ->
                            if (idx >= visibleCount) return@forEachIndexed
                            val px = pad + ((el.atomicNumber - xMin) / xSpan).toFloat() * plotW
                            val py = pad + (1f - ((yv - yMin) / ySpan).toFloat()) * plotH
                            val isSelected = el.atomicNumber == selectedZ
                            val dotColor = PeriodicElementPalette.categoryAccent(el.category, isDark)
                            if (isSelected) {
                                drawCircle(
                                    color = lineColor.copy(alpha = 0.22f),
                                    radius = 12.dp.toPx(),
                                    center = Offset(px, py),
                                )
                            }
                            drawCircle(
                                color = if (isSelected) lineColor else dotColor,
                                radius = if (isSelected) 7.5.dp.toPx() else 3.8.dp.toPx(),
                                center = Offset(px, py),
                            )
                            if (isSelected) {
                                drawCircle(
                                    color = Color.White,
                                    radius = 3.dp.toPx(),
                                    center = Offset(px, py),
                                )
                            }
                        }
                    }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.ps_z_fmt, xMin.toInt()),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.ps_tap_point_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.ps_z_fmt, xMax.toInt()),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    // Dot colors in the chart encode chemical category.
                    val legendCategories = remember(plotted, isDark) {
                        val present = plotted.map { it.first.category }.toSet()
                        PeriodicElementPalette.ALL_CATEGORIES.filter { it in present }
                    }
                    if (legendCategories.size > 1) {
                        Text(
                            text = stringResource(R.string.ps_dot_color_legend),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            legendCategories.forEach { cat ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(PeriodicElementPalette.categoryAccent(cat, isDark), CircleShape),
                                    )
                                    Text(
                                        text = cat,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Reserved-height selected point inspector (prevents abrupt layout shift when tapping points)
        AnimatedContent(
            targetState = selectedPoint,
            transitionSpec = {
                (fadeIn(spring()) + scaleIn(initialScale = 0.98f)) togetherWith fadeOut(spring())
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            label = "selectedTrendPoint",
        ) { point ->
            if (point == null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.ps_tap_point_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            } else {
                val (el, raw, _) = point
                val colors = PeriodicElementPalette.categoryTileColors(el.category, isDark)
                ExpressiveCard(
                    onClick = { onOpenElementDetail(el.atomicNumber) },
                    compactGlass = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    containerColor = colors.container,
                    contentColor = colors.content,
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${el.name} (${el.symbol}), Z = ${el.atomicNumber}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.content,
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.3g", raw)} ${property.unit} (${el.category})",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = colors.content.copy(alpha = 0.88f),
                            )
                        }
                        Text(
                            text = stringResource(R.string.ps_open_detail),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.content,
                        )
                    }
                }
            }
        }

        // Real min / max summary from plotted slice
        if (peakPoint != null && lowPoint != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SummaryStatCard(
                    label = stringResource(R.string.ps_lowest_in_view),
                    value = "${lowPoint.first.symbol} (${String.format(Locale.US, "%.3g", lowPoint.second)} ${property.unit})",
                    sublabel = lowPoint.first.name,
                    onClick = { onSelectElementPoint(lowPoint.first.atomicNumber) },
                    modifier = Modifier.weight(1f),
                )
                SummaryStatCard(
                    label = stringResource(R.string.ps_highest_in_view),
                    value = "${peakPoint.first.symbol} (${String.format(Locale.US, "%.3g", peakPoint.second)} ${property.unit})",
                    sublabel = peakPoint.first.name,
                    onClick = { onSelectElementPoint(peakPoint.first.atomicNumber) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: String,
    sublabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ExpressiveCard(
        onClick = onClick,
        compactGlass = true,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
