package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Use Android's true multi-weight hinted sans-serif family (Roboto for Latin,
 * system Noto Sans Ethiopic Regular/Bold for Ge'ez/Amharic).
 *
 * Previously, single static 400-weight .ttf files were registered across every
 * weight (Medium/SemiBold/Bold/ExtraBold), which caused synthetic faux-bold
 * smearing and blurry headings. True hinted weights render razor-sharp at every DPI.
 */
val PlusJakartaSans: FontFamily = FontFamily.SansSerif
val NotoSansEthiopic: FontFamily = FontFamily.SansSerif
val InterFontFamily: FontFamily = FontFamily.SansSerif

fun appFontFamily(isAmharic: Boolean): FontFamily = FontFamily.SansSerif

/**
 * Fixed 6-step type scale: 12 / 14 / 16 / 20 / 28 / 40 sp
 * Crisp optical tracking and extra vertical line-height headroom for Ethiopic script.
 */
fun buildAppTypography(isAmharic: Boolean): Typography {
    val family = appFontFamily(isAmharic)
    val lhBoost = if (isAmharic) 4 else 0

    return Typography(
        displayLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 40.sp,
            lineHeight = (46 + lhBoost).sp,
            letterSpacing = (-0.8).sp
        ),
        displaySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            lineHeight = (34 + lhBoost).sp,
            letterSpacing = (-0.4).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            lineHeight = (34 + lhBoost).sp,
            letterSpacing = (-0.4).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = (26 + lhBoost).sp,
            letterSpacing = (-0.2).sp
        ),
        titleLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = (26 + lhBoost).sp,
            letterSpacing = (-0.2).sp
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = (22 + lhBoost).sp,
            letterSpacing = 0.sp
        ),
        titleSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = (20 + lhBoost).sp,
            letterSpacing = 0.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = (24 + lhBoost).sp,
            letterSpacing = 0.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = (20 + lhBoost).sp,
            letterSpacing = 0.sp
        ),
        bodySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = (18 + lhBoost).sp,
            letterSpacing = 0.1.sp
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = (20 + lhBoost).sp,
            letterSpacing = 0.sp
        ),
        labelMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = (16 + lhBoost).sp,
            letterSpacing = 0.1.sp
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = (16 + lhBoost).sp,
            letterSpacing = 0.1.sp
        )
    )
}

val Typography = buildAppTypography(isAmharic = false)

/** Helper style for aligned tabular numerals (stats, Birr amounts, serials, dates). */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
