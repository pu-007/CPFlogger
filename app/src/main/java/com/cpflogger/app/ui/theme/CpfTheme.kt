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
    carbs = Color(0xFF007D78),
    carbsDeep = Color(0xFF006660),
    carbsMid = Color(0xFF007D78),
    carbsLight = Color(0xFFD3F5EE),
    protein = Color(0xFF3E70AD),
    proteinDeep = Color(0xFF305D91),
    proteinMid = Color(0xFF3E70AD),
    proteinLight = Color(0xFFE2EEFC),
    fat = Color(0xFF976000),
    fatDeep = Color(0xFF805000),
    fatMid = Color(0xFF976000),
    fatLight = Color(0xFFFFEEC9),
    overTarget = Color(0xFFD65D0E),
    gentleError = Color(0xFF9D0006),
    quickSetupRed = Color(0xFF007D78),
    onQuickSetupRed = Color.White,
    heatmapEmpty = Color(0xFFE6EFED),
    heatmapNoteBorder = Color(0xFF007D78),
    heatmapLevel1 = Color(0xFFB6EADF),
    heatmapLevel2 = Color(0xFF65C9BA),
    heatmapLevel3 = Color(0xFF007D78),
    chartTarget = Color(0xFF788B88),
)

val DarkCpfColors = CpfExtendedColors(
    carbs = Color(0xFF71D9C9),
    carbsDeep = Color(0xFF71D9C9),
    carbsMid = Color(0xFF275C55),
    carbsLight = Color(0xFF183B36),
    protein = Color(0xFFA2C9FF),
    proteinDeep = Color(0xFFA2C9FF),
    proteinMid = Color(0xFF345477),
    proteinLight = Color(0xFF23374E),
    fat = Color(0xFFF2C772),
    fatDeep = Color(0xFFF2C772),
    fatMid = Color(0xFF685026),
    fatLight = Color(0xFF3E321D),
    overTarget = Color(0xFFFE8019),
    gentleError = Color(0xFFFB4934),
    quickSetupRed = Color(0xFF71D9C9),
    onQuickSetupRed = Color(0xFF003832),
    heatmapEmpty = Color(0xFF263A36),
    heatmapNoteBorder = Color(0xFF71D9C9),
    heatmapLevel1 = Color(0xFF285E54),
    heatmapLevel2 = Color(0xFF3F9989),
    heatmapLevel3 = Color(0xFF71D9C9),
    chartTarget = Color(0xFF9AAEAA),
)

val LocalCpfColors = staticCompositionLocalOf { LightCpfColors }

private val LightScheme = lightColorScheme(
    primary = Color(0xFF007D78),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFF5EC),
    onPrimaryContainer = Color(0xFF004D46),
    secondary = Color(0xFF476A78),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0EFF4),
    onSecondaryContainer = Color(0xFF254651),
    tertiary = Color(0xFF805B31),
    onTertiary = Color.White,
    error = Color(0xFF9D0006),
    onError = Color.White,
    background = Color(0xFFF4FAF8),
    onBackground = Color(0xFF19332F),
    surface = Color.White,
    onSurface = Color(0xFF19332F),
    surfaceVariant = Color(0xFFE8F2EF),
    onSurfaceVariant = Color(0xFF526963),
    surfaceContainerLow = Color(0xFFEDF6F3),
    surfaceContainerHigh = Color(0xFFE0EFEB),
    outline = Color(0xFF6D8780),
    outlineVariant = Color(0xFFD3E4DE),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF71D9C9),
    onPrimary = Color(0xFF003832),
    primaryContainer = Color(0xFF21554C),
    onPrimaryContainer = Color(0xFFCFF5EC),
    secondary = Color(0xFFACCBD7),
    onSecondary = Color(0xFF133640),
    secondaryContainer = Color(0xFF304E57),
    onSecondaryContainer = Color(0xFFD1EAF2),
    tertiary = Color(0xFFD3869B),
    onTertiary = Color(0xFF282828),
    error = Color(0xFFFB4934),
    onError = Color(0xFF282828),
    background = Color(0xFF10201D),
    onBackground = Color(0xFFE0EFE9),
    surface = Color(0xFF172B26),
    onSurface = Color(0xFFE0EFE9),
    surfaceVariant = Color(0xFF2B4039),
    onSurfaceVariant = Color(0xFFADC5BB),
    surfaceContainerLow = Color(0xFF1C332B),
    surfaceContainerHigh = Color(0xFF304B40),
    outline = Color(0xFF8BA79A),
    outlineVariant = Color(0xFF3B5649),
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
