package com.example.presentation.screens.history

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FilterListOff
import androidx.compose.material.icons.outlined.Insights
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
import com.example.ui.theme.*
import java.text.NumberFormat
import java.util.Locale

@Composable
fun HistoryOverviewDiagramCard(
    summary: ScanHistorySummary,
    isAm: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val numberFormat = remember { NumberFormat.getIntegerInstance(Locale.US) }
    var animateTrigger by remember { mutableStateOf(false) }

    LaunchedEffect(summary.totalCount, summary.genuineCount, summary.suspectCount) {
        animateTrigger = true
    }

    val progress by animateFloatAsState(
        targetValue = if (animateTrigger) 1f else 0f,
        animationSpec = tween(durationMillis = 480, easing = AppMotion.EaseOut),
        label = "history_diagram_progress"
    )

    val cardBrush = Brush.verticalGradient(
        colors = if (colors.isDark) {
            listOf(colors.cardElevated, colors.card)
        } else {
            listOf(colors.card, colors.cardSubtle.copy(alpha = 0.6f))
        }
    )

    val genuineBarColor = if (colors.isDark) BrandLime else colors.genuineFg
    val denom100Color = if (colors.isDark) BrandLime else BrandInk
    val denom200Color = colors.infoFg

    val chartA11yText = if (summary.hasData) {
        if (isAm) {
            "የፍተሻ ማጠቃለያ። ጠቅላላ ${summary.totalCount}፣ ትክክለኛ ${summary.genuineCount}፣ ተጠርጣሪ ${summary.suspectCount}።"
        } else {
            "Scan overview. Total ${summary.totalCount}, genuine ${summary.genuineCount}, suspect ${summary.suspectCount}, ${summary.genuineRatePct} percent genuine."
        }
    } else {
        if (isAm) "እስካሁን የተፈተሸ ብር የለም" else "No scans recorded yet. Diagrams will populate after your first scan."
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = chartA11yText }
            .testTag("history_overview_diagram_card")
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
                            imageVector = Icons.Outlined.Insights,
                            contentDescription = null,
                            tint = if (colors.isDark) BrandLime else BrandInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (isAm) "የፍተሻ ትንተና" else "Scan Breakdown",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isAm) "የመጨረሻዎቹ 7 ቀናት እና ጠቅላላ" else "Authenticity split & 7-day trend",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }

                Surface(
                    shape = AppRadius.pillShape,
                    color = if (summary.hasData) colors.genuineBg else colors.cardSubtle,
                    border = BorderStroke(1.dp, if (summary.hasData) colors.genuineBorder else colors.border)
                ) {
                    Text(
                        text = if (summary.hasData) {
                            if (isAm) "አማካይ ${summary.averageConfidencePct}%" else "Avg ${summary.averageConfidencePct}% conf"
                        } else {
                            if (isAm) "ዝግጁ" else "Ready"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
                        color = if (summary.hasData) colors.genuineFg else colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Donut Chart + Metric Legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpace.md)
            ) {
                DonutBreakdownChart(
                    summary = summary,
                    progress = progress,
                    isAm = isAm,
                    modifier = Modifier.size(116.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LegendValueRow(
                        dotColor = colors.genuineFg,
                        label = if (isAm) "ትክክለኛ" else "Genuine",
                        count = "${summary.genuineCount}",
                        valueText = "${numberFormat.format(summary.genuineValueEtb)} ETB",
                        valueColor = colors.genuineFg
                    )
                    LegendValueRow(
                        dotColor = colors.suspectFg,
                        label = if (isAm) "ተጠርጣሪ" else "Suspect",
                        count = "${summary.suspectCount}",
                        valueText = "${numberFormat.format(summary.suspectValueEtb)} ETB",
                        valueColor = colors.suspectFg
                    )

                    // 100 / 200 ETB split horizontal bar
                    val denomTotal = summary.denom100Count + summary.denom200Count
                    val frac100 = if (denomTotal > 0) summary.denom100Count.toFloat() / denomTotal else 0.5f
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "100 ETB (${summary.denom100Count})",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "200 ETB (${summary.denom200Count})",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        ) {
                            val r = CornerRadius(size.height / 2f, size.height / 2f)
                            drawRoundRect(
                                color = colors.border,
                                cornerRadius = r,
                                size = size
                            )
                            if (denomTotal > 0) {
                                val w100 = (size.width * frac100 * progress).coerceAtLeast(0f)
                                val gap = if (summary.denom100Count > 0 && summary.denom200Count > 0) 2.dp.toPx() else 0f
                                if (w100 > 0f) {
                                    drawRoundRect(
                                        color = denom100Color,
                                        cornerRadius = r,
                                        size = Size((w100 - gap / 2f).coerceAtLeast(2.dp.toPx()), size.height)
                                    )
                                }
                                val w200 = (size.width * (1f - frac100) * progress).coerceAtLeast(0f)
                                if (w200 > 0f) {
                                    val x200 = (size.width * frac100 * progress) + gap / 2f
                                    drawRoundRect(
                                        color = denom200Color,
                                        topLeft = Offset(x200.coerceAtMost(size.width), 0f),
                                        cornerRadius = r,
                                        size = Size((size.width - x200).coerceAtLeast(0f), size.height)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.border, thickness = 1.dp)

            // 7-Day Stacked Bar Activity Chart
            Column(verticalArrangement = Arrangement.spacedBy(AppSpace.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAm) "የ7 ቀናት እንቅስቃሴ" else "7-Day Activity",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (summary.hasData) {
                            val weeklyTotal = summary.dailyBuckets.sumOf { it.totalCount }
                            if (isAm) "$weeklyTotal ፍተሻዎች" else "$weeklyTotal check${if (weeklyTotal == 1) "" else "s"}"
                        } else {
                            if (isAm) "ባዶ" else "Awaiting scans"
                        },
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = colors.textSecondary
                    )
                }

                WeeklyActivityBarChart(
                    buckets = summary.dailyBuckets,
                    genuineColor = genuineBarColor,
                    suspectColor = colors.suspectFg,
                    trackColor = if (colors.isDark) Color(0xFF23291B) else colors.cardSubtle,
                    gridColor = colors.border,
                    progress = progress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    summary.dailyBuckets.forEachIndexed { idx, bucket ->
                        val isToday = idx == summary.dailyBuckets.lastIndex
                        Text(
                            text = if (isToday) (if (isAm) "ዛሬ" else "Today") else bucket.dayLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 10.sp
                            ),
                            color = if (isToday) (if (colors.isDark) BrandLime else BrandInk) else colors.textSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DonutBreakdownChart(
    summary: ScanHistorySummary,
    progress: Float,
    isAm: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val genuineColor = colors.genuineFg
    val suspectColor = colors.suspectFg
    val trackColor = if (colors.isDark) Color(0xFF252C1C) else colors.cardSubtle
    val dashColor = colors.border

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 11.dp.toPx()
            val inset = strokeWidth / 2f + 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            if (!summary.hasData) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )
                drawArc(
                    color = dashColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                    )
                )
            } else {
                val gapDegrees = if (summary.genuineCount > 0 && summary.suspectCount > 0) 6f else 0f
                val totalDegrees = 360f - gapDegrees * (if (gapDegrees > 0f) 2 else 0)
                val genuineSweep = (summary.genuineCount.toFloat() / summary.totalCount) * totalDegrees * progress
                val suspectSweep = (summary.suspectCount.toFloat() / summary.totalCount) * totalDegrees * progress

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )

                var start = -90f
                if (genuineSweep > 0f) {
                    drawArc(
                        color = genuineColor,
                        startAngle = start,
                        sweepAngle = genuineSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    start += genuineSweep + gapDegrees
                }
                if (suspectSweep > 0f) {
                    drawArc(
                        color = suspectColor,
                        startAngle = start,
                        sweepAngle = suspectSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (summary.hasData) "${summary.genuineRatePct}%" else "0",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 24.sp
                ).tabular(),
                color = colors.textPrimary
            )
            Text(
                text = if (summary.hasData) {
                    if (isAm) "ትክክለኛ" else "Genuine"
                } else {
                    if (isAm) "ፍተሻዎች" else "Checks"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun LegendValueRow(
    dotColor: Color,
    label: String,
    count: String,
    valueText: String,
    valueColor: Color
) {
    val colors = ETBTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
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
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = count,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold).tabular(),
                color = colors.textPrimary
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp).tabular(),
                color = valueColor
            )
        }
    }
}

@Composable
private fun WeeklyActivityBarChart(
    buckets: List<DailyScanBucket>,
    genuineColor: Color,
    suspectColor: Color,
    trackColor: Color,
    gridColor: Color,
    progress: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val count = buckets.size.coerceAtLeast(1)
        val slotWidth = size.width / count
        val barWidth = (slotWidth * 0.44f).coerceIn(10.dp.toPx(), 24.dp.toPx())
        val topPad = 6.dp.toPx()
        val bottomPad = 4.dp.toPx()
        val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val maxTotal = (buckets.maxOfOrNull { it.totalCount } ?: 0).coerceAtLeast(1)
        val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

        // Mid dashed guide line
        val midY = topPad + usableHeight * 0.5f
        drawLine(
            color = gridColor.copy(alpha = 0.65f),
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        )

        // Baseline
        val baseY = topPad + usableHeight
        drawLine(
            color = gridColor,
            start = Offset(0f, baseY),
            end = Offset(size.width, baseY),
            strokeWidth = 1.dp.toPx()
        )

        buckets.forEachIndexed { index, bucket ->
            val centerX = slotWidth * index + slotWidth / 2f
            val left = centerX - barWidth / 2f

            // Subtle slot background rail
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(left, topPad),
                size = Size(barWidth, usableHeight),
                cornerRadius = radius
            )

            if (bucket.totalCount > 0) {
                val totalH = (bucket.totalCount.toFloat() / maxTotal) * usableHeight * progress
                val genuineH = (bucket.genuineCount.toFloat() / bucket.totalCount) * totalH
                val suspectH = (bucket.suspectCount.toFloat() / bucket.totalCount) * totalH

                // Genuine segment (bottom)
                if (genuineH > 0f) {
                    drawRoundRect(
                        color = genuineColor,
                        topLeft = Offset(left, baseY - genuineH),
                        size = Size(barWidth, genuineH),
                        cornerRadius = radius
                    )
                }

                // Suspect segment (stacked above genuine)
                if (suspectH > 0f) {
                    val gap = if (genuineH > 0f) 2.dp.toPx() else 0f
                    val topY = (baseY - genuineH - gap - suspectH).coerceAtLeast(topPad)
                    val h = (baseY - genuineH - gap - topY).coerceAtLeast(2.dp.toPx())
                    drawRoundRect(
                        color = suspectColor,
                        topLeft = Offset(left, topY),
                        size = Size(barWidth, h),
                        cornerRadius = radius
                    )
                }
            }
        }
    }
}

@Composable
fun ScanHistoryEmptyStateCard(
    hasAnyScans: Boolean,
    isAm: Boolean,
    onScanNote: () -> Unit,
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val ringColor = if (colors.isDark) BrandLime else BrandInk

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .testTag("history_empty_state_card")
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
                        .background(if (colors.isDark) BrandLime.copy(alpha = 0.16f) else BrandLime.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (hasAnyScans) Icons.Outlined.FilterListOff else Icons.Outlined.DocumentScanner,
                        contentDescription = null,
                        tint = ringColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Text(
                text = if (hasAnyScans) {
                    if (isAm) "ተዛማጅ ፍተሻ አልተገኘም" else "No matching checks"
                } else {
                    if (isAm) "የመጀመሪያውን ብር ይፈትሹ" else "No saved checks yet"
                },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (hasAnyScans) {
                    if (isAm) "ፍለጋዎን ወይም ማጣሪያዎን ያጽዱና እንደገና ይሞክሩ።" else "Try clearing your search or switching filters to see saved checks."
                } else {
                    if (isAm) "100 ወይም 200 ብር ሲፈትሹ ቻርቱ እና የ7 ቀናት ታሪኩ እዚህ ይታያል።" else "Scan a 100 or 200 ETB note to track genuine rates, ETB totals, and weekly trends here."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(AppSpace.xxs))

            if (hasAnyScans) {
                OutlinedButton(
                    onClick = onResetFilters,
                    shape = AppRadius.mediumShape,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("history_reset_filters_button")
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
                    onClick = onScanNote,
                    shape = AppRadius.mediumShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandLime,
                        contentColor = BrandInk
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("history_scan_first_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DocumentScanner,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpace.xs))
                    Text(
                        text = if (isAm) "ብር ይፈትሹ" else "Scan a note",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}
