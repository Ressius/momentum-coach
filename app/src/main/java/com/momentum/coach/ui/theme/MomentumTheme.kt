package com.momentum.coach.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val MomentumObsidian = Color(0xFF0B1020)
val MomentumSurface = Color(0xFF131B30)
val MomentumSurfaceVariant = Color(0xFF1B2540)
val MomentumBorder = Color(0xFF283558)

// Signature Turquoise & Mauve OLED Palette (locked in DESIGN.md)
val MomentumTurquoise = Color(0xFF00D4E6)
val MomentumMauve = Color(0xFFA855F7)
val MomentumMauveSoft = Color(0xFFC084FC)
val MomentumAmber = Color(0xFFFFB74D)
val MomentumCoral = Color(0xFFFF6B6B)
val MomentumTextPrimary = Color(0xFFF3F6FC)
val MomentumTextSecondary = Color(0xFFA0AECB)

private val MomentumDarkColorScheme = darkColorScheme(
    primary = MomentumTurquoise,
    onPrimary = Color(0xFF032329),
    primaryContainer = Color(0xFF0E3845),
    onPrimaryContainer = Color(0xFFA8F4FC),
    secondary = MomentumMauveSoft,
    onSecondary = Color(0xFF270A42),
    secondaryContainer = Color(0xFF33194F),
    onSecondaryContainer = Color(0xFFE9D5FF),
    tertiary = MomentumMauve,
    onTertiary = Color(0xFFFFFFFF),
    background = MomentumObsidian,
    onBackground = MomentumTextPrimary,
    surface = MomentumObsidian,
    onSurface = MomentumTextPrimary,
    surfaceVariant = MomentumSurfaceVariant,
    onSurfaceVariant = MomentumTextSecondary,
    surfaceContainer = MomentumSurface,
    surfaceContainerHigh = MomentumSurfaceVariant,
    outline = MomentumBorder,
)

private val MomentumTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 36.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.75).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum",
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    ),
)

@Composable
fun MomentumTheme(
    useDynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else {
        MomentumDarkColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MomentumTypography,
        content = content,
    )
}
