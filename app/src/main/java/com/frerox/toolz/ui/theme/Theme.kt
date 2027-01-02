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

package com.frerox.toolz.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.frerox.toolz.util.VibrationManager
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

val LocalPerformanceMode = staticCompositionLocalOf { false }
val LocalHapticEnabled = staticCompositionLocalOf { true }
val LocalBackgroundGradientEnabled = staticCompositionLocalOf { true }
val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalVibrationManager = staticCompositionLocalOf<VibrationManager?> { null }
val LocalShowTopAppBarDescriptions = staticCompositionLocalOf { false }
val LocalAppFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val ToolzExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
    largeIncreased = RoundedCornerShape(32.dp),
    extraLargeIncreased = RoundedCornerShape(36.dp),
)

val BouncyShape = RoundedCornerShape(32.dp)
val SquircleShape = RoundedCornerShape(28.dp)

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = TertiaryDark,
    onTertiary = OnTertiaryDark,
    tertiaryContainer = TertiaryContainerDark,
    onTertiaryContainer = OnTertiaryContainerDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceDim = SurfaceDimDark,
    surfaceBright = SurfaceBrightDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
    outline = PrimaryDark.copy(alpha = 0.5f),
    outlineVariant = SecondaryDark.copy(alpha = 0.3f),
    surfaceTint = PrimaryDark,
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = SecondaryLight,
    onSecondary = OnSecondaryLight,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = TertiaryLight,
    onTertiary = OnTertiaryLight,
    tertiaryContainer = TertiaryContainerLight,
    onTertiaryContainer = OnTertiaryContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceDim = SurfaceDimLight,
    surfaceBright = SurfaceBrightLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
    outline = PrimaryLight.copy(alpha = 0.5f),
    outlineVariant = SecondaryLight.copy(alpha = 0.3f),
    surfaceTint = PrimaryLight,
)

/**
 * Enhanced background brush utility.
 */
fun toolzAppBackgroundBrush(
    darkTheme: Boolean,
    performanceMode: Boolean,
    gradientEnabled: Boolean = true,
    primaryColor: Color? = null,
    secondaryColor: Color? = null,
    backgroundColor: Color? = null
): Brush {
    val primary = primaryColor ?: if (darkTheme) PrimaryDark else PrimaryLight
    val secondary = secondaryColor ?: if (darkTheme) SecondaryDark else SecondaryLight
    val background = backgroundColor ?: if (darkTheme) BackgroundDark else BackgroundLight
    
    if (!gradientEnabled) return SolidColor(background)

    return if (darkTheme) {
        val colors = listOf(
            background,
            primary.copy(alpha = if (performanceMode) 0.08f else 0.15f),
            secondary.copy(alpha = if (performanceMode) 0.04f else 0.1f),
            background
        )
        Brush.verticalGradient(colors)
    } else {
        Brush.linearGradient(
            colors = listOf(
                primary.copy(alpha = if (performanceMode) 0.08f else 0.15f),
                background,
                secondary.copy(alpha = if (performanceMode) 0.05f else 0.10f),
                background
            ),
            start = Offset(0f, 0f),
            end = Offset(2500f, 1500f)
        )
    }
}

/**
 * Animated background modifier with expressive depth.
 */
@Composable
fun Modifier.toolzBackground(): Modifier = composed {
    val performanceMode = LocalPerformanceMode.current
    val gradientEnabled = LocalBackgroundGradientEnabled.current
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val colorScheme = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    
    if (!gradientEnabled) return@composed this.background(colorScheme.background)

    if (performanceMode) {
        return@composed this.background(
            toolzAppBackgroundBrush(
                isDark,
                performanceMode = true,
                primaryColor = colorScheme.primary,
                secondaryColor = colorScheme.secondary,
                backgroundColor = colorScheme.background
            )
        )
    }

    if (liquidGlassEnabled) {
        val primaryGlow = colorScheme.primary.copy(alpha = if (isDark) 0.36f else 0.28f)
        val secondaryGlow = colorScheme.secondary.copy(alpha = if (isDark) 0.22f else 0.18f)
        val tertiaryGlow = colorScheme.tertiary.copy(alpha = if (isDark) 0.26f else 0.22f)
        val base = colorScheme.background
        return@composed this.drawBehind {
            drawRect(base)
            drawRect(
                Brush.radialGradient(
                    colors = listOf(primaryGlow, Color.Transparent),
                    center = Offset(size.width * 0.18f, size.height * 0.14f),
                    radius = size.maxDimension * 0.80f,
                )
            )
            drawRect(
                Brush.radialGradient(
                    colors = listOf(secondaryGlow, Color.Transparent),
                    center = Offset(size.width * 0.55f, size.height * 0.48f),
                    radius = size.maxDimension * 0.72f,
                )
            )
            drawRect(
                Brush.radialGradient(
                    colors = listOf(tertiaryGlow, Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.82f),
                    radius = size.maxDimension * 0.78f,
                )
            )
        }
    }

    val primaryTint = colorScheme.primary.copy(alpha = if (isDark) 0.16f else 0.14f)
    val secondaryTint = colorScheme.secondary.copy(alpha = if (isDark) 0.10f else 0.09f)
    this.drawBehind {
        drawRect(colorScheme.background)
        drawRect(
            Brush.radialGradient(
                colors = listOf(primaryTint, Color.Transparent),
                center = Offset(size.width * 0.18f, size.height * 0.12f),
                radius = size.maxDimension * 0.80f,
            )
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(secondaryTint, Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.85f),
                radius = size.maxDimension * 0.70f,
            )
        )
    }
}

private fun Color.relativeLuminanceValue(): Float {
    fun lin(c: Float): Float =
        if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    return 0.2126f * lin(red) + 0.7152f * lin(green) + 0.0722f * lin(blue)
}

private fun Color.contrastRatioAgainst(other: Color): Float {
    val a = relativeLuminanceValue()
    val b = other.relativeLuminanceValue()
    return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
}

/** White or black, whichever contrasts more against [solid] (always >= ~4.5:1). */
private fun readableOnSolid(solid: Color): Color =
    if (solid.contrastRatioAgainst(Color.White) >= solid.contrastRatioAgainst(Color.Black)) {
        Color.White
    } else {
        Color.Black
    }

private fun Color.blendedOverOpaque(bg: Color): Color {
    val a = alpha
    return Color(
        red = red * a + bg.red * (1f - a),
        green = green * a + bg.green * (1f - a),
        blue = blue * a + bg.blue * (1f - a),
        alpha = 1f
    )
}

/**
 * [preferred] if it reaches 4.5:1 against [effectiveContainer], else the same
 * hue blended toward [toward] (black in light themes) until it does. Keeps the
 * tinted-label look for dark accents, fixes pale accents (yellow/white picks)
 * that were unreadable on their own 12% container tint.
 */
private fun readableOnContainer(effectiveContainer: Color, preferred: Color, toward: Color): Color {
    if (preferred.contrastRatioAgainst(effectiveContainer) >= 4.5f) return preferred
    for (i in 1..20) {
        val f = i / 20f
        val blended = Color(
            red = preferred.red + (toward.red - preferred.red) * f,
            green = preferred.green + (toward.green - preferred.green) * f,
            blue = preferred.blue + (toward.blue - preferred.blue) * f,
            alpha = 1f
        )
        if (blended.contrastRatioAgainst(effectiveContainer) >= 4.5f) return blended
    }
    return toward
}

/**
 * Bounds for adaptive text. The system font scale runs to 2.0 ("huge" text),
 * which breaks fixed-height rows, grids, and the pill; clamping keeps the
 * accessibility growth users asked for while layouts stay intact. The lower
 * bound keeps "smallest" from shrinking body text past readability, and the
 * upper bound still engages the large-text branches keyed at 1.15/1.2.
 */
internal const val ADAPTIVE_FONT_SCALE_MIN = 0.85f
internal const val ADAPTIVE_FONT_SCALE_MAX = 1.30f

/** Effective font scale for [enabled]: fixed 1.0 when off, clamped system scale when on. */
internal fun effectiveFontScale(enabled: Boolean, systemFontScale: Float): Float =
    if (enabled) systemFontScale.coerceIn(ADAPTIVE_FONT_SCALE_MIN, ADAPTIVE_FONT_SCALE_MAX) else 1f

/**
 * Whether dynamic (wallpaper) colour will actually be applied for a stored
 * [dynamicColor] request: only on API 31+. Below that the request is a no-op
 * and [ToolzTheme] falls back to custom/skin colours, so every scene that
 * resolves accents (main, popup activities, config) must gate on this — not
 * on the raw stored flag — or skins silently lose their accents pre-31.
 */
internal fun dynamicColorAvailable(dynamicColor: Boolean): Boolean =
    dynamicColor && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S

/**
 * Resolves a stored theme mode ("SYSTEM" | "LIGHT" | "DARK") to dark-or-not.
 * Case/whitespace tolerant and fail-open to the system setting for any
 * unknown, blank, or legacy stored value, so skins restored from older
 * builds or the server feed cannot strand a scene in the wrong mode.
 */
internal fun effectiveDarkTheme(themeMode: String?, systemDark: Boolean): Boolean =
    when (themeMode?.trim()?.uppercase()) {
        "LIGHT" -> false
        "DARK" -> true
        else -> systemDark
    }

@Composable
fun ToolzTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    customPrimary: Color? = null,
    customSecondary: Color? = null,
    backgroundGradientEnabled: Boolean = true,
    performanceMode: Boolean = false,
    hapticEnabled: Boolean = true,
    showTopAppBarDescriptions: Boolean = false,
    vibrationManager: VibrationManager? = null,
    liquidGlassModeEnabled: Boolean = false,
    adaptiveTextFonts: Boolean = true,
    appFontFamily: FontFamily = FontFamily.Default,
    content: @Composable () -> Unit
) {
    // Dynamic color only exists on API 31+. Below that the request is a no-op,
    // so explicit custom colors must apply instead of being silently dropped
    // for the static brand palette.
    val dynamicAvailable = dynamicColorAvailable(dynamicColor)
    val colorScheme = when {
        (!dynamicAvailable) && (customPrimary != null || customSecondary != null) -> {
            val base = if (darkTheme) DarkColorScheme else LightColorScheme
            val bg = if (darkTheme) BackgroundDark else BackgroundLight
            // Custom picks are opaque by construction; normalize so a stray
            // translucent value cannot make primary surfaces disappear.
            val primary = (customPrimary ?: base.primary).copy(alpha = 1f)
            val secondary = (customSecondary ?: base.secondary).copy(alpha = 1f)
            val primaryContainer = primary.copy(alpha = if (darkTheme) 0.25f else 0.12f)
            val secondaryContainer = secondary.copy(alpha = if (darkTheme) 0.25f else 0.12f)
            base.copy(
                primary = primary,
                // Base onPrimary/onSecondary are tuned to the *brand* primaries;
                // a near-white or near-black pick made them invisible. Only
                // re-derive the slot the user actually overrode.
                onPrimary = if (customPrimary != null) readableOnSolid(primary) else base.onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = readableOnContainer(
                    effectiveContainer = primaryContainer.blendedOverOpaque(bg),
                    preferred = if (darkTheme) Color.White else primary,
                    toward = if (darkTheme) Color.White else Color.Black
                ),
                secondary = secondary,
                onSecondary = if (customSecondary != null) readableOnSolid(secondary) else base.onSecondary,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = readableOnContainer(
                    effectiveContainer = secondaryContainer.blendedOverOpaque(bg),
                    preferred = if (darkTheme) Color.White else secondary,
                    toward = if (darkTheme) Color.White else Color.Black
                ),
                surfaceTint = primary,
                surfaceVariant = secondary.copy(alpha = if (darkTheme) 0.08f else 0.04f),
                onSurface = if (darkTheme) Color(0xFFFBF8FF) else Color(0xFF1B1B1F),
                background = bg,
                surface = if (darkTheme) SurfaceDark else SurfaceLight,
                onBackground = if (darkTheme) Color(0xFFFBF8FF) else Color(0xFF1B1B1F)
            )
        }
        dynamicAvailable -> {
            val context = LocalContext.current
            val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            dynamic.copy(
                onSurface = if (darkTheme) Color(0xFFFBF8FF) else dynamic.onSurface,
                background = if (darkTheme) BackgroundDark else BackgroundLight,
                surface = if (darkTheme) SurfaceDark else SurfaceLight,
                onBackground = if (darkTheme) Color(0xFFFBF8FF) else dynamic.onBackground
            )
        }
        darkTheme -> DarkColorScheme.copy(onSurface = Color(0xFFFBF8FF), onBackground = Color(0xFFFBF8FF))
        else -> LightColorScheme
    }

    val reducedMotion = com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled()
    val animatedColorScheme = if (performanceMode || reducedMotion) {
        colorScheme
    } else {
        val spec = tween<Color>(durationMillis = 360, easing = FastOutSlowInEasing)
        colorScheme.copy(
            primary = animateColorAsState(colorScheme.primary, spec, label = "theme_primary").value,
            onPrimary = animateColorAsState(colorScheme.onPrimary, spec, label = "theme_onPrimary").value,
            primaryContainer = animateColorAsState(colorScheme.primaryContainer, spec, label = "theme_primaryContainer").value,
            onPrimaryContainer = animateColorAsState(colorScheme.onPrimaryContainer, spec, label = "theme_onPrimaryContainer").value,
            secondary = animateColorAsState(colorScheme.secondary, spec, label = "theme_secondary").value,
            onSecondary = animateColorAsState(colorScheme.onSecondary, spec, label = "theme_onSecondary").value,
            secondaryContainer = animateColorAsState(colorScheme.secondaryContainer, spec, label = "theme_secondaryContainer").value,
            onSecondaryContainer = animateColorAsState(colorScheme.onSecondaryContainer, spec, label = "theme_onSecondaryContainer").value,
            tertiary = animateColorAsState(colorScheme.tertiary, spec, label = "theme_tertiary").value,
            onTertiary = animateColorAsState(colorScheme.onTertiary, spec, label = "theme_onTertiary").value,
            tertiaryContainer = animateColorAsState(colorScheme.tertiaryContainer, spec, label = "theme_tertiaryContainer").value,
            onTertiaryContainer = animateColorAsState(colorScheme.onTertiaryContainer, spec, label = "theme_onTertiaryContainer").value,
            background = animateColorAsState(colorScheme.background, spec, label = "theme_background").value,
            onBackground = animateColorAsState(colorScheme.onBackground, spec, label = "theme_onBackground").value,
            surface = animateColorAsState(colorScheme.surface, spec, label = "theme_surface").value,
            onSurface = animateColorAsState(colorScheme.onSurface, spec, label = "theme_onSurface").value,
            surfaceVariant = animateColorAsState(colorScheme.surfaceVariant, spec, label = "theme_surfaceVariant").value,
            onSurfaceVariant = animateColorAsState(colorScheme.onSurfaceVariant, spec, label = "theme_onSurfaceVariant").value,
            surfaceContainerLowest = animateColorAsState(colorScheme.surfaceContainerLowest, spec, label = "theme_scLowest").value,
            surfaceContainerLow = animateColorAsState(colorScheme.surfaceContainerLow, spec, label = "theme_scLow").value,
            surfaceContainer = animateColorAsState(colorScheme.surfaceContainer, spec, label = "theme_sc").value,
            surfaceContainerHigh = animateColorAsState(colorScheme.surfaceContainerHigh, spec, label = "theme_scHigh").value,
            surfaceContainerHighest = animateColorAsState(colorScheme.surfaceContainerHighest, spec, label = "theme_scHighest").value,
            outline = animateColorAsState(colorScheme.outline, spec, label = "theme_outline").value,
            outlineVariant = animateColorAsState(colorScheme.outlineVariant, spec, label = "theme_outlineVariant").value,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
            
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.Transparent.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.Transparent.toArgb()
        }
    }

    val systemDensity = LocalDensity.current
    val resolvedTypography = remember(appFontFamily) { toolzTypography(appFontFamily) }
    CompositionLocalProvider(
        LocalDensity provides Density(
            density = systemDensity.density,
            fontScale = effectiveFontScale(adaptiveTextFonts, systemDensity.fontScale),
        ),
        LocalPerformanceMode provides performanceMode,
        LocalHapticEnabled provides hapticEnabled,
        LocalBackgroundGradientEnabled provides backgroundGradientEnabled,
        LocalIsDarkTheme provides darkTheme,
        LocalVibrationManager provides vibrationManager,
        LocalShowTopAppBarDescriptions provides showTopAppBarDescriptions,
        LocalAppFontFamily provides appFontFamily,
        com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled provides liquidGlassModeEnabled
    ) {
        @OptIn(ExperimentalMaterial3ExpressiveApi::class)
        MaterialExpressiveTheme(
            colorScheme = animatedColorScheme,
            shapes = ToolzExpressiveShapes,
            typography = resolvedTypography,
            motionScheme = MotionScheme.expressive(),
            content = content,
        )
    }
}
