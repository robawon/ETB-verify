package com.example.presentation.screens.result

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.CloudVisionPreferences
import com.example.domain.classifier.CloudVisionScreener
import com.example.domain.classifier.ImagePreprocessor
import com.example.domain.model.ClassificationResult
import com.example.domain.model.formatModelLabel
import com.example.domain.report.ReportData
import com.example.domain.report.buildReportPdf
import com.example.domain.report.shareReportPdf
import com.example.presentation.components.GlowingAppBackground
import com.example.presentation.components.TopShieldBar
import com.example.presentation.localization.Loc
import com.example.presentation.localization.LocalAppLanguage
import com.example.presentation.voice.VerdictSpeaker
import com.example.presentation.voice.buildSpokenVerdict
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Calm, one-second-readable Result screen:
 * - ONE large color-coded card: Genuine (green + check), Suspect (red + warning), Scan Again (amber + retry)
 * - One-sentence plain-language reason + denomination + "See Details" link for technical checks
 * - Two obvious buttons ONLY: primary "Scan Another" (lime) and secondary "Report This Note"
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InspectionResultScreen(
    result: ClassificationResult,
    onScanNext: () -> Unit,
    onBroadcastHeatmap: () -> Unit,
    onReportThisNote: () -> Unit = onBroadcastHeatmap,
    onCheckSerial: (String) -> Unit = {},
    onOpenPolicyCenter: () -> Unit = {},
    onResultUpdated: (ClassificationResult) -> Unit = {},
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors

    val isScanAgain = result.isUncertain
    val isGenuine = !isScanAgain && result.isGenuine

    var showDetailsSheet by remember { mutableStateOf(false) }
    var isBuildingPdf by remember { mutableStateOf(false) }
    var isReverifyingCloud by remember { mutableStateOf(false) }
    var showCloudConsentDialog by remember { mutableStateOf(false) }
    val cloudPrefs = remember { CloudVisionPreferences(context) }
    val cloudScreener = remember { CloudVisionScreener() }
    val coroutineScope = rememberCoroutineScope()

    fun runCloudReverify() {
        if (isReverifyingCloud || result.imagePath.isBlank()) return
        isReverifyingCloud = true
        coroutineScope.launch(Dispatchers.IO) {
            val bitmap = ImagePreprocessor.decodeFileBitmap(result.imagePath)
            if (bitmap == null) {
                withContext(Dispatchers.Main) {
                    isReverifyingCloud = false
                    Toast.makeText(
                        context,
                        if (isAm) "የተቀመጠው ፎቶ ሊከፈት አልቻለም።" else "Could not open the captured note photo.",
                        Toast.LENGTH_LONG
                    ).show()
                }
                return@launch
            }
            val cloudResult = cloudScreener.screenBanknote(
                bitmap = bitmap,
                targetDenomination = result.denomination
            )
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
            val updated = cloudResult.copy(
                serialNumber = result.serialNumber,
                locationName = result.locationName,
                imagePath = result.imagePath,
                allProbabilities = result.allProbabilities
            )
            withContext(Dispatchers.Main) {
                isReverifyingCloud = false
                if (!result.isUncertain && cloudResult.isUncertain && cloudResult.confidence == 0f) {
                    Toast.makeText(
                        context,
                        cloudResult.uncertainReason.ifBlank {
                            if (isAm) "የደመና AI ፍተሻ አልተሳካም።" else "Cloud AI check failed."
                        },
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    onResultUpdated(updated)
                }
            }
        }
    }

    val speaker = remember {
        VerdictSpeaker(context) {
            Toast.makeText(
                context,
                "Amharic voice is not installed on this phone. Using English.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    val spoken = remember(result) { buildSpokenVerdict(result) }
    LaunchedEffect(result) {
        if (!isScanAgain) speaker.speak(spoken, isAm)
    }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    val cardBg = when {
        isScanAgain -> colors.amberBg
        isGenuine -> colors.genuineBg
        else -> colors.suspectBg
    }
    val cardBorder = when {
        isScanAgain -> colors.amberBorder
        isGenuine -> colors.genuineBorder
        else -> colors.suspectBorder
    }
    val accentColor = when {
        isScanAgain -> colors.amberFg
        isGenuine -> colors.genuineFg
        else -> colors.suspectFg
    }
    val iconCircleBg = when {
        isScanAgain -> ScanAgainAmberBright
        isGenuine -> colors.genuineSolid
        else -> colors.suspectSolid
    }
    val stateIcon = when {
        isScanAgain -> Icons.Default.Refresh
        isGenuine -> Icons.Default.CheckCircle
        else -> Icons.Default.Warning
    }
    val stateTitle = when {
        isScanAgain -> Loc.scanAgain(isAm)
        isGenuine -> Loc.genuine(isAm)
        else -> Loc.suspect(isAm)
    }
    val denomText = if (result.denomination > 0) {
        if (isAm) "${result.denomination} ብር" else "${result.denomination} ETB"
    } else {
        if (isAm) "100 / 200 ብር" else "100 / 200 ETB"
    }
    val isCloudScreening = result.analysisSource == CloudVisionScreener.SOURCE_CLOUD_AI
    val isSampleReference = result.analysisSource == "sample_reference"
    val plainReason = when {
        result.screeningSummary.isNotBlank() -> result.screeningSummary
        isScanAgain && result.uncertainReason.isNotBlank() -> result.uncertainReason
        isScanAgain -> Loc.scanAgainReason(isAm)
        isGenuine -> Loc.genuineReason(isAm, if (result.denomination > 0) result.denomination else 200)
        else -> Loc.suspectReason(isAm, if (result.denomination > 0) result.denomination else 200)
    }

    GlowingAppBackground {
        Scaffold(
            topBar = {
                TopShieldBar(
                    // [AM-REVIEW]
                    title = if (isAm) "ውጤት" else "Result",
                    subtitle = denomText,
                    showBack = true,
                    onBackClick = onBackClick
                )
            },
            containerColor = Color.Transparent
        ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .navigationBarsPadding()
                .testTag("inspection_result_content"),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg,
                    border = BorderStroke(1.5.dp, cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(
                            when {
                                isScanAgain -> "scan_again_verdict_banner"
                                isGenuine -> "genuine_verdict_banner"
                                else -> "counterfeit_verdict_banner"
                            }
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(iconCircleBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = stateIcon,
                                contentDescription = stateTitle,
                                tint = BrandWhite,
                                modifier = Modifier.size(42.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Text(
                            text = stateTitle,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 30.sp
                            ),
                            color = accentColor,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = colors.card,
                            border = BorderStroke(1.dp, cardBorder)
                        ) {
                            Text(
                                text = denomText,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }

                        if (isCloudScreening || isSampleReference) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.card.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.testTag(
                                    if (isSampleReference) "sample_reference_badge" else "preliminary_cloud_screening_badge"
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSampleReference) Icons.Outlined.Science else Icons.Outlined.CloudDone,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isSampleReference) {
                                            if (isAm) "የናሙና ማመሳከሪያ • የሙከራ ብር" else "Sample Reference • Demo Note"
                                        } else {
                                            if (isAm) {
                                                "የቅድመ AI እይታ • የመጨረሻ ማረጋገጫ አይደለም"
                                            } else {
                                                "Preliminary AI Screening • Not Final Proof"
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = plainReason,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 16.sp,
                                lineHeight = 23.sp
                            ),
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )

                        val capturedPhotoFile = remember(result.imagePath) {
                            if (result.imagePath.isNotBlank()) File(result.imagePath).takeIf { it.exists() } else null
                        }
                        if (capturedPhotoFile != null) {
                            Spacer(modifier = Modifier.height(16.dp))
                            AsyncImage(
                                model = capturedPhotoFile,
                                contentDescription = if (isAm) "የተነሳው የብር ፎቶ" else "Captured banknote photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(132.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                                    .testTag("result_captured_photo")
                            )
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showDetailsSheet = true }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("see_details_link"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Loc.seeDetails(isAm),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                ),
                                color = accentColor
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onScanNext,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandLime,
                        contentColor = BrandInk
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("scan_next_banknote_button")
                ) {
                    Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = Loc.scanAnother(isAm),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    )
                }

                if (result.imagePath.isNotBlank() && !isCloudScreening) {
                    OutlinedButton(
                        onClick = {
                            if (cloudPrefs.isCloudVisionEnabled()) {
                                runCloudReverify()
                            } else {
                                showCloudConsentDialog = true
                            }
                        },
                        enabled = !isReverifyingCloud,
                        border = BorderStroke(1.5.dp, colors.border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("reverify_cloud_ai_button")
                    ) {
                        if (isReverifyingCloud) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isAm) "በደመና AI በመፈተሽ ላይ..." else "Checking with Cloud AI...",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                            )
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isAm) "በደመና AI እንደገና ያረጋግጡ" else "Verify with Cloud AI",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onReportThisNote,
                    border = BorderStroke(1.5.dp, colors.border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("report_this_note_button")
                ) {
                    Icon(Icons.Outlined.ReportProblem, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = Loc.reportThisNote(isAm),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                    )
                }

                Text(
                    // [AM-REVIEW]
                    text = if (isAm) {
                        "ይህ የAI እገዛ ውጤት ነው። ጥርጣሬ ካለ በእጅ ያረጋግጡ ወይም ባንክ ይጠይቁ።"
                    } else {
                        "AI check helper only — not an official bank verification. When unsure, check by hand or ask a bank."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                )
            }
        }
    }
    }

    if (showCloudConsentDialog) {
        AlertDialog(
            onDismissRequest = { showCloudConsentDialog = false },
            containerColor = colors.card,
            title = {
                Text(
                    text = if (isAm) "የደመና AI ፍተሻ ይፈቀድ?" else "Enable Cloud AI Screening?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (isAm) {
                        "ይህንን የተነሳ የብር ፎቶ በተመሰጠረ ግንኙነት ለሁለተኛ ቅድመ እይታ ፍተሻ ወደ Firebase AI መላክ ይፈልጋሉ? ይህ የመጨረሻ የባንክ ማረጋገጫ አይደለም።"
                    } else {
                        "Send this captured banknote photo over encrypted HTTPS for a second-opinion Cloud AI visual screening? This is a visual helper only — never official bank proof."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        cloudPrefs.setCloudVisionEnabled(true)
                        showCloudConsentDialog = false
                        runCloudReverify()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandLime, contentColor = BrandInk),
                    modifier = Modifier.testTag("result_confirm_cloud_ai_button")
                ) {
                    Text(if (isAm) "ፍቀድ እና ፈትሽ" else "Allow & Screen", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloudConsentDialog = false }) {
                    Text(if (isAm) "ይቅር" else "Cancel")
                }
            }
        )
    }

    if (showDetailsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDetailsSheet = false },
            containerColor = colors.card,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp)
                    .testTag("see_details_sheet"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = Loc.seeDetails(isAm),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )

                val detailPhotoFile = remember(result.imagePath) {
                    if (result.imagePath.isNotBlank()) File(result.imagePath).takeIf { it.exists() } else null
                }
                if (detailPhotoFile != null) {
                    AsyncImage(
                        model = detailPhotoFile,
                        contentDescription = if (isAm) "የተነሳው የብር ፎቶ" else "Captured banknote photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                            .testTag("result_detail_captured_photo")
                    )
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "በፍተሻው ወቅት የተነሳ ፎቶ" else "Photo captured during this scan",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                } else {
                    val thumbRes = if (result.denomination == 100) R.drawable.etb_100_front else R.drawable.etb_200_front
                    Image(
                        painter = painterResource(id = thumbRes),
                        contentDescription = denomText,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                    )
                }

                DetailInfoRow(
                    label = if (isAm) "ሁኔታ" else "Result",
                    value = stateTitle,
                    valueColor = accentColor
                )
                DetailInfoRow(
                    label = if (isAm) "የገንዘብ መጠን" else "Note value",
                    value = denomText
                )
                DetailInfoRow(
                    label = if (isAm) "መተማመኛ መጠን" else "Match score",
                    value = if (isScanAgain) "—" else "${(result.confidence * 100).toInt()}%"
                )
                DetailInfoRow(
                    label = if (isAm) "ተከታታይ ቁጥር" else "Serial number",
                    value = result.serialNumber.ifBlank { if (isAm) "አልተገኘም" else "Not found" }
                )
                DetailInfoRow(
                    label = if (isAm) "ሰዓት" else "Time",
                    value = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(result.timestamp))
                )

                DetailInfoRow(
                    label = if (isAm) "የፍተሻ ምንጭ" else "Source",
                    value = when (result.analysisSource) {
                        CloudVisionScreener.SOURCE_CLOUD_AI -> if (isAm) "የደመና AI ቅድመ እይታ" else "Cloud AI Screening"
                        "sample_reference" -> if (isAm) "የናሙና ማመሳከሪያ ብር" else "Sample Reference Note"
                        "unavailable" -> if (isAm) "AI አልተገኘም" else "Unavailable"
                        else -> if (isAm) "የመሳሪያ AI ሞዴል" else "On-device Model"
                    }
                )

                if (isScanAgain && result.uncertainReason.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.amberBg,
                        border = BorderStroke(1.dp, colors.amberBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = result.uncertainReason,
                            color = colors.amberFg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (result.visibleChecks.isNotEmpty() || result.defects.isNotEmpty()) {
                    HorizontalDivider(color = colors.border)
                    Text(
                        text = if (isAm) "የታዩ ምልክቶች" else "Visual observations",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    result.visibleChecks.forEach { check ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Visibility,
                                contentDescription = null,
                                tint = colors.genuineFg,
                                modifier = Modifier.size(16.dp).padding(top = 2.dp)
                            )
                            Text(
                                text = check,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }
                    }
                    result.defects.forEach { concern ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = colors.amberFg,
                                modifier = Modifier.size(16.dp).padding(top = 2.dp)
                            )
                            Text(
                                text = concern,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }
                    }
                }

                if (isCloudScreening) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.cardSubtle,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isAm) {
                                "በእጅ ያረጋግጡ (ይንኩ • ይመልከቱ • ያዘንብሉ): ከፍ ያለ ቀለም፣ የውሃ ምልክት፣ የደህንነት ክር እና ቀለም የሚቀይር ቁጥር ያረጋግጡ።"
                            } else {
                                "Verify by hand (Feel • Look • Tilt): check raised ink, watermark, embedded security thread, and color-shifting numeral. Confirm doubtful notes at a bank."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (result.allProbabilities.isNotEmpty()) {
                    HorizontalDivider(color = colors.border)
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "ዝርዝር ውጤቶች" else "Check breakdown",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    result.allProbabilities.forEach { (cls, prob) ->
                        DetailInfoRow(
                            label = formatModelLabel(cls),
                            value = "${(prob * 100).toInt()}%"
                        )
                    }
                }

                HorizontalDivider(color = colors.border)

                OutlinedButton(
                    onClick = {
                        showDetailsSheet = false
                        onCheckSerial(result.serialNumber)
                    },
                    border = BorderStroke(1.dp, colors.border),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("result_check_serial_button")
                ) {
                    Icon(Icons.Outlined.ManageSearch, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAm) "ተከታታይ ቁጥር አረጋግጥ" else "Check serial against alerts",
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }

                OutlinedButton(
                    onClick = { speaker.speak(spoken, isAm) },
                    border = BorderStroke(1.dp, colors.border),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("listen_to_result_button")
                ) {
                    Icon(Icons.Outlined.VolumeUp, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "ውጤቱን ያዳምጡ" else "Listen to result",
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (isBuildingPdf) return@OutlinedButton
                        isBuildingPdf = true
                        coroutineScope.launch(Dispatchers.IO) {
                            try {
                                val reportData = ReportData(
                                    denomination = result.denomination,
                                    serialNumber = result.serialNumber,
                                    locationText = result.locationName,
                                    notes = result.defects.joinToString("; "),
                                    isAnonymous = true,
                                    aiVerdictCounterfeit = !isGenuine && !isScanAgain,
                                    aiConfidence = result.confidence,
                                    timestamp = result.timestamp,
                                    isAmharic = isAm,
                                    imagePath = result.imagePath
                                )
                                val pdfFile = buildReportPdf(context, reportData)
                                withContext(Dispatchers.Main) {
                                    isBuildingPdf = false
                                    shareReportPdf(context, pdfFile)
                                }
                            } catch (_: Exception) {
                                withContext(Dispatchers.Main) {
                                    isBuildingPdf = false
                                    Toast.makeText(context, "Could not create PDF", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    },
                    border = BorderStroke(1.dp, colors.border),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("share_pdf_report_button")
                ) {
                    if (isBuildingPdf) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.textPrimary)
                    } else {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.textPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "PDF አጋራ" else "Share PDF report",
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    }
                }

                if (!isGenuine && !isScanAgain) {
                    Button(
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:991")))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SuspectRedBright, contentColor = BrandWhite),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("call_federal_police_button")
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(Loc.callPolice(isAm), fontWeight = FontWeight.Bold)
                    }
                }

                TextButton(
                    onClick = {
                        showDetailsSheet = false
                        onOpenPolicyCenter()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("result_open_policy_center_button")
                ) {
                    Text(
                        text = Loc.legalDesc(isAm),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailInfoRow(
    label: String,
    value: String,
    valueColor: Color = ETBTheme.colors.textPrimary
) {
    val colors = ETBTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor
        )
    }
}
