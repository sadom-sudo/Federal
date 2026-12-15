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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.ThemeMode

private val FotoFixDarkColorScheme = darkColorScheme(
    primary = OpticalCyanDark,
    onPrimary = OpticalCyanOnDark,
    primaryContainer = OpticalCyanContainerDark,
    onPrimaryContainer = OpticalCyanOnContainerDark,
    secondary = StudioTealDark,
    onSecondary = StudioTealOnDark,
    secondaryContainer = StudioTealContainerDark,
    onSecondaryContainer = StudioTealOnContainerDark,
    tertiary = WarmGoldDark,
    onTertiary = WarmGoldOnDark,
    tertiaryContainer = WarmGoldContainerDark,
    onTertiaryContainer = WarmGoldOnContainerDark,
    background = ObsidianBackground,
    onBackground = DarkOnBackground,
    surface = ObsidianSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = ObsidianSurfaceContainerLow,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceContainerHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = StudioErrorDark
)

private val FotoFixLightColorScheme = lightColorScheme(
    primary = OpticalCyanLight,
    onPrimary = OpticalCyanOnLight,
    primaryContainer = OpticalCyanContainerLight,
    onPrimaryContainer = OpticalCyanOnContainerLight,
    secondary = StudioTealLight,
    onSecondary = StudioTealOnLight,
    secondaryContainer = StudioTealContainerLight,
    onSecondaryContainer = StudioTealOnContainerLight,
    tertiary = WarmGoldLight,
    onTertiary = WarmGoldOnLight,
    tertiaryContainer = WarmGoldContainerLight,
    onTertiaryContainer = WarmGoldOnContainerLight,
    background = AlabasterBackground,
    onBackground = LightOnBackground,
    surface = AlabasterSurface,
    onSurface = LightOnSurface,
    surfaceVariant = AlabasterSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLow = AlabasterSurfaceContainerLow,
    surfaceContainer = AlabasterSurfaceContainer,
    surfaceContainerHigh = AlabasterSurfaceContainerHigh,
    outline = AlabasterOutline,
    outlineVariant = AlabasterOutlineVariant,
    error = StudioErrorLight
)

val FotoFixShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun FotoFixTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) FotoFixDarkColorScheme else FotoFixLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FotoFixTypography,
        shapes = FotoFixShapes,
        content = content
    )
}
