package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val CairoFontFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal),
    Font(R.font.cairo, FontWeight.Medium),
    Font(R.font.cairo, FontWeight.SemiBold),
    Font(R.font.cairo, FontWeight.Bold),
)

val IbmPlexArabicFontFamily = FontFamily(
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Bold),
)

fun moallemTypography(scale: Float = 1.0f): Typography {
    fun s(v: Float) = (v * scale).sp
    return Typography(
        displayLarge = TextStyle(
            fontFamily = CairoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(34f),
            lineHeight = s(42f),
        ),
        displayMedium = TextStyle(
            fontFamily = CairoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(28f),
            lineHeight = s(36f),
        ),
        headlineLarge = TextStyle(
            fontFamily = CairoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(24f),
            lineHeight = s(32f),
        ),
        headlineMedium = TextStyle(
            fontFamily = CairoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(20f),
            lineHeight = s(28f),
        ),
        headlineSmall = TextStyle(
            fontFamily = CairoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(18f),
            lineHeight = s(25f),
        ),
        titleLarge = TextStyle(
            fontFamily = CairoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(17f),
            lineHeight = s(24f),
        ),
        titleMedium = TextStyle(
            fontFamily = CairoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(15f),
            lineHeight = s(22f),
        ),
        titleSmall = TextStyle(
            fontFamily = CairoFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = s(13.5f),
            lineHeight = s(19f),
        ),
        bodyLarge = TextStyle(
            fontFamily = IbmPlexArabicFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(15.5f),
            lineHeight = s(23f),
        ),
        bodyMedium = TextStyle(
            fontFamily = IbmPlexArabicFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(14f),
            lineHeight = s(21f),
        ),
        bodySmall = TextStyle(
            fontFamily = IbmPlexArabicFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(12.5f),
            lineHeight = s(18f),
        ),
        labelLarge = TextStyle(
            fontFamily = CairoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(13.5f),
            lineHeight = s(18f),
        ),
        labelMedium = TextStyle(
            fontFamily = CairoFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = s(12f),
            lineHeight = s(16f),
        ),
        labelSmall = TextStyle(
            fontFamily = IbmPlexArabicFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = s(11f),
            lineHeight = s(15f),
        ),
    )
}
