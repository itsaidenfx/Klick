package com.unimoteclone.presentation.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Apple-inspired color scheme optimized for TV remote context
// Dark theme: deep charcoal with subtle accent for reduced eye strain
private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF0A8477),           // refined teal primary
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF0C4A42),
    onPrimaryContainer = Color(0xFFCFFFE6),
    secondary = Color(0xFF6B7383),         // refined text-muted
    onSecondary = Color(0xFFF0F2F5),
    tertiary = Color(0xFFFF6B6B),          // danger (kept for backward compat)
    onTertiary = Color(0xFF2A0B0B),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2A0B0B),
    background = Color(0xFF080F13),        // deeper OLED black for richness
    onBackground = Color(0xFFF8FAFC),      // crisp off-white text
    surface = Color(0xFF11181F),           // softer surface
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF1A2229),    // elevated surface with subtle warmth
    onSurfaceVariant = Color(0xFFF8FAFC),
    outline = Color(0xFF2A2F39),           // refined border
    outlineVariant = Color(0xFF353B45),    // border-input
    scrim = Color(0x90000000),             // slightly more opaque scrim
    inverseSurface = Color(0xFFF8FAFC),
    inverseOnSurface = Color(0xFF080F13),
    inversePrimary = Color(0xFF67C5C0),    // lighter accent for inverses
    surfaceTint = Color(0xFF0A8477),
)

// Light color scheme (follows system)
private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0A8477),           // refined teal primary
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5F9F1),
    onPrimaryContainer = Color(0xFF063A33),
    secondary = Color(0xFF5B6577),         // refined text-muted
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFFE5484D),          // danger
    onTertiary = Color(0xFFFFFFFF),
    error = Color(0xFFE5484D),
    onError = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),        // pristine white
    onBackground = Color(0xFF0F0F12),      // near-black text for readability
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F0F12),
    surfaceVariant = Color(0xFFF5F7FA),    // subtle surface elevation
    onSurfaceVariant = Color(0xFF10151D),
    outline = Color(0xFFD1D5DB),           // light border
    outlineVariant = Color(0xFF9CA3AF),
    scrim = Color(0x80000000),
    inverseSurface = Color(0xFF0F0F12),
    inverseOnSurface = Color(0xFFFFFFFF),
    inversePrimary = Color(0xFF67C5C0),
    surfaceTint = Color(0xFF0A8477),
)

@Composable
fun UniMoteTheme(
    darkTheme: Boolean = true, // default dark for TV remote
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = UniMoteTypography,
        shapes = UniMoteShapes,
        content = content
    )
}

// Apple-inspired typography with optical sizing principles
// Tracking (letter-spacing) adjusts with size: tight for large, neutral for body
val UniMoteTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(700),
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.02).sp   // Negative tracking for large display text
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(700),
        fontSize = 22.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.01).sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(600),
        fontSize = 18.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(600),
        fontSize = 22.sp,
        lineHeight = 30.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(600),
        fontSize = 18.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(500),
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(500),
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(500),
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.15.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(500),
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(400),
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(400),
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(400),
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(500),
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(500),
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight(500),
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
)

// Shapes matching tokens.json - with Apple's preference for subtle rounding
val UniMoteShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),   // radius-sm
    small = RoundedCornerShape(12.dp),        // radius-md
    medium = RoundedCornerShape(16.dp),       // radius-lg
    large = RoundedCornerShape(24.dp),        // radius-xl
    extraLarge = RoundedCornerShape(999.dp),  // radius-pill
)

// Color scheme extensions - Apple Design System style
val ColorScheme.accent: Color
    get() = primary

val ColorScheme.accentMuted: Color
    get() = primaryContainer.copy(alpha = 0.7f)

val ColorScheme.onAccent: Color
    get() = onPrimary

val ColorScheme.danger: Color
    get() = tertiary

val ColorScheme.success: Color
    get() = Color(0xFF4ADE80)

val ColorScheme.warning: Color
    get() = Color(0xFFFBBF24)

// Adam theme: red and gray - a high-contrast professional theme
val ColorScheme.adam: ColorScheme
    get() = lightColorScheme(
        primary = Color(0xFFC53030),           // deep red primary
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFB80F0A),
        onPrimaryContainer = Color(0xFFFFF0F0),
        secondary = Color(0xFF6B7383),         // neutral gray text-muted
        onSecondary = Color(0xFFF0F2F5),
        tertiary = Color(0xFFFF6B6B),          // danger red (kept for compat)
        onTertiary = Color(0xFF2A0B0B),
        error = Color(0xFFFF6B6B),
        onError = Color(0xFF2A0B0B),
        background = Color(0xFFFFFBF9),         // warm off-white
        onBackground = Color(0xFF1F1F1F),       // near-black text
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1F1F1F),
        surfaceVariant = Color(0xFFF5F5F5),     // light gray variant
        onSurfaceVariant = Color(0xFF262626),
        outline = Color(0xFFA0A0A0),
        outlineVariant = Color(0xFF737373),
        scrim = Color(0x80000000),
        inverseSurface = Color(0xFF1F1F1F),
        inverseOnSurface = Color(0xFFFFFBF9),
        inversePrimary = Color(0xFFFD8D6F),     // light red for inverses
        surfaceTint = Color(0xFFC53030),
    )

// Dincy theme: yellow with supportive secondary - cheerful and optimistic
val ColorScheme.dincy: ColorScheme
    get() = lightColorScheme(
        primary = Color(0xFFFDD835),           // bright yellow primary
        onPrimary = Color(0xFF1A1A1A),         // dark on yellow for readability
        primaryContainer = Color(0xFFFDBA4C),
        onPrimaryContainer = Color(0xFF212121),
        secondary = Color(0xFF00C853),         // supportive green accent
        onSecondary = Color(0xFFFFFFFF),
        tertiary = Color(0xFFFF6B6B),          // danger red (kept for compat)
        onTertiary = Color(0xFF2A0B0B),
        error = Color(0xFFFF6B6B),
        onError = Color(0xFF2A0B0B),
        background = Color(0xFFFFFBF1),         // very warm off-white
        onBackground = Color(0xFF212121),      // dark text for readability
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF212121),
        surfaceVariant = Color(0xFFF3E5F5),     // pale lavender/pink tint
        onSurfaceVariant = Color(0xFF262626),
        outline = Color(0xFFC5E1A5),
        outlineVariant = Color(0xFFA3E165),
        scrim = Color(0x80000000),
        inverseSurface = Color(0xFF212121),
        inverseOnSurface = Color(0xFFFFFBF1),
        inversePrimary = Color(0xFFB2EBF2),     // light cyan for inverses
        surfaceTint = Color(0xFFD4E157),
    )

val ColorScheme.textMuted: Color
    get() = onSurface.copy(alpha = 0.6f)

val ColorScheme.textSubtle: Color
    get() = onSurface.copy(alpha = 0.45f)

val ColorScheme.focusRing: Color
    get() = primary