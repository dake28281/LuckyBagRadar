package com.dake.luckybagradar.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val AppColorScheme = darkColorScheme(
    primary = DouyinRed,
    onPrimary = TextPrimary,
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF5C1224),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFFFD9E0),
    secondary = DouyinCyan,
    onSecondary = androidx.compose.ui.graphics.Color(0xFF003733),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF0E3B3A),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFB8FFFA),
    tertiary = Amber,
    onTertiary = androidx.compose.ui.graphics.Color(0xFF3D2A00),
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFF4A3500),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFFFFE2A8),
    background = Bg,
    onBackground = TextPrimary,
    surface = Surface,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = Outline,
    outlineVariant = OutlineLight,
    error = androidx.compose.ui.graphics.Color(0xFFFF5A5F),
    onError = TextPrimary,
)

private val AppTypography = Typography(
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun LuckyBagTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        typography = AppTypography,
        content = content,
    )
}
