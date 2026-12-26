package com.example.presentation.screens.home

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.example.data.local.ScanRecordEntity
import com.example.domain.model.HotspotZone
import com.example.domain.model.RiskLevel
import com.example.presentation.components.BottomShieldNavigation
import com.example.presentation.components.BrandLogo
import com.example.presentation.components.GlowingAppBackground
import com.example.presentation.localization.Loc
import com.example.presentation.localization.LocalAppLanguage
import com.example.presentation.screens.policy.PolicyCenterTab
import com.example.ui.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class CompactAlertPill(
    val placeEn: String,
    val placeAm: String,
    val detail: String,
    val isHigh: Boolean
)

/**
 * High-contrast signature Home screen inspired by the attached reference:
 * - Vibrant lime rounded top header sheet with top bar, inner light-lime summary/action card,
 *   4 dark icon tiles (Scan · Guide · Report · History), and a sculpted chevron notch.
 * - Deep obsidian-olive lower canvas (or crisp warm paper in Light mode) with:
 *   • Horizontal Alerts pill strip (+ dashed quick scan tile)
 *   • Transaction-style Recent Checks list
 *   • Compact Learn & Policy row
 * - Curved bright-lime bottom navigation bar with dark raised Scan orb.
 */
@Composable
fun HomeScreen(
    scans: List<ScanRecordEntity>,
    totalCount: Int,
    genuineCount: Int,
    counterfeitCount: Int,
    liveHotspots: List<HotspotZone> = emptyList(),
    isCloudEnabled: Boolean = false,
    userDisplayName: String? = null,
    onSignOut: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToScan: () -> Unit,
    onNavigateToMap: () -> Unit,
    onNavigateToReport: () -> Unit,
    onNavigateToGuide: () -> Unit,
    onNavigateToAlerts: () -> Unit,
    onNavigateToIntel: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToSerialLookup: () -> Unit = {},
    onNavigateToPaymentCheck: () -> Unit = {},
    onNavigateToPolicyCenter: (PolicyCenterTab) -> Unit,
    onScanDetailClick: (ScanRecordEntity) -> Unit
) {
    val langManager = LocalAppLanguage.current
    val themeManager = LocalAppTheme.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    var showSignOutDialog by remember { mutableStateOf(false) }

    val homeAlertPills = remember(liveHotspots) {
        liveHotspots.take(6).map { zone ->
            CompactAlertPill(
                placeEn = zone.subCity.ifBlank { zone.nameEn },
                placeAm = zone.nameAm.ifBlank { zone.subCity },
                detail = "${zone.reportsCount} report${if (zone.reportsCount == 1) "" else "s"} · ${zone.timeAgo}",
                isHigh = zone.risk == RiskLevel.HIGH
            )
        }
    }

    // Status bar icons stay dark over the bright lime top header sheet
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = true
    }
    DisposableEffect(themeManager.isDark) {
        onDispose {
            val window = (view.context as? Activity)?.window ?: return@onDispose
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !themeManager.isDark
        }
    }

    val genuineRatioPct = if (totalCount > 0) ((genuineCount.toFloat() / totalCount) * 100).toInt() else 100
    val lowerCardBg = if (colors.isDark) Color(0xFF171C11) else colors.card
    val lowerCardBorder = if (colors.isDark) Color(0xFF2E3620) else colors.border
    val onLimeMuted = Color(0xFF363C10)

    GlowingAppBackground {
        Scaffold(
            bottomBar = {
                BottomShieldNavigation(
                    currentRoute = "home",
                    onNavigate = { route ->
                        when (route) {
                            "scanner" -> onNavigateToScan()
                            "fraud_map" -> onNavigateToMap()
                            "alerts" -> onNavigateToAlerts()
                            "intelligence" -> onNavigateToIntel()
                        }
                    }
                )
            },
            containerColor = Color.Transparent
        ) { paddingValues ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = paddingValues.calculateBottomPadding())
                    .testTag("home_screen_content"),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                // 1) Vibrant Lime Rounded Top Header Sheet with sculpted chevron notch
                item {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp)
                                .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                                .background(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(BrandLime, Color(0xFFD2DF14))
                                    )
                                )
                                .statusBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            // Top Identity Row inside the lime sheet
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BrandLogo(size = 40.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = Loc.appTitle(isAm),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp,
                                            letterSpacing = (-0.2).sp
                                        ),
                                        color = BrandInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = Loc.tagline(isAm),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 12.sp
                                        ),
                                        color = onLimeMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Dark rounded-square Theme toggle button
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = BrandInk,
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
                                            contentDescription = if (themeManager.isDark) "Switch to light theme" else "Switch to dark theme",
                                            tint = BrandLime,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                // Dark rounded-square Language toggle button
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = BrandInk,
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
                                    Box(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (isAm) "EN" else "አማርኛ",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFamily = if (isAm) PlusJakartaSans else NotoSansEthiopic
                                            ),
                                            color = BrandWhite,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                // Dark rounded-square Account & Settings button
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = BrandInk,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onNavigateToSettings()
                                        }
                                        .testTag("settings_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.Settings,
                                            contentDescription = if (isAm) "መለያና ቅንብሮች" else "Account and settings",
                                            tint = BrandLime,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Crisp light-lime summary card with solid 1dp edge
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = Color(0xFFF0FA68),
                                border = BorderStroke(1.dp, Color(0xFFC4D110)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 18.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = Loc.yourChecks(isAm),
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp
                                            ),
                                            color = onLimeMuted
                                        )
                                        Icon(
                                            imageVector = Icons.Outlined.MoreHoriz,
                                            contentDescription = Loc.scanHistory(isAm),
                                            tint = onLimeMuted,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable { onNavigateToHistory() }
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(2.dp))

                                    // Headline count + small pill badge (matches "$23,590.73" + pill)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            // [AM-REVIEW]
                                            text = if (isAm) "$totalCount ፍተሻዎች" else "$totalCount Checked",
                                            style = MaterialTheme.typography.displayLarge.copy(
                                                fontSize = 34.sp,
                                                lineHeight = 40.sp,
                                                letterSpacing = (-1.0).sp
                                            ).tabular(),
                                            color = BrandInk
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFD5E219))
                                                .clickable { onNavigateToScan() },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DocumentScanner,
                                                contentDescription = Loc.checkBanknote(isAm),
                                                tint = BrandInk,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // Green genuine rate pill (matches ↑ 24% pill)
                                        Surface(
                                            shape = AppRadius.pillShape,
                                            color = GenuineGreen
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (totalCount > 0) "↑ $genuineRatioPct%" else "100 / 200",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp
                                                    ).tabular(),
                                                    color = BrandWhite
                                                )
                                            }
                                        }
                                        Text(
                                            // [AM-REVIEW]
                                            text = if (isAm) {
                                                "ትክክለኛ $genuineCount · ሀሰተኛ $counterfeitCount"
                                            } else {
                                                "$genuineCount Genuine · $counterfeitCount Suspect"
                                            },
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            ).tabular(),
                                            color = onLimeMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(20.dp))

                                    // 4 dark rounded-square action buttons (matches Send · Request · Payment · Withdraw)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        LimeSheetActionButton(
                                            icon = Icons.Outlined.DocumentScanner,
                                            label = Loc.navScan(isAm),
                                            onClick = onNavigateToScan,
                                            modifier = Modifier.weight(1f).testTag("hero_scan_button")
                                        )
                                        LimeSheetActionButton(
                                            icon = Icons.AutoMirrored.Outlined.MenuBook,
                                            label = if (isAm) "መመሪያ" else "Guide", // [AM-REVIEW]
                                            onClick = onNavigateToGuide,
                                            modifier = Modifier.weight(1f).testTag("quick_action_guide")
                                        )
                                        LimeSheetActionButton(
                                            icon = Icons.Outlined.ReportProblem,
                                            label = if (isAm) "ሪፖርት" else "Report", // [AM-REVIEW]
                                            onClick = onNavigateToReport,
                                            modifier = Modifier.weight(1f).testTag("quick_action_report")
                                        )
                                        LimeSheetActionButton(
                                            icon = Icons.Outlined.History,
                                            label = if (isAm) "ታሪክ" else "History", // [AM-REVIEW]
                                            onClick = onNavigateToHistory,
                                            modifier = Modifier.weight(1f).testTag("quick_action_history")
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Surface(
                                        onClick = onNavigateToSerialLookup,
                                        shape = RoundedCornerShape(14.dp),
                                        color = BrandInk.copy(alpha = 0.08f),
                                        border = BorderStroke(1.dp, BrandInk.copy(alpha = 0.16f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("home_serial_lookup_button")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.ManageSearch,
                                                contentDescription = null,
                                                tint = BrandInk,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (isAm) "ተከታታይ ቁጥር በእጅ አረጋግጥ" else "Check Serial Number Manually",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                color = BrandInk
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Surface(
                                        onClick = onNavigateToPaymentCheck,
                                        shape = RoundedCornerShape(14.dp),
                                        color = BrandInk,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("home_payment_check_button")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.ReceiptLong,
                                                contentDescription = null,
                                                tint = BrandLime,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (isAm) "የክፍያ ደረሰኝ አረጋግጥ" else "Check payment receipt",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                color = BrandLime
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        // Sculpted downward chevron notch at bottom center of lime header sheet
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .size(width = 64.dp, height = 22.dp)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onNavigateToPolicyCenter(PolicyCenterTab.LEARN)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                val p = Path().apply {
                                    moveTo(0f, 0f)
                                    cubicTo(w * 0.25f, 0f, w * 0.28f, h, w * 0.5f, h)
                                    cubicTo(w * 0.72f, h, w * 0.75f, 0f, w, 0f)
                                    close()
                                }
                                drawPath(p, color = Color(0xFFD2DF14))
                            }
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = Loc.learnAndPolicy(isAm),
                                tint = BrandInk,
                                modifier = Modifier
                                    .offset(y = (-2).dp)
                                    .size(16.dp)
                            )
                        }
                    }
                }

                // 2) Horizontal Alerts Strip (matches "Favourite Contacts")
                item {
                    Spacer(modifier = Modifier.height(14.dp))
                    SectionHeaderRow(
                        title = Loc.navAlerts(isAm),
                        actionText = Loc.viewAll(isAm),
                        onActionClick = onNavigateToAlerts
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.testTag("compact_alert_strip")
                    ) {
                        // Dashed "+" quick scan button
                        item {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(width = 56.dp, height = 60.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onNavigateToReport()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawRoundRect(
                                        color = if (colors.isDark) Color(0xFF434F2C) else colors.border,
                                        style = Stroke(
                                            width = 1.5.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                                        ),
                                        cornerRadius = CornerRadius(16.dp.toPx())
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = Loc.reportAFake(isAm),
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        if (homeAlertPills.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = lowerCardBg,
                                    border = BorderStroke(1.dp, lowerCardBorder),
                                    modifier = Modifier
                                        .height(60.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onNavigateToAlerts()
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isCloudEnabled) Icons.Outlined.CloudDone else Icons.Outlined.Shield,
                                            contentDescription = null,
                                            tint = colors.genuineFg,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            Text(
                                                // [AM-REVIEW]
                                                text = if (isCloudEnabled) {
                                                    if (isAm) "የቀጥታ ማስጠንቀቂያዎች ዝግጁ" else "Live alerts active"
                                                } else {
                                                    if (isAm) "በስልክ ላይ ብቻ" else "On-device mode"
                                                },
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp
                                                ),
                                                color = colors.textPrimary,
                                                maxLines = 1
                                            )
                                            Text(
                                                // [AM-REVIEW]
                                                text = if (isCloudEnabled) {
                                                    if (isAm) "አሁን አዲስ ሪፖርት የለም" else "No active warnings yet"
                                                } else {
                                                    if (isAm) "መግባት አያስፈልግም" else "No sign-in required"
                                                },
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                                color = colors.textSecondary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            items(homeAlertPills) { pill ->
                                val badgeFg = if (pill.isHigh) colors.suspectFg else colors.amberFg
                                val badgeBg = if (pill.isHigh) colors.suspectBg else colors.amberBg
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = lowerCardBg,
                                    border = BorderStroke(1.dp, lowerCardBorder),
                                    modifier = Modifier
                                        .height(60.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onNavigateToAlerts()
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(badgeBg),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.WarningAmber,
                                                contentDescription = null,
                                                tint = badgeFg,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = if (isAm) pill.placeAm else pill.placeEn,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 14.sp
                                                ),
                                                color = colors.textPrimary,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = pill.detail,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontSize = 11.sp
                                                ).tabular(),
                                                color = colors.textSecondary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3) Recent Checks section (matches "Transactions")
                item {
                    Spacer(modifier = Modifier.height(22.dp))
                    SectionHeaderRow(
                        // [AM-REVIEW]
                        title = if (isAm) "የቅርብ ጊዜ ፍተሻዎች" else "Recent Checks",
                        actionText = Loc.viewAll(isAm),
                        onActionClick = onNavigateToHistory
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "ዛሬ" else "Today",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (scans.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = lowerCardBg,
                            border = BorderStroke(1.dp, lowerCardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onNavigateToScan()
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (colors.isDark) Color(0xFF212915) else colors.cardSubtle),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DocumentScanner,
                                        contentDescription = null,
                                        tint = if (colors.isDark) BrandLime else BrandInk,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        // [AM-REVIEW]
                                        text = if (isAm) "እስካሁን የተፈተሸ ብር የለም" else "No checks yet",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        ),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        // [AM-REVIEW]
                                        text = if (isAm) "የመጀመሪያውን 100 ወይም 200 ብር ይፈትሹ" else "Tap to scan your first 100 or 200 ETB note",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(scans.take(4), key = { it.id }) { scan ->
                        TransactionStyleScanRow(
                            scan = scan,
                            isAm = isAm,
                            onClick = { onScanDetailClick(scan) }
                        )
                    }
                }

                // 4) Compact Learn & Policy row
                item {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = lowerCardBg,
                        border = BorderStroke(1.dp, lowerCardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onNavigateToPolicyCenter(PolicyCenterTab.LEARN)
                            }
                            .testTag("home_learn_policy_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (colors.isDark) Color(0xFF212915) else BrandLime.copy(alpha = 0.35f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.School,
                                    contentDescription = Loc.learnAndPolicy(isAm),
                                    tint = if (colors.isDark) BrandLime else BrandInk,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = Loc.learnAndPolicy(isAm),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp
                                    ),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = Loc.learnAndPolicySub(isAm),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = Loc.learnAndPolicy(isAm),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = colors.card,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = {
                Text(
                    // [AM-REVIEW]
                    text = if (isAm) "ከመለያ መውጣት" else "Sign out?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                val accountLabel = userDisplayName?.takeIf { it.isNotBlank() }
                Text(
                    // [AM-REVIEW]
                    text = if (isAm) {
                        if (accountLabel != null) "ከ $accountLabel መለያ መውጣት ይፈልጋሉ? የደመና መረጃዎ ይቀመጣል።"
                        else "ከመለያዎ መውጣት ይፈልጋሉ? የደመና መረጃዎ ይቀመጣል።"
                    } else {
                        if (accountLabel != null) "Sign out from $accountLabel? Your synced scans and reports stay saved in the cloud."
                        else "Your synced scans and reports stay saved in the cloud."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandLime, contentColor = BrandInk),
                    modifier = Modifier.testTag("confirm_sign_out_button")
                ) {
                    Text(if (isAm) "ውጣ" else "Sign out", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSignOutDialog = false },
                    modifier = Modifier.testTag("cancel_sign_out_button")
                ) {
                    Text(if (isAm) "ይቅር" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun LimeSheetActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(BrandInk),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = BrandLime,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            ),
            color = BrandInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    actionText: String,
    onActionClick: () -> Unit
) {
    val colors = ETBTheme.colors
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            ),
            color = colors.textPrimary
        )
        Surface(
            shape = AppRadius.pillShape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, if (colors.isDark) Color(0xFF333B25) else colors.border),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .height(30.dp)
                .clip(AppRadius.pillShape)
                .clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onActionClick()
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = colors.textPrimary
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun TransactionStyleScanRow(
    scan: ScanRecordEntity,
    isAm: Boolean,
    onClick: () -> Unit
) {
    val colors = ETBTheme.colors
    val haptics = LocalHapticFeedback.current
    val timeText = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(scan.timestamp))
    val iconColor = if (scan.isGenuine) colors.genuineFg else colors.suspectFg
    val iconBg = if (scan.isGenuine) Color(0xFF1A2414) else Color(0xFF261714)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val photoFile = remember(scan.imageUri) {
            if (scan.imageUri.isNotBlank()) File(scan.imageUri).takeIf { it.exists() } else null
        }
        if (photoFile != null) {
            AsyncImage(
                model = photoFile,
                contentDescription = "${scan.denomination} ETB scan photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (colors.isDark) iconBg else if (scan.isGenuine) colors.genuineBg else colors.suspectBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (scan.isGenuine) Icons.Outlined.ArrowDownward else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                // [AM-REVIEW]
                text = if (isAm) "${scan.denomination} ብር ኖት" else "${scan.denomination} ETB Note",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                ).tabular(),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (scan.serialNumber.isNotBlank()) "Serial: ${scan.serialNumber}" else if (isAm) "ተከታታይ ቁጥር የለም" else "No serial found",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp).tabular(),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (scan.isGenuine) Loc.genuine(isAm) else Loc.suspect(isAm),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                ),
                color = iconColor
            )
            Text(
                text = timeText,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp).tabular(),
                color = colors.textSecondary
            )
        }
    }
}
