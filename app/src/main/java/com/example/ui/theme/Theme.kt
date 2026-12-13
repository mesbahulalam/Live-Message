package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val LiveMessageColorScheme = darkColorScheme(
    primary = LiveDarkPrimary,
    onPrimary = LiveDarkOnPrimary,
    primaryContainer = LiveDarkPrimaryContainer,
    onPrimaryContainer = LiveDarkOnPrimaryContainer,
    secondary = LiveDarkSecondary,
    onSecondary = LiveDarkOnSecondary,
    background = LiveDarkSurface,
    onBackground = LiveDarkOnSurface,
    surface = LiveDarkSurface,
    onSurface = LiveDarkOnSurface,
    surfaceVariant = LiveDarkSurfaceVariant,
    onSurfaceVariant = LiveDarkOnSurfaceVariant,
    outline = LiveDarkOutline,
    error = LiveDarkError
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LiveMessageColorScheme,
        typography = Typography,
        content = content
    )
}
