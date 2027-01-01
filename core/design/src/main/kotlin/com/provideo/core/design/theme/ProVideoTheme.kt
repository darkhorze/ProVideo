package com.provideo.core.design.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.provideo.domain.model.AppThemeMode

object ProVideoColors {
    val TrueBlack = Color(0xFF000000)
    val SurfaceDark = Color(0xFF0D0D10)
    val SurfaceCard = Color(0xFF141418)
    val SurfaceElevated = Color(0xFF1C1C22)
    val SurfaceHighest = Color(0xFF26262E)
    val BorderSubtle = Color(0xFF2A2A34)

    val TextPrimary = Color(0xFFF7F7FA)
    val TextSecondary = Color(0xFFA8A8B6)
    val TextTertiary = Color(0xFF6F6F7E)

    // Refined cinema accent palette (amber-gold + cool electric slate accent)
    val AccentGold = Color(0xFFE5B567)
    val AccentAmber = Color(0xFFFFC857)
    val AccentTeal = Color(0xFF4FD1C5)
    val AccentCrimson = Color(0xFFE5534B)
    val AccentEmerald = Color(0xFF3FB950)
    val OnAccent = Color(0xFF120E05)

    // Standard dark (non-AMOLED) variant
    val SoftDarkBg = Color(0xFF0F1014)
    val SoftDarkSurface = Color(0xFF17181E)
}

private val AmoledColorScheme = darkColorScheme(
    primary = ProVideoColors.AccentGold,
    onPrimary = ProVideoColors.OnAccent,
    primaryContainer = Color(0xFF352811),
    onPrimaryContainer = Color(0xFFFFE1AD),
    secondary = ProVideoColors.AccentTeal,
    onSecondary = Color(0xFF042220),
    secondaryContainer = Color(0xFF123432),
    onSecondaryContainer = Color(0xFFA6F2EA),
    tertiary = Color(0xFF9FB4FF),
    background = ProVideoColors.TrueBlack,
    onBackground = ProVideoColors.TextPrimary,
    surface = ProVideoColors.TrueBlack,
    onSurface = ProVideoColors.TextPrimary,
    surfaceVariant = ProVideoColors.SurfaceCard,
    onSurfaceVariant = ProVideoColors.TextSecondary,
    surfaceContainerLowest = ProVideoColors.TrueBlack,
    surfaceContainerLow = ProVideoColors.SurfaceDark,
    surfaceContainer = ProVideoColors.SurfaceCard,
    surfaceContainerHigh = ProVideoColors.SurfaceElevated,
    surfaceContainerHighest = ProVideoColors.SurfaceHighest,
    outline = ProVideoColors.BorderSubtle,
    outlineVariant = Color(0xFF1F1F28),
    error = ProVideoColors.AccentCrimson,
    onError = Color.White
)

private val SoftDarkColorScheme = AmoledColorScheme.copy(
    background = ProVideoColors.SoftDarkBg,
    surface = ProVideoColors.SoftDarkBg,
    surfaceContainerLowest = ProVideoColors.SoftDarkBg,
    surfaceContainerLow = ProVideoColors.SoftDarkSurface
)

val ProVideoTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.4.sp
    )
)

@Composable
fun ProVideoTheme(
    themeMode: AppThemeMode = AppThemeMode.AMOLED_DARK,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.AMOLED_DARK -> AmoledColorScheme
        AppThemeMode.DARK -> SoftDarkColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.Transparent.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.Transparent.toArgb()
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ProVideoTypography,
        content = content
    )
}
