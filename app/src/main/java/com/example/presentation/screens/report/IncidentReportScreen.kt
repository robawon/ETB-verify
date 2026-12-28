package com.example.presentation.screens.report

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.IncidentReportEntity
import com.example.domain.model.ClassificationResult
import com.example.domain.report.ReportData
import com.example.domain.report.buildReportPdf
import com.example.domain.report.shareReportPdf
import com.example.presentation.components.GlowingAppBackground
import com.example.presentation.components.LocationPermissionStatus
import com.example.presentation.components.PermissionNotice
import com.example.presentation.components.TopShieldBar
import com.example.presentation.components.getCurrentLatLng
import com.example.presentation.components.hasLocationPermission
import com.example.presentation.components.openAppSettings
import com.example.presentation.components.rememberLocationPermissionRequester
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Composable screen for submitting a report about a suspected fake banknote.
 */
@Composable
fun IncidentReportScreen(
    initialSerial: String = "",
    initialDenom: Int = 200,
    scanResult: ClassificationResult? = null,
    onSubmitReport: suspend (IncidentReportEntity) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors

    var denomination by remember { mutableIntStateOf(initialDenom) }
    var serialNumber by remember { mutableStateOf("") }
    var subCity by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var isAnonymous by remember { mutableStateOf(true) }
    var isSubmitting by remember { mutableStateOf(false) }
    var isSuccess by remember { mutableStateOf(false) }
    var isBuildingPdf by remember { mutableStateOf(false) }

    var gpsLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var locationProblem by remember { mutableStateOf<String?>(null) }
    var locationPermanentlyDenied by remember { mutableStateOf(false) }
    var isLocating by remember { mutableStateOf(false) }

    fun locateMe() {
        coroutineScope.launch {
            isLocating = true
            val result = withTimeoutOrNull(10_000) { getCurrentLatLng(context) }
            isLocating = false
            if (result != null) {
                gpsLocation = result
                locationProblem = null
                locationPermanentlyDenied = false
            } else {
                locationProblem = if (isAm) {
                    // [AM-REVIEW]
                    "አካባቢዎን ማግኘት አልተቻለም። GPS መብራቱን ያረጋግጡ። ያለ እሱም ሪፖርት መላክ ይችላሉ።"
                } else {
                    "Couldn't get your location. Make sure GPS is turned on. You can still send without it."
                }
            }
        }
    }

    val deniedMessage = if (isAm) {
        // [AM-REVIEW]
        "አካባቢ ፈቃድ አልተሰጠም። ሪፖርቱ ያለ ቦታ መለያ ይላካል።"
    } else {
        "Location access was denied, so this report will not include GPS coordinates. You can still send it."
    }

    val requestLocation = rememberLocationPermissionRequester { status ->
        when (status) {
            LocationPermissionStatus.GRANTED -> locateMe()
            LocationPermissionStatus.DENIED -> {
                locationPermanentlyDenied = false
                locationProblem = deniedMessage
            }
            LocationPermissionStatus.PERMANENTLY_DENIED -> {
                locationPermanentlyDenied = true
                locationProblem = deniedMessage
            }
        }
    }

    LaunchedEffect(Unit) {
        if (hasLocationPermission(context)) locateMe() else requestLocation()
    }

    GlowingAppBackground {
        Scaffold(
            topBar = {
                TopShieldBar(
                    title = if (isAm) "ሀሰተኛ ሪፖርት" else "Report a Fake",
                    // [AM-REVIEW]
                    subtitle = if (isAm) "ቦታውንና ዝርዝሩን ያጋሩ" else "Share location and details",
                    showBack = true,
                    onBackClick = onBackClick
                )
            },
            containerColor = Color.Transparent,
        bottomBar = {
            if (!isSuccess) {
                Surface(
                    color = colors.card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = colors.border, thickness = 1.dp)
                        Box(modifier = Modifier.padding(16.dp)) {
                            Button(
                                onClick = {
                                    isSubmitting = true
                                    coroutineScope.launch {
                                        val incident = IncidentReportEntity(
                                            denomination = denomination,
                                            serialNumber = serialNumber.ifBlank { "UNKNOWN" },
                                            riskLevel = "CRITICAL",
                                            subCity = subCity,
                                            latitude = gpsLocation?.first ?: 9.0345,
                                            longitude = gpsLocation?.second ?: 38.7360,
                                            notes = notes,
                                            isAnonymous = isAnonymous
                                        )
                                        onSubmitReport(incident)
                                        isSubmitting = false
                                        isSuccess = true
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BrandLime,
                                    contentColor = BrandInk
                                ),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .testTag("submit_report_button")
                            ) {
                                if (isSubmitting) {
                                    CircularProgressIndicator(
                                        color = BrandInk,
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        // [AM-REVIEW]
                                        text = if (isAm) "ሪፖርቱን ላክ" else "Send Report",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        if (isSuccess) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.card,
                    border = BorderStroke(1.5.dp, colors.genuineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(colors.genuineBg)
                                .border(1.dp, colors.genuineBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = colors.genuineFg,
                                modifier = Modifier.size(36.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "ሪፖርቱ ተቀምጧል" else "Report Saved",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Ref: #ETB-${System.currentTimeMillis() % 10000}",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            // [AM-REVIEW]
                            text = if (isAm)
                                "ማህበረሰቡን ስለጠበቁ እናመሰግናለን። ሪፖርትዎን በPDF ለፖሊስ ወይም ለባንክ ማጋራት ይችላሉ።"
                            else
                                "Thank you for helping protect your community. You can share this report as a PDF with local police or your bank.",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        Button(
                            onClick = onBackClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandLime,
                                contentColor = BrandInk
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            // [AM-REVIEW]
                            Text(if (isAm) "ወደ መነሻ ተመለስ" else "Back to Home", fontWeight = FontWeight.Bold)
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = {
                                if (isBuildingPdf) return@OutlinedButton
                                isBuildingPdf = true
                                coroutineScope.launch(Dispatchers.IO) {
                                    try {
                                        val reportData = ReportData(
                                            denomination = denomination,
                                            serialNumber = serialNumber,
                                            locationText = subCity,
                                            notes = notes,
                                            isAnonymous = isAnonymous,
                                            aiVerdictCounterfeit = scanResult?.let { !it.isGenuine },
                                            aiConfidence = scanResult?.confidence,
                                            timestamp = System.currentTimeMillis(),
                                            isAmharic = isAm,
                                            imagePath = scanResult?.imagePath ?: ""
                                        )
                                        val pdfFile = buildReportPdf(context, reportData)
                                        withContext(Dispatchers.Main) {
                                            isBuildingPdf = false
                                            shareReportPdf(context, pdfFile)
                                        }
                                    } catch (_: Exception) {
                                        withContext(Dispatchers.Main) {
                                            isBuildingPdf = false
                                            Toast.makeText(context, "Could not create the PDF", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            },
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            if (isBuildingPdf) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.textPrimary
                                )
                            } else {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAm) "በPDF አጋራ" else "Share as PDF",
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.card,
                unfocusedContainerColor = colors.card,
                focusedBorderColor = colors.textPrimary,
                unfocusedBorderColor = colors.border,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .testTag("report_form_content"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "የተጠረጠረ ብር ዝርዝር" else "Suspect Note Details",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "ማህበረሰቡን ለመጠበቅ የሚያውቁትን መረጃ ያጋሩ።" else "Share what you know to help warn people nearby.",
                            fontSize = 13.sp,
                            color = colors.textSecondary
                        )
                    }
                }

                // Denomination Selector
                item {
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "የብር መጠን" else "Note Value",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(200, 100).forEach { denom ->
                            val isSelected = denomination == denom
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) BrandLime else colors.card,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) BrandLime else colors.border
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { denomination = denom }
                                    .testTag("report_denom_$denom")
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isAm) "$denom ብር" else "$denom ETB",
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) BrandInk else colors.textPrimary,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // Serial Number Field
                item {
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "ተከታታይ ቁጥር (አማራጭ)" else "Serial Number (optional)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = serialNumber,
                        onValueChange = { serialNumber = it.uppercase() },
                        placeholder = { Text("e.g. AB 1234567", color = colors.textSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("report_serial_input")
                    )
                }

                // Location / Sub-city
                item {
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "ቦታ / ክፍለ ከተማ" else "Place / Area",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = subCity,
                        onValueChange = { subCity = it },
                        placeholder = { Text("e.g. Merkato, Adama, Bole", color = colors.textSecondary) },
                        leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = colors.genuineFg) },
                        trailingIcon = {
                            Surface(
                                color = if (gpsLocation != null) colors.genuineBg else colors.suspectBg,
                                border = BorderStroke(1.dp, if (gpsLocation != null) colors.genuineBorder else colors.suspectBorder),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.padding(end = 8.dp)
                            ) {
                                Text(
                                    text = if (gpsLocation != null) "GPS" else "No GPS",
                                    color = if (gpsLocation != null) colors.genuineFg else colors.suspectFg,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("report_subcity_input")
                    )
                    if (isLocating) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "አካባቢዎን በመፈለግ ላይ…" else "Finding your location…",
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    }
                    gpsLocation?.let { (lat, lng) ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = (if (isAm) "መጋጠሚያ: " else "GPS: ") + "%.5f, %.5f".format(lat, lng),
                            color = colors.genuineFg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    locationProblem?.let { problem ->
                        Spacer(modifier = Modifier.height(10.dp))
                        PermissionNotice(
                            // [AM-REVIEW]
                            title = if (isAm) "አካባቢ ያስፈልጋል" else "Location access needed",
                            message = problem,
                            buttonText = if (locationPermanentlyDenied) {
                                if (isAm) "ቅንብሮችን ክፈት" else "Open Settings"
                            } else {
                                if (isAm) "ድጋሚ ሞክር" else "Try again"
                            },
                            onButtonClick = {
                                when {
                                    locationPermanentlyDenied -> openAppSettings(context)
                                    hasLocationPermission(context) -> locateMe()
                                    else -> requestLocation()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Notes / Description
                item {
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "ማስታወሻ" else "Notes",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        placeholder = {
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm) "ምን አስተዋሉ? (ወረቀቱ፣ ቀለሙ...)" else "What looked wrong? (paper feel, colors, thread...)",
                                color = colors.textSecondary
                            )
                        },
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().height(120.dp).testTag("report_notes_input"),
                        shape = RoundedCornerShape(16.dp)
                    )
                }

                // Anonymous Toggle
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAnonymous) {
                                        if (isAm) "ስም አይታይም" else "Send anonymously"
                                    } else {
                                        if (isAm) "ስም ይታያል" else "Include my contact"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = colors.textPrimary
                                )
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAnonymous) {
                                        if (isAm) "ማንነትዎ አይጋራም።" else "Your name is not shared."
                                    } else {
                                        if (isAm) "ሪፖርቱ መረጃዎን ይይዛል።" else "Your details may be attached to the PDF."
                                    },
                                    fontSize = 12.sp,
                                    color = colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = isAnonymous,
                                onCheckedChange = { isAnonymous = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = BrandInk,
                                    checkedTrackColor = BrandLime,
                                    uncheckedThumbColor = colors.textSecondary,
                                    uncheckedTrackColor = colors.cardSubtle
                                )
                            )
                        }
                    }
                }
            }
        }
    }
    }
}
