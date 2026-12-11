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
)

val LightCpfColors = CpfExtendedColors(
    // 莫兰迪鼠尾草绿系 (Carbs) — 3 distinct luminance tiers with ≥4.5:1 text contrast
    carbs = Color(0xFF4F8A6E),
    carbsDeep = Color(0xFF285943),
    carbsMid = Color(0xFF3A7359),
    carbsLight = Color(0xFFDDEEE4),

    // 莫兰迪雾霾青蓝系 (Protein) — 3 distinct luminance tiers with ≥4.5:1 text contrast
    protein = Color(0xFF557FA1),
    proteinDeep = Color(0xFF2B5272),
    proteinMid = Color(0xFF3E6C8F),
    proteinLight = Color(0xFFDEEBF4),

    // 莫兰迪暖杏驼黄系 (Fat) — 3 distinct luminance tiers with ≥4.5:1 text contrast
    fat = Color(0xFFC89155),
    fatDeep = Color(0xFF7B4E1D),
    fatMid = Color(0xFF9C662B),
    fatLight = Color(0xFFF6E9D8),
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
    // Dark Morandi Sage (Carbs)
    carbs = Color(0xFF7EC29E),
    carbsDeep = Color(0xFFBCE6CE),
    carbsMid = Color(0xFF2D5E46),
    carbsLight = Color(0xFF1D362A),

    // Dark Morandi Slate Blue (Protein)
    protein = Color(0xFF83B3D6),
    proteinDeep = Color(0xFFC3DFEF),
    proteinMid = Color(0xFF2B4F6B),
    proteinLight = Color(0xFF1C3040),

    // Dark Morandi Warm Sand (Fat)
    fat = Color(0xFFDFB07A),
    fatDeep = Color(0xFFF5D8B3),
    fatMid = Color(0xFF6B4A24),
    fatLight = Color(0xFF382817),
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
