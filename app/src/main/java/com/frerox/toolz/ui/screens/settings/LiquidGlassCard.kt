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

package com.frerox.toolz.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frerox.toolz.R
import com.frerox.toolz.data.skin.IconCatalog
import com.frerox.toolz.data.skin.IconShape
import com.frerox.toolz.ui.components.ExpressiveSlider
import com.frerox.toolz.ui.components.ExpressiveSwitch
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.liquidglass.LiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.LiquidGlassDefaults
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.ToolzMarkGlass
import com.frerox.toolz.ui.liquidglass.components.GlassButton
import com.frerox.toolz.ui.liquidglass.components.GlassSlider
import com.frerox.toolz.ui.liquidglass.components.GlassToggle
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.liquidglass.engine.toGlassAppearance
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalVibrationManager
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveSurface

/**
 * Liquid Glass settings card in [AppSkinScreen].
 *
 * Hosts its own scoped [GlassScope] so the live preview [GlassToggle],
 * [GlassSlider], and [GlassButton] refract the card's own gradient surface
 * without lifting above the screen's top bar or bottom pill when scrolling.
 */
@Composable
fun LiquidGlassCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onEnableAnimation: () -> Unit = {},
    onToggleAnimation: ((Boolean) -> Unit)? = null,
    performanceMode: Boolean = false,
    onPerformanceModeChange: (Boolean) -> Unit = {},
    blurRadius: Float = LiquidGlassDefaults.BLUR_DP,
    onBlurRadiusChange: (Float) -> Unit = {},
    tintAlpha: Float = LiquidGlassDefaults.TINT_ALPHA,
    onTintAlphaChange: (Float) -> Unit = {},
    refraction: Float = LiquidGlassDefaults.REFRACTION_DP,
    onRefractionChange: (Float) -> Unit = {},
    onResetCustomization: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val vibrationManager = LocalVibrationManager.current
    val scheme = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotionEnabled()

    var animateOnToggle by remember { mutableStateOf(false) }
    fun handleToggle(next: Boolean) {
        animateOnToggle = true
        vibrationManager?.vibrateClick()
        onToggle(next)
        if (onToggleAnimation != null) {
            onToggleAnimation(next)
        } else if (next) {
            onEnableAnimation()
        }
    }

    val cardTint by animateColorAsState(
        targetValue = if (enabled) {
            scheme.surfaceVariant.copy(alpha = 0.35f)
        } else {
            scheme.surfaceVariant.copy(alpha = 0.20f)
        },
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "liquidGlassCardTint",
    )

    val rootGlassConfig = LocalLiquidGlassConfig.current
    var localBlur by remember(blurRadius) { mutableFloatStateOf(blurRadius) }
    var localTint by remember(tintAlpha) { mutableFloatStateOf(tintAlpha) }
    var localRefraction by remember(refraction) { mutableFloatStateOf(refraction) }

    val previewConfig = LiquidGlassConfig(
        blurRadiusDp = localBlur,
        tintAlpha = localTint,
        refractionDp = localRefraction,
        performanceMode = performanceMode || rootGlassConfig.performanceMode,
    )
    val useScopedGlass = enabled && !previewConfig.performanceMode

    CompositionLocalProvider(LocalLiquidGlassConfig provides previewConfig) {
        if (useScopedGlass) {
            GlassScope(
                modifier = modifier.fillMaxWidth().clip(SettingsShape.Section),
                appearance = previewConfig.toGlassAppearance(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    scheme.primaryContainer.copy(alpha = 0.40f),
                                    scheme.surfaceContainerLow,
                                    scheme.tertiaryContainer.copy(alpha = 0.32f),
                                ),
                            ),
                        ),
                ) {
                    LiquidGlassCardInner(
                        enabled = enabled,
                        glassScope = this@GlassScope,
                        performanceMode = performanceMode,
                        reducedMotion = reducedMotion,
                        animateOnToggle = animateOnToggle,
                        localBlur = localBlur,
                        localTint = localTint,
                        localRefraction = localRefraction,
                        onLocalBlur = { localBlur = it },
                        onLocalTint = { localTint = it },
                        onLocalRefraction = { localRefraction = it },
                        onBlurRadiusChange = onBlurRadiusChange,
                        onTintAlphaChange = onTintAlphaChange,
                        onRefractionChange = onRefractionChange,
                        onToggle = ::handleToggle,
                        onPerformanceModeChange = onPerformanceModeChange,
                        onResetCustomization = onResetCustomization,
                    )
                }
            }
        } else {
            GlassCard(
                backdrop = null,
                shape = SettingsShape.Section,
                tint = cardTint,
                modifier = modifier.fillMaxWidth(),
            ) {
                LiquidGlassCardInner(
                    enabled = enabled,
                    glassScope = null,
                    performanceMode = performanceMode,
                    reducedMotion = reducedMotion,
                    animateOnToggle = animateOnToggle,
                    localBlur = localBlur,
                    localTint = localTint,
                    localRefraction = localRefraction,
                    onLocalBlur = { localBlur = it },
                    onLocalTint = { localTint = it },
                    onLocalRefraction = { localRefraction = it },
                    onBlurRadiusChange = onBlurRadiusChange,
                    onTintAlphaChange = onTintAlphaChange,
                    onRefractionChange = onRefractionChange,
                    onToggle = ::handleToggle,
                    onPerformanceModeChange = onPerformanceModeChange,
                    onResetCustomization = onResetCustomization,
                )
            }
        }
    }
}

@Composable
private fun LiquidGlassCardInner(
    enabled: Boolean,
    glassScope: GlassScope?,
    performanceMode: Boolean,
    reducedMotion: Boolean,
    animateOnToggle: Boolean,
    localBlur: Float,
    localTint: Float,
    localRefraction: Float,
    onLocalBlur: (Float) -> Unit,
    onLocalTint: (Float) -> Unit,
    onLocalRefraction: (Float) -> Unit,
    onBlurRadiusChange: (Float) -> Unit,
    onTintAlphaChange: (Float) -> Unit,
    onRefractionChange: (Float) -> Unit,
    onToggle: (Boolean) -> Unit,
    onPerformanceModeChange: (Boolean) -> Unit,
    onResetCustomization: () -> Unit,
) {
    val vibrationManager = LocalVibrationManager.current
    val scheme = MaterialTheme.colorScheme

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .bouncyClick(onClick = { onToggle(!enabled) })
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(SettingsShape.Item),
                contentAlignment = Alignment.Center,
            ) {
                ToolzMarkGlass(
                    spec = IconCatalog.find(IconCatalog.DEFAULT_ID),
                    backdrop = glassScope,
                    frame = IconShape.OCTAGON,
                    modifier = Modifier.size(42.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.st_LiquidGlass_Title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant,
                    )
                    ExpressiveSurface(
                        shape = CircleShape,
                        color = if (enabled) scheme.primaryContainer else scheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(
                            0.5.dp,
                            if (enabled) scheme.primary.copy(alpha = 0.45f) else scheme.outlineVariant.copy(alpha = 0.25f),
                        ),
                    ) {
                        Text(
                            text = "12+",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = if (enabled) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }

                Text(
                    text = stringResource(
                        if (enabled) R.string.st_LiquidGlass_DescOn else R.string.st_LiquidGlass_DescOff
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    lineHeight = 16.sp,
                )
            }

            if (glassScope != null) {
                with(glassScope) {
                    GlassToggle(
                        checked = enabled,
                        onCheckedChange = onToggle,
                    )
                }
            } else {
                ExpressiveSwitch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                )
            }
        }

        AnimatedVisibility(
            visible = enabled,
            enter = when {
                reducedMotion -> fadeIn(tween(1))
                animateOnToggle -> expandVertically(tween(380, easing = FastOutSlowInEasing)) +
                    fadeIn(tween(300, easing = FastOutSlowInEasing))
                else -> EnterTransition.None
            },
            exit = when {
                reducedMotion -> fadeOut(tween(1))
                animateOnToggle -> shrinkVertically(tween(260, easing = FastOutSlowInEasing)) +
                    fadeOut(tween(200, easing = FastOutSlowInEasing))
                else -> ExitTransition.None
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ExpressiveDivider(
                    color = scheme.outlineVariant.copy(alpha = 0.45f),
                    thickness = 0.5.dp,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bouncyClick(onClick = {
                            vibrationManager?.vibrateClick()
                            onPerformanceModeChange(!performanceMode)
                        })
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.st_LiquidGlass_PerformanceMode),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = stringResource(
                                if (performanceMode) R.string.st_LiquidGlass_PerformanceOn else R.string.st_LiquidGlass_PerformanceOff
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            lineHeight = 15.sp,
                        )
                    }
                    if (glassScope != null) {
                        with(glassScope) {
                            GlassToggle(
                                checked = performanceMode,
                                onCheckedChange = { next ->
                                    vibrationManager?.vibrateClick()
                                    onPerformanceModeChange(next)
                                },
                            )
                        }
                    } else {
                        ExpressiveSwitch(
                            checked = performanceMode,
                            onCheckedChange = { next ->
                                vibrationManager?.vibrateClick()
                                onPerformanceModeChange(next)
                            },
                        )
                    }
                }

                ExpressiveDivider(
                    color = scheme.outlineVariant.copy(alpha = 0.30f),
                    thickness = 0.5.dp,
                )

                GlassSliderSettingRow(
                    label = stringResource(R.string.st_LiquidGlass_Blur),
                    valueText = stringResource(R.string.st_LiquidGlass_DpValue, localBlur.toInt()),
                    value = localBlur,
                    range = LiquidGlassDefaults.BLUR_MIN_DP..LiquidGlassDefaults.BLUR_MAX_DP,
                    glassScope = glassScope,
                    onValueChange = onLocalBlur,
                    onValueChangeFinished = { onBlurRadiusChange(localBlur) },
                )

                GlassSliderSettingRow(
                    label = stringResource(R.string.st_LiquidGlass_Opacity),
                    valueText = stringResource(R.string.st_LiquidGlass_OpacityValue, (localTint * 100).toInt()),
                    value = localTint,
                    range = LiquidGlassDefaults.TINT_MIN..LiquidGlassDefaults.TINT_MAX,
                    glassScope = glassScope,
                    onValueChange = onLocalTint,
                    onValueChangeFinished = { onTintAlphaChange(localTint) },
                )

                GlassSliderSettingRow(
                    label = stringResource(R.string.st_LiquidGlass_Refraction),
                    valueText = stringResource(R.string.st_LiquidGlass_DpValue, localRefraction.toInt()),
                    value = localRefraction,
                    range = LiquidGlassDefaults.REFRACTION_MIN_DP..LiquidGlassDefaults.REFRACTION_MAX_DP,
                    glassScope = glassScope,
                    onValueChange = onLocalRefraction,
                    onValueChangeFinished = { onRefractionChange(localRefraction) },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (glassScope != null) {
                        with(glassScope) {
                            GlassButton(
                                onClick = {
                                    vibrationManager?.vibrateClick()
                                    onResetCustomization()
                                },
                                tint = scheme.primary,
                                contentColor = scheme.onPrimary,
                                modifier = Modifier.padding(top = 4.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.st_LiquidGlass_ResetDefaults),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    } else {
                        ToolzExpressiveButton(
                            onClick = {
                                vibrationManager?.vibrateClick()
                                onResetCustomization()
                            },
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.st_LiquidGlass_ResetDefaults),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassSliderSettingRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    glassScope: GlassScope?,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.primary,
            )
        }
        Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (glassScope != null) {
                with(glassScope) {
                    GlassSlider(
                        value = { value },
                        onValueChange = onValueChange,
                        onValueChangeFinished = onValueChangeFinished,
                        valueRange = range,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            } else {
                ExpressiveSlider(
                    value = { value },
                    onValueChange = onValueChange,
                    onValueChangeFinished = onValueChangeFinished,
                    valueRange = range,
                )
            }
        }
    }
}
