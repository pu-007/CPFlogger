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
    val carbsDeep: Color,
    val carbsLight: Color,

    val protein: Color,
    val proteinDeep: Color,
    val proteinLight: Color,

    val fat: Color,
    val fatDeep: Color,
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
    carbs = Color(0xFF226F61),
    carbsDeep = Color(0xFF206B5C),
    carbsLight = Color(0xFFE1F1E8),
    protein = Color(0xFFB76055),
    proteinDeep = Color(0xFF99473D),
    proteinLight = Color(0xFFFBE8E2),
    fat = Color(0xFFB17621),
    fatDeep = Color(0xFF86520F),
    fatLight = Color(0xFFFFF0D3),
    overTarget = Color(0xFFA25118),
    gentleError = Color(0xFFB33D37),
    quickSetupRed = Color(0xFF226F61),
    onQuickSetupRed = Color.White,
    heatmapEmpty = Color(0xFFEAE9E1),
    heatmapNoteBorder = Color(0xFF226F61),
    heatmapLevel1 = Color(0xFFB9DFD1),
    heatmapLevel2 = Color(0xFF65B19F),
    heatmapLevel3 = Color(0xFF226F61),
    chartTarget = Color(0xFF788B88),
)

val DarkCpfColors = CpfExtendedColors(
    carbs = Color(0xFF8BD5BC),
    carbsDeep = Color(0xFF8BD5BC),
    carbsLight = Color(0xFF23483E),
    protein = Color(0xFFF6A99A),
    proteinDeep = Color(0xFFF6A99A),
    proteinLight = Color(0xFF4B302D),
    fat = Color(0xFFEBC17F),
    fatDeep = Color(0xFFEBC17F),
    fatLight = Color(0xFF49391E),
    overTarget = Color(0xFFFFBA79),
    gentleError = Color(0xFFFFAFA4),
    quickSetupRed = Color(0xFF8BD5BC),
    onQuickSetupRed = Color(0xFF0A382D),
    heatmapEmpty = Color(0xFF263A36),
    heatmapNoteBorder = Color(0xFF8BD5BC),
    heatmapLevel1 = Color(0xFF285E54),
    heatmapLevel2 = Color(0xFF3F9989),
    heatmapLevel3 = Color(0xFF8BD5BC),
    chartTarget = Color(0xFF9AAEAA),
)

val LocalCpfColors = staticCompositionLocalOf { LightCpfColors }

private val LightScheme = lightColorScheme(
    primary = Color(0xFF226F61),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEFE6),
    onPrimaryContainer = Color(0xFF194D42),
    secondary = Color(0xFF705B46),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF5EADD),
    onSecondaryContainer = Color(0xFF56412D),
    tertiary = Color(0xFF895527),
    onTertiary = Color.White,
    error = Color(0xFFB33D37),
    onError = Color.White,
    background = Color(0xFFF8F6EF),
    onBackground = Color(0xFF2E352F),
    surface = Color.White,
    onSurface = Color(0xFF2E352F),
    surfaceVariant = Color(0xFFECECE3),
    onSurfaceVariant = Color(0xFF63685F),
    surfaceContainerLow = Color(0xFFF5F4ED),
    surfaceContainerHigh = Color(0xFFEDECE3),
    surfaceContainer = Color(0xFFF5F4ED),
    surfaceContainerHighest = Color(0xFFECECE3),
    outline = Color(0xFF84877D),
    outlineVariant = Color(0xFFE5E4DA),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF8BD5BC),
    onPrimary = Color(0xFF0A382D),
    primaryContainer = Color(0xFF284E41),
    onPrimaryContainer = Color(0xFFDCEFE6),
    secondary = Color(0xFFE0C2A4),
    onSecondary = Color(0xFF442F1C),
    secondaryContainer = Color(0xFF4B3E30),
    onSecondaryContainer = Color(0xFFF8E2CB),
    tertiary = Color(0xFFEAC18E),
    onTertiary = Color(0xFF282828),
    error = Color(0xFFFFAFA4),
    onError = Color(0xFF282828),
    background = Color(0xFF191C19),
    onBackground = Color(0xFFF2F0E7),
    surface = Color(0xFF232823),
    onSurface = Color(0xFFF2F0E7),
    surfaceVariant = Color(0xFF343B34),
    onSurfaceVariant = Color(0xFFBFC6B9),
    surfaceContainerLow = Color(0xFF2B302B),
    surfaceContainerHigh = Color(0xFF393F38),
    surfaceContainer = Color(0xFF303630),
    surfaceContainerHighest = Color(0xFF404740),
    outline = Color(0xFF90988E),
    outlineVariant = Color(0xFF444B43),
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
