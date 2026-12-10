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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.frerox.toolz.data.dashboard.DashboardStatusEngine
import com.frerox.toolz.data.dashboard.StatusAccent
import com.frerox.toolz.data.dashboard.StatusCandidate
import com.frerox.toolz.data.dashboard.StatusEvidenceContext
import com.frerox.toolz.data.dashboard.StatusIconKey
import com.frerox.toolz.data.dashboard.StatusTier
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DashboardStatusHero(
    visible: Boolean,
    evidenceContext: StatusEvidenceContext,
    isEditMode: Boolean,
    onHideStatus: () -> Unit,
    onShowStatus: () -> Unit,
    onOpenCustomize: () -> Unit,
    onOpenPrivilegedAccess: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (!visible && !isEditMode) return

    val cs = MaterialTheme.colorScheme
    val performanceMode = LocalPerformanceMode.current
    val vibrationManager = LocalVibrationManager.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var rotationStep by remember { mutableIntStateOf(0) }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(lifecycleOwner, isEditMode, visible) {
        if (!visible || isEditMode) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(35_000L)
                rotationStep++
            }
        }
    }

    if (!visible && isEditMode) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = DashSpace.Xl, vertical = DashSpace.Xs),
            shape = DashShape.Tile,
            color = cs.surfaceContainerLow,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.35f)),
            onClick = {
                vibrationManager?.vibrateTick()
                onShowStatus()
            },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = DashSpace.L, vertical = DashSpace.M),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(DashSpace.M))
                    Text(
                        text = "Status bar hidden, tap to restore",
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Visibility,
                    contentDescription = "Show status bar",
                    tint = cs.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        return
    }

    // Refresh wall-clock fields at pick time: the caller may cache its
    // Calendar across recompositions, which would freeze the greeting (and
    // the 10-minute rotation bucket) at whatever hour the screen opened.
    val freshEvidence = remember(evidenceContext, rotationStep) {
        val now = java.util.Calendar.getInstance()
        evidenceContext.copy(
            hourOfDay = now.get(java.util.Calendar.HOUR_OF_DAY),
            dayOfWeek = now.get(java.util.Calendar.DAY_OF_WEEK),
            nowMs = System.currentTimeMillis(),
            // A level outside 1..100 is the "not loaded / unsupported" sentinel
            // (stats start at 0): never claim "Battery at 0%" from it.
            isBatteryCharging = evidenceContext.isBatteryCharging &&
                evidenceContext.batteryLevel in 1..100,
        )
    }
    val candidate = remember(freshEvidence, rotationStep) {
        DashboardStatusEngine.pick(freshEvidence, rotationStep)
    }
    val isLiveClock = candidate.id == "timer_running" || candidate.id == "pomodoro" ||
        candidate.id == "stopwatch"

    val (badgeContainer, badgeOnContainer) = when (candidate.accent) {
        StatusAccent.PRIMARY -> cs.primaryContainer to cs.onPrimaryContainer
        StatusAccent.SECONDARY -> cs.secondaryContainer to cs.onSecondaryContainer
        StatusAccent.TERTIARY -> cs.tertiaryContainer to cs.onTertiaryContainer
        StatusAccent.ERROR -> cs.errorContainer to cs.onErrorContainer
        StatusAccent.SUCCESS -> cs.primaryContainer to cs.onPrimaryContainer
    }
    val eyebrowTarget = when (candidate.accent) {
        StatusAccent.ERROR -> cs.error
        StatusAccent.TERTIARY -> cs.tertiary
        StatusAccent.SECONDARY -> cs.secondary
        else -> cs.primary
    }

    val animatedEyebrow by animateColorAsState(
        targetValue = eyebrowTarget,
        animationSpec = tween(durationMillis = if (performanceMode) 0 else 320),
        label = "statusEyebrowColor",
    )
    val animatedBadgeContainer by animateColorAsState(
        targetValue = badgeContainer,
        animationSpec = tween(durationMillis = if (performanceMode) 0 else 320),
        label = "statusBadgeContainer",
    )
    val animatedBadgeContent by animateColorAsState(
        targetValue = badgeOnContainer,
        animationSpec = tween(durationMillis = if (performanceMode) 0 else 320),
        label = "statusBadgeContent",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DashSpace.Xl, vertical = DashSpace.Xs)
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(DashShape.Tile)
                .combinedClickable(
                    onClickLabel = if (candidate.id == "privileged_setup") {
                        "Open privileged access setup"
                    } else {
                        "Show next status"
                    },
                    onLongClickLabel = "Status bar options",
                    onClick = {
                        if (!isEditMode) {
                            vibrationManager?.vibrateTick()
                            // The privileged setup warning is actionable:
                            // one tap goes straight to the fix.
                            if (candidate.id == "privileged_setup") {
                                onOpenPrivilegedAccess()
                            } else {
                                rotationStep++
                            }
                        }
                    },
                    onLongClick = {
                        if (!isEditMode) {
                            vibrationManager?.vibrateLongClick()
                            menuExpanded = true
                        }
                    },
                )
                .heightIn(min = 48.dp)
                .padding(vertical = DashSpace.Xs)
                .semantics {
                    // Live clocks tick every second; announcing each tick
                    // would spam screen-reader users, so they get no live
                    // region at all (this Compose version has no Off value).
                    if (!isLiveClock) liveRegion = LiveRegionMode.Polite
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                MorphingStatusText(
                    target = candidate,
                    performanceMode = performanceMode,
                    eyebrowColor = animatedEyebrow,
                    headlineColor = cs.onSurface,
                )
            }

            Spacer(Modifier.width(DashSpace.M))

            if (isEditMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Fixed position",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    IconButton(
                        onClick = {
                            vibrationManager?.vibrateTick()
                            onHideStatus()
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Hide status bar",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            } else if (candidate.tier != StatusTier.AMBIENT || candidate.id != "greeting_primary") {
                Surface(
                    shape = DashShape.Tile,
                    color = animatedBadgeContainer,
                    contentColor = animatedBadgeContent,
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = candidate,
                            contentKey = { it.id },
                            transitionSpec = {
                                (fadeIn(tween(200)) + scaleIn(initialScale = 0.8f)) togetherWith
                                    (fadeOut(tween(140)) + scaleOut(targetScale = 0.8f))
                            },
                            label = "statusBadgeIcon",
                        ) { iconState ->
                            Icon(
                                imageVector = resolveStatusIcon(iconState),
                                // Decorative: the adjacent eyebrow/headline text
                                // already says this; repeating it as a separate
                                // TalkBack stop would read the same words twice.
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            if (candidate.id == "privileged_setup") {
                DropdownMenuItem(
                    text = { Text("Set up privileged access") },
                    leadingIcon = { Icon(Icons.Rounded.AdminPanelSettings, null) },
                    onClick = {
                        menuExpanded = false
                        onOpenPrivilegedAccess()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("Hide status bar") },
                leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) },
                onClick = {
                    menuExpanded = false
                    onHideStatus()
                },
            )
            DropdownMenuItem(
                text = { Text("Customize dashboard") },
                leadingIcon = { Icon(Icons.Rounded.Tune, null) },
                onClick = {
                    menuExpanded = false
                    onOpenCustomize()
                },
            )
        }
    }
}

@Composable
private fun MorphingStatusText(
    target: StatusCandidate,
    performanceMode: Boolean,
    eyebrowColor: Color,
    headlineColor: Color,
) {
    AnimatedContent(
        targetState = target,
        contentKey = { state ->
            // Live clocks (timer, pomodoro, stopwatch) tick every second: keep key stable
            // so digits update smoothly in-place with tabular numerals instead of re-popping.
            if (state.id == "timer_running" || state.id == "pomodoro" || state.id == "stopwatch") {
                "${state.id}:${state.eyebrow}"
            } else {
                "${state.id}:${state.eyebrow}:${state.headline}"
            }
        },
        transitionSpec = {
            if (performanceMode) {
                fadeIn(tween(120)) togetherWith fadeOut(tween(80))
            } else {
                (slideInVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    initialOffsetY = { it / 4 },
                ) + fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                    scaleIn(
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        initialScale = 0.96f,
                    )) togetherWith (slideOutVertically(
                    animationSpec = tween(160, easing = FastOutSlowInEasing),
                    targetOffsetY = { -it / 4 },
                ) + fadeOut(tween(140)) +
                    scaleOut(
                        animationSpec = tween(140),
                        targetScale = 0.96f,
                    )) using SizeTransform(clip = false)
            }
        },
        label = "morphingStatusText",
    ) { state ->
        val liveHeadline = if (state.id == target.id) target.headline else state.headline
        val isMusic = state.id == "music_playing"
        val isClock = state.id == "timer_running" || state.id == "pomodoro" || state.id == "stopwatch"
        val headlineStyle = when {
            isMusic || liveHeadline.length > 22 -> MaterialTheme.typography.titleLarge
            else -> MaterialTheme.typography.headlineSmall
        }.let { base ->
            if (isClock) base.copy(fontFeatureSettings = "tnum") else base
        }

        Column {
            Text(
                text = state.eyebrow,
                style = MaterialTheme.typography.labelLarge,
                color = eyebrowColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = liveHeadline,
                style = headlineStyle,
                color = headlineColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun resolveStatusIcon(candidate: StatusCandidate): ImageVector = when (candidate.icon) {
    StatusIconKey.SUN -> Icons.Rounded.WbSunny
    StatusIconKey.MOON -> Icons.Rounded.NightsStay
    StatusIconKey.MUSIC -> Icons.Rounded.MusicNote
    StatusIconKey.TIMER -> Icons.Rounded.Timer
    StatusIconKey.POMODORO -> Icons.Rounded.SelfImprovement
    StatusIconKey.STOPWATCH -> Icons.Rounded.Timer
    StatusIconKey.MIC -> Icons.Rounded.Mic
    StatusIconKey.BATTERY -> if (candidate.id == "battery_charging") Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryAlert
    StatusIconKey.STORAGE -> Icons.Rounded.SdStorage
    StatusIconKey.OFFLINE -> Icons.Rounded.CloudOff
    StatusIconKey.UPDATE -> Icons.Rounded.SystemUpdate
    StatusIconKey.NEWS -> Icons.Rounded.Newspaper
    StatusIconKey.TASKS -> Icons.Rounded.CheckCircle
    StatusIconKey.STEPS -> Icons.Rounded.DirectionsWalk
    StatusIconKey.SPARK -> Icons.Rounded.AutoAwesome
    StatusIconKey.PRIVILEGED -> Icons.Rounded.AdminPanelSettings
}
