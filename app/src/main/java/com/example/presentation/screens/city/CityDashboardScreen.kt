package com.example.presentation.screens.city

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.example.data.firebase.AlertDoc
import com.example.data.firebase.AlertSeverity
import com.example.data.firebase.CloudAlertRepository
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
 * City Administration dashboard with two tabs:
 * 1) Reports: tracks reports assigned to cityOfficeId. Can only move bank_verified -> investigating/closed,
 *    or investigating -> closed (with optional cityNotes).
 * 2) Alerts: both staff & manager can create alerts (city locked to office.city).
 *    Only approved city managers can edit alerts or toggle active/inactive.
 */
@Composable
fun CityDashboardScreen(
    profile: UserProfileDoc,
    office: OfficeDoc?,
    cloudReportRepo: CloudReportRepository,
    cloudAlertRepo: CloudAlertRepository,
    onOpenApprovals: () -> Unit,
    onSignOut: () -> Unit,
    onBackToHome: () -> Unit
) {
    val isAm = LocalAppLanguage.current.isAmharic()
    val scope = rememberCoroutineScope()
    val dateFormat = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Reports, 1 = Alerts
    var feedbackOk by remember { mutableStateOf<String?>(null) }
    var feedbackError by remember { mutableStateOf<String?>(null) }

    var updatingReport by remember { mutableStateOf<ReportDoc?>(null) }
    var isSavingReport by remember { mutableStateOf(false) }

    var showCreateAlertDialog by remember { mutableStateOf(false) }
    var editingAlert by remember { mutableStateOf<AlertDoc?>(null) }
    var isSavingAlert by remember { mutableStateOf(false) }

    val reports by remember(profile.officeId) {
        cloudReportRepo.observeCityReports(profile.officeId).catch { e ->
            feedbackError = e.localizedMessage ?: "Failed to load city reports."
            emit(emptyList())
        }
    }.collectAsState(initial = emptyList())

    val alerts by remember(profile.officeId) {
        cloudAlertRepo.observeAlertsForCityOffice(profile.officeId).catch { e ->
            feedbackError = e.localizedMessage ?: "Failed to load city alerts."
            emit(emptyList())
        }
    }.collectAsState(initial = emptyList())

    val sortedReports = remember(reports) {
        reports.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: it.scannedAt?.seconds ?: 0L }
    }
    val sortedAlerts = remember(alerts) {
        alerts.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
    }
    val officeCity = office?.city.orEmpty().trim()

    Scaffold(
        topBar = {
            TopShieldBar(
                title = if (isAm) "የከተማ አስተዳደር" else "City Dashboard",
                subtitle = office?.name ?: profile.officeId,
                showBack = true,
                onBackClick = onBackToHome,
                actions = {
                    if (profile.approvedManager) {
                        IconButton(
                            onClick = onOpenApprovals,
                            modifier = Modifier.testTag("city_open_approvals_button")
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
                        modifier = Modifier.testTag("city_sign_out_button")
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
        floatingActionButton = {
            if (activeTab == 1 && officeCity.isNotBlank()) {
                ExtendedFloatingActionButton(
                    onClick = {
                        feedbackError = null
                        feedbackOk = null
                        showCreateAlertDialog = true
                    },
                    containerColor = EthioRed,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Default.AddAlert, contentDescription = null) },
                    text = { Text(if (isAm) "ማስጠንቀቂያ አውጣ" else "Publish Alert") },
                    modifier = Modifier.testTag("city_create_alert_fab")
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            TabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text(if (isAm) "ሪፖርቶች (${sortedReports.size})" else "Reports (${sortedReports.size})") },
                    modifier = Modifier.testTag("city_tab_reports")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text(if (isAm) "ማስጠንቀቂያዎች (${sortedAlerts.size})" else "Alerts (${sortedAlerts.size})") },
                    modifier = Modifier.testTag("city_tab_alerts")
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(if (activeTab == 0) "city_reports_list" else "city_alerts_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                feedbackError?.let { msg ->
                    item { CityNoticeBanner(text = msg, isError = true) }
                }
                feedbackOk?.let { msg ->
                    item { CityNoticeBanner(text = msg, isError = false) }
                }

                if (activeTab == 0) {
                    if (sortedReports.isEmpty()) {
                        item {
                            CityEmptyCard(
                                icon = Icons.Default.Inbox,
                                title = if (isAm) "ምንም ሪፖርት የለም" else "No assigned reports yet",
                                body = if (isAm)
                                    "ለዚህ ከተማ ቢሮ የተላኩ ሪፖርቶች እዚህ ይታያሉ።"
                                else
                                    "Reports assigned to this city office will appear here."
                            )
                        }
                    } else {
                        items(sortedReports, key = { it.id }) { report ->
                            CityReportCard(
                                report = report,
                                isAm = isAm,
                                dateFormat = dateFormat,
                                onUpdateClick = {
                                    feedbackError = null
                                    feedbackOk = null
                                    updatingReport = report
                                }
                            )
                        }
                    }
                } else {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SurfaceContainerLow,
                            border = BorderStroke(1.dp, OutlineVariantLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.LocationCity, contentDescription = null, tint = EthioGreen)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = (if (isAm) "ከተማ: " else "City: ") + officeCity.ifBlank { "—" },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = if (profile.approvedManager) {
                                            if (isAm) "እንደ ኃላፊ ማስጠንቀቂያ መፍጠር፣ ማስተካከልና ማብራት/ማጥፋት ይችላሉ።"
                                            else "As manager, you can create, edit, and toggle alerts."
                                        } else {
                                            if (isAm) "ማስጠንቀቂያ መፍጠር ይችላሉ። ማስተካከል ወይም ማጥፋት ለኃላፊ ብቻ ነው።"
                                            else "Staff can publish new alerts. Editing or toggling alerts is manager-only."
                                        },
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (sortedAlerts.isEmpty()) {
                        item {
                            CityEmptyCard(
                                icon = Icons.Default.NotificationsOff,
                                title = if (isAm) "ምንም የከተማ ማስጠንቀቂያ የለም" else "No alerts published yet",
                                body = if (isAm)
                                    "የተረጋገጠ የሀሰተኛ ብር ስርጭት ካለ ከታች ባለው ቁልፍ ማስጠንቀቂያ ያውጡ።"
                                else
                                    "Use Publish Alert to broadcast verified warnings to the public Alerts & Map tabs."
                            )
                        }
                    } else {
                        items(sortedAlerts, key = { it.id }) { alert ->
                            CityAlertCard(
                                alert = alert,
                                isAm = isAm,
                                canManage = profile.approvedManager,
                                dateFormat = dateFormat,
                                onEditClick = { editingAlert = alert },
                                onToggleActive = { active ->
                                    scope.launch {
                                        feedbackError = null
                                        feedbackOk = null
                                        val res = cloudAlertRepo.setAlertActive(alert.id, active)
                                        if (res.isSuccess) {
                                            feedbackOk = if (active) {
                                                if (isAm) "ማስጠንቀቂያው ነቅቷል።" else "Alert activated."
                                            } else {
                                                if (isAm) "ማስጠንቀቂያው ተደብቋል።" else "Alert deactivated."
                                            }
                                        } else {
                                            feedbackError = res.exceptionOrNull()?.localizedMessage
                                                ?: "Failed to toggle alert status."
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    updatingReport?.let { target ->
        CityReportUpdateDialog(
            report = target,
            isAm = isAm,
            isSaving = isSavingReport,
            onDismiss = { if (!isSavingReport) updatingReport = null },
            onConfirm = { nextStatus, notes ->
                scope.launch {
                    isSavingReport = true
                    feedbackError = null
                    feedbackOk = null
                    val res = cloudReportRepo.cityUpdateReport(
                        reportId = target.id,
                        nextStatus = nextStatus,
                        cityNotes = notes,
                        actorUid = profile.uid
                    )
                    isSavingReport = false
                    if (res.isSuccess) {
                        feedbackOk = if (isAm) {
                            "ሁኔታው ወደ ${nextStatus.wireValue} ተቀይሯል።"
                        } else {
                            "Report moved to ${nextStatus.wireValue}."
                        }
                        updatingReport = null
                    } else {
                        feedbackError = res.exceptionOrNull()?.localizedMessage
                            ?: "Could not update city report status."
                    }
                }
            }
        )
    }

    if (showCreateAlertDialog || editingAlert != null) {
        val current = editingAlert
        CityAlertEditorDialog(
            lockedCity = officeCity.ifBlank { current?.city.orEmpty() },
            existing = current,
            isAm = isAm,
            isSaving = isSavingAlert,
            onDismiss = {
                if (!isSavingAlert) {
                    showCreateAlertDialog = false
                    editingAlert = null
                }
            },
            onSave = { title, titleAm, message, messageAm, severity, denom, serial, active ->
                scope.launch {
                    isSavingAlert = true
                    feedbackError = null
                    feedbackOk = null
                    val result: Result<Unit> = if (current == null) {
                        cloudAlertRepo.publishAlert(
                            title = title,
                            titleAm = titleAm,
                            message = message,
                            messageAm = messageAm,
                            cityOfficeId = profile.officeId,
                            city = officeCity,
                            severity = severity,
                            denomination = denom,
                            relatedSerial = serial,
                            createdByUid = profile.uid
                        ).map { Unit }
                    } else {
                        cloudAlertRepo.updateAlert(
                            alertId = current.id,
                            title = title,
                            titleAm = titleAm,
                            message = message,
                            messageAm = messageAm,
                            severity = severity,
                            denomination = denom,
                            relatedSerial = serial,
                            active = active
                        )
                    }
                    isSavingAlert = false
                    if (result.isSuccess) {
                        feedbackOk = if (current == null) {
                            if (isAm) "ማስጠንቀቂያው ታትሟል።" else "Alert published."
                        } else {
                            if (isAm) "ማስጠንቀቂያው ተዘምኗል።" else "Alert updated."
                        }
                        showCreateAlertDialog = false
                        editingAlert = null
                    } else {
                        feedbackError = result.exceptionOrNull()?.localizedMessage
                            ?: "Failed to save alert."
                    }
                }
            }
        )
    }
}

@Composable
private fun CityReportCard(
    report: ReportDoc,
    isAm: Boolean,
    dateFormat: SimpleDateFormat,
    onUpdateClick: () -> Unit
) {
    val status = report.parsedStatus
    val canAdvance = status == ReportStatus.BANK_VERIFIED || status == ReportStatus.INVESTIGATING
    val (badgeBg, badgeColor, label) = when (status) {
        ReportStatus.SUBMITTED -> Triple(SurfaceContainerLow, MaterialTheme.colorScheme.onSurfaceVariant, if (isAm) "የባንክ ግምገማ ይጠብቃል" else "Awaiting bank")
        ReportStatus.BANK_VERIFIED -> Triple(BadgeCounterfeitBg, BadgeCounterfeitText, if (isAm) "በባንክ የተረጋገጠ" else "bank_verified")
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
            .testTag("city_report_card_${report.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                    Text(
                        text = label,
                        color = badgeColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (ts.time > 0) {
                    Text(text = dateFormat.format(ts), fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                }
            }

            Text(
                text = "${report.denomination} ETB • ${report.serialNumber.ifBlank { "No serial" }}",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )

            if (report.locationText.isNotBlank()) {
                Text(
                    text = report.locationText,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!report.bankNotes.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SurfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = if (isAm) "የባንክ ማስታወሻ" else "Bank notes (${report.bankDecision ?: ""})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(text = report.bankNotes, fontSize = 12.sp)
                    }
                }
            }

            if (!report.cityNotes.isNullOrBlank()) {
                Text(
                    text = (if (isAm) "የከተማ ማስታወሻ: " else "City notes: ") + report.cityNotes,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (canAdvance) {
                Button(
                    onClick = onUpdateClick,
                    colors = ButtonDefaults.buttonColors(containerColor = EthioGreen),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("city_update_report_${report.id}")
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAm) "የምርመራ ሁኔታ አዘምን" else "Update Case Status",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun CityAlertCard(
    alert: AlertDoc,
    isAm: Boolean,
    canManage: Boolean,
    dateFormat: SimpleDateFormat,
    onEditClick: () -> Unit,
    onToggleActive: (Boolean) -> Unit
) {
    val severity = alert.parsedSeverity
    val sevColor = when (severity) {
        AlertSeverity.CRITICAL -> EthioRed
        AlertSeverity.HIGH -> EthioRedContainer
        AlertSeverity.MEDIUM -> EthioGold
        AlertSeverity.LOW -> EthioGreen
    }
    val ts = alert.updatedAt?.toDate() ?: alert.createdAt?.toDate() ?: Date(0)
    val displayTitle = if (isAm && alert.titleAm.isNotBlank()) alert.titleAm else alert.title
    val displayMsg = if (isAm && alert.messageAm.isNotBlank()) alert.messageAm else alert.message

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceContainerLowest,
        border = BorderStroke(1.dp, if (alert.active) sevColor else OutlineVariantLight),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("city_alert_card_${alert.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(8.dp), color = sevColor.copy(alpha = 0.14f)) {
                        Text(
                            text = severity.wireValue.uppercase(Locale.US),
                            color = sevColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (alert.active) BadgeAuthenticBg else SurfaceContainerLow
                    ) {
                        Text(
                            text = if (alert.active) {
                                if (isAm) "ንቁ" else "Active"
                            } else {
                                if (isAm) "ተደብቋል" else "Inactive"
                            },
                            color = if (alert.active) BadgeAuthenticText else MaterialTheme.colorScheme.outline,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (ts.time > 0) {
                    Text(dateFormat.format(ts), fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                }
            }

            Text(text = displayTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(text = displayMsg, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (alert.denomination != null || alert.relatedSerial.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    alert.denomination?.let { d ->
                        Surface(color = SurfaceContainerLow, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "$d ETB",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (alert.relatedSerial.isNotBlank()) {
                        Surface(color = SurfaceContainerLow, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "SN: ${alert.relatedSerial}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (canManage) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isAm) "ለህዝብ ይታይ" else "Active publicly",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = alert.active,
                            onCheckedChange = onToggleActive,
                            modifier = Modifier.testTag("city_alert_toggle_${alert.id}")
                        )
                    }
                    TextButton(
                        onClick = onEditClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("city_alert_edit_${alert.id}")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isAm) "አስተካክል" else "Edit")
                    }
                }
            }
        }
    }
}

@Composable
private fun CityReportUpdateDialog(
    report: ReportDoc,
    isAm: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (ReportStatus, String?) -> Unit
) {
    val allowedTargets = if (report.parsedStatus == ReportStatus.BANK_VERIFIED) {
        listOf(ReportStatus.INVESTIGATING, ReportStatus.CLOSED)
    } else {
        listOf(ReportStatus.CLOSED)
    }
    var selectedStatus by remember(report.id) { mutableStateOf(allowedTargets.first()) }
    var cityNotes by remember(report.id) { mutableStateOf(report.cityNotes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAm) "የከተማ ሁኔታ አዘምን" else "Update Case Status", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${report.denomination} ETB • ${report.serialNumber.ifBlank { "No serial" }}",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    allowedTargets.forEach { target ->
                        FilterChip(
                            selected = selectedStatus == target,
                            onClick = { selectedStatus = target },
                            label = { Text(target.wireValue) },
                            modifier = Modifier.testTag("city_status_option_${target.wireValue}")
                        )
                    }
                }
                OutlinedTextField(
                    value = cityNotes,
                    onValueChange = { if (it.length <= 1000) cityNotes = it },
                    label = { Text(if (isAm) "የምርመራ ማስታወሻ (አማራጭ)" else "City notes (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("city_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedStatus, cityNotes.ifBlank { null }) },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = EthioGreen),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("city_status_confirm_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Text(if (isAm) "አስቀምጥ" else "Save")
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
private fun CityAlertEditorDialog(
    lockedCity: String,
    existing: AlertDoc?,
    isAm: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        titleAm: String?,
        message: String,
        messageAm: String?,
        severity: AlertSeverity,
        denomination: Int?,
        relatedSerial: String?,
        active: Boolean
    ) -> Unit
) {
    var title by remember(existing?.id) { mutableStateOf(existing?.title.orEmpty()) }
    var titleAm by remember(existing?.id) { mutableStateOf(existing?.titleAm.orEmpty()) }
    var message by remember(existing?.id) { mutableStateOf(existing?.message.orEmpty()) }
    var messageAm by remember(existing?.id) { mutableStateOf(existing?.messageAm.orEmpty()) }
    var severity by remember(existing?.id) { mutableStateOf(existing?.parsedSeverity ?: AlertSeverity.HIGH) }
    var denomination by remember(existing?.id) { mutableStateOf(existing?.denomination?.toInt()) }
    var relatedSerial by remember(existing?.id) { mutableStateOf(existing?.relatedSerial.orEmpty()) }
    var active by remember(existing?.id) { mutableStateOf(existing?.active ?: true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existing == null) {
                    if (isAm) "አዲስ የከተማ ማስጠንቀቂያ" else "Publish City Alert"
                } else {
                    if (isAm) "ማስጠንቀቂያ አስተካክል" else "Edit Alert"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = lockedCity,
                    onValueChange = {},
                    enabled = false,
                    label = { Text(if (isAm) "ከተማ (የቢሮዎ)" else "City (locked to office)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 160) title = it },
                    label = { Text(if (isAm) "ርዕስ (English) *" else "Title *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alert_title_input")
                )
                OutlinedTextField(
                    value = titleAm,
                    onValueChange = { if (it.length <= 160) titleAm = it },
                    label = { Text(if (isAm) "ርዕስ (አማርኛ - አማራጭ)" else "Amharic title (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { if (it.length <= 1000) message = it },
                    label = { Text(if (isAm) "መልዕክት (English) *" else "Message *") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alert_message_input")
                )
                OutlinedTextField(
                    value = messageAm,
                    onValueChange = { if (it.length <= 1000) messageAm = it },
                    label = { Text(if (isAm) "መልዕክት (አማርኛ - አማራጭ)" else "Amharic message (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = if (isAm) "የአደጋ ደረጃ" else "Severity",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AlertSeverity.entries.forEach { sev ->
                        FilterChip(
                            selected = severity == sev,
                            onClick = { severity = sev },
                            label = { Text(sev.wireValue.uppercase(Locale.US), fontSize = 11.sp) },
                            modifier = Modifier.testTag("alert_severity_${sev.wireValue}")
                        )
                    }
                }

                Text(
                    text = if (isAm) "የብር መጠን (አማራጭ)" else "Denomination (optional)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf<Int?>(null, 200, 100, 50, 10).forEach { denom ->
                        FilterChip(
                            selected = denomination == denom,
                            onClick = { denomination = denom },
                            label = { Text(denom?.let { "$it ETB" } ?: if (isAm) "ምንም" else "Any", fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = relatedSerial,
                    onValueChange = { if (it.length <= 40) relatedSerial = it.uppercase(Locale.US) },
                    label = { Text(if (isAm) "ተከታታይ ቁጥር (አማራጭ)" else "Related serial (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (existing != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (isAm) "ለህዝብ ይታይ" else "Active publicly", fontSize = 13.sp)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }

                validationError?.let {
                    Text(text = it, color = EthioRed, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        lockedCity.isBlank() -> validationError = "Office city is missing."
                        title.trim().isEmpty() -> validationError = "Title is required."
                        message.trim().isEmpty() -> validationError = "Message is required."
                        else -> {
                            validationError = null
                            onSave(
                                title.trim(),
                                titleAm.trim().ifBlank { null },
                                message.trim(),
                                messageAm.trim().ifBlank { null },
                                severity,
                                denomination,
                                relatedSerial.trim().ifBlank { null },
                                active
                            )
                        }
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = EthioRed),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("alert_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Text(if (existing == null) (if (isAm) "አትም" else "Publish") else (if (isAm) "አስቀምጥ" else "Save"))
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
private fun CityEmptyCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String
) {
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
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(36.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(body, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CityNoticeBanner(text: String, isError: Boolean) {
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
