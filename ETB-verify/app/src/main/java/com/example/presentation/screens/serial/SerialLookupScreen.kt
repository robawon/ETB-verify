package com.example.presentation.screens.serial

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.firebase.SharedAlertRecord
import com.example.data.local.ScanRecordEntity
import com.example.presentation.components.GlowingAppBackground
import com.example.presentation.components.TopShieldBar
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun normalizeSerial(raw: String): String =
    raw.uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")

private val VALID_SERIAL_REGEX = Regex("^[A-Z]{1,3}\\d{4,10}$")

private data class SerialMatchItem(
    val id: String,
    val serialNumber: String,
    val denomination: Int,
    val sourceLabel: String,
    val locationLabel: String,
    val timestampMs: Long,
    val isExact: Boolean,
    val isCounterfeitAlert: Boolean
)

/**
 * Manual Serial Number Lookup & Watchlist screen.
 * Searches live Firestore community counterfeit alerts and the user's synced/local scan history
 * with space-insensitive normalization and exact vs. batch-prefix matching.
 */
@Composable
fun SerialLookupScreen(
    initialSerial: String = "",
    communityAlerts: List<SharedAlertRecord>,
    scans: List<ScanRecordEntity>,
    isAlertsLoading: Boolean = false,
    alertsError: String? = null,
    onReportSerial: (String) -> Unit,
    onNavigateToScan: () -> Unit,
    onBackClick: () -> Unit
) {
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors
    val focusManager = LocalFocusManager.current

    var query by remember { mutableStateOf(initialSerial.trim().uppercase(Locale.ROOT)) }
    val normalizedQuery = remember(query) { normalizeSerial(query) }
    val isFormatLikelyValid = remember(normalizedQuery) {
        normalizedQuery.isEmpty() || VALID_SERIAL_REGEX.matches(normalizedQuery)
    }

    val matches = remember(normalizedQuery, communityAlerts, scans) {
        if (normalizedQuery.length < 3) {
            emptyList()
        } else {
            val alertMatches = communityAlerts.mapNotNull { alert ->
                val normAlert = normalizeSerial(alert.serialNumber)
                if (normAlert.isEmpty()) return@mapNotNull null
                val isExact = normAlert == normalizedQuery
                val isPrefix = !isExact && (
                    normAlert.startsWith(normalizedQuery) ||
                        (normalizedQuery.length >= 4 && normAlert.contains(normalizedQuery))
                    )
                if (!isExact && !isPrefix) return@mapNotNull null
                SerialMatchItem(
                    id = "alert_${alert.id}_${normAlert}",
                    serialNumber = alert.serialNumber.trim().uppercase(Locale.ROOT),
                    denomination = alert.denomination,
                    sourceLabel = if (isAm) "የማህበረሰብ ማስጠንቀቂያ" else "Community Alert",
                    locationLabel = alert.subCity.ifBlank { if (isAm) "ቦታ አልተጠቀሰም" else "Location not listed" },
                    timestampMs = alert.createdAt?.toDate()?.time ?: 0L,
                    isExact = isExact,
                    isCounterfeitAlert = true
                )
            }

            val scanMatches = scans.mapNotNull { scan ->
                val normScan = normalizeSerial(scan.serialNumber)
                if (normScan.isEmpty()) return@mapNotNull null
                val isExact = normScan == normalizedQuery
                val isPrefix = !isExact && (
                    normScan.startsWith(normalizedQuery) ||
                        (normalizedQuery.length >= 4 && normScan.contains(normalizedQuery))
                    )
                if (!isExact && !isPrefix) return@mapNotNull null
                SerialMatchItem(
                    id = "scan_${scan.id}_${normScan}",
                    serialNumber = scan.serialNumber.trim().uppercase(Locale.ROOT),
                    denomination = scan.denomination,
                    sourceLabel = when {
                        scan.isGenuine -> if (isAm) "የእርስዎ ፍተሻ (ትክክለኛ)" else "Your Scan (Likely Genuine)"
                        else -> if (isAm) "የእርስዎ ፍተሻ (ተጠርጣሪ)" else "Your Scan (Suspect)"
                    },
                    locationLabel = scan.locationName.ifBlank { if (isAm) "ቦታ አልተጠቀሰም" else "Location not listed" },
                    timestampMs = scan.timestamp,
                    isExact = isExact,
                    isCounterfeitAlert = !scan.isGenuine
                )
            }

            (alertMatches + scanMatches).sortedWith(
                compareByDescending<SerialMatchItem> { it.isExact }
                    .thenByDescending { it.isCounterfeitAlert }
                    .thenByDescending { it.timestampMs }
            )
        }
    }

    val exactFlaggedCount = remember(matches) { matches.count { it.isExact && it.isCounterfeitAlert } }
    val partialFlaggedCount = remember(matches) { matches.count { !it.isExact && it.isCounterfeitAlert } }

    GlowingAppBackground {
        Scaffold(
            topBar = {
                TopShieldBar(
                    title = if (isAm) "ተከታታይ ቁጥር ፍለጋ" else "Serial Number Lookup",
                    subtitle = if (isAm) "ከማህበረሰብ ሪፖርቶች እና ታሪክ ጋር ያረጋግጡ" else "Check live alerts & scan history",
                    onBackClick = onBackClick
                )
            },
            containerColor = Color.Transparent
        ) { paddingValues ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .testTag("serial_lookup_screen"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Input card
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (isAm) "የብር ተከታታይ ቁጥር ያስገቡ" else "Enter banknote serial number",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            OutlinedTextField(
                                value = query,
                                onValueChange = { raw ->
                                    query = raw.uppercase(Locale.ROOT).take(16)
                                },
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = "e.g. FJ 0302758",
                                        color = colors.textSecondary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = null,
                                        tint = colors.textSecondary
                                    )
                                },
                                trailingIcon = {
                                    if (query.isNotEmpty()) {
                                        IconButton(
                                            onClick = { query = "" },
                                            modifier = Modifier.testTag("serial_lookup_clear_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = if (isAm) "አጽዳ" else "Clear",
                                                tint = colors.textSecondary
                                            )
                                        }
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Characters,
                                    imeAction = ImeAction.Search
                                ),
                                keyboardActions = KeyboardActions(
                                    onSearch = { focusManager.clearFocus() }
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("serial_lookup_input")
                            )

                            Text(
                                text = if (!isFormatLikelyValid && normalizedQuery.length >= 6) {
                                    if (isAm) {
                                        "ቅርጸት ማሳሰቢያ፡ የኢትዮጵያ ብር ቁጥር ብዙውን ጊዜ 1-2 ፊደላት እና 7 አሃዞች ነው (ለምሳሌ FJ 0302758)"
                                    } else {
                                        "Tip: ETB serials usually have 1–2 letters followed by 7 digits (e.g. FJ 0302758). Partial prefix search still works."
                                    }
                                } else {
                                    if (isAm) {
                                        "ክፍተት አያስፈልግም — ቢያንስ 3 ቁምፊዎች ያስገቡ (ለምሳሌ FJ ወይም FJ0302758)።"
                                    } else {
                                        "Spaces are optional — type at least 3 characters for exact or batch-prefix matches."
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )

                            if (isAlertsLoading) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = BrandLime
                                    )
                                    Text(
                                        text = if (isAm) "የቀጥታ ማስጠንቀቂያዎችን በመጫን ላይ…" else "Refreshing live community alerts…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                            } else if (!alertsError.isNullOrBlank()) {
                                Text(
                                    text = if (isAm) {
                                        "የቀጥታ ማስጠንቀቂያ አልተገኘም፤ የስልክ ታሪክ ብቻ ይፈተሻል።"
                                    } else {
                                        "Live alerts unavailable — checking your local scan history only."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.amberFg
                                )
                            }
                        }
                    }
                }

                // Result summary banner once user types >= 3 chars
                if (normalizedQuery.length >= 3) {
                    item {
                        val (bg, border, fg, icon, title, subtitle) = when {
                            exactFlaggedCount > 0 -> StatusBannerStyle(
                                bg = colors.suspectBg,
                                border = colors.suspectBorder,
                                fg = colors.suspectFg,
                                icon = Icons.Outlined.WarningAmber,
                                title = if (isAm) "ሪፖርት የተደረገ ተከታታይ ቁጥር ተገኝቷል!" else "Reported Match Found",
                                subtitle = if (isAm) {
                                    "$exactFlaggedCount ትክክለኛ ተጠርጣሪ ሪፖርት(ዎች) ተገኝተዋል። ይህን ብር አይቀበሉ፤ በባንክ ያረጋግጡ።"
                                } else {
                                    "$exactFlaggedCount exact flagged record(s) match '$query'. Handle carefully and verify at a bank."
                                }
                            )
                            partialFlaggedCount > 0 -> StatusBannerStyle(
                                bg = colors.amberBg,
                                border = colors.amberBorder,
                                fg = colors.amberFg,
                                icon = Icons.Outlined.Info,
                                title = if (isAm) "ተመሳሳይ የቡድን ቁጥር ተገኝቷል" else "Similar Batch Prefix Found",
                                subtitle = if (isAm) {
                                    "$partialFlaggedCount ተመሳሳይ ሪፖርቶች ተገኝተዋል። የብሩን ደህንነት ምልክቶች በእጅ ያረጋግጡ።"
                                } else {
                                    "$partialFlaggedCount related flagged alert(s) share part of this serial. Double-check the physical security features."
                                }
                            )
                            else -> StatusBannerStyle(
                                bg = colors.genuineBg,
                                border = colors.genuineBorder,
                                fg = colors.genuineFg,
                                icon = Icons.Outlined.VerifiedUser,
                                title = if (isAm) "ምንም ሪፖርት አልተገኘም" else "No Counterfeit Reports Found",
                                subtitle = if (isAm) {
                                    "ይህ ቁጥር በእርስዎ ታሪክ ወይም በቀጥታ ማስጠንቀቂያዎች ውስጥ የለም። ነገር ግን ይህ ብሩ ትክክለኛ መሆኑን አያረጋግጥም — በእጅ ያረጋግጡ።"
                                } else {
                                    "Not found in live alerts or your scan history. Absence of a report does not prove a note is genuine — always verify physically."
                                }
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = bg,
                            border = BorderStroke(1.25.dp, border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("serial_lookup_status_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = title,
                                    tint = fg,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = fg
                                    )
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Action buttons
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onReportSerial(query.trim()) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BrandLime,
                                    contentColor = BrandInk
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("serial_lookup_report_button")
                            ) {
                                Icon(Icons.Outlined.ReportProblem, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isAm) "ሪፖርት አድርግ" else "Report Serial",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = onNavigateToScan,
                                border = BorderStroke(1.dp, colors.border),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("serial_lookup_scan_button")
                            ) {
                                Icon(Icons.Outlined.DocumentScanner, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isAm) "ብር ፈትሽ" else "Scan Note",
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Match results list
                if (matches.isNotEmpty()) {
                    item {
                        Text(
                            text = if (isAm) "የተገኙ መዝገቦች (${matches.size})" else "Matching records (${matches.size})",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    items(matches, key = { it.id }) { item ->
                        MatchRecordCard(item = item, isAm = isAm)
                    }
                } else if (normalizedQuery.isEmpty()) {
                    // Show quick stats summary of live records being checked
                    item {
                        val flaggedAlertsWithSerial = remember(communityAlerts) {
                            communityAlerts.count { normalizeSerial(it.serialNumber).length >= 3 }
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = colors.card,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ManageSearch,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = if (isAm) {
                                        "በ $flaggedAlertsWithSerial የማህበረሰብ ሪፖርቶች እና በ ${scans.size} የእርስዎ ፍተሻዎች ውስጥ ይፈልጋል።"
                                    } else {
                                        "Searches $flaggedAlertsWithSerial community alert serial(s) and ${scans.size} saved scan(s) in real time."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class StatusBannerStyle(
    val bg: Color,
    val border: Color,
    val fg: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val subtitle: String
)

@Composable
private fun MatchRecordCard(
    item: SerialMatchItem,
    isAm: Boolean
) {
    val colors = ETBTheme.colors
    val badgeBg = when {
        item.isExact && item.isCounterfeitAlert -> colors.suspectBg
        item.isCounterfeitAlert -> colors.amberBg
        else -> colors.genuineBg
    }
    val badgeFg = when {
        item.isExact && item.isCounterfeitAlert -> colors.suspectFg
        item.isCounterfeitAlert -> colors.amberFg
        else -> colors.genuineFg
    }
    val dateText = remember(item.timestampMs) {
        if (item.timestampMs > 0L) {
            SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(item.timestampMs))
        } else {
            ""
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = item.serialNumber,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                    color = colors.textPrimary
                )
                Text(
                    text = "${item.sourceLabel} • ${item.denomination} ETB",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                val meta = listOf(item.locationLabel, dateText).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeBg
            ) {
                Text(
                    text = if (item.isExact) {
                        if (isAm) "ትክክለኛ ግጥሚያ" else "EXACT"
                    } else {
                        if (isAm) "ተመሳሳይ" else "PARTIAL"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
