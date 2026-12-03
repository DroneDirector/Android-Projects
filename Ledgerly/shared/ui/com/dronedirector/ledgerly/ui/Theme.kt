package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Navy = Color(0xFF0F2A44)
val NavyDeep = Color(0xFF081A2E)
val Teal = Color(0xFF14B8A6)
val Sky = Color(0xFF38BDF8)
val Amber = Color(0xFFF59E0B)
val Rose = Color(0xFFE11D48)
val Green = Color(0xFF16A34A)
val Violet = Color(0xFF7C3AED)

val HeroGradient = Brush.linearGradient(listOf(NavyDeep, Navy, Color(0xFF0E5A6B), Teal))
val AccentGradient = Brush.horizontalGradient(listOf(Teal, Sky))

private val LightColors = lightColorScheme(
    primary = Navy, onPrimary = Color.White,
    secondary = Teal, onSecondary = Color.White,
    tertiary = Sky,
    background = Color(0xFFF3F6FA), onBackground = Color(0xFF111827),
    surface = Color.White, onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFE8EDF3), onSurfaceVariant = Color(0xFF5B6574),
    primaryContainer = Color(0xFFDCE8F5), onPrimaryContainer = Navy,
    secondaryContainer = Color(0xFFCCF4EE), onSecondaryContainer = Color(0xFF064E47),
    outline = Color(0xFFCBD3DD), error = Rose,
)

private val DarkColors = darkColorScheme(
    // Buttons in dark mode: white text on a clear blue (easy to read).
    primary = Color(0xFF2F6FD6), onPrimary = Color.White,
    secondary = Teal, onSecondary = Color.White,
    tertiary = Sky,
    background = Color(0xFF0A1220), onBackground = Color(0xFFE6EDF5),
    surface = Color(0xFF111C2E), onSurface = Color(0xFFE6EDF5),
    surfaceVariant = Color(0xFF1A2840), onSurfaceVariant = Color(0xFF9AA8BC),
    primaryContainer = Color(0xFF1C3554), onPrimaryContainer = Color(0xFFDCE8F5),
    secondaryContainer = Color(0xFF0D3F3A), onSecondaryContainer = Color(0xFFCCF4EE),
    outline = Color(0xFF2B3B55), error = Color(0xFFFB7185),
)

private val AppTypography = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp),
)

@Composable
fun LedgerlyTheme(mode: String = "system", content: @Composable () -> Unit) {
    val dark = when (mode) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val colors = if (dark) DarkColors else LightColors
    MaterialTheme(colorScheme = colors, typography = AppTypography, shapes = AppShapes) {
        // Text drawn straight on the background follows the theme: white in dark mode, dark in light mode.
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides colors.onBackground, content = content)
    }
}
