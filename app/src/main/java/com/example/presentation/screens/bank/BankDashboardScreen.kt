package com.example.presentation.screens.bank

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.firebase.BankDecision
import com.example.data.firebase.CloudReportRepository
import com.example.data.firebase.OfficeDoc
import com.example.data.firebase.ReportDoc
import com.example.data.firebase.ReportStatus
import com.example.data.firebase.UserProfileDoc
import com.example.presentation.components.TopShieldBar
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Bank staff/manager review dashboard:
 * - Observes reports assigned to the caller's bankOfficeId.
 * - Moves "submitted" reports to "bank_verified" (counterfeit) or "closed" (genuine).
 */
@Composable
fun BankDashboardScreen(
    profile: UserProfileDoc,
    office: OfficeDoc?,
    cloudReportRepo: CloudReportRepository,
    onOpenApprovals: () -> Unit,
    onSignOut: () -> Unit,
    onBackToHome: () -> Unit
) {
    val isAm = LocalAppLanguage.current.isAmharic()
    val scope = rememberCoroutineScope()
    val dateFormat = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }

    var selectedStatusFilter by remember { mutableStateOf<ReportStatus?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var reviewingReport by remember { mutableStateOf<ReportDoc?>(null) }
    var isSavingDecision by remember { mutableStateOf(false) }

    val reports by remember(profile.officeId) {
        cloudReportRepo.observeBankReports(profile.officeId).catch { e ->
            loadError = e.localizedMessage ?: "Failed to load bank reports."
            emit(emptyList())
        }
    }.collectAsState(initial = emptyList())

    val filteredReports = remember(reports, selectedStatusFilter) {
        reports
            .filter { selectedStatusFilter == null || it.parsedStatus == selectedStatusFilter }
            .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: it.scannedAt?.seconds ?: 0L }
    }

    val pendingCount = remember(reports) { reports.count { it.parsedStatus == ReportStatus.SUBMITTED } }

    Scaffold(
        topBar = {
            TopShieldBar(
                title = if (isAm) "የባንክ ግምገማ" else "Bank Dashboard",
                subtitle = office?.name ?: profile.officeId,
                showBack = true,
                onBackClick = onBackToHome,
                actions = {
                    if (profile.approvedManager) {
                        IconButton(
                            onClick = onOpenApprovals,
                            modifier = Modifier.testTag("bank_open_approvals_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.GroupAdd,
                                contentDescription = if (isAm) "የሰራተኞች ማጽደቂያ" else "Staff Approvals",
                                tint = EthioGreen
                            )
                        }
                    }
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("bank_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = if (isAm) "ውጣ" else "Sign out",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .testTag("bank_dashboard_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF005018),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = office?.name ?: if (isAm) "የባንክ ቅርንጫፍ" else "Bank Branch",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = buildString {
                                    append(profile.displayName.ifBlank { profile.email })
                                    append(" • ")
                                    append(if (profile.approvedManager) "Manager" else "Staff")
                                },
                                color = Color(0xFFE0F2E9),
                                fontSize = 12.sp
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0x33FFFFFF)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "$pendingCount",
                                    color = EthioGoldContainer,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp
                                )
                                Text(
                                    text = if (isAm) "በመጠባበቅ" else "To review",
                                    color = Color.White,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val chips = listOf(
                        null to (if (isAm) "ሁሉም" else "All"),
                        ReportStatus.SUBMITTED to (if (isAm) "አዲስ" else "submitted"),
                        ReportStatus.BANK_VERIFIED to (if (isAm) "የተረጋገጠ" else "bank_verified"),
                        ReportStatus.CLOSED to (if (isAm) "የተዘጋ" else "closed")
                    )
                    chips.forEach { (status, label) ->
                        FilterChip(
                            selected = selectedStatusFilter == status,
                            onClick = { selectedStatusFilter = status },
                            label = { Text(label, fontSize = 12.sp) },
                            modifier = Modifier.testTag("bank_filter_${status?.wireValue ?: "all"}")
                        )
                    }
                }
            }

            loadError?.let { msg ->
                item {
                    BankNoticeBanner(text = msg, isError = true)
                }
            }
            actionError?.let { msg ->
                item {
                    BankNoticeBanner(text = msg, isError = true)
                }
            }
            actionFeedback?.let { msg ->
                item {
                    BankNoticeBanner(text = msg, isError = false)
                }
            }

            if (filteredReports.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceContainerLow,
                        border = BorderStroke(1.dp, OutlineVariantLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Inbox,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isAm) "ለዚህ ማጣሪያ ምንም ሪፖርት የለም" else "No reports match this filter",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = if (isAm)
                                    "ዜጎች ለዚህ የባንክ ቅርንጫፍ ሪፖርት ሲልኩ እዚህ ይታያሉ።"
                                else
                                    "Citizen reports routed to this bank office will appear here.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredReports, key = { it.id }) { report ->
                    BankReportCard(
                        report = report,
                        isAm = isAm,
                        dateFormat = dateFormat,
                        onReviewClick = {
                            actionError = null
                            actionFeedback = null
                            reviewingReport = report
                        }
                    )
                }
            }
        }
    }

    reviewingReport?.let { target ->
        BankDecisionDialog(
            report = target,
            isAm = isAm,
            isSaving = isSavingDecision,
            onDismiss = { if (!isSavingDecision) reviewingReport = null },
            onConfirm = { decision, notes ->
                scope.launch {
                    isSavingDecision = true
                    actionError = null
                    actionFeedback = null
                    val res = cloudReportRepo.bankVerifyReport(
                        reportId = target.id,
                        decision = decision,
                        bankNotes = notes,
                        actorUid = profile.uid
                    )
                    isSavingDecision = false
                    if (res.isSuccess) {
                        actionFeedback = if (decision == BankDecision.COUNTERFEIT) {
                            if (isAm) "ሪፖርቱ እንደ ሀሰተኛ ተረጋግጧል (bank_verified)።"
                            else "Marked as counterfeit (bank_verified) for city review."
                        } else {
                            if (isAm) "ሪፖርቱ እንደ ትክክለኛ ተዘግቷል (closed)።"
                            else "Marked as genuine and closed."
                        }
                        reviewingReport = null
                    } else {
                        actionError = res.exceptionOrNull()?.localizedMessage
                            ?: "Could not update report status."
                    }
                }
            }
        )
    }
}

@Composable
private fun BankReportCard(
    report: ReportDoc,
    isAm: Boolean,
    dateFormat: SimpleDateFormat,
    onReviewClick: () -> Unit
) {
    val status = report.parsedStatus
    val (badgeBg, badgeColor, statusLabel) = when (status) {
        ReportStatus.SUBMITTED -> Triple(BadgeSuspiciousBg, BadgeSuspiciousText, if (isAm) "ግምገማ ይጠብቃል" else "submitted")
        ReportStatus.BANK_VERIFIED -> Triple(BadgeCounterfeitBg, BadgeCounterfeitText, if (isAm) "ሀሰተኛ ተረጋግጧል" else "bank_verified")
        ReportStatus.INVESTIGATING -> Triple(SurfaceContainer, Color(0xFF0D47A1), if (isAm) "በምርመራ ላይ" else "investigating")
        ReportStatus.CLOSED -> Triple(BadgeAuthenticBg, BadgeAuthenticText, if (isAm) "ተዘግቷል" else "closed")
    }
    val ts = report.scannedAt?.toDate() ?: report.createdAt?.toDate() ?: Date(0)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceContainerHighest),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bank_report_card_${report.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                    Text(
                        text = statusLabel,
                        color = badgeColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (ts.time > 0) {
                    Text(
                        text = dateFormat.format(ts),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${report.denomination} ETB • ${report.serialNumber.ifBlank { "No serial" }}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = "${(report.confidence * 100).toInt()}%",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (report.locationText.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = EthioGreen,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = report.locationText,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (report.notes.isNotBlank()) {
                Text(
                    text = report.notes,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (!report.bankDecision.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SurfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = (if (isAm) "የባንክ ውሳኔ: " else "Bank decision: ") + report.bankDecision,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (!report.bankNotes.isNullOrBlank()) {
                            Text(
                                text = report.bankNotes,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (status == ReportStatus.SUBMITTED) {
                Button(
                    onClick = onReviewClick,
                    colors = ButtonDefaults.buttonColors(containerColor = EthioGreen),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("bank_review_button_${report.id}")
                ) {
                    Icon(Icons.Default.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAm) "ሪፖርቱን ገምግም" else "Review Note Report",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun BankDecisionDialog(
    report: ReportDoc,
    isAm: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (BankDecision, String?) -> Unit
) {
    var selectedDecision by remember { mutableStateOf(BankDecision.COUNTERFEIT) }
    var bankNotes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isAm) "የባንክ ግምገማ ውሳኔ" else "Bank Verification Decision",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${report.denomination} ETB • ${report.serialNumber.ifBlank { "No serial" }}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedDecision == BankDecision.COUNTERFEIT,
                        onClick = { selectedDecision = BankDecision.COUNTERFEIT },
                        label = { Text(if (isAm) "ሀሰተኛ" else "Counterfeit") },
                        leadingIcon = {
                            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bank_decision_counterfeit")
                    )
                    FilterChip(
                        selected = selectedDecision == BankDecision.GENUINE,
                        onClick = { selectedDecision = BankDecision.GENUINE },
                        label = { Text(if (isAm) "ትክክለኛ" else "Genuine") },
                        leadingIcon = {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bank_decision_genuine")
                    )
                }
                Text(
                    text = if (selectedDecision == BankDecision.COUNTERFEIT) {
                        if (isAm) "ሁኔታው ወደ bank_verified ይቀየራል እና ለከተማ አስተዳደር ይታያል።"
                        else "Status becomes bank_verified and advances to the assigned city office."
                    } else {
                        if (isAm) "ሁኔታው ወደ closed ይቀየራል እና ሪፖርቱ ይዘጋል።"
                        else "Status becomes closed (genuine note)."
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = bankNotes,
                    onValueChange = { if (it.length <= 1000) bankNotes = it },
                    label = { Text(if (isAm) "የባንክ ማስታወሻ (አማራጭ)" else "Bank notes (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bank_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedDecision, bankNotes.ifBlank { null }) },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selectedDecision == BankDecision.COUNTERFEIT) EthioRed else EthioGreen
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("bank_decision_confirm_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(if (isAm) "አስቀምጥ" else "Confirm")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (isAm) "ሰርዝ" else "Cancel")
            }
        }
    )
}

@Composable
private fun BankNoticeBanner(text: String, isError: Boolean) {
    val bg = if (isError) BadgeCounterfeitBg else BadgeAuthenticBg
    val fg = if (isError) BadgeCounterfeitText else BadgeAuthenticText
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, if (isError) EthioRed else EthioGreen),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(fg)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}
