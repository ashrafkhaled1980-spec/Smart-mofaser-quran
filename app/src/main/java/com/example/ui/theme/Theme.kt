package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = JadeLight,
    onPrimary = OnJadeDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = OnEmeraldContainerDark,
    secondary = LuminousGold,
    onSecondary = OnGoldDark,
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = OnGoldContainerDark,
    tertiary = Color(0xFFE0B490),
    background = ObsidianBackground,
    onBackground = IvoryOnDark,
    surface = ObsidianSurface,
    onSurface = IvoryOnDark,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = MutedIvoryDark,
    outline = OutlineDark,
    error = CrimsonErrorDark
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = OnEmeraldContainerLight,
    secondary = AntiqueGold,
    onSecondary = Color.White,
    secondaryContainer = GoldSoftLight,
    onSecondaryContainer = OnGoldContainerLight,
    tertiary = WarmSandTertiary,
    tertiaryContainer = WarmSandContainerLight,
    background = ParchmentBackground,
    onBackground = InkOnParchment,
    surface = ParchmentSurface,
    onSurface = InkOnParchment,
    surfaceVariant = ParchmentSurfaceVariant,
    onSurfaceVariant = MutedInkLight,
    outline = OutlineLight,
    error = CrimsonError
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MuadhinMushafTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
