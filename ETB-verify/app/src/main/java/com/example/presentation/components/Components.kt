package com.example.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.presentation.localization.Loc
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*

/**
 * Clean brand-tinted canvas.
 */
@Composable
fun GlowingAppBackground(
    modifier: Modifier = Modifier,
    intenseCenter: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val bg = ETBTheme.colors.background
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
    ) {
        content()
    }
}

/**
 * Quiet structural surface with unified radius and crisp 1px low-opacity hairline border.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = AppRadius.largeShape,
    containerColor: Color = ETBTheme.colors.card,
    showOrganicPattern: Boolean = false,
    glowTint: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = ETBTheme.colors
    val borderColor = glowTint ?: colors.border
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        }
                    )
                } else {
                    Modifier
                }
            )
    ) {
        content()
    }
}

/**
 * Signature Brand Lime hero card with subtle corner registration brackets.
 */
@Composable
fun LimeWaveHeroCard(
    modifier: Modifier = Modifier,
    shape: Shape = AppRadius.largeShape,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .clip(shape)
            .background(BrandLime)
            .border(width = 1.dp, color = Color(0xFFC2CE10), shape = shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onClick()
                        }
                    )
                } else {
                    Modifier
                }
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val inset = 10.dp.toPx()
            val arm = 12.dp.toPx()
            val stroke = 1.5.dp.toPx()
            val ink = BrandInk.copy(alpha = 0.22f)

            drawLine(ink, Offset(inset, inset + arm), Offset(inset, inset), stroke, StrokeCap.Round)
            drawLine(ink, Offset(inset, inset), Offset(inset + arm, inset), stroke, StrokeCap.Round)
            drawLine(ink, Offset(w - inset - arm, inset), Offset(w - inset, inset), stroke, StrokeCap.Round)
            drawLine(ink, Offset(w - inset, inset), Offset(w - inset, inset + arm), stroke, StrokeCap.Round)
            drawLine(ink, Offset(inset, h - inset - arm), Offset(inset, h - inset), stroke, StrokeCap.Round)
            drawLine(ink, Offset(inset, h - inset), Offset(inset + arm, h - inset), stroke, StrokeCap.Round)
            drawLine(ink, Offset(w - inset - arm, h - inset), Offset(w - inset, h - inset), stroke, StrokeCap.Round)
            drawLine(ink, Offset(w - inset, h - inset), Offset(w - inset, h - inset - arm), stroke, StrokeCap.Round)
        }
        content()
    }
}

/**
 * Clean flat rounded ratio bar.
 */
@Composable
fun LimeProgressPill(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp
) {
    val colors = ETBTheme.colors
    val clamped = progress.coerceIn(0f, 1f)
    val trackColor = if (colors.isDark) CardHighestDark else CardElevatedLight

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(AppRadius.pillShape)
            .background(trackColor)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped.coerceAtLeast(0.04f))
                    .fillMaxHeight()
                    .clip(AppRadius.pillShape)
                    .background(if (colors.isDark) BrandLime else BrandInk)
            )
        }
    }
}

/**
 * Exact ETB Verify brand logo.
 */
@Composable
fun BrandLogo(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val outerRadius = w * 0.24f

        drawRoundRect(
            color = BrandLime,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(outerRadius, outerRadius)
        )

        val pad = w * 0.16f
        val arm = w * 0.16f
        val cornerR = w * 0.04f
        val bracketStroke = Stroke(
            width = w * 0.06f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        fun drawBracket(path: Path.() -> Unit) {
            drawPath(Path().apply(path), color = BrandInk, style = bracketStroke)
        }

        drawBracket {
            moveTo(pad, pad + arm)
            lineTo(pad, pad + cornerR)
            quadraticTo(pad, pad, pad + cornerR, pad)
            lineTo(pad + arm, pad)
        }
        drawBracket {
            moveTo(w - pad - arm, pad)
            lineTo(w - pad - cornerR, pad)
            quadraticTo(w - pad, pad, w - pad, pad + cornerR)
            lineTo(w - pad, pad + arm)
        }
        drawBracket {
            moveTo(pad, h - pad - arm)
            lineTo(pad, h - pad - cornerR)
            quadraticTo(pad, h - pad, pad + cornerR, h - pad)
            lineTo(pad + arm, h - pad)
        }
        drawBracket {
            moveTo(w - pad - arm, h - pad)
            lineTo(w - pad - cornerR, h - pad)
            quadraticTo(w - pad, h - pad, w - pad, h - pad - cornerR)
            lineTo(w - pad, h - pad - arm)
        }

        val rectW = w * 0.56f
        val rectH = h * 0.36f
        val rectLeft = (w - rectW) / 2f
        val rectTop = (h - rectH) / 2f
        drawRoundRect(
            color = BrandInk,
            topLeft = Offset(rectLeft, rectTop),
            size = Size(rectW, rectH),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
        )

        val cx = w / 2f
        val cy = h / 2f
        val circleR = h * 0.125f
        drawCircle(
            color = BrandWhite,
            radius = circleR,
            center = Offset(cx, cy)
        )

        val checkPath = Path().apply {
            moveTo(cx - circleR * 0.45f, cy + circleR * 0.02f)
            lineTo(cx - circleR * 0.10f, cy + circleR * 0.36f)
            lineTo(cx + circleR * 0.48f, cy - circleR * 0.30f)
        }
        drawPath(
            path = checkPath,
            color = BrandInk,
            style = Stroke(
                width = w * 0.042f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
fun TopShieldBar(
    title: String = "ETB Verify",
    subtitle: String = "",
    showBack: Boolean = false,
    onBackClick: () -> Unit = {},
    darkSurface: Boolean = ETBTheme.colors.isDark,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val langManager = LocalAppLanguage.current
    val themeManager = LocalAppTheme.current
    val isAm = langManager.isAmharic()
    val haptics = LocalHapticFeedback.current
    val colors = ETBTheme.colors
    val fgColor = if (darkSurface) Color(0xFFF1F2EC) else BrandInk
    val subColor = if (darkSurface) MutedDark else MutedLight
    val chipBg = if (darkSurface) CardDark else CardLight
    val chipBorder = if (darkSurface) HairlineDark else HairlineLight

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBack) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = chipBg,
                    border = BorderStroke(1.dp, chipBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBackClick()
                        }
                        .testTag("back_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isAm) "ተመለስ" else "Back",
                            tint = fgColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(AppSpace.sm))
            } else {
                BrandLogo(size = 36.dp)
                Spacer(modifier = Modifier.width(AppSpace.sm))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp
                    ),
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = subColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(AppSpace.xs))

            // Rounded-square theme toggle matching the reference header buttons
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = chipBg,
                border = BorderStroke(1.dp, chipBorder),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        themeManager.toggleTheme()
                    }
                    .testTag("theme_toggle_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (themeManager.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = if (themeManager.isDark) {
                            if (isAm) "ነጭ ገጽታ" else "Switch to light theme"
                        } else {
                            if (isAm) "ጨለማ ገጽታ" else "Switch to dark theme"
                        },
                        tint = fgColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(AppSpace.xs))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = chipBg,
                border = BorderStroke(1.dp, chipBorder),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        langManager.toggleLanguage()
                    }
                    .testTag("language_toggle_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = AppSpace.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAm) "EN" else "አማርኛ",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = if (isAm) PlusJakartaSans else NotoSansEthiopic
                        ),
                        color = fgColor,
                        maxLines = 1
                    )
                }
            }

            actions()
        }
        HorizontalDivider(color = colors.border, thickness = 1.dp)
    }
}

/**
 * Signature curved bright-lime bottom navigation bar matching the reference design:
 * Rounded top corners, sculpted center convex arch, deep olive-ink Scan orb in the middle,
 * and 4 crisp ink-black navigation items flanking it (Home · Map · [Scan] · Alerts · Insights).
 */
@Composable
fun BottomShieldNavigation(
    currentRoute: String,
    onNavigate: (String) -> Unit
) {
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors
    val haptics = LocalHapticFeedback.current

    val navBarLimeTop = BrandLime
    val navBarLimeBottom = Color(0xFFD5E116)
    val navBackdrop = colors.background

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(navBackdrop)
            .testTag("bottom_nav_bar")
    ) {
        // Fill behind system gesture bar seamlessly in lime
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(navBarLimeBottom)
                .navigationBarsPadding()
        ) {
            Spacer(modifier = Modifier.height(64.dp))
        }

        // Sculpted curved lime bar + raised center dark Scan orb
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(84.dp)
        ) {
            // Custom curved lime bar path with sculpted center arch
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .align(Alignment.BottomCenter)
            ) {
                val w = size.width
                val h = size.height
                val barTop = 20.dp.toPx()
                val cornerR = 26.dp.toPx()
                val cx = w / 2f
                val bumpHalf = 54.dp.toPx()
                val bumpPeak = 0.dp.toPx()

                val path = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, barTop + cornerR)
                    quadraticTo(0f, barTop, cornerR, barTop)
                    lineTo(cx - bumpHalf, barTop)
                    // Smooth convex rise around the center Scan button
                    cubicTo(
                        cx - bumpHalf * 0.56f, barTop,
                        cx - bumpHalf * 0.48f, bumpPeak,
                        cx, bumpPeak
                    )
                    cubicTo(
                        cx + bumpHalf * 0.48f, bumpPeak,
                        cx + bumpHalf * 0.56f, barTop,
                        cx + bumpHalf, barTop
                    )
                    lineTo(w - cornerR, barTop)
                    quadraticTo(w, barTop, w, barTop + cornerR)
                    lineTo(w, h)
                    close()
                }

                drawPath(
                    path = path,
                    color = BrandLime
                )
                drawPath(
                    path = path,
                    color = Color(0xFFC2CF10),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // 4 flanking navigation items + empty spacer for center Scan orb
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LimeBarTabItem(
                    icon = if (currentRoute == "home") Icons.Filled.Home else Icons.Outlined.Home,
                    label = Loc.navHome(isAm),
                    selected = currentRoute == "home",
                    onClick = { onNavigate("home") },
                    modifier = Modifier.weight(1f).testTag("nav_home")
                )
                LimeBarTabItem(
                    icon = if (currentRoute == "fraud_map") Icons.Filled.Map else Icons.Outlined.Map,
                    label = Loc.navMap(isAm),
                    selected = currentRoute == "fraud_map",
                    onClick = { onNavigate("fraud_map") },
                    modifier = Modifier.weight(1f).testTag("nav_map")
                )

                // Center space reserved for the raised Scan orb
                Spacer(modifier = Modifier.width(84.dp))

                LimeBarTabItem(
                    icon = if (currentRoute == "alerts") Icons.Filled.Notifications else Icons.Outlined.Notifications,
                    label = Loc.navAlerts(isAm),
                    selected = currentRoute == "alerts",
                    onClick = { onNavigate("alerts") },
                    modifier = Modifier.weight(1f).testTag("nav_alerts")
                )
                LimeBarTabItem(
                    icon = if (currentRoute == "intelligence") Icons.Filled.BarChart else Icons.Outlined.BarChart,
                    label = Loc.navInsights(isAm),
                    selected = currentRoute == "intelligence",
                    onClick = { onNavigate("intelligence") },
                    modifier = Modifier.weight(1f).testTag("nav_insights")
                )
            }

            // Razor-sharp raised dark Scan orb (no muddy colored shadow halo)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = 10.dp)
                    .minimumInteractiveComponentSize()
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF171B0A))
                    .border(3.dp, BrandLime, CircleShape)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onNavigate("scanner")
                    }
                    .testTag("nav_scan_fab"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.DocumentScanner,
                    contentDescription = Loc.checkBanknote(isAm),
                    tint = BrandLime,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun LimeBarTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val tint = if (selected) BrandInk else Color(0xFF3E4510)

    Column(
        modifier = modifier
            .fillMaxHeight()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.sp
            ),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatusBadge(
    isGenuine: Boolean,
    modifier: Modifier = Modifier,
    isUncertain: Boolean = false,
    textOverride: String? = null
) {
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors

    val bgColor = when {
        isUncertain -> colors.amberBg
        isGenuine -> colors.genuineBg
        else -> colors.suspectBg
    }
    val borderColor = when {
        isUncertain -> colors.amberBorder
        isGenuine -> colors.genuineBorder
        else -> colors.suspectBorder
    }
    val textColor = when {
        isUncertain -> colors.amberFg
        isGenuine -> colors.genuineFg
        else -> colors.suspectFg
    }
    val icon = when {
        isUncertain -> Icons.Outlined.Refresh
        isGenuine -> Icons.Outlined.CheckCircle
        else -> Icons.Outlined.WarningAmber
    }
    val defaultText = when {
        isUncertain -> Loc.scanAgain(isAm)
        isGenuine -> Loc.genuine(isAm)
        else -> Loc.suspect(isAm)
    }

    Row(
        modifier = modifier
            .clip(AppRadius.smallShape)
            .background(bgColor)
            .border(1.dp, borderColor, AppRadius.smallShape)
            .padding(horizontal = AppSpace.xs, vertical = AppSpace.xxs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = textColor,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(AppSpace.xxs))
        Text(
            text = textOverride ?: defaultText,
            color = textColor,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1
        )
    }
}
