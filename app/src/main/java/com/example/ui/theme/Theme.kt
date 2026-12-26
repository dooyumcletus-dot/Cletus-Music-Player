package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System"),
}

enum class AccentPalette(
    val label: String,
    val primaryDark: Color,
    val secondaryDark: Color,
    val primaryLight: Color,
    val secondaryLight: Color,
) {
    VIOLET_BLUE("Violet Pulse", VioletPrimary, AzureSecondary, Color(0xFF6D28D9), Color(0xFF1D4ED8)),
    CYAN_AURORA("Cyan Aurora", CyanPrimary, IndigoSecondary, Color(0xFF0891B2), Color(0xFF4338CA)),
    MAGENTA_PULSE("Magenta Wave", MagentaPrimary, CobaltSecondary, Color(0xFFA21CAF), Color(0xFF1D4ED8)),
    EMERALD_WAVE("Emerald Glow", EmeraldPrimary, SkySecondary, Color(0xFF047857), Color(0xFF0369A1)),
}

data class CletusExtendedColors(
    val isDark: Boolean,
    val accentStart: Color,
    val accentEnd: Color,
    val accentGradient: Brush,
    val subtleSurfaceGradient: Brush,
    val favoriteColor: Color = HeartRose,
)

val LocalCletusColors = staticCompositionLocalOf {
    CletusExtendedColors(
        isDark = true,
        accentStart = VioletPrimary,
        accentEnd = AzureSecondary,
        accentGradient = Brush.linearGradient(listOf(VioletPrimary, AzureSecondary)),
        subtleSurfaceGradient = Brush.verticalGradient(listOf(ObsidianSurfaceContainer, ObsidianBg)),
    )
}

val CletusShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

object CletusThemeExtras {
    val colors: CletusExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalCletusColors.current
}

@Composable
fun CletusMusicTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentPalette: AccentPalette = AccentPalette.VIOLET_BLUE,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accentPalette.primaryDark,
            onPrimary = Color.White,
            primaryContainer = accentPalette.primaryDark.copy(alpha = 0.22f),
            onPrimaryContainer = Color.White,
            secondary = accentPalette.secondaryDark,
            onSecondary = Color.White,
            secondaryContainer = accentPalette.secondaryDark.copy(alpha = 0.20f),
            onSecondaryContainer = Color.White,
            tertiary = AzureBright,
            onTertiary = ObsidianBg,
            background = ObsidianBg,
            onBackground = ObsidianOnSurface,
            surface = ObsidianSurface,
            onSurface = ObsidianOnSurface,
            surfaceVariant = ObsidianSurfaceContainer,
            onSurfaceVariant = ObsidianOnSurfaceVariant,
            surfaceContainerLowest = ObsidianBg,
            surfaceContainerLow = ObsidianSurface,
            surfaceContainer = ObsidianSurfaceContainer,
            surfaceContainerHigh = ObsidianSurfaceHigh,
            surfaceContainerHighest = ObsidianSurfaceHighest,
            outline = ObsidianOutline,
            outlineVariant = ObsidianOutlineVariant,
            error = ErrorCoral,
            onError = ObsidianBg,
        )
    } else {
        lightColorScheme(
            primary = accentPalette.primaryLight,
            onPrimary = Color.White,
            primaryContainer = accentPalette.primaryLight.copy(alpha = 0.14f),
            onPrimaryContainer = accentPalette.primaryLight,
            secondary = accentPalette.secondaryLight,
            onSecondary = Color.White,
            secondaryContainer = accentPalette.secondaryLight.copy(alpha = 0.14f),
            onSecondaryContainer = accentPalette.secondaryLight,
            tertiary = AzureSecondary,
            onTertiary = Color.White,
            background = PearlBg,
            onBackground = PearlOnSurface,
            surface = PearlSurface,
            onSurface = PearlOnSurface,
            surfaceVariant = PearlSurfaceContainer,
            onSurfaceVariant = PearlOnSurfaceVariant,
            surfaceContainerLowest = PearlSurface,
            surfaceContainerLow = PearlBg,
            surfaceContainer = PearlSurfaceContainer,
            surfaceContainerHigh = PearlSurfaceHigh,
            surfaceContainerHighest = PearlSurfaceHighest,
            outline = PearlOutline,
            outlineVariant = PearlOutlineVariant,
            error = Color(0xFFBE123C),
            onError = Color.White,
        )
    }

    val extendedColors = CletusExtendedColors(
        isDark = isDark,
        accentStart = colorScheme.primary,
        accentEnd = colorScheme.secondary,
        accentGradient = Brush.linearGradient(listOf(colorScheme.primary, colorScheme.secondary)),
        subtleSurfaceGradient = if (isDark) {
            Brush.verticalGradient(
                listOf(
                    colorScheme.primary.copy(alpha = 0.14f),
                    colorScheme.secondary.copy(alpha = 0.06f),
                    ObsidianBg,
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    colorScheme.primary.copy(alpha = 0.08f),
                    colorScheme.secondary.copy(alpha = 0.04f),
                    PearlBg,
                )
            )
        },
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !isDark
            insetsController.isAppearanceLightNavigationBars = !isDark
        }
    }

    CompositionLocalProvider(LocalCletusColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CletusTypography,
            shapes = CletusShapes,
            content = content,
        )
    }
}
