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

package com.frerox.toolz.ui.screens.light

import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R
import android.app.Activity
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.frerox.toolz.ui.components.*
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun ScreenLightScreen(
    viewModel: ScreenLightViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity
    var showControls by remember { mutableStateOf(true) }
    
    // Strobe logic
    var strobeFlash by remember { mutableStateOf(false) }
    LaunchedEffect(state.isStrobeEnabled, state.strobeInterval) {
        if (state.isStrobeEnabled) {
            while (true) {
                strobeFlash = !strobeFlash
                delay(state.strobeInterval)
            }
        } else {
            strobeFlash = false
        }
    }

    val displayColor = if (state.isStrobeEnabled) {
        if (strobeFlash) state.color else Color.Black
    } else {
        state.color
    }

    val contentColor = if (displayColor.luminance() > 0.5f) Color.Black else Color.White
    val interactionSource = remember { MutableInteractionSource() }

    val presets = listOf(
        Color.White, 
        Color(0xFFFFEB3B), // Soft Yellow
        Color(0xFFFF9800), // Orange
        Color(0xFFF44336), // Red
        Color(0xFFE91E63), // Pink
        Color(0xFF9C27B0), // Purple
        Color(0xFF2196F3), // Blue
        Color(0xFF00BCD4), // Cyan
        Color(0xFF4CAF50), // Green
    )

    // Handle Brightness and System Bars
    DisposableEffect(state.brightness) {
        val window = activity?.window
        if (window != null) {
            val params = window.attributes
            params.screenBrightness = state.brightness.coerceIn(0.01f, 1.0f)
            window.attributes = params
        }
        onDispose {}
    }

    DisposableEffect(Unit) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            
            onDispose {
                val params = window.attributes
                params.screenBrightness = -1f // Restore system default
                window.attributes = params
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        } else {
            onDispose {}
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(displayColor)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (!state.isLocked) showControls = !showControls },
                onLongClick = { if (state.isLocked) viewModel.toggleLock() }
            )
    ) {
        // Main Display Info (when controls are hidden)
        AnimatedVisibility(
            visible = !showControls && !state.isLocked,
            enter = fadeIn() + expandIn(expandFrom = Alignment.Center),
            exit = fadeOut() + shrinkOut(shrinkTowards = Alignment.Center),
            modifier = Modifier.align(Alignment.Center)
        ) {
            ExpressiveSurface(
                color = contentColor.copy(alpha = 0.1f),
                shape = MediumExpressiveShape,
                border = BorderStroke(1.dp, contentColor.copy(alpha = 0.1f))
            ) {
                Text(
                    stringResource(R.string.st_ScreenLightScreen_f1a2),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor.copy(alpha = 0.6f),
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp
                )
            }
        }

        // Lock Status Indicator
        AnimatedVisibility(
            visible = state.isLocked,
            enter = fadeIn(tween(400)) + scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)),
            exit = fadeOut(tween(300)) + scaleOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ExpressiveSurface(
                    modifier = Modifier.size(160.dp),
                    shape = ExtraLargeExpressiveShape,
                    color = contentColor.copy(alpha = 0.15f),
                    border = BorderStroke(2.dp, contentColor.copy(alpha = 0.2f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = stringResource(R.string.st_ScreenLightScreen_3d5b),
                            tint = contentColor,
                            modifier = Modifier.size(64.dp)
                        )
                    }
                }
                Spacer(Modifier.height(32.dp))
                Text(
                    stringResource(R.string.st_ScreenLightScreen_9e2c),
                    style = MaterialTheme.typography.headlineMedium,
                    color = contentColor,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.st_ScreenLightScreen_1a2b),
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor.copy(alpha = 0.6f),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
        }

        // Controls Overlay
        AnimatedVisibility(
            visible = showControls && !state.isLocked,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ToolzExpressiveIconButton(
                        onClick = onBack,
                        shape = SmallExpressiveShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = contentColor.copy(alpha = 0.15f),
                            contentColor = contentColor
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.st_ScreenLightScreen_7c4d))
                    }
                    
                    ExpressiveSurface(
                        color = contentColor.copy(alpha = 0.15f),
                        shape = SmallExpressiveShape
                    ) {
                        Text(
                            stringResource(R.string.st_ScreenLightScreen_5f6e),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                            color = contentColor,
                            letterSpacing = 2.sp
                        )
                    }

                    ToolzExpressiveIconToggleButton(
                        checked = false,
                        onCheckedChange = { viewModel.toggleLock() },
                        shapes = IconButtonDefaults.toggleableShapes(),
                        colors = IconButtonDefaults.filledIconToggleButtonColors(
                            containerColor = contentColor.copy(alpha = 0.15f),
                            contentColor = contentColor
                        )
                    ) {
                        Icon(Icons.Rounded.LockOpen, stringResource(R.string.st_ScreenLightScreen_2b8a))
                    }
                }

                // Bottom Control Panel
                ExpressiveSurface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(24.dp)
                        .fillMaxWidth()
                        .expressivePressScale(interactionSource),
                    shape = ExtraLargeExpressiveShape,
                    color = (if (state.color.luminance() > 0.5f) Color.Black else Color.White).copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, contentColor.copy(alpha = 0.15f)),
                    tonalElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Strobe Toggle & Intensity Label
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.LightMode, null, tint = contentColor, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    stringResource(R.string.st_ScreenLightScreen_4d9c),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Black,
                                    color = contentColor,
                                    letterSpacing = 1.sp
                                )
                            }

                            ToolzExpressiveIconToggleButton(
                                checked = state.isStrobeEnabled,
                                onCheckedChange = { viewModel.toggleStrobe() },
                                modifier = Modifier.height(36.dp),
                                colors = IconButtonDefaults.filledIconToggleButtonColors(
                                    checkedContainerColor = contentColor,
                                    checkedContentColor = if (contentColor == Color.White) Color.Black else Color.White,
                                    containerColor = contentColor.copy(alpha = 0.1f),
                                    contentColor = contentColor
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        if (state.isStrobeEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                        null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(R.string.st_ScreenLightScreen_6a1b),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // Intensity Slider
                        SquigglySlider(
                            value = state.brightness,
                            onValueChange = { viewModel.setBrightness(it) },
                            valueRange = 0.01f..1.0f,
                            activeColor = contentColor,
                            inactiveColor = contentColor.copy(alpha = 0.2f),
                            isPlaying = !state.isLocked
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        // Presets
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(presets) { color ->
                                val isSelected = state.color == color && !state.isStrobeEnabled
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .border(
                                            width = if (isSelected) 3.dp else 1.dp,
                                            color = if (isSelected) contentColor else contentColor.copy(alpha = 0.2f),
                                            shape = CircleShape
                                        )
                                        .bouncyClick { viewModel.setColor(color) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.Check, 
                                            null, 
                                            tint = if (color.luminance() > 0.5f) Color.Black else Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(24.dp))
                        
                        // Custom Color Hue Slider / Strobe Speed Slider
                        if (state.isStrobeEnabled) {
                           Column(modifier = Modifier.fillMaxWidth()) {
                               Row(verticalAlignment = Alignment.CenterVertically) {
                                   Icon(Icons.Rounded.Speed, null, tint = contentColor, modifier = Modifier.size(18.dp))
                                   Spacer(Modifier.width(12.dp))
                                   Text(
                                       stringResource(R.string.st_ScreenLightScreen_1b2c),
                                       style = MaterialTheme.typography.labelSmall,
                                       fontWeight = FontWeight.Black,
                                       color = contentColor,
                                       letterSpacing = 1.sp
                                   )
                               }
                               com.frerox.toolz.ui.components.ExpressiveSlider(
                                   value = (1000L - state.strobeInterval).toFloat(),
                                   onValueChange = { viewModel.setStrobeInterval(1000L - it.toLong()) },
                                   valueRange = 0f..950f,
                                   colors = SliderDefaults.colors(
                                       thumbColor = contentColor,
                                       activeTrackColor = contentColor,
                                       inactiveTrackColor = contentColor.copy(alpha = 0.2f)
                                   )
                               )
                           }
                        } else {
                            var hue by remember { mutableFloatStateOf(0f) }
                            val hueColors = remember {
                                listOf(
                                    Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red
                                )
                            }
                            
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(Brush.horizontalGradient(hueColors))
                                )
                                
                                com.frerox.toolz.ui.components.ExpressiveSlider(
                                    value = hue,
                                    onValueChange = { 
                                        hue = it
                                        val hsv = floatArrayOf(it * 360f, 1f, 1f)
                                        viewModel.setColor(Color(android.graphics.Color.HSVToColor(hsv)))
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = SliderDefaults.colors(
                                        thumbColor = contentColor,
                                        activeTrackColor = Color.Transparent,
                                        inactiveTrackColor = Color.Transparent
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
