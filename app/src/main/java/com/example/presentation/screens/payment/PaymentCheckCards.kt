package com.example.presentation.screens.payment

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.domain.payment.PaymentCheckResult
import com.example.domain.payment.PaymentProvider
import com.example.domain.payment.PaymentVerdict
import com.example.domain.payment.formatAmount
import com.example.domain.payment.unofficialWebsiteWarning
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.ETBTheme

/**
 * Tracks where the current transaction ID or link came from so the user can see how it was read.
 */
internal enum class DetectionSource {
    NONE,
    QR_CODE,
    RECEIPT_TEXT,
    TYPED
}

/**
 * Renders the top navigation bar with back button, screen title, and EN/AM language toggle.
 */
@Composable
internal fun PaymentTopBar(
    isAm: Boolean,
    onBackClick: () -> Unit
) {
    val colors = ETBTheme.colors
    val langManager = LocalAppLanguage.current
    Surface(
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.testTag("receipt_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = if (isAm) "ተመለስ" else "Back",
                    tint = colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isAm) "የክፍያ ደረሰኝ ማረጋገጫ" else "Check payment receipt",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.cardSubtle,
                border = BorderStroke(1.dp, colors.border),
                onClick = { langManager.toggleLanguage() },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("receipt_language_toggle")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isAm) "EN" else "አማርኛ",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}

/**
 * Displays a compact preview of the selected receipt screenshot or captured camera photo with a remove button.
 */
@Composable
internal fun ReceiptImagePreview(
    uri: Uri?,
    bitmap: Bitmap?,
    isAm: Boolean,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .padding(8.dp)
        ) {
            if (uri != null) {
                AsyncImage(
                    model = uri,
                    contentDescription = if (isAm) "የተመረጠ የደረሰኝ ምስል" else "Selected receipt screenshot",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardSubtle)
                )
            } else if (bitmap != null && !bitmap.isRecycled) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = if (isAm) "የተነሳ የደረሰኝ ፎቶ" else "Captured receipt photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardSubtle)
                )
            }
            Surface(
                shape = CircleShape,
                color = colors.card.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("remove_receipt_image_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Clear,
                        contentDescription = if (isAm) "ምስሉን አስወግድ" else "Remove image",
                        tint = colors.textPrimary
                    )
                }
            }
        }
    }
}

/**
 * Scales a captured camera bitmap into a small in-memory preview copy so the full bitmap can be recycled immediately.
 */
internal fun createPreviewThumbnail(source: Bitmap, maxSidePx: Int): Bitmap? {
    return try {
        val longest = maxOf(source.width, source.height)
        if (longest <= 0) return null
        val scale = if (longest > maxSidePx) maxSidePx.toFloat() / longest else 1f
        val targetW = (source.width * scale).toInt().coerceAtLeast(1)
        val targetH = (source.height * scale).toInt().coerceAtLeast(1)
        if (scale == 1f) {
            source.copy(source.config ?: Bitmap.Config.ARGB_8888, false)
        } else {
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }
    } catch (_: OutOfMemoryError) {
        null
    }
}

/**
 * Shows a red warning banner whenever a QR code or link points to an unofficial website.
 */
@Composable
internal fun UnofficialLinkWarningBanner(
    isAm: Boolean,
    unofficialUrls: List<String>,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.suspectBg,
        border = BorderStroke(1.dp, colors.suspectBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = colors.suspectFg,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = unofficialWebsiteWarning(isAm),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.suspectFg
                )
            }
            Text(
                text = unofficialUrls.first(),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.suspectFg,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Displays where the ID was found, provider selector chips (Telebirr / CBE), and editable ID field.
 */
@Composable
internal fun DetailsEditorCard(
    isAm: Boolean,
    detectionSource: DetectionSource,
    selectedProvider: PaymentProvider?,
    transactionNumber: String,
    onSelectProvider: (PaymentProvider) -> Unit,
    onTransactionNumberChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val sourceLabel = when (detectionSource) {
        DetectionSource.QR_CODE -> if (isAm) "ከQR ኮድ ተገኝቷል" else "Found from QR code"
        DetectionSource.RECEIPT_TEXT -> if (isAm) "ከደረሰኝ ጽሁፍ ተገኝቷል" else "Found from receipt text"
        DetectionSource.TYPED -> if (isAm) "በእርስዎ የተጻፈ" else "Typed by you"
        DetectionSource.NONE -> if (isAm) "አገልግሎት ሰጪ እና ቁጥር" else "Provider & transaction number"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = sourceLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (detectionSource == DetectionSource.QR_CODE) colors.genuineFg else colors.textSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProviderChip(
                    label = if (isAm) "ቴሌብር" else "Telebirr",
                    icon = Icons.Outlined.PhoneAndroid,
                    selected = selectedProvider == PaymentProvider.TELEBIRR,
                    onClick = { onSelectProvider(PaymentProvider.TELEBIRR) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("provider_chip_telebirr")
                )
                ProviderChip(
                    label = "CBE",
                    icon = Icons.Outlined.AccountBalance,
                    selected = selectedProvider == PaymentProvider.CBE,
                    onClick = { onSelectProvider(PaymentProvider.CBE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("provider_chip_cbe")
                )
            }

            OutlinedTextField(
                value = transactionNumber,
                onValueChange = onTransactionNumberChange,
                label = { Text(if (isAm) "የግብይት ቁጥር / መለያ" else "Transaction number / Receipt ID") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                ),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    keyboardType = KeyboardType.Ascii
                ),
                trailingIcon = {
                    if (transactionNumber.isNotEmpty()) {
                        IconButton(onClick = { onTransactionNumberChange("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Clear,
                                contentDescription = if (isAm) "ቁጥር አጽዳ" else "Clear ID"
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentFg,
                    unfocusedBorderColor = colors.border,
                    focusedLabelColor = colors.accentFg,
                    unfocusedLabelColor = colors.textSecondary,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transaction_number_input")
            )
        }
    }
}

/**
 * Renders a selectable Telebirr or CBE provider chip with a 48dp minimum touch target.
 */
@Composable
private fun ProviderChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val bg = if (selected) MaterialTheme.colorScheme.primary else colors.cardSubtle
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else colors.textPrimary
    val border = if (selected) MaterialTheme.colorScheme.primary else colors.border
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (selected) Icons.Outlined.Check else icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Displays the big RIGHT (green), WRONG (red), or COULD NOT CHECK (grey) verdict card with exact details.
 */
@Composable
internal fun VerdictResultCard(
    result: PaymentCheckResult,
    isAm: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val visuals = when (result.verdict) {
        PaymentVerdict.VERIFIED -> VerdictVisuals(
            headline = if (isAm) "ትክክል" else "RIGHT",
            foreground = colors.genuineFg,
            background = colors.genuineBg,
            border = colors.genuineBorder,
            icon = Icons.Outlined.CheckCircle
        )
        PaymentVerdict.MISMATCH, PaymentVerdict.NOT_FOUND -> VerdictVisuals(
            headline = if (isAm) "ስህተት" else "WRONG",
            foreground = colors.suspectFg,
            background = colors.suspectBg,
            border = colors.suspectBorder,
            icon = Icons.Outlined.Cancel
        )
        PaymentVerdict.UNABLE_TO_CHECK -> VerdictVisuals(
            headline = if (isAm) "ማረጋገጥ አልተቻለም" else "COULD NOT CHECK",
            foreground = MaterialTheme.colorScheme.onSurfaceVariant,
            background = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = MaterialTheme.colorScheme.outlineVariant,
            icon = Icons.Outlined.HelpOutline
        )
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = visuals.background,
        border = BorderStroke(1.5.dp, visuals.border),
        modifier = modifier
            .fillMaxWidth()
            .testTag("payment_result_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = visuals.icon,
                    contentDescription = visuals.headline,
                    tint = visuals.foreground,
                    modifier = Modifier.size(40.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = visuals.headline,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp
                        ),
                        color = visuals.foreground
                    )
                    Text(
                        text = result.message,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary
                    )
                }
            }

            if (result.mismatches.isNotEmpty()) {
                HorizontalDivider(color = visuals.border)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    result.mismatches.forEach { diff ->
                        Text(
                            text = "• $diff",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.suspectFg
                        )
                    }
                }
            }

            result.providerReceipt?.let { receipt ->
                HorizontalDivider(color = visuals.border)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    receipt.amount?.let { amt ->
                        ReceiptDetailRow(if (isAm) "መጠን" else "Amount", "${formatAmount(amt)} ETB")
                    }
                    if (receipt.status.isNotBlank()) {
                        ReceiptDetailRow(if (isAm) "ሁኔታ" else "Status", receipt.status)
                    }
                    receipt.sender?.takeIf { it.isNotBlank() }?.let { sender ->
                        ReceiptDetailRow(if (isAm) "ላኪ" else "Sender", sender)
                    }
                    receipt.receiver?.takeIf { it.isNotBlank() }?.let { receiver ->
                        ReceiptDetailRow(if (isAm) "ተቀባይ" else "Receiver", receiver)
                    }
                    receipt.dateText?.takeIf { it.isNotBlank() }?.let { date ->
                        ReceiptDetailRow(if (isAm) "ቀን" else "Date", date)
                    }
                }
            }

            if (result.warnings.isNotEmpty()) {
                HorizontalDivider(color = visuals.border)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    result.warnings.forEach { warning ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = colors.amberFg,
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(16.dp)
                            )
                            Text(
                                text = warning,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.amberFg
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Visual styling bundle for the verdict card.
 */
private data class VerdictVisuals(
    val headline: String,
    val foreground: Color,
    val background: Color,
    val border: Color,
    val icon: ImageVector
)

/**
 * Renders one key/value row inside the provider details section of the verdict card.
 */
@Composable
private fun ReceiptDetailRow(label: String, value: String) {
    val colors = ETBTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            textAlign = TextAlign.End
        )
    }
}
