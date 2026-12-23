package com.example.presentation.screens.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.HotspotZone
import com.example.domain.model.SerialDuplicateAlert
import com.example.presentation.components.BottomShieldNavigation
import com.example.presentation.components.GlowingAppBackground
import com.example.presentation.components.TopShieldBar
import com.example.presentation.localization.Loc
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*

/**
 * Calm, editorial Insights screen with open tabular stats and divider-separated serial list.
 */
@Composable
fun IntelligenceScreen(
    liveHotspots: List<HotspotZone>,
    liveDuplicateAlerts: List<SerialDuplicateAlert>,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onNavigateToHome: () -> Unit,
    onNavigateToScan: () -> Unit,
    onNavigateToMap: () -> Unit,
    onNavigateToAlerts: () -> Unit
) {
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors
    val duplicateAlerts = liveDuplicateAlerts
    val hotspots = liveHotspots

    GlowingAppBackground {
        Scaffold(
            topBar = {
                TopShieldBar(
                    title = Loc.navInsights(isAm),
                    // [AM-REVIEW]
                    subtitle = if (isAm) "ተደጋጋሚ ተከታታይ ቁጥሮችና መረጃዎች" else "Trends & repeated serials"
                )
            },
            bottomBar = {
                BottomShieldNavigation(
                    currentRoute = "intelligence",
                    onNavigate = { route ->
                        when (route) {
                            "home" -> onNavigateToHome()
                            "scanner" -> onNavigateToScan()
                            "fraud_map" -> onNavigateToMap()
                            "alerts" -> onNavigateToAlerts()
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
                    .testTag("intelligence_screen_content"),
                contentPadding = PaddingValues(top = AppSpace.md, bottom = AppSpace.xl)
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpace.md)
                    ) {
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "የተደጋጋሚ ቁጥር ማጠቃለያ" else "Overview",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(AppSpace.xxs))
                        Text(
                            // [AM-REVIEW]
                            text = when {
                                errorMessage != null -> errorMessage
                                isLoading -> if (isAm) "የቀጥታ መረጃ በመጫን ላይ…" else "Loading live community data…"
                                else -> if (isAm) "የቀጥታ የማህበረሰብ መረጃ" else "Live community data"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (errorMessage != null) colors.suspectFg else colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(AppSpace.md))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${duplicateAlerts.size}",
                                    style = MaterialTheme.typography.displaySmall.tabular(),
                                    color = colors.textPrimary
                                )
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAm) "ተደጋጋሚ ቁጥሮች" else "Repeated serials",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            VerticalDivider(color = colors.border, thickness = 1.dp)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = AppSpace.md)
                            ) {
                                Text(
                                    text = "${hotspots.sumOf { it.reportsCount }}",
                                    style = MaterialTheme.typography.displaySmall.tabular(),
                                    color = colors.textPrimary
                                )
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAm) "ጠቅላላ ሪፖርቶች" else "Total reports",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(AppSpace.lg))
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "በቅርቡ የታዩ ተመሳሳይ ቁጥሮች" else "Flagged serial numbers",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(AppSpace.xs))
                    }
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                }

                if (duplicateAlerts.isEmpty() && !isLoading) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpace.xl),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm) "እስካሁን የተደጋገመ ተከታታይ ቁጥር አልተገኘም።" else "No duplicate serial numbers flagged yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                itemsIndexed(duplicateAlerts) { index, alert ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpace.md, vertical = AppSpace.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpace.xxs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = alert.serialNumber,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ).tabular(),
                                color = colors.textPrimary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpace.xxs)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = colors.suspectFg,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${alert.occurrences}×",
                                    color = colors.suspectFg,
                                    style = MaterialTheme.typography.labelLarge.tabular()
                                )
                            }
                        }
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "${alert.denomination} ብር" else "${alert.denomination} ETB note",
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = colors.textSecondary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(AppSpace.xxs))
                            Text(
                                text = alert.locations.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    if (index < duplicateAlerts.lastIndex) {
                        HorizontalDivider(
                            color = colors.border,
                            thickness = 1.dp,
                            modifier = Modifier.padding(horizontal = AppSpace.md)
                        )
                    } else {
                        HorizontalDivider(color = colors.border, thickness = 1.dp)
                    }
                }
            }
        }
    }
}
