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
    // Morandi 3-family macro palette (each has 3 luminance tiers: deep=grams, mid=eaten%, light=quota%)
    val carbs: Color,
    val carbsDeep: Color,
    val carbsMid: Color,
    val carbsLight: Color,

    val protein: Color,
    val proteinDeep: Color,
    val proteinMid: Color,
    val proteinLight: Color,

    val fat: Color,
    val fatDeep: Color,
    val fatMid: Color,
    val fatLight: Color,

    val overTarget: Color,
    val gentleError: Color,
    val quickSetupRed: Color,
    val onQuickSetupRed: Color,
    val heatmapEmpty: Color,
    val heatmapNoteBorder: Color,
    val heatmapLevel1: Color,
    val heatmapLevel2: Color,
    val heatmapLevel3: Color,
    val chartTarget: Color,
)

val LightCpfColors = CpfExtendedColors(
    carbs = Color(0xFF79740E),
    carbsDeep = Color(0xFF665C00),
    carbsMid = Color(0xFF79740E),
    carbsLight = Color(0xFFEBDBB2),
    protein = Color(0xFF076678),
    proteinDeep = Color(0xFF075565),
    proteinMid = Color(0xFF076678),
    proteinLight = Color(0xFFD5C4A1),
    fat = Color(0xFFAF3A03),
    fatDeep = Color(0xFF9D3A00),
    fatMid = Color(0xFFAF3A03),
    fatLight = Color(0xFFF2E5BC),
    overTarget = Color(0xFFD65D0E),
    gentleError = Color(0xFF9D0006),
    quickSetupRed = Color(0xFFCC241D),
    onQuickSetupRed = Color(0xFFFBF1C7),
    heatmapEmpty = Color(0xFFEBDBB2),
    heatmapNoteBorder = Color(0xFF689D6A),
    heatmapLevel1 = Color(0xFFB8BB26),
    heatmapLevel2 = Color(0xFF98971A),
    heatmapLevel3 = Color(0xFF79740E),
    chartTarget = Color(0xFF7C6F64),
)

val DarkCpfColors = CpfExtendedColors(
    carbs = Color(0xFFB8BB26),
    carbsDeep = Color(0xFFB8BB26),
    carbsMid = Color(0xFF665C00),
    carbsLight = Color(0xFF3C3836),
    protein = Color(0xFF8EC07C),
    proteinDeep = Color(0xFF8EC07C),
    proteinMid = Color(0xFF075565),
    proteinLight = Color(0xFF3C3836),
    fat = Color(0xFFFABD2F),
    fatDeep = Color(0xFFFABD2F),
    fatMid = Color(0xFF7C4A03),
    fatLight = Color(0xFF504945),
    overTarget = Color(0xFFFE8019),
    gentleError = Color(0xFFFB4934),
    quickSetupRed = Color(0xFFFB4934),
    onQuickSetupRed = Color(0xFF282828),
    heatmapEmpty = Color(0xFF3C3836),
    heatmapNoteBorder = Color(0xFF8EC07C),
    heatmapLevel1 = Color(0xFF689D6A),
    heatmapLevel2 = Color(0xFF98971A),
    heatmapLevel3 = Color(0xFFB8BB26),
    chartTarget = Color(0xFF928374),
)

val LocalCpfColors = staticCompositionLocalOf { LightCpfColors }

private val LightScheme = lightColorScheme(
    primary = Color(0xFF79740E),
    onPrimary = Color(0xFFFBF1C7),
    primaryContainer = Color(0xFFD5C4A1),
    onPrimaryContainer = Color(0xFF282828),
    secondary = Color(0xFF076678),
    onSecondary = Color(0xFFFBF1C7),
    secondaryContainer = Color(0xFFD5C4A1),
    onSecondaryContainer = Color(0xFF282828),
    tertiary = Color(0xFF8F3F71),
    onTertiary = Color(0xFFFBF1C7),
    error = Color(0xFF9D0006),
    onError = Color(0xFFFBF1C7),
    background = Color(0xFFFBF1C7),
    onBackground = Color(0xFF3C3836),
    surface = Color(0xFFF9F5D7),
    onSurface = Color(0xFF3C3836),
    surfaceVariant = Color(0xFFEBDBB2),
    onSurfaceVariant = Color(0xFF665C54),
    surfaceContainerLow = Color(0xFFEBDBB2),
    surfaceContainerHigh = Color(0xFFD5C4A1),
    outline = Color(0xFF7C6F64),
    outlineVariant = Color(0xFFA89984),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFB8BB26),
    onPrimary = Color(0xFF282828),
    primaryContainer = Color(0xFF504945),
    onPrimaryContainer = Color(0xFFFBF1C7),
    secondary = Color(0xFF83A598),
    onSecondary = Color(0xFF1D2021),
    secondaryContainer = Color(0xFF3C3836),
    onSecondaryContainer = Color(0xFFEBDBB2),
    tertiary = Color(0xFFD3869B),
    onTertiary = Color(0xFF282828),
    error = Color(0xFFFB4934),
    onError = Color(0xFF282828),
    background = Color(0xFF282828),
    onBackground = Color(0xFFEBDBB2),
    surface = Color(0xFF32302F),
    onSurface = Color(0xFFEBDBB2),
    surfaceVariant = Color(0xFF3C3836),
    onSurfaceVariant = Color(0xFFBDAE93),
    surfaceContainerLow = Color(0xFF3C3836),
    surfaceContainerHigh = Color(0xFF504945),
    outline = Color(0xFF928374),
    outlineVariant = Color(0xFF665C54),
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
