package com.example.presentation.screens.alerts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.HotspotZone
import com.example.domain.model.RiskLevel
import com.example.presentation.components.BottomShieldNavigation
import com.example.presentation.components.GlowingAppBackground
import com.example.presentation.components.TopShieldBar
import com.example.presentation.localization.Loc
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*

/**
 * Calm, divider-separated Alerts feed opening a clear Alert Detail sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsScreen(
    liveHotspots: List<HotspotZone>,
    isCloudEnabled: Boolean = false,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onNavigateToHome: () -> Unit,
    onNavigateToScan: () -> Unit,
    onNavigateToMap: () -> Unit,
    onNavigateToIntel: () -> Unit,
    onInspectGuideClick: () -> Unit,
    onCheckSerialClick: () -> Unit = {}
) {
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors
    val hotspots = liveHotspots
    var selectedAlert by remember { mutableStateOf<HotspotZone?>(null) }

    GlowingAppBackground {
        Scaffold(
            topBar = {
                TopShieldBar(
                    title = Loc.navAlerts(isAm),
                    // [AM-REVIEW]
                    subtitle = if (isAm) "የአካባቢ ሀሰተኛ ብር ማስጠንቀቂያዎች" else "Recent fake note warnings"
                )
            },
            bottomBar = {
                BottomShieldNavigation(
                    currentRoute = "alerts",
                    onNavigate = { route ->
                        when (route) {
                            "home" -> onNavigateToHome()
                            "scanner" -> onNavigateToScan()
                            "fraud_map" -> onNavigateToMap()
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
                    .padding(paddingValues)
                    .testTag("alerts_screen_content"),
                contentPadding = PaddingValues(top = AppSpace.md, bottom = AppSpace.xl)
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpace.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpace.xxs)
                    ) {
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "${hotspots.size} የአካባቢ ማስጠንቀቂያዎች" else "${hotspots.size} active warnings",
                            style = MaterialTheme.typography.headlineSmall.tabular(),
                            color = colors.textPrimary
                        )
                        Text(
                            // [AM-REVIEW]
                            text = if (isCloudEnabled) {
                                if (isAm) "ዝርዝር ለማየት ማንኛውንም ማስጠንቀቂያ ይንኩ (የቀጥታ ማመሳሰል)" else "Select a warning for details. Live cloud sync."
                            } else {
                                if (isAm) "የቀጥታ ማስጠንቀቂያዎች መግባት ይፈልጋሉ። ተከታታይ ቁጥር ከታች ማረጋገጥ ይችላሉ።" else "Shared alerts are off without sign-in. Manual serial lookup works locally."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(AppSpace.sm))
                        Surface(
                            onClick = onCheckSerialClick,
                            shape = RoundedCornerShape(14.dp),
                            color = colors.card,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("alerts_serial_lookup_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ManageSearch,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (isAm) "ተከታታይ ቁጥር በእጅ አረጋግጥ" else "Check Serial Number Manually",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(AppSpace.md))
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                }

                if (isLoading && hotspots.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AppSpace.xxl),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = BrandLime)
                        }
                    }
                } else if (errorMessage != null && hotspots.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpace.lg),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AppSpace.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudOff,
                                contentDescription = null,
                                tint = colors.suspectFg,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.suspectFg
                            )
                        }
                    }
                } else if (hotspots.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpace.xl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AppSpace.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = colors.genuineFg,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                // [AM-REVIEW]
                                text = if (isCloudEnabled) {
                                    if (isAm) "ምንም የቀጥታ ማስጠንቀቂያ የለም" else "No live warnings yet"
                                } else {
                                    if (isAm) "የማህበረሰብ ማስጠንቀቂያዎች ዝግ ናቸው" else "Community alerts offline"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                // [AM-REVIEW]
                                text = if (isCloudEnabled) {
                                    if (isAm) "ሪፖርት ሲላክ እዚህ ወዲያው ይታያል።" else "Community counterfeit reports will appear here in real time."
                                } else {
                                    if (isAm) "መግባት ስለተሰናከለ የጋራ ማስጠንቀቂያዎች አይጫኑም። ፍተሻዎችዎ በስልክዎ ላይ ይቀመጣሉ።" else "Sign-in is disabled, so shared warnings aren't loaded. Your scans and serial lookup stay on this device."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                itemsIndexed(hotspots, key = { _, h -> h.id }) { index, hotspot ->
                    val isHigh = hotspot.risk == RiskLevel.HIGH
                    val isMed = hotspot.risk == RiskLevel.MEDIUM
                    val badgeFg = when {
                        isHigh -> colors.suspectFg
                        isMed -> colors.amberFg
                        else -> colors.genuineFg
                    }
                    val badgeIcon = when {
                        isHigh -> Icons.Outlined.WarningAmber
                        isMed -> Icons.Outlined.Info
                        else -> Icons.Outlined.CheckCircle
                    }
                    val riskLabel = when {
                        // [AM-REVIEW]
                        isHigh -> if (isAm) "ከፍተኛ ስጋት" else "High risk"
                        isMed -> if (isAm) "መጠነኛ ስጋት" else "Medium risk"
                        else -> if (isAm) "ዝቅተኛ ስጋት" else "Low risk"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { selectedAlert = hotspot }
                            .padding(horizontal = AppSpace.md, vertical = AppSpace.md)
                            .testTag("alert_card_${hotspot.id}"),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = riskLabel,
                            tint = badgeFg,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpace.sm))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpace.xs)
                            ) {
                                Text(
                                    text = riskLabel,
                                    color = badgeFg,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = "· ${hotspot.timeAgo}",
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.labelMedium.tabular()
                                )
                            }
                            Spacer(modifier = Modifier.height(AppSpace.xxs))
                            Text(
                                text = if (isAm) hotspot.nameAm else hotspot.nameEn,
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(AppSpace.xxs))
                            Text(
                                text = hotspot.batchDescription,
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpace.xs))
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = Loc.seeDetails(isAm),
                            tint = colors.textSecondary,
                            modifier = Modifier.padding(top = AppSpace.xxs)
                        )
                    }
                    if (index < hotspots.lastIndex) {
                        HorizontalDivider(
                            color = colors.border,
                            thickness = 1.dp,
                            modifier = Modifier.padding(start = AppSpace.xxxl)
                        )
                    } else {
                        HorizontalDivider(color = colors.border, thickness = 1.dp)
                    }
                }
            }
        }
    }

    selectedAlert?.let { alert ->
        val isHigh = alert.risk == RiskLevel.HIGH
        val badgeColor = if (isHigh) colors.suspectFg else if (alert.risk == RiskLevel.MEDIUM) colors.amberFg else colors.genuineFg
        ModalBottomSheet(
            onDismissRequest = { selectedAlert = null },
            containerColor = colors.card,
            shape = RoundedCornerShape(topStart = AppRadius.lg, topEnd = AppRadius.lg)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpace.md)
                    .padding(bottom = AppSpace.xl)
                    .testTag("alert_detail_sheet"),
                verticalArrangement = Arrangement.spacedBy(AppSpace.md)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpace.sm)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = if (isAm) alert.nameAm else alert.nameEn,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${alert.subCity} · ${alert.distanceKm} km · ${alert.timeAgo}",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = colors.textSecondary
                        )
                    }
                }

                Text(
                    text = alert.batchDescription,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary
                )

                HorizontalDivider(color = colors.border, thickness = 1.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "የተመዘገቡ ሪፖርቶች" else "Reports in area",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Text(
                        text = "${alert.reportsCount}",
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        color = colors.textPrimary
                    )
                }

                Button(
                    onClick = {
                        selectedAlert = null
                        onNavigateToScan()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandLime, contentColor = BrandInk),
                    shape = AppRadius.mediumShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(AppSpace.xs))
                    Text(Loc.checkBanknote(isAm), style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = {
                        selectedAlert = null
                        onInspectGuideClick()
                    },
                    border = BorderStroke(1.dp, colors.border),
                    shape = AppRadius.mediumShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.textPrimary)
                    Spacer(modifier = Modifier.width(AppSpace.xs))
                    Text(Loc.howToCheck(isAm), color = colors.textPrimary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
