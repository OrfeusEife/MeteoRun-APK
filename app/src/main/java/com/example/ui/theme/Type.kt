package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val OutfitFont = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold),
    Font(R.font.outfit, FontWeight.ExtraBold)
)

val PlusJakartaFont = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val JetBrainsMonoFont = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

fun meteoTypography(scale: Float = 1.0f): Typography {
    fun s(base: Float) = (base * scale).sp
    return Typography(
        displayLarge = TextStyle(
            fontFamily = OutfitFont,
            fontWeight = FontWeight.Bold,
            fontSize = s(38f),
            lineHeight = s(44f)
        ),
        displayMedium = TextStyle(
            fontFamily = OutfitFont,
            fontWeight = FontWeight.Bold,
            fontSize = s(30f),
            lineHeight = s(36f)
        ),
        headlineLarge = TextStyle(
            fontFamily = OutfitFont,
            fontWeight = FontWeight.Bold,
            fontSize = s(24f),
            lineHeight = s(30f)
        ),
        headlineMedium = TextStyle(
            fontFamily = OutfitFont,
            fontWeight = FontWeight.Bold,
            fontSize = s(20f),
            lineHeight = s(26f)
        ),
        titleLarge = TextStyle(
            fontFamily = OutfitFont,
            fontWeight = FontWeight.Bold,
            fontSize = s(17f),
            lineHeight = s(22f)
        ),
        titleMedium = TextStyle(
            fontFamily = PlusJakartaFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(15f),
            lineHeight = s(20f)
        ),
        titleSmall = TextStyle(
            fontFamily = PlusJakartaFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(13f),
            lineHeight = s(18f)
        ),
        bodyLarge = TextStyle(
            fontFamily = PlusJakartaFont,
            fontWeight = FontWeight.Normal,
            fontSize = s(15f),
            lineHeight = s(22f)
        ),
        bodyMedium = TextStyle(
            fontFamily = PlusJakartaFont,
            fontWeight = FontWeight.Normal,
            fontSize = s(13f),
            lineHeight = s(19f)
        ),
        bodySmall = TextStyle(
            fontFamily = PlusJakartaFont,
            fontWeight = FontWeight.Normal,
            fontSize = s(11.5f),
            lineHeight = s(16f)
        ),
        labelLarge = TextStyle(
            fontFamily = PlusJakartaFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(13f),
            lineHeight = s(18f)
        ),
        labelMedium = TextStyle(
            fontFamily = PlusJakartaFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(11.5f),
            lineHeight = s(15f)
        ),
        labelSmall = TextStyle(
            fontFamily = PlusJakartaFont,
            fontWeight = FontWeight.Medium,
            fontSize = s(10.5f),
            lineHeight = s(14f)
        )
    )
}
