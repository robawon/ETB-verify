package com.example.presentation.screens.payment

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.payment.PaymentCheckRecord
import com.example.domain.payment.PaymentProvider
import com.example.domain.payment.PaymentVerdict
import com.example.ui.theme.ETBTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Renders the collapsible header for the previous checks list with CSV export and clear actions.
 */
@Composable
internal fun PreviousChecksHeader(
    isAm: Boolean,
    history: List<PaymentCheckRecord>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onExport: () -> Unit,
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(onClick = onToggleExpand)
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = colors.accentFg,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isAm) "ያለፉ ፍተሻዎች (${history.size})" else "Previous checks (${history.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            if (history.isNotEmpty()) {
                IconButton(
                    onClick = onExport,
                    modifier = Modifier.testTag("export_payment_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileDownload,
                        contentDescription = if (isAm) "ታሪክ ወደ CSV ላክ" else "Export history (CSV)",
                        tint = colors.accentFg
                    )
                }
            }
            if (history.isNotEmpty() && expanded) {
                TextButton(
                    onClick = onClear,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clear_payment_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isAm) "አጥፋ" else "Clear")
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

/**
 * Renders one saved payment check row displaying provider, ID, amount, date, and RIGHT/WRONG badge.
 */
@Composable
internal fun PreviousCheckRow(
    record: PaymentCheckRecord,
    isAm: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val badgeColor = when (record.verdict) {
        PaymentVerdict.VERIFIED -> colors.genuineFg
        PaymentVerdict.MISMATCH, PaymentVerdict.NOT_FOUND -> colors.suspectFg
        PaymentVerdict.UNABLE_TO_CHECK -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val badgeText = when (record.verdict) {
        PaymentVerdict.VERIFIED -> if (isAm) "ትክክል" else "RIGHT"
        PaymentVerdict.MISMATCH, PaymentVerdict.NOT_FOUND -> if (isAm) "ስህተት" else "WRONG"
        PaymentVerdict.UNABLE_TO_CHECK -> if (isAm) "አልተረጋገጠም" else "COULD NOT CHECK"
    }
    val dateLabel = remember(record.timestampMillis) {
        SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(record.timestampMillis))
    }
    val providerLabel = when (record.provider) {
        PaymentProvider.TELEBIRR -> if (isAm) "ቴሌብር" else "Telebirr"
        PaymentProvider.CBE -> "CBE"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(badgeColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.transactionNumber,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = buildList {
                    add(providerLabel)
                    record.amount?.let { add("$it ETB") }
                    add(dateLabel)
                }.joinToString(" · ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = badgeColor
            )
        }
    }
}
