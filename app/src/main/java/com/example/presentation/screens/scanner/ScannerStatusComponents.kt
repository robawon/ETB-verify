package com.example.presentation.screens.scanner

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.classifier.FrameQualityLevel
import com.example.domain.classifier.FrameQualityStatus
import com.example.domain.classifier.ModelDiagnostics
import com.example.domain.classifier.ModelLoadState
import com.example.ui.theme.*

@Composable
fun ModelStatusBadge(
    diagnostics: ModelDiagnostics,
    isAmharic: Boolean,
    onClick: () -> Unit,
    cloudAiActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val isCloudFallback = cloudAiActive && diagnostics.state != ModelLoadState.READY
    val bgColor by animateColorAsState(
        targetValue = when {
            diagnostics.state == ModelLoadState.READY -> GenuineGreenDark.copy(alpha = 0.22f)
            isCloudFallback -> GenuineGreenDark.copy(alpha = 0.22f)
            diagnostics.state == ModelLoadState.MISSING -> ScanAgainAmberBright.copy(alpha = 0.22f)
            diagnostics.state == ModelLoadState.ERROR -> SuspectRedDark.copy(alpha = 0.22f)
            else -> CardElevatedDark.copy(alpha = 0.9f)
        },
        animationSpec = tween(220),
        label = "modelBadgeBg"
    )
    val fgColor = when {
        diagnostics.state == ModelLoadState.READY -> BrandLime
        isCloudFallback -> BrandLime
        diagnostics.state == ModelLoadState.MISSING -> ScanAgainAmberBright
        diagnostics.state == ModelLoadState.ERROR -> SuspectRedDark
        else -> BrandOffWhite
    }
    val label = when {
        // [AM-REVIEW]
        diagnostics.state == ModelLoadState.READY -> if (isAmharic) "ከመስመር ውጭ AI" else "Offline AI Ready"
        isCloudFallback -> if (isAmharic) "Cloud AI ዝግጁ" else "Cloud AI Ready"
        diagnostics.state == ModelLoadState.MISSING -> if (isAmharic) "ሞዴል የለም" else "Model Missing"
        diagnostics.state == ModelLoadState.ERROR -> if (isAmharic) "የሞዴል ስህተት" else "Model Error"
        else -> if (isAmharic) "በመጫን ላይ…" else "Warming up…"
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        border = BorderStroke(1.dp, fgColor.copy(alpha = 0.45f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("model_status_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (diagnostics.state == ModelLoadState.LOADING && !isCloudFallback) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 1.8.dp,
                    color = fgColor
                )
            } else {
                Icon(
                    imageVector = when {
                        diagnostics.state == ModelLoadState.READY -> Icons.Outlined.Verified
                        isCloudFallback -> Icons.Outlined.CloudDone
                        diagnostics.state == ModelLoadState.MISSING -> Icons.Outlined.DownloadForOffline
                        else -> Icons.Outlined.ErrorOutline
                    },
                    contentDescription = label,
                    tint = fgColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                color = fgColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun FrameQualityPill(
    status: FrameQualityStatus,
    isAmharic: Boolean,
    modifier: Modifier = Modifier
) {
    val (label, icon, fgColor, bgColor) = when (status.level) {
        FrameQualityLevel.GOOD -> QualityPillStyle(
            // [AM-REVIEW]
            label = if (isAmharic) "ጥሩ ብርሃንና ጥራት" else "Good light & focus",
            icon = Icons.Outlined.CheckCircle,
            fg = BrandLime,
            bg = BrandInk.copy(alpha = 0.78f)
        )
        FrameQualityLevel.TOO_DARK -> QualityPillStyle(
            // [AM-REVIEW]
            label = if (isAmharic) "በጣም ጨለማ — ፍላሽ ያብሩ" else "Too dark — turn on flash",
            icon = Icons.Outlined.FlashlightOn,
            fg = ScanAgainAmberBright,
            bg = BrandInk.copy(alpha = 0.85f)
        )
        FrameQualityLevel.OVEREXPOSED -> QualityPillStyle(
            // [AM-REVIEW]
            label = if (isAmharic) "በጣም ብሩህ — ብሩን ያዘንብሉ" else "Too bright — tilt note",
            icon = Icons.Outlined.WbSunny,
            fg = ScanAgainAmberBright,
            bg = BrandInk.copy(alpha = 0.85f)
        )
        FrameQualityLevel.BLURRY -> QualityPillStyle(
            // [AM-REVIEW]
            label = if (isAmharic) "አይንቀሳቀሱ — ደብዛዛ ነው" else "Hold steady — blurry",
            icon = Icons.Outlined.BlurOn,
            fg = ScanAgainAmberBright,
            bg = BrandInk.copy(alpha = 0.85f)
        )
    }

    val borderCol by animateColorAsState(
        targetValue = fgColor.copy(alpha = 0.55f),
        animationSpec = tween(220),
        label = "qualityBorder"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderCol),
        modifier = modifier.testTag("frame_quality_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fgColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = fgColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

private data class QualityPillStyle(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val fg: Color,
    val bg: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelDiagnosticsSheet(
    diagnostics: ModelDiagnostics,
    modelFileName: String,
    isAmharic: Boolean,
    communityAlertsCount: Int = 0,
    onDismiss: () -> Unit
) {
    val colors = ETBTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("model_info_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                // [AM-REVIEW]
                text = if (isAmharic) "የAI ምርመራ ሁኔታ" else "AI Inspection Mode",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )

            InfoLine(
                label = if (isAmharic) "ንቁ ሁነታ" else "Active engine",
                value = if (diagnostics.state == ModelLoadState.READY) {
                    if (isAmharic) "ከመስመር ውጭ TFLite" else "Offline TFLite"
                } else {
                    if (isAmharic) "Cloud Vision AI (እገዛ)" else "Cloud Vision AI (Assisted)"
                }
            )
            InfoLine(
                label = if (isAmharic) "የተከታታይ ቁጥር ፍተሻ" else "Serial cross-check",
                value = if (isAmharic) "$communityAlertsCount ንቁ ማስጠንቀቂያዎች" else "$communityAlertsCount live alerts"
            )
            InfoLine(
                label = if (isAmharic) "ከመስመር ውጭ ሞዴል" else "Offline asset",
                value = when (diagnostics.state) {
                    ModelLoadState.READY -> if (isAmharic) "ዝግጁ" else "Ready"
                    ModelLoadState.MISSING -> if (isAmharic) "አልተጫነም" else "Not bundled"
                    ModelLoadState.ERROR -> if (isAmharic) "ስህተት" else "Load error"
                    ModelLoadState.LOADING -> if (isAmharic) "በመጫን ላይ" else "Loading"
                }
            )
            InfoLine(
                label = if (isAmharic) "ግብዓት" else "Offline input spec",
                value = diagnostics.inputSpec
            )
            InfoLine(
                label = if (isAmharic) "ዝቅተኛ እርግጠኛነት" else "Confidence gate",
                value = "80% (strict)"
            )
            if (diagnostics.assetPath.isNotBlank()) {
                InfoLine(
                    label = if (isAmharic) "ፋይል" else "Asset path",
                    value = diagnostics.assetPath
                )
            }

            if (diagnostics.state != ModelLoadState.READY) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.genuineBg,
                    border = BorderStroke(1.dp, colors.genuineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        // [AM-REVIEW]
                        text = if (isAmharic) {
                            "Cloud Vision AI የምስል ምልክቶችን፣ መጠንን እና ተከታታይ ቁጥርን በመስመር ላይ ይፈትሻል እንዲሁም ከማህበረሰብ ማስጠንቀቂያዎች ጋር ያነጻጽራል። የራስዎን TFLite ሞዴል ($modelFileName) ወደ app/src/main/assets/ ሲጨምሩ ከመስመር ውጭ ሁነታ በራሱ ይነሳል።"
                        } else {
                            "Cloud Vision AI checks visible print cues, denomination, and serial numbers online, and cross-checks against live counterfeit alerts. This is an assisted visual check — not bank-certified proof. If you later place $modelFileName in app/src/main/assets/, offline mode activates automatically."
                        },
                        color = colors.genuineFg,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (diagnostics.errorMessage.isNotBlank() && diagnostics.state == ModelLoadState.ERROR) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.suspectBg)
                        .padding(10.dp)
                ) {
                    Text(
                        text = diagnostics.errorMessage,
                        color = colors.suspectFg,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val colors = ETBTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold).tabular(),
            color = colors.textPrimary
        )
    }
}
