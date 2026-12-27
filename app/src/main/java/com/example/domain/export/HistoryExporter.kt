package com.example.domain.export

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.local.ScanRecordEntity
import com.example.domain.payment.PaymentCheckRecord
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val EXPORT_DIR_NAME = "reports"

/**
 * Exports payment receipt check history as a CSV file via FileProvider without storage permissions.
 */
fun exportPaymentChecksCsv(
    context: Context,
    records: List<PaymentCheckRecord>,
    isAm: Boolean
) {
    if (records.isEmpty()) {
        Toast.makeText(
            context,
            if (isAm) "የሚላክ የክፍያ ፍተሻ ታሪክ የለም።" else "No payment checks to export.",
            Toast.LENGTH_SHORT
        ).show()
        return
    }
    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    val csv = buildString {
        appendLine("Type,Provider,TransactionNumber,Verdict,AmountETB,Timestamp")
        records.forEach { rec ->
            appendLine(
                listOf(
                    "PaymentCheck",
                    rec.provider.name,
                    rec.transactionNumber,
                    rec.verdict.name,
                    rec.amount.orEmpty(),
                    dateFmt.format(Date(rec.timestampMillis))
                ).joinToString(",", transform = ::escapeCsvCell)
            )
        }
    }
    shareCsvFile(
        context = context,
        fileNamePrefix = "etb_verify_payment_history",
        csvContent = csv,
        chooserTitle = if (isAm) "የክፍያ ታሪክ ላክ" else "Export payment history",
        isAm = isAm
    )
}

/**
 * Exports banknote scan history as a CSV file via FileProvider without storage permissions.
 */
fun exportScanHistoryCsv(
    context: Context,
    scans: List<ScanRecordEntity>,
    isAm: Boolean
) {
    if (scans.isEmpty()) {
        Toast.makeText(
            context,
            if (isAm) "የሚላክ የብር ፍተሻ ታሪክ የለም።" else "No scan history to export.",
            Toast.LENGTH_SHORT
        ).show()
        return
    }
    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    val csv = buildString {
        appendLine("Type,DenominationETB,Result,ConfidencePercent,Location,Timestamp")
        scans.forEach { scan ->
            val pct = (scan.confidence * 100f).toInt().coerceIn(0, 100)
            appendLine(
                listOf(
                    "BanknoteScan",
                    scan.denomination.toString(),
                    if (scan.isGenuine) "GENUINE" else "SUSPECT",
                    pct.toString(),
                    scan.locationName,
                    dateFmt.format(Date(scan.timestamp))
                ).joinToString(",", transform = ::escapeCsvCell)
            )
        }
    }
    shareCsvFile(
        context = context,
        fileNamePrefix = "etb_verify_scan_history",
        csvContent = csv,
        chooserTitle = if (isAm) "የፍተሻ ታሪክ ላክ" else "Export scan history",
        isAm = isAm
    )
}

/**
 * Exports both banknote scans and payment receipt checks into a single CSV report.
 */
fun exportAllHistoryCsv(
    context: Context,
    scans: List<ScanRecordEntity>,
    paymentRecords: List<PaymentCheckRecord>,
    isAm: Boolean
) {
    if (scans.isEmpty() && paymentRecords.isEmpty()) {
        Toast.makeText(
            context,
            if (isAm) "የሚላክ ታሪክ የለም።" else "No history to export yet.",
            Toast.LENGTH_SHORT
        ).show()
        return
    }
    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    val csv = buildString {
        appendLine("RecordType,Details,Result,AmountOrConfidence,Reference,Location,Timestamp")
        scans.forEach { scan ->
            val pct = (scan.confidence * 100f).toInt().coerceIn(0, 100)
            appendLine(
                listOf(
                    "BanknoteScan",
                    "${scan.denomination} ETB",
                    if (scan.isGenuine) "GENUINE" else "SUSPECT",
                    "$pct%",
                    "",
                    scan.locationName,
                    dateFmt.format(Date(scan.timestamp))
                ).joinToString(",", transform = ::escapeCsvCell)
            )
        }
        paymentRecords.forEach { rec ->
            appendLine(
                listOf(
                    "PaymentCheck",
                    rec.provider.name,
                    rec.verdict.name,
                    rec.amount?.let { "$it ETB" }.orEmpty(),
                    rec.transactionNumber,
                    "",
                    dateFmt.format(Date(rec.timestampMillis))
                ).joinToString(",", transform = ::escapeCsvCell)
            )
        }
    }
    shareCsvFile(
        context = context,
        fileNamePrefix = "etb_verify_full_history",
        csvContent = csv,
        chooserTitle = if (isAm) "ሙሉ ታሪክ ላክ" else "Export full history",
        isAm = isAm
    )
}

/**
 * Writes CSV content into cacheDir/reports and launches the Android share sheet via FileProvider.
 */
private fun shareCsvFile(
    context: Context,
    fileNamePrefix: String,
    csvContent: String,
    chooserTitle: String,
    isAm: Boolean
) {
    try {
        val dir = File(context.cacheDir, EXPORT_DIR_NAME).apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "${fileNamePrefix}_$stamp.csv")
        file.writeText(csvContent, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, chooserTitle)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    } catch (_: Exception) {
        Toast.makeText(
            context,
            if (isAm) "ታሪኩን መላክ አልተቻለም።" else "Could not export history right now.",
            Toast.LENGTH_SHORT
        ).show()
    }
}

/**
 * Escapes one CSV field and guards spreadsheet formula prefixes (=, +, -, @).
 */
private fun escapeCsvCell(raw: String): String {
    val sanitized = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@')) {
        "'$raw"
    } else {
        raw
    }
    val escaped = sanitized.replace("\"", "\"\"")
    return if (escaped.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
        "\"$escaped\""
    } else {
        escaped
    }
}
