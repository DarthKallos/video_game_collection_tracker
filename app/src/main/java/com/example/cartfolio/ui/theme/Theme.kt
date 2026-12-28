package com.example.cartfolio.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF94323A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF7D9D8),
    onPrimaryContainer = Color(0xFF3F0A10),
    secondary = Color(0xFF6B5856),
    secondaryContainer = Color(0xFFEFDFDB),
    onSecondaryContainer = Color(0xFF261816),
    tertiary = Color(0xFF7A5A1E),
    background = Color(0xFFFBF8F6),
    surface = Color(0xFFFBF8F6),
    surfaceVariant = Color(0xFFECE4E0),
    onSurfaceVariant = Color(0xFF554A47),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF6F1EE),
    surfaceContainer = Color(0xFFF1EBE8),
    surfaceContainerHigh = Color(0xFFECE5E1),
    surfaceContainerHighest = Color(0xFFE7DFDB),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFF2B1AF),
    onPrimary = Color(0xFF55141B),
    primaryContainer = Color(0xFF74232B),
    onPrimaryContainer = Color(0xFFF7D9D8),
    secondary = Color(0xFFD8C2BE),
    secondaryContainer = Color(0xFF51413E),
    onSecondaryContainer = Color(0xFFEFDFDB),
    tertiary = Color(0xFFE6C382),
    background = Color(0xFF171211),
    surface = Color(0xFF171211),
    surfaceVariant = Color(0xFF3A302E),
    onSurfaceVariant = Color(0xFFD2C4C0),
    surfaceContainerLowest = Color(0xFF110D0C),
    surfaceContainerLow = Color(0xFF1F1918),
    surfaceContainer = Color(0xFF241D1C),
    surfaceContainerHigh = Color(0xFF2E2625),
    surfaceContainerHighest = Color(0xFF39302F),
)

@Composable
fun CartfolioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        content = content,
    )
}
