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

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.frerox.toolz.data.dashboard.DashboardStatusEngine
import com.frerox.toolz.data.dashboard.StatusAccent
import com.frerox.toolz.data.dashboard.StatusCandidate
import com.frerox.toolz.data.dashboard.StatusEvidenceContext
import com.frerox.toolz.data.dashboard.StatusIconKey
import com.frerox.toolz.data.dashboard.StatusText
import com.frerox.toolz.data.dashboard.StatusTier
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager
import kotlinx.coroutines.delay
import com.frerox.toolz.ui.components.ExpressiveDropdownMenu
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveSurface

/**
 * Resolves engine copy at the UI layer. Literals (user data) render as-is;
 * plurals pass [StatusText.pluralCount] as the first format arg (ahead of
 * any extra [StatusText.args]) so base plurals use %1$d for the count;
 * everything else goes through stringResource with its args.
 */
@Composable
internal fun resolveStatusText(text: StatusText): String = when {
    text.literal != null -> text.literal
    text.pluralResId != 0 -> pluralStringResource(
        text.pluralResId,
        text.pluralCount,
        text.pluralCount,
        *text.args.toTypedArray(),
    )
    text.resId != 0 -> stringResource(text.resId, *text.args.toTypedArray())
    else -> ""
}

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
    // Self-contained: caller may pass performanceMode only, so reduced
    // motion is OR-ed in here for every perf branch below.
    val performanceMode = LocalPerformanceMode.current || rememberReducedMotionEnabled()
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
        candidate.id == "stopwatch" || candidate.id == "recording"

    // Tier legibility, kept subtle: URGENT/ACTIVITY carry the engine accent,
    // plain AMBIENT stays quiet (muted eyebrow + neutral icon well). The
    // privileged-setup candidate is AMBIENT by tier but actionable, so it
    // keeps its tertiary accent — distinguishable without looking urgent,
    // and matching the separate PrivilegedSetupWarningRow treatment.
    val isPrivilegedSetup = candidate.id == "privileged_setup"
    val useAccentTreatment = isPrivilegedSetup || candidate.tier != StatusTier.AMBIENT

    val (badgeContainer, badgeOnContainer) = if (useAccentTreatment) {
        when (candidate.accent) {
            StatusAccent.PRIMARY -> cs.primaryContainer to cs.onPrimaryContainer
            StatusAccent.SECONDARY -> cs.secondaryContainer to cs.onSecondaryContainer
            StatusAccent.TERTIARY -> cs.tertiaryContainer to cs.onTertiaryContainer
            StatusAccent.ERROR -> cs.errorContainer to cs.onErrorContainer
            StatusAccent.SUCCESS -> cs.primaryContainer to cs.onPrimaryContainer
        }
    } else {
        cs.surfaceVariant to cs.onSurfaceVariant
    }
    val eyebrowTarget = if (useAccentTreatment) {
        when (candidate.accent) {
            StatusAccent.ERROR -> cs.error
            StatusAccent.TERTIARY -> cs.tertiary
            StatusAccent.SECONDARY -> cs.secondary
            else -> cs.primary
        }
    } else {
        cs.onSurfaceVariant
    }

    // Stable text height: eyebrow line + two headline lines, derived from the
    // Material roles (so font scale scales the reservation too). Reserving
    // the 2-line block up front means 1-line and 2-line headlines occupy the
    // same height and rotation never bounces the layout below the hero.
    val density = LocalDensity.current
    val typography = MaterialTheme.typography
    val eyebrowLineHeight = if (typography.labelLarge.lineHeight != TextUnit.Unspecified) {
        typography.labelLarge.lineHeight
    } else {
        typography.labelLarge.fontSize
    }
    val headlineLineHeight = if (typography.headlineSmall.lineHeight != TextUnit.Unspecified) {
        typography.headlineSmall.lineHeight
    } else {
        typography.headlineSmall.fontSize
    }
    val reservedTextHeight = with(density) {
        eyebrowLineHeight.toDp() + headlineLineHeight.toDp() * 2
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
            .animateContentSize(
                if (performanceMode) snap() else DashMotion.settled()
            )
            .padding(horizontal = DashSpace.Xl, vertical = DashSpace.Xs),
    ) {
        // Hidden-in-edit placeholder crossfades with the hero inside this
        // one container; the placeholder reserves the same text height as
        // the visible hero (reservedTextHeight) so toggling never jumps.
        Crossfade(
            targetState = !visible && isEditMode,
            animationSpec = tween(
                durationMillis = if (performanceMode) 0 else 180,
                easing = FastOutSlowInEasing,
            ),
            label = "statusHeroHiddenPlaceholder",
        ) { showPlaceholder ->
            if (showPlaceholder) {
                ExpressiveSurface(
                    modifier = Modifier.fillMaxWidth(),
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
                            .heightIn(min = reservedTextHeight)
                            .padding(horizontal = DashSpace.L, vertical = DashSpace.Xs),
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
                                text = stringResource(R.string.st_StatusHero_Hidden),
                                style = MaterialTheme.typography.labelLarge,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = stringResource(R.string.st_StatusHero_Show),
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            } else {
                val heroInteractionSource = remember { MutableInteractionSource() }
                val heroPressed by heroInteractionSource.collectIsPressedAsState()
                val heroPressScale by animateFloatAsState(
                    targetValue = if (heroPressed && !performanceMode) 0.98f else 1f,
                    animationSpec = DashMotion.spatial(),
                    label = "statusHeroPressScale",
                )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = heroPressScale
                    scaleY = heroPressScale
                }
                .clip(DashShape.Tile)
                .combinedClickable(
                    interactionSource = heroInteractionSource,
                    onClickLabel = stringResource(
                        if (candidate.id == "privileged_setup") R.string.st_StatusHero_OpenPrivileged
                        else R.string.st_StatusHero_ShowNext
                    ),
                    onLongClickLabel = stringResource(R.string.st_StatusHero_Options),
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
                .semantics(mergeDescendants = !isEditMode) {
                    // Merged outside edit mode: eyebrow + headline + the
                    // click/long-press labels read as one hero action.
                    // In edit mode the lock + hide controls must stay
                    // separate stops, so descendants are not merged there.
                    //
                    // Live clocks tick every second; announcing each tick
                    // would spam screen-reader users, so they get no live
                    // region at all (this Compose version has no Off value).
                    if (!isEditMode && !isLiveClock) liveRegion = LiveRegionMode.Polite
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                StatusHeroUnit(
                    target = candidate,
                    performanceMode = performanceMode,
                    eyebrowColor = animatedEyebrow,
                    headlineColor = cs.onSurface,
                    badgeContainer = animatedBadgeContainer,
                    badgeContentColor = animatedBadgeContent,
                    reservedTextHeight = reservedTextHeight,
                    showIconWell = !isEditMode,
                )
            }

            AnimatedVisibility(
                visible = isEditMode,
                enter = fadeIn(tween(if (performanceMode) 0 else 180, easing = FastOutSlowInEasing)) +
                    expandHorizontally(tween(if (performanceMode) 0 else 220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(if (performanceMode) 0 else 140)) +
                    shrinkHorizontally(tween(if (performanceMode) 0 else 180, easing = FastOutSlowInEasing)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(DashSpace.M))
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = stringResource(R.string.st_StatusHero_FixedPosition),
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    ExpressiveIconButton(
                        onClick = {
                            vibrationManager?.vibrateTick()
                            onHideStatus()
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = stringResource(R.string.st_StatusHero_Hide),
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            // Non-edit mode: the icon well is part of StatusHeroUnit (one
            // animated unit, always-reserved slot) — it must not appear or
            // disappear as a sibling, or the text column width would jump
            // between candidates (the old greeting_primary case).
        }
            }
        }

        ExpressiveDropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            if (candidate.id == "privileged_setup") {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.st_StatusHero_SetupPrivileged)) },
                    leadingIcon = { Icon(Icons.Rounded.AdminPanelSettings, null) },
                    onClick = {
                        menuExpanded = false
                        onOpenPrivilegedAccess()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.st_StatusHero_Hide)) },
                leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) },
                onClick = {
                    menuExpanded = false
                    onHideStatus()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.st_Dashboard_CustomizeDashboard)) },
                leadingIcon = { Icon(Icons.Rounded.Tune, null) },
                onClick = {
                    menuExpanded = false
                    onOpenCustomize()
                },
            )
        }
    }
}

/**
 * Eyebrow + headline + icon well animated as ONE unit on candidate change
 * (auto-rotate, tap, or evidence change). Previously the text morphed while
 * the icon scaled on its own timing — and the icon ignored performance mode.
 *
 * Performance mode renders the content directly: no AnimatedContent at all,
 * so the change snaps like other dashboard surfaces (the badge/eyebrow
 * colours already snap via 0-duration tweens at the call site).
 */
@Composable
private fun StatusHeroUnit(
    target: StatusCandidate,
    performanceMode: Boolean,
    eyebrowColor: Color,
    headlineColor: Color,
    badgeContainer: Color,
    badgeContentColor: Color,
    reservedTextHeight: Dp,
    showIconWell: Boolean,
) {
    if (performanceMode) {
        StatusHeroUnitContent(
            state = target,
            freshHeadline = target.headline,
            eyebrowColor = eyebrowColor,
            headlineColor = headlineColor,
            badgeContainer = badgeContainer,
            badgeContentColor = badgeContentColor,
            reservedTextHeight = reservedTextHeight,
            showIconWell = showIconWell,
            performanceMode = performanceMode,
        )
        return
    }

    AnimatedContent(
        targetState = target,
        contentKey = { state ->
            // Keyed on candidate id+tier only, never on rendered text: live
            // clocks (timer, pomodoro, stopwatch, recording) tick every
            // second, so digits — and a pomodoro phase eyebrow — update
            // smoothly in place instead of re-popping, and a headline-only
            // change (e.g. battery % ticking) likewise updates in place.
            // The full transition runs only on id/tier change.
            "${state.id}:${state.tier}"
        },
        transitionSpec = {
            (slideInVertically(
                animationSpec = DashMotion.spatial(),
                initialOffsetY = { it / 4 },
            ) + fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                scaleIn(
                    animationSpec = DashMotion.spatial(),
                    initialScale = 0.97f,
                )) togetherWith (slideOutVertically(
                animationSpec = DashMotion.spatial(),
                targetOffsetY = { -it / 4 },
            ) + fadeOut(tween(160)) +
                scaleOut(
                    animationSpec = DashMotion.spatial(),
                    targetScale = 0.97f,
                )) using SizeTransform(clip = false)
        },
        label = "statusHeroUnit",
    ) { state ->
        StatusHeroUnitContent(
            state = state,
            // Entering/current content tracks the freshest live headline;
            // exiting content keeps the snapshot it entered with.
            freshHeadline = if (state.id == target.id) target.headline else state.headline,
            eyebrowColor = eyebrowColor,
            headlineColor = headlineColor,
            badgeContainer = badgeContainer,
            badgeContentColor = badgeContentColor,
            reservedTextHeight = reservedTextHeight,
            showIconWell = showIconWell,
            performanceMode = performanceMode,
        )
    }
}

@Composable
private fun StatusHeroUnitContent(
    state: StatusCandidate,
    freshHeadline: StatusText,
    eyebrowColor: Color,
    headlineColor: Color,
    badgeContainer: Color,
    badgeContentColor: Color,
    reservedTextHeight: Dp,
    showIconWell: Boolean,
    performanceMode: Boolean = false,
) {
    val isClock = state.id == "timer_running" || state.id == "pomodoro" || state.id == "stopwatch" || state.id == "recording"
    // One headline style for every candidate. The old length/music-based
    // style switch (headlineSmall <-> titleLarge) changed the block height
    // by content, which is exactly the bounce this hero must not have.
    // Material roles carry the weight — no fontWeight/letterSpacing overrides.
    val headlineStyle = MaterialTheme.typography.headlineSmall.let { base ->
        if (isClock) base.copy(fontFeatureSettings = "tnum") else base
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = reservedTextHeight),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = resolveStatusText(state.eyebrow),
                style = MaterialTheme.typography.labelLarge,
                color = eyebrowColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = resolveStatusText(freshHeadline),
                style = headlineStyle,
                color = headlineColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Fixed 36dp well slot reserved in BOTH modes: edit mode crossfades
        // the well out to an empty slot of the same size, so entering edit
        // mode never widens the text column with a snap.
        Spacer(Modifier.width(DashSpace.M))
        Box(
            modifier = Modifier.size(36.dp),
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(
                targetState = showIconWell,
                animationSpec = tween(
                    durationMillis = if (performanceMode) 0 else 180,
                    easing = FastOutSlowInEasing,
                ),
                label = "statusIconWell",
            ) { showWell ->
                if (showWell) {
                    // Hero status icon (not a tool icon): keep the existing flat
                    // tile well — one container colour, no gradient/glow/dot. The
                    // slot is fixed-size and always reserved in both modes so
                    // the text column never reflows when the candidate changes
                    // or edit mode toggles; the greeting's sun/moon icon now
                    // shows (quietly, ambient) instead of being discarded.
                    ExpressiveSurface(
                        shape = DashShape.Tile,
                        color = badgeContainer,
                        contentColor = badgeContentColor,
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = resolveStatusIcon(state),
                                // Decorative: the merged hero semantics already read
                                // eyebrow + headline, which say what this icon shows.
                                // A description here would be a second TalkBack stop
                                // repeating the same words, and tier never needs a
                                // separate spoken label — the text carries it.
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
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
