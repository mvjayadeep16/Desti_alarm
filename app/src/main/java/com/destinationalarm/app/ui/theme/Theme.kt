package com.destinationalarm.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val OledBlack = Color(0xFF000000)
val OledSurface = Color(0xFF0B0B0D)
val OledSurfaceElevated = Color(0xFF141418)
val OledBorder = Color(0xFF26262C)
val ElectricCyan = Color(0xFF00E5FF)
val AmberAccent = Color(0xFFFFAB00)
val AlertRed = Color(0xFFFF3B30)
val EmeraldGreen = Color(0xFF00E676)
val TextPrimary = Color(0xFFF5F7FA)
val TextSecondary = Color(0xFF9AA0A6)

private val OledDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF00363D),
    onPrimaryContainer = Color(0xFF97F0FF),
    secondary = AmberAccent,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF332200),
    onSecondaryContainer = Color(0xFFFFDEA6),
    tertiary = EmeraldGreen,
    onTertiary = Color.Black,
    background = OledBlack,
    onBackground = TextPrimary,
    surface = OledSurface,
    onSurface = TextPrimary,
    surfaceVariant = OledSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = OledBorder,
    error = AlertRed,
    onError = Color.White
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        color = TextPrimary
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        color = TextPrimary
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = TextPrimary
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = TextPrimary
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = TextSecondary
    )
)

@Composable
fun DestinationAlarmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OledDarkColorScheme,
        typography = AppTypography,
        content = content
    )
}
