package com.momentum.coach.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val MomentumObsidian = Color(0xFF0B1320)
val MomentumSurface = Color(0xFF131F33)
val MomentumSurfaceVariant = Color(0xFF1A2942)
val MomentumBorder = Color(0xFF243652)
val MomentumEmerald = Color(0xFF10E5A1)
val MomentumTeal = Color(0xFF00C8D7)
val MomentumAmber = Color(0xFFFFB74D)
val MomentumCoral = Color(0xFFFF6B6B)
val MomentumTextPrimary = Color(0xFFF3F7FC)
val MomentumTextSecondary = Color(0xFF9BB0CC)

private val MomentumDarkColorScheme = darkColorScheme(
    primary = MomentumEmerald,
    onPrimary = Color(0xFF04261B),
    primaryContainer = Color(0xFF0C3D2F),
    onPrimaryContainer = Color(0xFF9DF8D4),
    secondary = MomentumTeal,
    onSecondary = Color(0xFF03262A),
    secondaryContainer = Color(0xFF0E3844),
    onSecondaryContainer = Color(0xFFA9F1F7),
    tertiary = MomentumAmber,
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
        content = content,
    )
}
