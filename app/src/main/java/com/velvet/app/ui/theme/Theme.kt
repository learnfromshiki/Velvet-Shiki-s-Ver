package com.velvet.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Theme choice stored in Settings (Appearance > Theme).
 * SYSTEM follows the phone's dark mode setting; LIGHT always uses the light scheme;
 * DARK always uses the dark scheme.
 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Velvet brand palette, taken from the app icon: deep plum backgrounds with a
 * neon pink -> magenta -> vibrant purple gradient accent.
 */
object VelvetBrand {
    val Plum = Color(0xFF13091A)          // main background
    val PlumDeep = Color(0xFF1C0D25)      // secondary background
    val Violet = Color(0xFF28132F)        // surface
    val NeonPink = Color(0xFFEC3D86)      // primary accent
    val Magenta = Color(0xFFC52A91)       // secondary accent
    val Purple = Color(0xFFA43BC0)        // tertiary accent
    val SoftPink = Color(0xFFE56BAA)      // highlight
    val Lavender = Color(0xFFB9A5C4)      // muted text
    val White = Color(0xFFFFFFFF)

    /** The icon's pink -> magenta -> purple gradient. */
    val AccentGradient: List<Color> = listOf(NeonPink, Magenta, Purple)

    /** Lighter purple used where the accent must stay readable on dark plum. */
    val PurpleLight = Color(0xFFC273E8)
}

/**
 * Velvet dark scheme (default): deep plum surfaces, neon pink primary, soft pink
 * secondary and a readable vibrant purple tertiary.
 * A fixed light scheme exists for SYSTEM on a light phone. No dynamic color.
 */
private val VelvetDarkScheme = darkColorScheme(
    primary = VelvetBrand.NeonPink,
    onPrimary = Color(0xFF24060F),
    primaryContainer = Color(0xFF53132F),
    onPrimaryContainer = Color(0xFFFFD9E7),
    secondary = VelvetBrand.SoftPink,
    onSecondary = Color(0xFF2A0A1A),
    secondaryContainer = Color(0xFF4B1840),
    onSecondaryContainer = Color(0xFFFFD9EC),
    tertiary = VelvetBrand.PurpleLight,
    onTertiary = Color(0xFF240B33),
    tertiaryContainer = Color(0xFF4A1D63),
    onTertiaryContainer = Color(0xFFF3E1FF),
    background = VelvetBrand.Plum,
    onBackground = VelvetBrand.White,
    surface = VelvetBrand.PlumDeep,
    onSurface = VelvetBrand.White,
    surfaceVariant = VelvetBrand.Violet,
    onSurfaceVariant = VelvetBrand.Lavender,
    surfaceContainerLowest = Color(0xFF0E0514),
    surfaceContainerLow = Color(0xFF170B1F),
    surfaceContainer = VelvetBrand.PlumDeep,
    surfaceContainerHigh = Color(0xFF23102C),
    surfaceContainerHighest = Color(0xFF2D1538),
    surfaceBright = Color(0xFF35203F),
    surfaceDim = Color(0xFF170B1F),
    outline = Color(0xFF5A3E68),
    outlineVariant = Color(0xFF35203F),
    inverseSurface = Color(0xFFF7ECFF),
    inverseOnSurface = VelvetBrand.Violet,
    inversePrimary = VelvetBrand.Magenta,
    error = Color(0xFFFF6B81),
    onError = Color(0xFF2A0409),
    errorContainer = Color(0xFF7F1D2D),
    onErrorContainer = Color(0xFFFFDAD6),
)

/**
 * System dark scheme: used when the phone is in dark mode and the app follows it.
 * It is a lighter, softer plum than the DARK theme so the two choices look different.
 */
private val VelvetSystemDarkScheme = darkColorScheme(
    primary = VelvetBrand.NeonPink,
    onPrimary = Color(0xFF24060F),
    primaryContainer = Color(0xFF6A2340),
    onPrimaryContainer = Color(0xFFFFE3EE),
    secondary = VelvetBrand.SoftPink,
    onSecondary = Color(0xFF2A0A1A),
    secondaryContainer = Color(0xFF5E2652),
    onSecondaryContainer = Color(0xFFFFE3F2),
    tertiary = VelvetBrand.PurpleLight,
    onTertiary = Color(0xFF240B33),
    tertiaryContainer = Color(0xFF5C2B78),
    onTertiaryContainer = Color(0xFFF7EAFF),
    background = Color(0xFF33203F),
    onBackground = VelvetBrand.White,
    surface = Color(0xFF3D2749),
    onSurface = VelvetBrand.White,
    surfaceVariant = Color(0xFF4A3157),
    onSurfaceVariant = Color(0xFFE0D0E8),
    surfaceContainerLowest = Color(0xFF2B1A36),
    surfaceContainerLow = Color(0xFF362240),
    surfaceContainer = Color(0xFF3D2749),
    surfaceContainerHigh = Color(0xFF48305A),
    surfaceContainerHighest = Color(0xFF523869),
    surfaceBright = Color(0xFF5C4075),
    surfaceDim = Color(0xFF362240),
    outline = Color(0xFF8A6F9B),
    outlineVariant = Color(0xFF5C4568),
    inverseSurface = Color(0xFFF7ECFF),
    inverseOnSurface = Color(0xFF3D2749),
    inversePrimary = VelvetBrand.Magenta,
    error = Color(0xFFFF8095),
    onError = Color(0xFF2A0409),
    errorContainer = Color(0xFF8F2637),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val VelvetLightScheme = lightColorScheme(
    primary = VelvetBrand.Magenta,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E7),
    onPrimaryContainer = Color(0xFF3A0A25),
    secondary = Color(0xFF9C3FBF),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6E3FF),
    onSecondaryContainer = Color(0xFF2E1040),
    tertiary = Color(0xFF8E4BC4),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF3E1FF),
    onTertiaryContainer = Color(0xFF32134A),
    background = Color(0xFFFFF7FB),
    onBackground = Color(0xFF231226),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF231226),
    surfaceVariant = Color(0xFFF6E8F0),
    onSurfaceVariant = Color(0xFF6B5478),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF4F9),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFAEDF4),
    surfaceContainerHighest = Color(0xFFF4E3EE),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFEAD7E3),
    outline = Color(0xFF927A9E),
    outlineVariant = Color(0xFFE6D3DF),
    inverseSurface = Color(0xFF32233A),
    inverseOnSurface = Color(0xFFFFF7FB),
    inversePrimary = VelvetBrand.SoftPink,
    error = Color(0xFFC62841),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val VelvetShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val VelvetTypography = Typography(
    headlineLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp),
)

@Composable
fun VelvetTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    systemDark: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        !darkTheme -> VelvetLightScheme
        systemDark -> VelvetSystemDarkScheme
        else -> VelvetDarkScheme
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = VelvetTypography,
        shapes = VelvetShapes,
    ) {
        // Default text/icon colour for the whole app. Without this, text outside a
        // Surface (onboarding, music picker, full player, identify overlay) used the
        // framework default black and became unreadable on the dark plum background.
        // Surfaces, buttons and text fields still override it with their own colour.
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onBackground,
            content = content,
        )
    }
}
