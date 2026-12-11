package com.cpflogger.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class CpfExtendedColors(
    val carbs: Color,
    val protein: Color,
    val fat: Color,
    val overTarget: Color,
    val gentleError: Color,
    val quickSetupRed: Color,
    val onQuickSetupRed: Color,
    val heatmapEmpty: Color,
    val heatmapNoteBorder: Color,
    val heatmapLevel1: Color,
    val heatmapLevel2: Color,
    val heatmapLevel3: Color,
)

val LightCpfColors = CpfExtendedColors(
    carbs = Color(0xFF2E9E6B),
    protein = Color(0xFF2B8CBE),
    fat = Color(0xFFE09F3E),
    overTarget = Color(0xFFD97724),
    gentleError = Color(0xFFC84B4B),
    quickSetupRed = Color(0xFFD94A4A),
    onQuickSetupRed = Color(0xFFFFFFFF),
    heatmapEmpty = Color(0xFFEBF3ED),
    heatmapNoteBorder = Color(0xFF7FA990),
    heatmapLevel1 = Color(0xFFBFEAD0),
    heatmapLevel2 = Color(0xFF69C593),
    heatmapLevel3 = Color(0xFF248A59),
)

val DarkCpfColors = CpfExtendedColors(
    carbs = Color(0xFF68D8A3),
    protein = Color(0xFF72C3EE),
    fat = Color(0xFFF2BE6D),
    overTarget = Color(0xFFF4A259),
    gentleError = Color(0xFFF08A8A),
    quickSetupRed = Color(0xFFE05C5C),
    onQuickSetupRed = Color(0xFFFFFFFF),
    heatmapEmpty = Color(0xFF1B2821),
    heatmapNoteBorder = Color(0xFF7FA990),
    heatmapLevel1 = Color(0xFF1F4E37),
    heatmapLevel2 = Color(0xFF2E7D56),
    heatmapLevel3 = Color(0xFF58C88D),
)

val LocalCpfColors = staticCompositionLocalOf { LightCpfColors }

private val LightScheme = lightColorScheme(
    primary = Color(0xFF21784E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3F3E0),
    onPrimaryContainer = Color(0xFF0A3820),
    background = Color(0xFFF6FBF7),
    onBackground = Color(0xFF18241D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF18241D),
    surfaceVariant = Color(0xFFEEF6F0),
    onSurfaceVariant = Color(0xFF526358),
    surfaceContainerLow = Color(0xFFEEF6F0),
    surfaceContainerHigh = Color(0xFFE3EFE7),
    outlineVariant = Color(0xFFD7E5DC),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF6CD69D),
    onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF0F5232),
    onPrimaryContainer = Color(0xFFBFF0D3),
    background = Color(0xFF0F1713),
    onBackground = Color(0xFFE2ECE5),
    surface = Color(0xFF16221C),
    onSurface = Color(0xFFE2ECE5),
    surfaceVariant = Color(0xFF1C2B23),
    onSurfaceVariant = Color(0xFFA5B8AC),
    surfaceContainerLow = Color(0xFF1C2B23),
    surfaceContainerHigh = Color(0xFF24362C),
    outlineVariant = Color(0xFF2E4036),
)

val CpfTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
        fontFeatureSettings = "tnum",
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    ),
)

@Composable
fun CpfTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val scheme = if (darkTheme) DarkScheme else LightScheme
    val ext = if (darkTheme) DarkCpfColors else LightCpfColors
    CompositionLocalProvider(LocalCpfColors provides ext) {
        MaterialTheme(
            colorScheme = scheme,
            typography = CpfTypography,
            content = content,
        )
    }
}
