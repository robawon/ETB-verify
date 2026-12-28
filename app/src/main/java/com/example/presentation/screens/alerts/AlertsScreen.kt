package com.example.presentation.screens.alerts

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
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
 * Alerts feed with animated risk gauge, area bar chart, search/filter chips,
 * and shareable warning detail sheet.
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
    val context = LocalContext.current
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors
    val hotspots = liveHotspots

    var searchQuery by remember { mutableStateOf("") }
    var riskFilter by remember { mutableStateOf(AlertRiskFilter.ALL) }
    var denomFilter by remember { mutableStateOf(AlertDenomFilter.ALL) }
    var selectedAlert by remember { mutableStateOf<HotspotZone?>(null) }

    val summary = remember(hotspots, isAm) { computeAlertsSummary(hotspots, isAm) }
    val filteredHotspots = remember(hotspots, searchQuery, riskFilter, denomFilter) {
        filterAlerts(hotspots, searchQuery, riskFilter, denomFilter)
    }

    GlowingAppBackground {
        Scaffold(
            topBar = {
                TopShieldBar(
                    title = Loc.navAlerts(isAm),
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
                contentPadding = PaddingValues(top = AppSpace.sm, bottom = AppSpace.xl),
                verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
            ) {
                // 1) Risk Overview Gauge & Area Breakdown Card
                item(key = "risk_overview_diagram") {
                    AlertsRiskOverviewCard(
                        summary = summary,
                        isCloudEnabled = isCloudEnabled,
                        isLoading = isLoading,
                        isAm = isAm,
                        modifier = Modifier.padding(horizontal = AppSpace.md)
                    )
                }

                // 2) Quick Manual Serial Lookup shortcut
                item(key = "serial_lookup_cta") {
                    Surface(
                        onClick = onCheckSerialClick,
                        shape = RoundedCornerShape(14.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpace.md)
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

                // 3) Search & Filter Chips (shown when live alerts exist)
                if (hotspots.isNotEmpty()) {
                    item(key = "alerts_search") {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    text = if (isAm) "በአካባቢ ወይም ዝርዝር ይፈልጉ..." else "Search sub-city or batch details",
                                    color = colors.textSecondary
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.textSecondary)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.testTag("alerts_clear_search_button")
                                    ) {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = if (isAm) "ፍለጋ አጽዳ" else "Clear search",
                                            tint = colors.textSecondary
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = AppRadius.mediumShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.card,
                                unfocusedContainerColor = colors.card,
                                focusedBorderColor = if (colors.isDark) BrandLime else colors.textPrimary,
                                unfocusedBorderColor = colors.border,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpace.md)
                                .testTag("alerts_search_input")
                        )
                    }

                    item(key = "alerts_filter_chips") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpace.md),
                            horizontalArrangement = Arrangement.spacedBy(AppSpace.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                AlertFilterChip(
                                    label = if (isAm) "ሁሉም" else "All",
                                    selected = riskFilter == AlertRiskFilter.ALL,
                                    onClick = { riskFilter = AlertRiskFilter.ALL },
                                    testTag = "alerts_filter_all"
                                )
                            }
                            item {
                                AlertFilterChip(
                                    label = if (isAm) "ከፍተኛ" else "High Risk",
                                    selected = riskFilter == AlertRiskFilter.HIGH,
                                    onClick = { riskFilter = AlertRiskFilter.HIGH },
                                    testTag = "alerts_filter_high"
                                )
                            }
                            item {
                                AlertFilterChip(
                                    label = if (isAm) "መጠነኛ" else "Medium",
                                    selected = riskFilter == AlertRiskFilter.MEDIUM,
                                    onClick = { riskFilter = AlertRiskFilter.MEDIUM },
                                    testTag = "alerts_filter_medium"
                                )
                            }
                            item {
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp)
                                        .size(width = 1.dp, height = 22.dp)
                                        .background(colors.border)
                                )
                            }
                            item {
                                AlertFilterChip(
                                    label = "100 ETB",
                                    selected = denomFilter == AlertDenomFilter.ETB_100,
                                    onClick = {
                                        denomFilter = if (denomFilter == AlertDenomFilter.ETB_100) {
                                            AlertDenomFilter.ALL
                                        } else {
                                            AlertDenomFilter.ETB_100
                                        }
                                    },
                                    testTag = "alerts_filter_100"
                                )
                            }
                            item {
                                AlertFilterChip(
                                    label = "200 ETB",
                                    selected = denomFilter == AlertDenomFilter.ETB_200,
                                    onClick = {
                                        denomFilter = if (denomFilter == AlertDenomFilter.ETB_200) {
                                            AlertDenomFilter.ALL
                                        } else {
                                            AlertDenomFilter.ETB_200
                                        }
                                    },
                                    testTag = "alerts_filter_200"
                                )
                            }
                        }
                    }
                }

                // 4) Loading / Error / Empty / Alert Cards
                if (isLoading && hotspots.isEmpty()) {
                    item(key = "alerts_loading") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = colors.card,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpace.md)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = AppSpace.xxl),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = if (colors.isDark) BrandLime else BrandInk)
                            }
                        }
                    }
                } else if (errorMessage != null && hotspots.isEmpty()) {
                    item(key = "alerts_error") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = colors.suspectBg,
                            border = BorderStroke(1.dp, colors.suspectBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpace.md)
                        ) {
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
                    }
                } else if (filteredHotspots.isEmpty()) {
                    item(key = "alerts_empty") {
                        AlertsEmptyStateCard(
                            hasAnyAlerts = hotspots.isNotEmpty(),
                            isCloudEnabled = isCloudEnabled,
                            isAm = isAm,
                            onCheckSerialClick = onCheckSerialClick,
                            onInspectGuideClick = onInspectGuideClick,
                            onResetFilters = {
                                searchQuery = ""
                                riskFilter = AlertRiskFilter.ALL
                                denomFilter = AlertDenomFilter.ALL
                            },
                            modifier = Modifier.padding(horizontal = AppSpace.md)
                        )
                    }
                } else {
                    itemsIndexed(filteredHotspots, key = { _, h -> h.id }) { _, hotspot ->
                        AlertZoneCard(
                            hotspot = hotspot,
                            isAm = isAm,
                            onClick = { selectedAlert = hotspot },
                            modifier = Modifier.padding(horizontal = AppSpace.md)
                        )
                    }
                }
            }
        }
    }

    selectedAlert?.let { alert ->
        val isHigh = alert.risk == RiskLevel.HIGH
        val badgeColor = when (alert.risk) {
            RiskLevel.HIGH -> colors.suspectFg
            RiskLevel.MEDIUM -> colors.amberFg
            RiskLevel.LOW -> colors.genuineFg
        }
        val badgeBg = when (alert.risk) {
            RiskLevel.HIGH -> colors.suspectBg
            RiskLevel.MEDIUM -> colors.amberBg
            RiskLevel.LOW -> colors.genuineBg
        }

        ModalBottomSheet(
            onDismissRequest = { selectedAlert = null },
            containerColor = colors.card,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpace.md)
                    .padding(bottom = AppSpace.xl)
                    .testTag("alert_detail_sheet"),
                verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpace.sm)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isHigh) Icons.Outlined.WarningAmber else Icons.Outlined.Info,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAm) alert.nameAm else alert.nameEn,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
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

                Surface(
                    shape = AppRadius.mediumShape,
                    color = colors.cardSubtle,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isAm) "የተመዘገቡ ሪፖርቶች" else "Reports in area",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "${alert.reportsCount}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                            color = colors.textPrimary
                        )
                    }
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
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(AppSpace.xs))
                    Text(Loc.checkBanknote(isAm), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpace.xs)
                ) {
                    OutlinedButton(
                        onClick = {
                            val shareText = buildAlertShareText(alert, isAm)
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(
                                Intent.createChooser(
                                    sendIntent,
                                    if (isAm) "ማስጠንቀቂያ አጋራ" else "Share warning"
                                )
                            )
                        },
                        border = BorderStroke(1.dp, colors.border),
                        shape = AppRadius.mediumShape,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("alert_share_button")
                    ) {
                        Icon(
                            Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isAm) "አጋራ" else "Share",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            selectedAlert = null
                            onInspectGuideClick()
                        },
                        border = BorderStroke(1.dp, colors.border),
                        shape = AppRadius.mediumShape,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = Loc.howToCheck(isAm),
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = ETBTheme.colors
    Surface(
        shape = AppRadius.pillShape,
        color = if (selected) BrandLime else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) BrandLime else colors.border),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .clip(AppRadius.pillShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = AppSpace.md),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) BrandInk else colors.textPrimary,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AlertZoneCard(
    hotspot: HotspotZone,
    isAm: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val isHigh = hotspot.risk == RiskLevel.HIGH
    val isMed = hotspot.risk == RiskLevel.MEDIUM
    val badgeFg = when {
        isHigh -> colors.suspectFg
        isMed -> colors.amberFg
        else -> colors.genuineFg
    }
    val badgeBg = when {
        isHigh -> colors.suspectBg
        isMed -> colors.amberBg
        else -> colors.genuineBg
    }
    val badgeIcon = when {
        isHigh -> Icons.Outlined.WarningAmber
        isMed -> Icons.Outlined.Info
        else -> Icons.Outlined.CheckCircle
    }
    val riskLabel = when {
        isHigh -> if (isAm) "ከፍተኛ ስጋት" else "High risk"
        isMed -> if (isAm) "መጠነኛ ስጋት" else "Medium risk"
        else -> if (isAm) "ዝቅተኛ ስጋት" else "Low risk"
    }

    Surface(
        shape = AppRadius.largeShape,
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .clip(AppRadius.largeShape)
            .clickable(onClick = onClick)
            .testTag("alert_card_${hotspot.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpace.sm),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = riskLabel,
                    tint = badgeFg,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(AppSpace.sm))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$riskLabel · ${hotspot.timeAgo}",
                        color = badgeFg,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = AppRadius.pillShape,
                        color = colors.cardSubtle
                    ) {
                        Text(
                            text = "${hotspot.reportsCount} ${if (isAm) "ሪፖርት" else "rpt"}",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isAm) hotspot.nameAm else hotspot.nameEn,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = hotspot.batchDescription,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = Loc.seeDetails(isAm),
                tint = colors.textSecondary,
                modifier = Modifier.padding(top = AppSpace.xs)
            )
        }
    }
}
