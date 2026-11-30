package com.example.softwareproject.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = CosmicPurplePrimary,
    onPrimary = Color.White,
    primaryContainer = CosmicPurpleContainer,
    onPrimaryContainer = CosmicPurpleOnContainer,
    secondary = CosmicCyanSecondary,
    onSecondary = Color.Black,
    secondaryContainer = CosmicCyanContainer,
    onSecondaryContainer = Color.White,
    tertiary = CosmicGoldTertiary,
    onTertiary = Color.Black,
    background = CosmicDeepSpace,
    onBackground = CosmicTextPrimary,
    surface = CosmicDarkSurface,
    onSurface = CosmicTextPrimary,
    surfaceVariant = CosmicDarkSurfaceVariant,
    onSurfaceVariant = CosmicTextSecondary,
    error = CosmicError,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = CosmicLightPrimary,
    onPrimary = Color.White,
    primaryContainer = CosmicPurpleOnContainer,
    onPrimaryContainer = CosmicPurpleContainer,
    secondary = CosmicPurplePrimary,
    onSecondary = Color.White,
    tertiary = CosmicGoldTertiary,
    background = CosmicLightBackground,
    onBackground = Color(0xFF1C192B),
    surface = CosmicLightSurface,
    onSurface = Color(0xFF1C192B),
    surfaceVariant = CosmicLightSurfaceVariant,
    onSurfaceVariant = Color(0xFF494458),
    error = CosmicError
)

@Composable
fun SoftwareProjectTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else DarkColorScheme // Prefer deep space cosmic theme by default

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}