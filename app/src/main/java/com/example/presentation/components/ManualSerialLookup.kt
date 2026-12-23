package com.example.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.domain.classifier.BanknoteSerialMatcher
import com.example.domain.classifier.DuplicateSerialMatchResult
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*

private sealed interface SerialLookupOutcome {
    data object Idle : SerialLookupOutcome
    data object TooShort : SerialLookupOutcome
    data class Match(val result: DuplicateSerialMatchResult) : SerialLookupOutcome
    data class Clear(val normalizedSerial: String) : SerialLookupOutcome
}

/**
 * Reusable quick serial lookup card for checking a typed or pasted banknote serial
 * against live Firestore community counterfeit alerts.
 */
@Composable
fun ManualSerialLookupCard(
    communityAlertsCount: Int,
    isAlertsLoading: Boolean,
    alertsError: String?,
    onFindDuplicateSerial: (String) -> DuplicateSerialMatchResult?,
    onReportSerial: (serial: String, denomination: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val isAm = LocalAppLanguage.current.isAmharic()

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .testTag("manual_serial_lookup_card")
    ) {
        ManualSerialLookupContent(
            communityAlertsCount = communityAlertsCount,
            isAlertsLoading = isAlertsLoading,
            alertsError = alertsError,
            onFindDuplicateSerial = onFindDuplicateSerial,
            onReportSerial = onReportSerial,
            modifier = Modifier.padding(AppSpace.md)
        )
    }
}

/**
 * Modal bottom sheet variant for checking a serial number directly from the Scanner screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualSerialLookupSheet(
    communityAlertsCount: Int,
    isAlertsLoading: Boolean,
    alertsError: String?,
    onFindDuplicateSerial: (String) -> DuplicateSerialMatchResult?,
    onReportSerial: (serial: String, denomination: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ETBTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        ManualSerialLookupContent(
            communityAlertsCount = communityAlertsCount,
            isAlertsLoading = isAlertsLoading,
            alertsError = alertsError,
            onFindDuplicateSerial = onFindDuplicateSerial,
            onReportSerial = { serial, denom ->
                onDismiss()
                onReportSerial(serial, denom)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("manual_serial_lookup_sheet")
        )
    }
}

@Composable
private fun ManualSerialLookupContent(
    communityAlertsCount: Int,
    isAlertsLoading: Boolean,
    alertsError: String?,
    onFindDuplicateSerial: (String) -> DuplicateSerialMatchResult?,
    onReportSerial: (serial: String, denomination: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val isAm = LocalAppLanguage.current.isAmharic()
    val keyboardController = LocalSoftwareKeyboardController.current

    var query by remember { mutableStateOf("") }
    var outcome by remember { mutableStateOf<SerialLookupOutcome>(SerialLookupOutcome.Idle) }

    fun runLookup() {
        keyboardController?.hide()
        val normalized = BanknoteSerialMatcher.normalizeSerial(query)
        if (normalized.isEmpty()) {
            outcome = SerialLookupOutcome.TooShort
            return
        }
        val match = onFindDuplicateSerial(normalized)
        outcome = if (match != null) {
            SerialLookupOutcome.Match(match)
        } else {
            SerialLookupOutcome.Clear(normalized)
        }
    }

    // Re-evaluate automatically when live alerts finish updating while a result is shown
    LaunchedEffect(communityAlertsCount, alertsError) {
        if (outcome is SerialLookupOutcome.Match || outcome is SerialLookupOutcome.Clear) {
            val normalized = BanknoteSerialMatcher.normalizeSerial(query)
            if (normalized.isNotEmpty()) {
                val match = onFindDuplicateSerial(normalized)
                outcome = if (match != null) {
                    SerialLookupOutcome.Match(match)
                } else {
                    SerialLookupOutcome.Clear(normalized)
                }
            }
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = colors.genuineFg,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    // [AM-REVIEW]
                    text = if (isAm) "የተከታታይ ቁጥር ፍተሻ" else "Quick Serial Lookup",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (colors.isDark) CardElevatedDark else colors.cardSubtle,
                border = BorderStroke(1.dp, colors.border)
            ) {
                Text(
                    text = when {
                        isAlertsLoading -> if (isAm) "በመጫን…" else "Syncing…"
                        else -> if (isAm) "$communityAlertsCount ንቁ" else "$communityAlertsCount live"
                    },
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Text(
            // [AM-REVIEW]
            text = if (isAm) {
                "የብሩን ተከታታይ ቁጥር በመጻፍ ከማህበረሰብ ሀሰተኛ ብር ማስጠንቀቂያዎች ጋር ያነጻጽሩ።"
            } else {
                "Type or paste a serial number to check it against live counterfeit alerts."
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { newVal ->
                    query = newVal.uppercase().take(24)
                    if (newVal.isBlank()) {
                        outcome = SerialLookupOutcome.Idle
                    }
                },
                // [AM-REVIEW]
                placeholder = {
                    Text(
                        text = if (isAm) "ለምሳሌ፡ ET998877" else "e.g. ET998877",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(onSearch = { runLookup() }),
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                query = ""
                                outcome = SerialLookupOutcome.Idle
                            },
                            modifier = Modifier.testTag("manual_serial_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = if (isAm) "አጽዳ" else "Clear serial"
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("manual_serial_input")
            )

            Button(
                onClick = { runLookup() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandLime,
                    contentColor = BrandInk
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(56.dp)
                    .testTag("manual_serial_check_button")
            ) {
                Text(
                    // [AM-REVIEW]
                    text = if (isAm) "ፈትሽ" else "Check",
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (alertsError != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.amberBg,
                border = BorderStroke(1.dp, colors.amberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isAm) {
                        "የቀጥታ ማስጠንቀቂያዎች አልተጫኑም: $alertsError"
                    } else {
                        "Live alerts could not sync: $alertsError"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.amberFg,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        AnimatedVisibility(visible = outcome != SerialLookupOutcome.Idle) {
            when (val current = outcome) {
                SerialLookupOutcome.Idle -> Unit
                SerialLookupOutcome.TooShort -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.amberBg,
                        border = BorderStroke(1.dp, colors.amberBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_serial_too_short")
                    ) {
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) {
                                "ቢያንስ 4 ፊደላት ወይም ቁጥሮች ያስገቡ።"
                            } else {
                                "Enter at least 4 letters or digits to check a serial number."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.amberFg,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                is SerialLookupOutcome.Match -> {
                    val m = current.result
                    val primaryDenom = m.matchedDenominations.lastOrNull() ?: 200
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.suspectBg,
                        border = BorderStroke(1.5.dp, colors.suspectBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_serial_match_result")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = colors.suspectFg,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        // [AM-REVIEW]
                                        text = if (isAm) {
                                            "የተመዘገበ አጠራጣሪ ቁጥር (${m.highestRisk})"
                                        } else {
                                            "Flagged Serial Found (${m.highestRisk} Risk)"
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.suspectFg
                                    )
                                    Text(
                                        text = if (isAm) {
                                            "${m.normalizedSerial} በ ${m.locations.joinToString(", ")} ውስጥ ${m.matchCount} ጊዜ ተዘግቧል።"
                                        } else {
                                            "${m.normalizedSerial} matched ${m.matchCount} report(s) in ${m.locations.joinToString(", ")}."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary
                                    )
                                    if (m.matchedDenominations.isNotEmpty()) {
                                        Text(
                                            text = if (isAm) {
                                                "መጠን: ${m.matchedDenominations.joinToString(", ")} ብር"
                                            } else {
                                                "Reported value(s): ${m.matchedDenominations.joinToString(", ")} ETB"
                                            },
                                            style = MaterialTheme.typography.labelSmall.tabular(),
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = { onReportSerial(m.normalizedSerial, primaryDenom) },
                                border = BorderStroke(1.dp, colors.suspectBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("manual_serial_report_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ReportProblem,
                                    contentDescription = null,
                                    tint = colors.suspectFg,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAm) "ይህን ቁጥር ሪፖርት ያድርጉ" else "Report sighting",
                                    color = colors.suspectFg,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                is SerialLookupOutcome.Clear -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.genuineBg,
                        border = BorderStroke(1.dp, colors.genuineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_serial_clear_result")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.VerifiedUser,
                                    contentDescription = null,
                                    tint = colors.genuineFg,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        // [AM-REVIEW]
                                        text = if (isAm) "ምንም ተመሳሳይ ማስጠንቀቂያ የለም" else "No matching alerts",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.genuineFg
                                    )
                                    Text(
                                        text = if (isAm) {
                                            "${current.normalizedSerial} በአሁኑ ጊዜ በ${communityAlertsCount} ማስጠንቀቂያዎች ውስጥ አልተገኘም። አሁንም የደህንነት ምልክቶችን በእጅ ያረጋግጡ።"
                                        } else {
                                            "${current.normalizedSerial} was not found in $communityAlertsCount live report(s). Still verify security features by hand."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
