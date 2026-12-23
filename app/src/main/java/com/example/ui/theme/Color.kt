package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * ETB Verify Design System Color Tokens
 *
 * Strictly ONE accent color: Brand Lime (#DFEB1A)
 * Neutrals are subtly tinted toward warm lime-olive — NEVER pure #000000 or pure #FFFFFF.
 * Every text/background pair meets WCAG AA (4.5:1+) in both Light and Dark mode.
 */
val BrandLime = Color(0xFFDFEB1A)
val BrandLimePressed = Color(0xFFC9D412)
val BrandLimeGlow = BrandLime
val BrandLimeDeep = BrandLimePressed

// Lime-tinted Ink & Paper (no pure black #000, no pure white #FFF)
val BrandInk = Color(0xFF141610)
val BrandInkDeep = Color(0xFF10120D)
val BrandOffWhite = Color(0xFFF3F4EE)
val BrandWhite = Color(0xFFFBFBF7)

// High-contrast crisp secondary neutrals
val MutedLight = Color(0xFF4F5447)
val MutedDark = Color(0xFFB6BCA9)

// Surfaces & crisp 1px hairlines
val CardLight = Color(0xFFFAFBF6)
val CardSubtleLight = Color(0xFFEBECE5)
val CardElevatedLight = Color(0xFFE3E5DC)
val HairlineLight = Color(0xFFD5D9CC)

val CardDark = Color(0xFF171B12)
val CardElevatedDark = Color(0xFF202518)
val CardHighestDark = Color(0xFF282F1F)
val HairlineDark = Color(0xFF2B3221)

// Semantic Status Colors (always paired with icon + text label)
val GenuineGreen = Color(0xFF176938)
val GenuineGreenBright = Color(0xFF208448)
val GenuineGreenDark = Color(0xFF66DE94)
val GenuineBgLight = Color(0xFFE9F4EC)
val GenuineBorderLight = Color(0x3D176938)
val GenuineBgDark = Color(0xFF15221A)
val GenuineBorderDark = Color(0x4066DE94)

val SuspectRed = Color(0xFFA82419)
val SuspectRedBright = Color(0xFFC83024)
val SuspectRedDark = Color(0xFFF58E84)
val SuspectBgLight = Color(0xFFF8EBE9)
val SuspectBorderLight = Color(0x3DA82419)
val SuspectBgDark = Color(0xFF251614)
val SuspectBorderDark = Color(0x40F58E84)

val ScanAgainAmber = Color(0xFF834C06)
val ScanAgainAmberBright = Color(0xFFB3690A)
val ScanAgainAmberDark = Color(0xFFF0C46B)
val ScanAgainBgLight = Color(0xFFF8F1E4)
val ScanAgainBorderLight = Color(0x3D834C06)
val ScanAgainBgDark = Color(0xFF241D11)
val ScanAgainBorderDark = Color(0x40F0C46B)

val InfoBlueLight = Color(0xFF1F4E94)
val InfoBlueBgLight = Color(0xFFEBF0F7)
val InfoBlueBorderLight = Color(0x3D1F4E94)
val InfoBlueDark = Color(0xFF8FB8F2)
val InfoBlueBgDark = Color(0xFF151E2B)
val InfoBlueBorderDark = Color(0x408FB8F2)

// Kept for subtle edge highlights / legacy references
val GlowLimeStrong = Color(0xFF282D12)
val GlowLimeMid = Color(0xFF1E2210)
val GlowLimeSoft = Color(0xFF16190E)
val GlowLimeLightWash = Color(0xFFE7EBC8)
val HairlineGlassTopDark = HairlineDark
val HairlineGlassBottomDark = HairlineDark
val HairlineSubtleDark = HairlineDark

@Immutable
data class ETBColorTokens(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val cardSubtle: Color,
    val cardElevated: Color,
    val border: Color,
    val glassRimTop: Color,
    val glassRimBottom: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val heroCard: Color,
    val heroBorder: Color,
    val heroText: Color,
    val heroSubText: Color,
    val heroPillBg: Color,
    val genuineFg: Color,
    val genuineBg: Color,
    val genuineBorder: Color,
    val genuineSolid: Color,
    val suspectFg: Color,
    val suspectBg: Color,
    val suspectBorder: Color,
    val suspectSolid: Color,
    val amberFg: Color,
    val amberBg: Color,
    val amberBorder: Color,
    val infoFg: Color,
    val infoBg: Color,
    val infoBorder: Color,
    val accentFg: Color
)

val LightETBColors = ETBColorTokens(
    isDark = false,
    background = BrandOffWhite,
    card = CardLight,
    cardSubtle = CardSubtleLight,
    cardElevated = CardElevatedLight,
    border = HairlineLight,
    glassRimTop = HairlineLight,
    glassRimBottom = HairlineLight,
    textPrimary = BrandInk,
    textSecondary = MutedLight,
    heroCard = BrandInk,
    heroBorder = Color(0x28141610),
    heroText = BrandWhite,
    heroSubText = MutedDark,
    heroPillBg = Color(0xFF23261F),
    genuineFg = GenuineGreen,
    genuineBg = GenuineBgLight,
    genuineBorder = GenuineBorderLight,
    genuineSolid = GenuineGreen,
    suspectFg = SuspectRed,
    suspectBg = SuspectBgLight,
    suspectBorder = SuspectBorderLight,
    suspectSolid = SuspectRed,
    amberFg = ScanAgainAmber,
    amberBg = ScanAgainBgLight,
    amberBorder = ScanAgainBorderLight,
    infoFg = InfoBlueLight,
    infoBg = InfoBlueBgLight,
    infoBorder = InfoBlueBorderLight,
    accentFg = BrandInk
)

val DarkETBColors = ETBColorTokens(
    isDark = true,
    background = BrandInkDeep,
    card = CardDark,
    cardSubtle = CardElevatedDark,
    cardElevated = CardHighestDark,
    border = HairlineDark,
    glassRimTop = HairlineDark,
    glassRimBottom = HairlineDark,
    textPrimary = Color(0xFFF1F2EC),
    textSecondary = MutedDark,
    heroCard = CardElevatedDark,
    heroBorder = HairlineDark,
    heroText = Color(0xFFF1F2EC),
    heroSubText = MutedDark,
    heroPillBg = CardHighestDark,
    genuineFg = GenuineGreenDark,
    genuineBg = GenuineBgDark,
    genuineBorder = GenuineBorderDark,
    genuineSolid = GenuineGreenBright,
    suspectFg = SuspectRedDark,
    suspectBg = SuspectBgDark,
    suspectBorder = SuspectBorderDark,
    suspectSolid = SuspectRedBright,
    amberFg = ScanAgainAmberDark,
    amberBg = ScanAgainBgDark,
    amberBorder = ScanAgainBorderDark,
    infoFg = InfoBlueDark,
    infoBg = InfoBlueBgDark,
    infoBorder = InfoBlueBorderDark,
    accentFg = BrandLime
)

val LocalETBColors = staticCompositionLocalOf { DarkETBColors }

// Legacy aliases kept for compatibility
val EthioGreen = GenuineGreen
val EthioGreenContainer = GenuineGreenBright
val OnEthioGreen = BrandWhite
val EthioGreenFixed = BrandLime

val EthioGold = ScanAgainAmber
val EthioGoldContainer = BrandLime
val OnEthioGoldContainer = BrandInk

val EthioRed = SuspectRed
val EthioRedContainer = SuspectRedBright
val OnEthioRed = BrandWhite

val SurfaceLight = BrandOffWhite
val SurfaceDimLight = CardElevatedLight
val SurfaceContainerLowest = CardLight
val SurfaceContainerLow = CardSubtleLight
val SurfaceContainer = CardSubtleLight
val SurfaceContainerHigh = CardElevatedLight
val SurfaceContainerHighest = HairlineLight
val OnSurfaceLight = BrandInk
val OnSurfaceVariantLight = MutedLight
val OutlineLight = Color(0xFF707568)
val OutlineVariantLight = HairlineLight

val SurfaceDark = BrandInkDeep
val SurfaceContainerDark = CardDark
val SurfaceContainerHighDark = CardElevatedDark
val OnSurfaceDark = Color(0xFFF1F2EC)
val OnSurfaceVariantDark = MutedDark
val PrimaryDark = BrandLime
val SecondaryDark = BrandLimePressed
val TertiaryDark = SuspectRedDark

val BadgeAuthenticBg = GenuineBgLight
val BadgeAuthenticBorder = GenuineBorderLight
val BadgeAuthenticText = GenuineGreen

val BadgeSuspiciousBg = ScanAgainBgLight
val BadgeSuspiciousBorder = ScanAgainBorderLight
val BadgeSuspiciousText = ScanAgainAmber

val BadgeCounterfeitBg = SuspectBgLight
val BadgeCounterfeitBorder = SuspectBorderLight
val BadgeCounterfeitText = SuspectRed
