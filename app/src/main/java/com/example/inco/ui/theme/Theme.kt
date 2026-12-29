package com.example.inco.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val IncoDarkColorScheme = darkColorScheme(
    primary = Color(0xFF79BFFF),
    onPrimary = Color(0xFF0A101A),
    secondary = Color(0xFFA8B8CD),
    onSecondary = Color(0xFF0A101A),
    tertiary = Color(0xFF7EE0C1),
    background = Color(0xFF081321),
    onBackground = Color(0xFFF3F6FB),
    surface = Color(0xFF172D4B),
    onSurface = Color(0xFFF3F6FB),
    surfaceVariant = Color(0xFF1B3654),
    onSurfaceVariant = Color(0xFFA8B8CD),
    outline = Color(0xFF2C4A70)
)

@Composable
fun IncoTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = IncoDarkColorScheme,
        typography = Typography,
        content = content
    )
}