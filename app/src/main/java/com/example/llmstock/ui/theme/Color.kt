package com.example.llmstock.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Screenshot-inspired palette: warm cream, deep navy, restrained amber accent.
private val Cream = Color(0xFFFDF6EC)
private val NavyDark = Color(0xFF10243E)
private val NavySurface = Color(0xFF173252)
private val AmberAccent = Color(0xFFE8A33D)
private val AmberLight = Color(0xFFF6D9A8)
private val WarmBorder = Color(0xFFE6DCC0)
private val OnCream = Color(0xFF24333F)
private val OnNavy = Color(0xFFFFFFFF)

val LightColorScheme = lightColorScheme(
    background = Cream,
    surface = Cream,
    surfaceVariant = Color(0xFFF5EAD6),
    primary = NavyDark,
    onPrimary = OnNavy,
    primaryContainer = NavySurface,
    onPrimaryContainer = OnNavy,
    secondary = AmberAccent,
    onSecondary = OnNavy,
    secondaryContainer = AmberLight,
    onSecondaryContainer = OnNavy,
    tertiary = Color(0xFF5B7A9E),
    onTertiary = OnNavy,
    error = Color(0xFFB3402A),
    onError = OnNavy,
    outline = WarmBorder,
    outlineVariant = WarmBorder,
    onBackground = OnCream,
    onSurface = OnCream,
    onSurfaceVariant = Color(0xFF6B7A86),
    scrim = NavyDark.copy(alpha = 0.4f)
)

val DarkColorScheme = darkColorScheme(
    background = Color(0xFF121B27),
    surface = Color(0xFF121B27),
    surfaceVariant = Color(0xFF1C2B3A),
    primary = AmberAccent,
    onPrimary = Color(0xFF2A2008),
    primaryContainer = Color(0xFF2A4A73),
    onPrimaryContainer = OnNavy,
    secondary = AmberAccent,
    onSecondary = Color(0xFF2A2008),
    secondaryContainer = Color(0xFF3A3A24),
    onSecondaryContainer = OnNavy,
    tertiary = Color(0xFF8FB3D2),
    onTertiary = Color(0xFF1A2A3A),
    error = Color(0xFFE5735E),
    onError = Color(0xFF3A1A10),
    outline = Color(0xFF3A4A5A),
    outlineVariant = Color(0xFF2A3A4A),
    onBackground = Color(0xFFE6E2D8),
    onSurface = Color(0xFFE6E2D8),
    onSurfaceVariant = Color(0xFF9AA8B4),
    scrim = Color(0xFF000000).copy(alpha = 0.6f)
)