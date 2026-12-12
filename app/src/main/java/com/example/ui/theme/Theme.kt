package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Immutable
data class MoallemExtendedColors(
    val gold: Color,
    val goldContainer: Color,
    val onGoldContainer: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val academicBlue: Color,
    val academicBlueContainer: Color,
    val cardBorder: Color,
    val navContainer: Color,
    val heroTint: Color,
    val statLavenderBg: Color,
    val statLavenderTint: Color,
    val statSkyBg: Color,
    val statSkyTint: Color,
    val statAmberBg: Color,
    val statAmberTint: Color,
    val statMintBg: Color,
    val statMintTint: Color,
    val userBubble: Color,
    val aiBubble: Color,
    val isDark: Boolean,
)

private val LightExtendedColors = MoallemExtendedColors(
    gold = ChampagneGold,
    goldContainer = ChampagneGoldContainer,
    onGoldContainer = OnChampagneGold,
    success = EmeraldSuccess,
    successContainer = EmeraldSuccessContainer,
    warning = AmberWarning,
    warningContainer = AmberWarningContainer,
    academicBlue = CalmAcademicBlue,
    academicBlueContainer = CalmAcademicBlueContainer,
    cardBorder = IvoryOutline,
    navContainer = DeepNavy,
    heroTint = WarmIvoryHero,
    statLavenderBg = StatLavenderBg,
    statLavenderTint = StatLavenderTint,
    statSkyBg = StatSkyBg,
    statSkyTint = StatSkyTint,
    statAmberBg = StatAmberBg,
    statAmberTint = StatAmberTint,
    statMintBg = StatMintBg,
    statMintTint = StatMintTint,
    userBubble = UserBubbleIvory,
    aiBubble = AiBubbleSky,
    isDark = false,
)

private val DarkExtendedColors = MoallemExtendedColors(
    gold = ChampagneGoldBright,
    goldContainer = Color(0xFF3A2E14),
    onGoldContainer = Color(0xFFF6E2B1),
    success = Color(0xFF42C587),
    successContainer = Color(0xFF143526),
    warning = Color(0xFFF0A748),
    warningContainer = Color(0xFF3B280D),
    academicBlue = Color(0xFF6FA8DC),
    academicBlueContainer = Color(0xFF163047),
    cardBorder = DarkOutline,
    navContainer = Color(0xFF08172C),
    heroTint = Color(0xFF182438),
    statLavenderBg = Color(0xFF1E243B),
    statLavenderTint = Color(0xFF9AA8F2),
    statSkyBg = Color(0xFF16283B),
    statSkyTint = Color(0xFF75B9F5),
    statAmberBg = Color(0xFF332613),
    statAmberTint = Color(0xFFF4B65B),
    statMintBg = Color(0xFF132E22),
    statMintTint = Color(0xFF56D297),
    userBubble = Color(0xFF28241C),
    aiBubble = Color(0xFF172B42),
    isDark = true,
)

val LocalMoallemColors = staticCompositionLocalOf { LightExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = DeepNavy,
    onPrimary = Color.White,
    primaryContainer = DeepNavyContainer,
    onPrimaryContainer = OnDeepNavyContainer,
    secondary = ChampagneGold,
    onSecondary = OnChampagneGold,
    secondaryContainer = ChampagneGoldContainer,
    onSecondaryContainer = OnChampagneGold,
    tertiary = CalmAcademicBlue,
    onTertiary = Color.White,
    tertiaryContainer = CalmAcademicBlueContainer,
    onTertiaryContainer = OnCalmAcademicBlueContainer,
    background = WarmIvory,
    onBackground = InkPrimary,
    surface = WarmIvorySurface,
    onSurface = InkPrimary,
    surfaceVariant = WarmIvoryVariant,
    onSurfaceVariant = InkSecondary,
    outline = IvoryOutline,
    outlineVariant = Color(0xFFEBE4D4),
    error = CrimsonError,
    onError = Color.White,
    errorContainer = CrimsonErrorContainer,
    onErrorContainer = Color(0xFF4A0E0E),
)

private val DarkColorScheme = darkColorScheme(
    primary = ChampagneGoldBright,
    onPrimary = Color(0xFF1F1603),
    primaryContainer = DeepNavyLight,
    onPrimaryContainer = Color(0xFFE4ECF8),
    secondary = Color(0xFF8BB7E3),
    onSecondary = Color(0xFF0A2136),
    secondaryContainer = Color(0xFF1A334B),
    onSecondaryContainer = Color(0xFFD6E7F5),
    tertiary = Color(0xFF56C992),
    onTertiary = Color(0xFF072B19),
    tertiaryContainer = Color(0xFF143827),
    onTertiaryContainer = Color(0xFFC8F5DE),
    background = DarkCharcoal,
    onBackground = DarkInkPrimary,
    surface = DarkSurface,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkInkSecondary,
    outline = DarkOutline,
    outlineVariant = Color(0xFF253048),
    error = Color(0xFFF08080),
    onError = Color(0xFF420A0A),
    errorContainer = Color(0xFF4D1A1A),
    onErrorContainer = Color(0xFFFFDADA),
)

val MoallemShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MoallemTheme(
    darkTheme: Boolean = false,
    fontScale: Float = 1.0f,
    isArabic: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalMoallemColors provides extendedColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = moallemTypography(fontScale),
            shapes = MoallemShapes,
            content = content,
        )
    }
}
