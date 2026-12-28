package com.example.presentation.screens.alerts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.RiskLevel
import com.example.ui.theme.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AlertsRiskOverviewCard(
    summary: AlertsOverviewSummary,
    isCloudEnabled: Boolean,
    isLoading: Boolean,
    isAm: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    var animateTrigger by remember { mutableStateOf(false) }

    LaunchedEffect(summary.activeWarningsCount, summary.totalReportsCount) {
        animateTrigger = true
    }

    val progress by animateFloatAsState(
        targetValue = if (animateTrigger) 1f else 0f,
        animationSpec = tween(durationMillis = 480, easing = AppMotion.EaseOut),
        label = "alerts_gauge_progress"
    )

    val cardBrush = Brush.verticalGradient(
        colors = if (colors.isDark) {
            listOf(colors.cardElevated, colors.card)
        } else {
            listOf(colors.card, colors.cardSubtle.copy(alpha = 0.6f))
        }
    )

    val statusBadgeText = when {
        isLoading -> if (isAm) "በመጫን ላይ" else "Syncing"
        !isCloudEnabled -> if (isAm) "በስልክ ላይ" else "Offline"
        summary.highRiskCount > 0 -> if (isAm) "ከፍተኛ ስጋት" else "High Alert"
        summary.mediumRiskCount > 0 -> if (isAm) "መጠነኛ" else "Elevated"
        else -> if (isAm) "ቀጥታ" else "Live Sync"
    }

    val statusBadgeFg = when {
        isLoading -> colors.infoFg
        !isCloudEnabled -> colors.textSecondary
        summary.highRiskCount > 0 -> colors.suspectFg
        summary.mediumRiskCount > 0 -> colors.amberFg
        else -> colors.genuineFg
    }
    val statusBadgeBg = when {
        isLoading -> colors.infoBg
        !isCloudEnabled -> colors.cardSubtle
        summary.highRiskCount > 0 -> colors.suspectBg
        summary.mediumRiskCount > 0 -> colors.amberBg
        else -> colors.genuineBg
    }
    val statusBadgeBorder = when {
        isLoading -> colors.infoBorder
        !isCloudEnabled -> colors.border
        summary.highRiskCount > 0 -> colors.suspectBorder
        summary.mediumRiskCount > 0 -> colors.amberBorder
        else -> colors.genuineBorder
    }

    val gaugePosition = when {
        !summary.hasAlerts -> 0.08f
        summary.highRiskCount > 0 -> (0.72f + (summary.highRiskCount.coerceAtMost(5) * 0.045f)).coerceAtMost(0.94f)
        summary.mediumRiskCount > 0 -> (0.40f + (summary.mediumRiskCount.coerceAtMost(4) * 0.05f)).coerceAtMost(0.62f)
        else -> 0.22f
    }

    val a11ySummary = if (summary.hasAlerts) {
        if (isAm) {
            "${summary.activeWarningsCount} ንቁ ማስጠንቀቂያዎች፣ ${summary.highRiskCount} ከፍተኛ፣ ${summary.mediumRiskCount} መጠነኛ፣ ${summary.lowRiskCount} ዝቅተኛ።"
        } else {
            "${summary.activeWarningsCount} active warnings: ${summary.highRiskCount} high, ${summary.mediumRiskCount} medium, ${summary.lowRiskCount} low risk."
        }
    } else {
        if (isAm) "ምንም ንቁ ማስጠንቀቂያ የለም" else "No active community warnings."
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = a11ySummary }
            .testTag("alerts_overview_diagram_card")
    ) {
        Column(
            modifier = Modifier
                .background(cardBrush)
                .padding(AppSpace.md),
            verticalArrangement = Arrangement.spacedBy(AppSpace.md)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpace.xs)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(AppRadius.smallShape)
                            .background(if (colors.isDark) BrandLime.copy(alpha = 0.14f) else BrandLime.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Radar,
                            contentDescription = null,
                            tint = if (colors.isDark) BrandLime else BrandInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (isAm) "የስጋት ማጠቃለያ" else "Risk Overview",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isAm) "የአካባቢ ማስጠንቀቂያ መለኪያ" else "Severity gauge & top areas",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }

                Surface(
                    shape = AppRadius.pillShape,
                    color = statusBadgeBg,
                    border = BorderStroke(1.dp, statusBadgeBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusBadgeFg)
                        )
                        Text(
                            text = statusBadgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = statusBadgeFg
                        )
                    }
                }
            }

            // Risk Gauge + Severity Legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpace.md)
            ) {
                RiskSemiCircleGauge(
                    position = gaugePosition * progress,
                    isActive = summary.hasAlerts,
                    count = summary.activeWarningsCount,
                    caption = when {
                        !isCloudEnabled && !summary.hasAlerts -> if (isAm) "በስልክ ላይ" else "Local"
                        !summary.hasAlerts -> if (isAm) "ንቁ የለም" else "Warnings"
                        else -> if (isAm) "ማስጠንቀቂያ" else "Warnings"
                    },
                    modifier = Modifier.size(width = 148.dp, height = 92.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RiskLegendRow(
                        dotColor = colors.suspectFg,
                        label = if (isAm) "ከፍተኛ" else "High",
                        count = summary.highRiskCount
                    )
                    RiskLegendRow(
                        dotColor = colors.amberFg,
                        label = if (isAm) "መጠነኛ" else "Medium",
                        count = summary.mediumRiskCount
                    )
                    RiskLegendRow(
                        dotColor = colors.genuineFg,
                        label = if (isAm) "ዝቅተኛ" else "Low",
                        count = summary.lowRiskCount
                    )
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isAm) "ጠቅላላ ሪፖርቶች" else "Total reports",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "${summary.totalReportsCount}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold).tabular(),
                            color = colors.textPrimary
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.border, thickness = 1.dp)

            // Reports by Area Horizontal Bars
            Column(verticalArrangement = Arrangement.spacedBy(AppSpace.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAm) "ሪፖርቶች በአካባቢ" else "Reports by Area",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    if (summary.hasAlerts) {
                        Text(
                            text = "100 ETB (${summary.denom100Count}) · 200 ETB (${summary.denom200Count})",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (summary.topAreas.isEmpty()) {
                    // Clean ghost bars so the card looks intentionally designed at 0 alerts
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) { idx ->
                            val ghostWidth = when (idx) {
                                0 -> 0.72f
                                1 -> 0.50f
                                else -> 0.34f
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpace.sm)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(72.dp)
                                        .height(8.dp)
                                        .clip(AppRadius.pillShape)
                                        .background(colors.border.copy(alpha = 0.55f))
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(8.dp)
                                        .clip(AppRadius.pillShape)
                                        .background(colors.cardSubtle)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(ghostWidth)
                                            .fillMaxHeight()
                                            .clip(AppRadius.pillShape)
                                            .background(colors.border.copy(alpha = 0.45f))
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (isCloudEnabled) {
                                if (isAm) "አካባቢያዊ ሪፖርቶች ሲመጡ ከፍተኛ ስጋት ያላቸው አካባቢዎች እዚህ ይታያሉ።" else "Top affected sub-cities will appear here as reports arrive."
                            } else {
                                if (isAm) "የቀጥታ ማስጠንቀቂያዎች ሲበሩ የአካባቢ ደረጃዎች እዚህ ይታያሉ።" else "Sub-city risk bars appear when live community alerts are enabled."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                } else {
                    val maxReports = summary.topAreas.maxOf { it.reportsCount }.coerceAtLeast(1)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        summary.topAreas.forEach { area ->
                            val barColor = when (area.risk) {
                                RiskLevel.HIGH -> colors.suspectFg
                                RiskLevel.MEDIUM -> colors.amberFg
                                RiskLevel.LOW -> colors.genuineFg
                            }
                            val frac = (area.reportsCount.toFloat() / maxReports) * progress
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpace.sm)
                            ) {
                                Text(
                                    text = area.areaName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(88.dp)
                                )
                                Canvas(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(8.dp)
                                ) {
                                    val r = CornerRadius(size.height / 2f, size.height / 2f)
                                    drawRoundRect(
                                        color = colors.cardSubtle,
                                        cornerRadius = r,
                                        size = size
                                    )
                                    val w = (size.width * frac).coerceAtLeast(4.dp.toPx())
                                    drawRoundRect(
                                        color = barColor,
                                        cornerRadius = r,
                                        size = Size(w, size.height)
                                    )
                                }
                                Text(
                                    text = "${area.reportsCount}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RiskSemiCircleGauge(
    position: Float,
    isActive: Boolean,
    count: Int,
    caption: String,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val lowColor = colors.genuineFg
    val medColor = colors.amberFg
    val highColor = colors.suspectFg
    val mutedAlpha = if (isActive) 1f else 0.35f
    val indicatorColor = if (isActive) colors.textPrimary else colors.textSecondary
    val indicatorRingColor = colors.card

    Box(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 10.dp.toPx()
            val pad = strokeWidth / 2f + 4.dp.toPx()
            val diameter = minOf(size.width - pad * 2f, (size.height - pad) * 2f)
            val topLeft = Offset(
                x = (size.width - diameter) / 2f,
                y = size.height - diameter / 2f - 8.dp.toPx()
            )
            val arcSize = Size(diameter, diameter)

            val gap = 6f
            val segmentSweep = (180f - gap * 2f) / 3f

            // Low segment (left)
            drawArc(
                color = lowColor.copy(alpha = mutedAlpha),
                startAngle = 180f,
                sweepAngle = segmentSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            // Medium segment (middle)
            drawArc(
                color = medColor.copy(alpha = mutedAlpha),
                startAngle = 180f + segmentSweep + gap,
                sweepAngle = segmentSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            // High segment (right)
            drawArc(
                color = highColor.copy(alpha = mutedAlpha),
                startAngle = 180f + (segmentSweep + gap) * 2f,
                sweepAngle = segmentSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Indicator dot along arc
            val angleDeg = 180f + (position.coerceIn(0f, 1f) * 180f)
            val angleRad = angleDeg * (PI / 180.0)
            val cx = topLeft.x + diameter / 2f
            val cy = topLeft.y + diameter / 2f
            val r = diameter / 2f
            val dotX = cx + (r * cos(angleRad)).toFloat()
            val dotY = cy + (r * sin(angleRad)).toFloat()

            drawCircle(
                color = indicatorRingColor,
                radius = 7.dp.toPx(),
                center = Offset(dotX, dotY)
            )
            drawCircle(
                color = indicatorColor,
                radius = 4.5.dp.toPx(),
                center = Offset(dotX, dotY)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 28.sp
                ).tabular(),
                color = colors.textPrimary
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun RiskLegendRow(
    dotColor: Color,
    label: String,
    count: Int
) {
    val colors = ETBTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary
            )
        }
        Text(
            text = "$count",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold).tabular(),
            color = colors.textPrimary
        )
    }
}

@Composable
fun AlertsEmptyStateCard(
    hasAnyAlerts: Boolean,
    isCloudEnabled: Boolean,
    isAm: Boolean,
    onCheckSerialClick: () -> Unit,
    onInspectGuideClick: () -> Unit,
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val ringColor = if (hasAnyAlerts) colors.textSecondary else colors.genuineFg

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .testTag("alerts_empty_state_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpace.lg, vertical = AppSpace.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
        ) {
            Box(
                modifier = Modifier.size(92.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = ringColor.copy(alpha = 0.08f),
                        radius = size.minDimension / 2f
                    )
                    drawCircle(
                        color = ringColor.copy(alpha = 0.25f),
                        radius = size.minDimension * 0.38f,
                        style = Stroke(
                            width = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                        )
                    )
                }
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(
                            if (hasAnyAlerts) colors.cardSubtle else colors.genuineBg
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (hasAnyAlerts) Icons.Outlined.FilterListOff else Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = ringColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Text(
                text = when {
                    hasAnyAlerts -> if (isAm) "ተዛማጅ ማስጠንቀቂያ የለም" else "No matching warnings"
                    isCloudEnabled -> if (isAm) "ምንም የቀጥታ ማስጠንቀቂያ የለም" else "All clear right now"
                    else -> if (isAm) "የማህበረሰብ ማስጠንቀቂያዎች ዝግ ናቸው" else "Community alerts offline"
                },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = when {
                    hasAnyAlerts -> if (isAm) "ፍለጋዎን ወይም ማጣሪያዎን ያጽዱና እንደገና ይሞክሩ።" else "Try clearing your search or switching filters to view active warnings."
                    isCloudEnabled -> if (isAm) "ሪፖርት ሲላክ እዚህ ወዲያው ይታያል።" else "Community counterfeit reports will appear here in real time."
                    else -> if (isAm) "መግባት ስለተሰናከለ የጋራ ማስጠንቀቂያዎች አይጫኑም። ተከታታይ ቁጥር ማረጋገጫ እና መመሪያ ከመስመር ውጭ ይሰራሉ።" else "Sign-in is disabled, so shared warnings aren't loaded. Serial lookup and inspection guides still work locally."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(AppSpace.xxs))

            if (hasAnyAlerts) {
                OutlinedButton(
                    onClick = onResetFilters,
                    shape = AppRadius.mediumShape,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("alerts_reset_filters_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FilterListOff,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpace.xs))
                    Text(
                        text = if (isAm) "ማጣሪያዎችን ዳግም አስጀምር" else "Reset filters",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            } else {
                Button(
                    onClick = onCheckSerialClick,
                    shape = AppRadius.mediumShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandLime,
                        contentColor = BrandInk
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ManageSearch,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpace.xs))
                    Text(
                        text = if (isAm) "ተከታታይ ቁጥር አረጋግጥ" else "Check serial manually",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }

                OutlinedButton(
                    onClick = onInspectGuideClick,
                    shape = AppRadius.mediumShape,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpace.xs))
                    Text(
                        text = if (isAm) "የመለያ መመሪያ ክፈት" else "Open inspection guide",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
