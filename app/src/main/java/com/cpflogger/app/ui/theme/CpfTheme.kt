package com.cpflogger.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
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
    val assistantStart: Color,
    val assistantEnd: Color,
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
    assistantStart = Color(0xFFD2F2EF),
    assistantEnd = Color(0xFFDDECF7),
    carbs = Color(0xFF23936E),
    carbsDeep = Color(0xFF126346),
    carbsLight = Color(0xFFDCF4E5),
    protein = Color(0xFF8070CF),
    proteinDeep = Color(0xFF58469E),
    proteinLight = Color(0xFFEDE9FF),
    fat = Color(0xFFCE7837),
    fatDeep = Color(0xFF914309),
    fatLight = Color(0xFFFFECDD),
    overTarget = Color(0xFFAB4334),
    gentleError = Color(0xFFB42E4B),
    quickSetupRed = Color(0xFF126A50),
    onQuickSetupRed = Color.White,
    heatmapEmpty = Color(0xFFE6EDE7),
    heatmapNoteBorder = Color(0xFF58469E),
    heatmapLevel1 = Color(0xFFBCEAD3),
    heatmapLevel2 = Color(0xFF62BD97),
    heatmapLevel3 = Color(0xFF126A50),
    chartTarget = Color(0xFF647B89),
)

val DarkCpfColors = CpfExtendedColors(
    assistantStart = Color(0xFF164649),
    assistantEnd = Color(0xFF28465E),
    carbs = Color(0xFF65D6A8),
    carbsDeep = Color(0xFF90EAC0),
    carbsLight = Color(0xFF184437),
    protein = Color(0xFFAD9DF4),
    proteinDeep = Color(0xFFCEC2FF),
    proteinLight = Color(0xFF373054),
    fat = Color(0xFFF0A56B),
    fatDeep = Color(0xFFFFBF8B),
    fatLight = Color(0xFF4B3226),
    overTarget = Color(0xFFFFAB94),
    gentleError = Color(0xFFFFAFC0),
    quickSetupRed = Color(0xFF82E1B8),
    onQuickSetupRed = Color(0xFF043729),
    heatmapEmpty = Color(0xFF283D38),
    heatmapNoteBorder = Color(0xFFCEC2FF),
    heatmapLevel1 = Color(0xFF215D49),
    heatmapLevel2 = Color(0xFF369773),
    heatmapLevel3 = Color(0xFF82E1B8),
    chartTarget = Color(0xFF9EAFBC),
)

val LocalCpfColors = staticCompositionLocalOf { LightCpfColors }

private val LightScheme = lightColorScheme(
    primary = Color(0xFF126A50),
    onPrimary = Color.White,
    primaryContainer = LightCpfColors.carbsLight,
    onPrimaryContainer = Color(0xFF104D38),
    secondary = Color(0xFF485E56),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6F0E8),
    onSecondaryContainer = Color(0xFF264F41),
    tertiary = Color(0xFF604E9E),
    tertiaryContainer = LightCpfColors.proteinLight,
    onTertiaryContainer = LightCpfColors.proteinDeep,
    onTertiary = Color.White,
    error = LightCpfColors.gentleError,
    errorContainer = Color(0xFFFFE3E9), onErrorContainer = Color(0xFF851B36),
    onError = Color.White,
    background = Color(0xFFF7F7F1),
    onBackground = Color(0xFF1C302C),
    surface = Color.White,
    onSurface = Color(0xFF1C302C),
    surfaceVariant = Color(0xFFE5EDE7),
    onSurfaceVariant = Color(0xFF4B6059),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF4F7F2),
    surfaceContainer = Color(0xFFEFF3EE),
    surfaceContainerHigh = Color(0xFFE8EFE9),
    surfaceContainerHighest = Color(0xFFDEE9E1),
    surfaceBright = Color.White, surfaceDim = Color(0xFFDAE5DF),
    inverseSurface = Color(0xFF213A32), inverseOnSurface = Color(0xFFF7F7F1), inversePrimary = Color(0xFF82E1B8),
    outline = Color(0xFF70857B),
    outlineVariant = Color(0xFFD5E2D9),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF82E1B8), onPrimary = Color(0xFF043729),
    primaryContainer = DarkCpfColors.carbsLight, onPrimaryContainer = Color(0xFFC3F6DD),
    secondary = Color(0xFFB6D3C5), onSecondary = Color(0xFF16392B),
    secondaryContainer = Color(0xFF2C453C), onSecondaryContainer = Color(0xFFD9F0E3),
    tertiary = Color(0xFFCBBFFF), onTertiary = Color(0xFF322459),
    tertiaryContainer = DarkCpfColors.proteinLight, onTertiaryContainer = DarkCpfColors.proteinDeep,
    error = DarkCpfColors.gentleError, onError = Color(0xFF590C23),
    errorContainer = Color(0xFF632038), onErrorContainer = Color(0xFFFFDAE3),
    background = Color(0xFF111C1B), onBackground = Color(0xFFECF5F0),
    surface = Color(0xFF1C2B29), onSurface = Color(0xFFECF5F0),
    surfaceVariant = Color(0xFF354842), onSurfaceVariant = Color(0xFFBBD0C6),
    surfaceContainerLowest = Color(0xFF0D1615),
    surfaceContainerLow = Color(0xFF233531),
    surfaceContainer = Color(0xFF263B36),
    surfaceContainerHigh = Color(0xFF2B403A),
    surfaceContainerHighest = Color(0xFF354D46),
    surfaceBright = Color(0xFF41554E), surfaceDim = Color(0xFF111C1B),
    inverseSurface = Color(0xFFECF5F0), inverseOnSurface = Color(0xFF1C302C), inversePrimary = Color(0xFF126A50),
    outline = Color(0xFF8EAA9E), outlineVariant = Color(0xFF40584F),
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
            shapes = Shapes(extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(14.dp),
                medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(22.dp), extraLarge = RoundedCornerShape(28.dp)),
            content = content,
        )
    }
}
