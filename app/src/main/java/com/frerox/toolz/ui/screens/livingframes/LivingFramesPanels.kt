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

package com.frerox.toolz.ui.screens.livingframes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frerox.toolz.R
import com.frerox.toolz.data.livingframes.LivingFrame
import com.frerox.toolz.data.livingframes.LivingFrameCorners
import com.frerox.toolz.data.livingframes.LivingFrameEngine
import com.frerox.toolz.data.livingframes.LivingFrameEstimate
import com.frerox.toolz.data.livingframes.LivingFrameFit
import com.frerox.toolz.data.livingframes.LivingFrameFps
import com.frerox.toolz.data.livingframes.LivingFrameLoopMode
import com.frerox.toolz.data.livingframes.LivingFrameLoopTransition
import com.frerox.toolz.data.livingframes.LivingFrameResolution
import com.frerox.toolz.data.livingframes.LivingFrameSpeed
import com.frerox.toolz.data.livingframes.LivingFrameTapAction
import com.frerox.toolz.data.livingframes.LivingFrameType
import com.frerox.toolz.data.livingframes.LivingFramesRepository
import com.frerox.toolz.data.livingframes.LivingFramesStorage
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.SquircleShape
import com.frerox.toolz.ui.components.ToolzConnectedButtonGroup
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.widget.livingframes.LivingFramesSlideshow
import kotlin.math.roundToInt
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveIconButton

// ── Shared building blocks ───────────────────────────────────────────────

@Composable
internal fun livingFrameDisplayName(frame: LivingFrame): String =
    frame.name.ifBlank { stringResource(R.string.lw_untitled) }

@Composable
internal fun PanelCard(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        content()
    }
}

@Composable
internal fun SettingHeader(title: String, value: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        if (value != null) {
            Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun SettingBlock(title: String, value: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingHeader(title, value)
        content()
    }
}

@Composable
internal fun SwitchRow(
    title: String,
    subtitle: String = "",
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.clearAndSetSemantics{}) {
            com.frerox.toolz.ui.components.ExpressiveSwitch(checked = checked, onCheckedChange = onChange)
        }
    }
}

@Composable
internal fun StyledSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    valueLabel: String? = null,
    title: String? = null
) {
    // The setting's header is a separate Text node; without this the
    // slider announces only its value to TalkBack, never what it controls.
    val sliderModifier = Modifier.semantics {
        if (valueLabel != null) stateDescription = valueLabel
        if (title != null) contentDescription = title
    }
    com.frerox.toolz.ui.components.ExpressiveSlider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = onChange,
        modifier = sliderModifier,
        valueRange = range,
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary
        )
    )
}

@Composable
internal fun <T> ChoiceChips(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit
) {
    // FlowRow, not a nested LazyRow: horizontal chip rows inside the vertical
    // list stole diagonal scrolls and made the screen feel stuck.
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            ExpressiveFilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = {
                    Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            )
        }
    }
}

// ── Customize ────────────────────────────────────────────────────────────

@Composable
private fun slideshowIntervalLabel(mins: Int): String = when {
    mins == 1440 -> stringResource(R.string.lw_interval_daily)
    mins == 60 -> stringResource(R.string.lw_interval_one_hour)
    mins % 60 == 0 -> stringResource(R.string.lw_interval_hours, mins / 60)
    else -> stringResource(R.string.lw_interval_min, mins)
}

/**
 * Stacked studio controls: motion while it plays, then look, then the
 * collapsible advanced group (smoothness, detail, tap action).
 */
@Composable
internal fun CustomizePanel(
    frame: LivingFrame,
    nextIn: String?,
    vm: LivingFramesViewModel,
    skipBusy: Boolean
) {
    PanelCard {
        if (frame.isAnimated) {
            SettingBlock(stringResource(R.string.lw_speed), LivingFrameSpeed.label(frame.speed)) {
                ChoiceChips(
                    options = LivingFrameSpeed.STEPS,
                    selected = LivingFrameSpeed.snap(frame.speed),
                    label = { LivingFrameSpeed.label(it) },
                    onSelect = { vm.setSpeed(frame.id, it) }
                )
            }
            SettingBlock(stringResource(R.string.lw_direction)) {
                // Two-option choice: segmented, matching Framing below
                // (rule: ≤3 options segmented, ≥4 chips).
                ToolzConnectedButtonGroup(
                    selectedIndex = if (frame.loopMode == LivingFrameLoopMode.LOOP) 0 else 1,
                    options = listOf(
                        stringResource(R.string.lw_loop),
                        stringResource(R.string.lw_back_and_forth)
                    ),
                    onOptionSelected = {
                        vm.setLoopMode(
                            frame.id,
                            if (it == 0) LivingFrameLoopMode.LOOP else LivingFrameLoopMode.BOOMERANG
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (frame.loopMode != LivingFrameLoopMode.BOOMERANG) {
                SettingBlock(stringResource(R.string.lw_loop_transition)) {
                    ChoiceChips(
                        options = LivingFrameLoopTransition.entries,
                        selected = frame.loopTransition,
                        label = {
                            stringResource(
                                when (it) {
                                    LivingFrameLoopTransition.NONE -> R.string.lw_none
                                    LivingFrameLoopTransition.FADE -> R.string.lw_fade
                                    LivingFrameLoopTransition.BLUR -> R.string.lw_soft_blur
                                    LivingFrameLoopTransition.ZOOM_FADE -> R.string.lw_zoom_fade
                                }
                            )
                        },
                        onSelect = { vm.setLoopTransition(frame.id, it) }
                    )
                }
            }
        } else if (frame.isSlideshow) {
            SettingBlock(stringResource(R.string.lw_change_photo_every)) {
                ChoiceChips(
                    options = LivingFramesSlideshow.INTERVALS_MIN,
                    selected = frame.slideshowIntervalMin,
                    label = { slideshowIntervalLabel(it) },
                    onSelect = { vm.setSlideshowInterval(frame.id, it) }
                )
            }
            SwitchRow(
                title = stringResource(R.string.lw_shuffle),
                subtitle = stringResource(R.string.lw_shuffle_desc),
                checked = frame.shuffle,
                onChange = { vm.setShuffle(frame.id, it) }
            )
            if (nextIn != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.lw_next_photo_in, nextIn),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                        onClick = { vm.skipSlide(frame.id) },
                        enabled = !skipBusy
                    ) {
                        Icon(Icons.Rounded.SkipNext, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.lw_skip))
                    }
                }
            }
        }

        SettingBlock(stringResource(R.string.lw_framing)) {
            ToolzConnectedButtonGroup(
                selectedIndex = if (frame.fit == LivingFrameFit.FILL) 0 else 1,
                options = listOf(
                    stringResource(R.string.lw_fill),
                    stringResource(R.string.lw_fit)
                ),
                onOptionSelected = {
                    vm.setFit(frame.id, if (it == 0) LivingFrameFit.FILL else LivingFrameFit.FIT)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        SettingBlock(
            stringResource(R.string.lw_corners),
            stringResource(R.string.lw_corner_value, frame.cornerRadiusDp)
        ) {
            StyledSlider(
                value = frame.cornerRadiusDp.toFloat(),
                range = LivingFrameCorners.MIN.toFloat()..LivingFrameCorners.MAX.toFloat(),
                valueLabel = stringResource(R.string.lw_corner_value, frame.cornerRadiusDp),
                title = stringResource(R.string.lw_corners),
                onChange = { vm.setCorner(frame.id, it.roundToInt()) }
            )
        }
        SettingBlock(
            stringResource(R.string.lw_opacity),
            stringResource(R.string.lw_opacity_value, (frame.opacity * 100).roundToInt())
        ) {
            StyledSlider(
                value = frame.opacity,
                range = 0.4f..1f,
                valueLabel = stringResource(R.string.lw_opacity_value, (frame.opacity * 100).roundToInt()),
                title = stringResource(R.string.lw_opacity),
                onChange = { vm.setOpacity(frame.id, it) }
            )
        }
        SwitchRow(
            title = stringResource(R.string.lw_show_name),
            subtitle = stringResource(R.string.lw_show_name_desc),
            checked = frame.showCaption,
            onChange = { vm.setShowCaption(frame.id, it) }
        )
        ExpressiveDivider()
        AdvancedControls(frame, vm)
    }
}

@Composable
private fun AdvancedControls(frame: LivingFrame, vm: LivingFramesViewModel) {
    val displayFps = LivingFrameFps.snap(frame.fps)
    val sourceFps = frame.sourceFps.coerceAtLeast(1)
    val playFps = LivingFrameEngine.playbackFps(frame)
    val stored = LivingFrameEstimate.storedSize(frame.width, frame.height, frame.quality)
    val renderW = (stored.first * frame.resolutionPercent / 100f).roundToInt()
    val renderH = (stored.second * frame.resolutionPercent / 100f).roundToInt()
    var showQualityDetails by rememberSaveable(frame.id) { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val advancedStateDesc = stringResource(
            if (showQualityDetails) R.string.lw_fewer_options else R.string.lw_more_options
        )
        com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
            onClick = { showQualityDetails = !showQualityDetails },
            modifier = Modifier.fillMaxWidth().semantics {
                stateDescription = advancedStateDesc
            }
        ) {
            Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(
                    if (showQualityDetails) R.string.lw_fewer_options else R.string.lw_more_options
                ),
                modifier = Modifier.weight(1f)
            )
            Icon(
                if (showQualityDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                null,
                Modifier.size(20.dp)
            )
        }

        AnimatedVisibility(
            visible = showQualityDetails,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                if (frame.isAnimated) {
                    SettingBlock(
                        stringResource(R.string.lw_smoothness),
                        stringResource(R.string.lw_fps_value, displayFps)
                    ) {
                        StyledSlider(
                            value = LivingFrameFps.stepIndex(frame.fps).toFloat(),
                            range = 0f..LivingFrameFps.STEPS.lastIndex.toFloat(),
                            valueLabel = stringResource(R.string.lw_fps_value, displayFps),
                            title = stringResource(R.string.lw_smoothness),
                            onChange = {
                                val idx = it.roundToInt().coerceIn(0, LivingFrameFps.STEPS.lastIndex)
                                if (idx != LivingFrameFps.stepIndex(frame.fps)) {
                                    vm.setFps(frame.id, LivingFrameFps.STEPS[idx])
                                }
                            }
                        )
                        if (displayFps > playFps) {
                            Text(
                                stringResource(R.string.lw_capture_note, sourceFps, playFps),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                SettingBlock(
                    stringResource(R.string.lw_detail_detail),
                    stringResource(R.string.lw_detail_summary, frame.resolutionPercent, renderW, renderH)
                ) {
                    StyledSlider(
                        value = LivingFrameResolution.STEPS
                            .indexOf(LivingFrameResolution.snap(frame.resolutionPercent))
                            .coerceAtLeast(0)
                            .toFloat(),
                        range = 0f..LivingFrameResolution.STEPS.lastIndex.toFloat(),
                        valueLabel = "${frame.resolutionPercent}%",
                        title = stringResource(R.string.lw_detail_detail),
                        onChange = {
                            val idx = it.roundToInt().coerceIn(0, LivingFrameResolution.STEPS.lastIndex)
                            val percent = LivingFrameResolution.STEPS[idx]
                            if (percent != LivingFrameResolution.snap(frame.resolutionPercent)) {
                                vm.setResolution(frame.id, percent)
                            }
                        }
                    )
                    Text(
                        stringResource(R.string.lw_detail_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TapActionSetting(frame, vm)
            }
        }
    }
}

@Composable
private fun TapActionSetting(frame: LivingFrame, vm: LivingFramesViewModel) {
    val openWidgets = stringResource(R.string.lw_tap_open_widgets)
    val openTool = stringResource(R.string.lw_tap_open_tool)
    val nextPhoto = stringResource(R.string.lw_tap_next_photo)
    val pausePlay = stringResource(R.string.lw_tap_pause_play)
    val playAudio = stringResource(R.string.lw_tap_play_audio)
    val nothing = stringResource(R.string.lw_tap_nothing)
    val tapActions = buildList {
        if (frame.isAnimated) add(pausePlay to LivingFrameTapAction.PAUSE_PLAY)
        if (frame.type == LivingFrameType.VIDEO && frame.hasAudio && frame.loopMode == LivingFrameLoopMode.LOOP) add(playAudio to LivingFrameTapAction.PLAY_AUDIO)
        if (frame.isSlideshow) add(nextPhoto to LivingFrameTapAction.NEXT_FRAME)
        add(openWidgets to LivingFrameTapAction.OPEN_PREVIEW)
        add(openTool to LivingFrameTapAction.OPEN_TOOL)
        add(nothing to LivingFrameTapAction.NOTHING)
    }
    val effectiveTap = when {
        frame.tapAction == LivingFrameTapAction.NEXT_FRAME && !frame.isSlideshow ->
            LivingFrameTapAction.OPEN_PREVIEW
        frame.tapAction == LivingFrameTapAction.PAUSE_PLAY && !frame.isAnimated ->
            LivingFrameTapAction.OPEN_PREVIEW
        frame.tapAction == LivingFrameTapAction.PLAY_AUDIO && !(frame.type == LivingFrameType.VIDEO && frame.hasAudio && frame.loopMode == LivingFrameLoopMode.LOOP) ->
            LivingFrameTapAction.OPEN_PREVIEW
        else -> frame.tapAction
    }
    SettingBlock(stringResource(R.string.lw_when_tapped)) {
        ChoiceChips(
            options = tapActions,
            selected = tapActions.firstOrNull { it.second == effectiveTap },
            label = { it.first },
            onSelect = { vm.setTapAction(frame.id, it.second) }
        )
        if (effectiveTap == LivingFrameTapAction.PLAY_AUDIO) {
            Text(
                stringResource(R.string.lw_tap_play_audio_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (frame.tapAction == LivingFrameTapAction.OPEN_TOOL) {
            ToolChips(
                selectedRoute = frame.tapTargetRoute,
                onSelect = { vm.setTapTarget(frame.id, it) }
            )
        }
    }
}

@Composable
private fun ToolChips(selectedRoute: String?, onSelect: (String) -> Unit) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = LivingFrameTools.ALL.indexOfFirst { it.route == selectedRoute }
            .coerceAtLeast(0)
    )
    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .horizontalFadingEdges(left = 12.dp, right = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(LivingFrameTools.ALL, key = { it.route }) { tool ->
            ExpressiveFilterChip(
                selected = tool.route == selectedRoute,
                onClick = { onSelect(tool.route) },
                label = {
                    Text(
                        stringResource(tool.titleRes),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(tool.icon, null, Modifier.size(18.dp)) }
            )
        }
    }
}

// ── Placed widgets ───────────────────────────────────────────────────────

/** Only rendered when at least one copy is on the home screen. */
@Composable
internal fun PlacedWidgetsPanel(
    placed: List<PlacedWidget>,
    busyIds: Set<Int>,
    onRefresh: (Int) -> Unit
) {
    PanelCard {
        SettingHeader(stringResource(R.string.lw_placed_title), "${placed.size}")
        placed.forEach { PlacedRow(it, busyIds, onRefresh) }
    }
}

@Composable
private fun PlacedRow(w: PlacedWidget, busyIds: Set<Int>, onRefresh: (Int) -> Unit) {
    val info = w.info
    val failed = info?.error != null
    Row(
        Modifier
            .fillMaxWidth()
            .clip(SquircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (failed) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.secondaryContainer
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (failed) Icons.Rounded.Warning else Icons.Rounded.Widgets, null,
                Modifier.size(19.dp),
                tint = if (failed) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(w.cells, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                renderSummary(w),
                style = MaterialTheme.typography.bodySmall,
                color = if (failed) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (info?.reduced == true && !failed) {
                Text(
                    stringResource(R.string.lw_placed_optimized),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        ExpressiveIconButton(onClick = { onRefresh(w.widgetId) }, enabled = w.widgetId !in busyIds) {
            Icon(Icons.Rounded.Refresh, stringResource(R.string.lw_refresh_widget))
        }
    }
}

@Composable
private fun renderSummary(w: PlacedWidget): String {
    val i = w.info ?: return stringResource(R.string.lw_placed_waiting)
    // Launcher exceptions are technical and often truncated. Keep them in the
    // widget diagnostics; show an actionable sentence here instead.
    if (i.error != null) return stringResource(R.string.lw_placed_failed)
    val kind = if (i.frames == 1) stringResource(R.string.lw_placed_still)
    else stringResource(R.string.lw_fps_value, i.fps)
    val next = w.nextSlideIn?.let {
        " · " + stringResource(R.string.lw_placed_next_in, it)
    } ?: ""
    return stringResource(R.string.lw_placed_summary, kind, i.widthPx, i.heightPx, next)
}

// ── Storage ──────────────────────────────────────────────────────────────

@Composable
internal fun StoragePanel(storage: LivingFramesStorage, cleaning: Boolean, onCleanup: () -> Unit) {
    var expanded by rememberSaveable("lw_storage_expanded") { mutableStateOf(false) }
    val used = stringResource(
        R.string.lw_storage_used,
        LivingFramesRepository.formatBytes(storage.usedBytes)
    )
    val sets = pluralStringResource(
        R.plurals.lw_sets_count,
        storage.setCount,
        storage.setCount
    )
    PanelCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.lw_storage),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "$used · $sets",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val storageStateDesc = stringResource(
                if (expanded) R.string.lw_hide else R.string.lw_manage
            )
            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.semantics { stateDescription = storageStateDesc }
            ) {
                Text(
                    stringResource(
                        if (expanded) R.string.lw_hide else R.string.lw_manage
                    )
                )
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    null,
                    Modifier.size(18.dp)
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(
                    progress = { storage.fraction },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(
                        R.string.lw_free_space,
                        LivingFramesRepository.formatBytes(storage.freeBytes)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (storage.orphanBytes > 0L) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            pluralStringResource(
                                R.plurals.lw_unused_folders,
                                storage.orphanDirs.size,
                                storage.orphanDirs.size
                            ) + " (${LivingFramesRepository.formatBytes(storage.orphanBytes)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onCleanup, enabled = !cleaning) {
                            Text(stringResource(R.string.lw_clean_up))
                        }
                    }
                }
            }
        }
    }
}
