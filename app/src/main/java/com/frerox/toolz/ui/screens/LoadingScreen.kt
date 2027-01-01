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

package com.frerox.toolz.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frerox.toolz.R
import com.frerox.toolz.ui.components.CurrentToolzMark
import com.frerox.toolz.ui.components.ExpressiveContainedLoadingIndicator
import com.frerox.toolz.ui.components.ExtraLargeExpressiveShape
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.toolzBackground
import kotlinx.coroutines.delay

@Composable
fun LoadingOverlay(
    isVisible: Boolean,
    loadingMessage: String,
    loadingProgress: Float,
    onSkip: (() -> Unit)? = null,
) {
    val performanceMode = LocalPerformanceMode.current
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(tween(if (performanceMode) 150 else 280)),
        exit = fadeOut(tween(if (performanceMode) 180 else 420, easing = EaseOutCubic)) +
            if (performanceMode) ExitTransition.None else scaleOut(targetScale = 1.03f, animationSpec = tween(420)),
        modifier = Modifier.fillMaxSize(),
    ) {
        val entryAlpha = remember { Animatable(if (performanceMode) 1f else 0f) }
        val entryScale = remember { Animatable(if (performanceMode) 1f else 0.94f) }
        var showSkipButton by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            if (!performanceMode) {
                entryAlpha.animateTo(1f, tween(420, easing = EaseOutCubic))
                entryScale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
            }
            delay(2200L)
            showSkipButton = true
        }

        val animatedProgress by animateFloatAsState(
            targetValue = loadingProgress.coerceIn(0f, 1f),
            animationSpec = if (performanceMode) tween(120) else spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "boot_progress",
        )

        val readableStatus = bootMessageRes(loadingMessage)?.let { stringResource(it) }
            ?: formatBootMessage(loadingMessage)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .toolzBackground(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .graphicsLayer {
                        alpha = entryAlpha.value
                        scaleX = entryScale.value
                        scaleY = entryScale.value
                    },
            ) {
                CurrentToolzMark(
                    modifier = Modifier
                        .size(112.dp)
                        .clip(ExtraLargeExpressiveShape),
                )

                Spacer(Modifier.height(28.dp))

                Text(
                    text = stringResource(R.string.st_LoadingScreen_5c50),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Spacer(Modifier.height(40.dp))

                ExpressiveContainedLoadingIndicator(
                    modifier = Modifier.size(128.dp, 72.dp),
                    progress = { animatedProgress },
                    color = MaterialTheme.colorScheme.primary,
                    containerColor = if (liquidGlassEnabled) {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                )

                Spacer(Modifier.height(24.dp))

                AnimatedContent(
                    targetState = readableStatus,
                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                    label = "boot_status",
                ) { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            AnimatedVisibility(
                visible = onSkip != null && showSkipButton && loadingProgress < 0.98f,
                enter = fadeIn(tween(300)),
                exit = fadeOut(tween(200)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 32.dp),
            ) {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                    onClick = { onSkip?.invoke() },
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.st_Loading_Continue),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun bootMessageRes(raw: String): Int? = when (raw.trim().uppercase()) {
    "PREPARING WORKSPACE" -> R.string.st_Loading_Boot_Preparing
    "CHECKING FOR UPDATES" -> R.string.st_Loading_Boot_CheckingUpdates
    "CHECKING FOR NEWS" -> R.string.st_Loading_Boot_CheckingNews
    "SYNCING AI MODELS" -> R.string.st_Loading_Boot_SyncingAi
    "SYNCING DEVICE CATALOG" -> R.string.st_Loading_Boot_SyncingDevice
    "READY" -> R.string.st_Loading_Boot_Ready
    else -> null
}

private fun formatBootMessage(raw: String): String {
    return raw.lowercase().replaceFirstChar { it.uppercase() }
}
