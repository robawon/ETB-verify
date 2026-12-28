package com.example.domain.payment

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import com.example.BuildConfig
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import java.util.Locale
import java.util.zip.Inflater

private const val PARSER_LOG_TAG = "PaymentCheck"
private const val MAX_INFLATE_BYTES = 500 * 1024
private const val PDF_RENDER_SCALE = 2f
private const val MAX_PDF_BITMAP_SIDE_PX = 2400

private val CBE_FT_IN_SLIP_REGEX = Regex("(?i)\\b(FT[A-Z0-9]{8,14})\\b")
private val PDF_STREAM_REGEX = Regex("(?s)stream\\r?\\n(.*?)\\r?\\nendstream")
private val PDF_LITERAL_STRING_REGEX = Regex("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)")
private val SCRIPT_STYLE_REGEX = Regex("(?is)<(script|style|noscript)[^>]*>.*?</\\1>")
private val BLOCK_TAG_REGEX = Regex("(?i)</?(br|p|div|tr|td|th|li|h[1-6]|table|section|article|header|footer)[^>]*>")
private val ANY_TAG_REGEX = Regex("(?s)<[^>]+>")
private val MULTI_SPACE_REGEX = Regex("[\\t\\x0B\\f\\r ]+")
private val AMOUNT_VALUE_REGEX = Regex("(?i)(?:ETB|Birr|ብር)?\\s*([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)\\s*(?:ETB|Birr|ብር)?")
private val NUMERIC_AMOUNT_REGEX = Regex("([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)")

// Tunable CBE receipt parsing label constants (ordered most-specific to least-specific).
private val CBE_STATUS_LABELS = listOf("transaction status", "payment status", "status", "state")
private val CBE_AMOUNT_LABELS = listOf("transferred amount", "total amount debited", "total amount", "amount debited", "debit amount", "amount")
private val CBE_SENDER_LABELS = listOf("payer name", "payer", "sender name", "sender", "account holder", "debited account", "from")
private val CBE_RECEIVER_LABELS = listOf("receiver name", "receiver", "beneficiary", "credited party name", "credited party", "credited account", "to")
private val CBE_DATE_LABELS = listOf(
    "payment date & time",
    "payment date and time",
    "payment date",
    "payment time",
    "transaction date & time",
    "transaction date and time",
    "transaction date",
    "transaction time",
    "date & time",
    "date and time",
    "date of transaction",
    "transfer date",
    "transferred on",
    "completed on",
    "paid on",
    "value date",
    "date"
)

// Tunable Telebirr receipt parsing label constants (ordered most-specific to least-specific).
private val TELEBIRR_STATUS_LABELS = listOf("transaction status", "payment status", "status", "የክፍያ ሁኔታ", "ሁኔታ")
private val TELEBIRR_AMOUNT_LABELS = listOf("settled amount", "total amount", "total paid amount", "paid amount", "amount", "የገንዘብ መጠን", "መጠን")
private val TELEBIRR_SENDER_LABELS = listOf("payer name", "payer", "sender", "from", "debited party", "ከፋይ")
private val TELEBIRR_RECEIVER_LABELS = listOf("credited party name", "credited party", "receiver name", "receiver", "beneficiary", "merchant", "to", "ተቀባይ")
private val TELEBIRR_DATE_LABELS = listOf("payment date", "transaction date", "date & time", "date and time", "date", "ቀን")

private val NOT_FOUND_PHRASES = listOf(
    "no transaction found",
    "transaction not found",
    "receipt not found",
    "receipt not available",
    "no record found",
    "invalid receipt",
    "invalid transaction",
    "invalid link",
    "does not exist",
    "not exist",
    "no data found",
    "unable to find"
)

/**
 * Handles a downloaded CBE PDF slip using PdfRenderer (2x scale) + ML Kit OCR, falling back to stream parsing if needed.
 */
internal suspend fun handleCbePdfResponse(
    rawBytes: ByteArray,
    expectedTxId: String,
    context: Context?
): FetchResult {
    if (!startsWithPdfMagic(rawBytes)) {
        return FetchResult.UnableToCheck(MSG_PAGE_UNREADABLE)
    }

    val ocrText = if (context != null) renderFirstPdfPageAndOcr(context, rawBytes) else ""
    val lines = if (ocrText.isNotBlank()) {
        ocrText.lines().map { it.trim() }.filter { it.isNotEmpty() }
    } else {
        extractPdfTextLines(rawBytes)
    }

    val joinedText = lines.joinToString("\n")
    if (looksLikeNotFoundPage(joinedText.lowercase(Locale.ROOT))) {
        return FetchResult.NotFound
    }

    val receipt = parseCbePage(lines, expectedTxId)
        ?: return FetchResult.UnableToCheck(MSG_PAGE_UNREADABLE)

    val expectedFtPrefix = CBE_FT_IN_SLIP_REGEX.find(expectedTxId)?.groupValues?.get(1)?.uppercase(Locale.ROOT)
        ?: expectedTxId.uppercase(Locale.ROOT)
    return if (verifyCbeSlipReferenceMatches(joinedText, expectedFtPrefix)) {
        FetchResult.Found(receipt)
    } else {
        FetchResult.ReferenceMismatch(receipt, MSG_SLIP_DIFFERENT_PAYMENT)
    }
}

/**
 * Checks whether the expected CBE FT reference appears in the slip text (ignoring whitespace/hyphens).
 */
internal fun verifyCbeSlipReferenceMatches(slipText: String, expectedReference: String): Boolean {
    val normalizedExpected = expectedReference.filter(Char::isLetterOrDigit).uppercase(Locale.ROOT)
    val ftMatches = CBE_FT_IN_SLIP_REGEX.findAll(slipText)
        .map { it.groupValues[1].uppercase(Locale.ROOT) }
        .toList()
    if (ftMatches.isEmpty()) {
        val compactSlip = slipText.filter(Char::isLetterOrDigit).uppercase(Locale.ROOT)
        return compactSlip.contains(normalizedExpected.take(12))
    }
    return ftMatches.any { found ->
        found == normalizedExpected ||
            normalizedExpected.startsWith(found) ||
            found.startsWith(normalizedExpected.take(12))
    }
}

/**
 * Checks whether raw response bytes begin with the standard PDF magic header (%PDF-).
 */
internal fun startsWithPdfMagic(bytes: ByteArray): Boolean {
    if (bytes.size < 4) return false
    return bytes[0] == '%'.code.toByte() &&
        bytes[1] == 'P'.code.toByte() &&
        bytes[2] == 'D'.code.toByte() &&
        bytes[3] == 'F'.code.toByte()
}

/**
 * Writes PDF bytes to cacheDir, renders page 1 at ~2x scale via PdfRenderer, runs ML Kit OCR, and deletes the file.
 */
private suspend fun renderFirstPdfPageAndOcr(context: Context, pdfBytes: ByteArray): String {
    val tempFile = File.createTempFile("cbe_receipt_", ".pdf", context.cacheDir)
    var pfd: ParcelFileDescriptor? = null
    var renderer: PdfRenderer? = null
    var page: PdfRenderer.Page? = null
    var bitmap: Bitmap? = null
    return try {
        tempFile.writeBytes(pdfBytes)
        pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
        renderer = PdfRenderer(pfd)
        if (renderer.pageCount <= 0) return ""
        page = renderer.openPage(0)
        val rawW = (page.width * PDF_RENDER_SCALE).toInt().coerceAtLeast(1)
        val rawH = (page.height * PDF_RENDER_SCALE).toInt().coerceAtLeast(1)
        val clamp = if (maxOf(rawW, rawH) > MAX_PDF_BITMAP_SIDE_PX) {
            MAX_PDF_BITMAP_SIDE_PX.toFloat() / maxOf(rawW, rawH)
        } else {
            1f
        }
        val width = (rawW * clamp).toInt().coerceAtLeast(1)
        val height = (rawH * clamp).toInt().coerceAtLeast(1)
        bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        recognizeTextFromBitmap(bitmap)
    } catch (e: Exception) {
        if (BuildConfig.DEBUG) {
            Log.w(PARSER_LOG_TAG, "PdfRenderer OCR failed; will fall back to stream text extraction", e)
        }
        ""
    } finally {
        closeSafely("PdfRenderer.Page") { page?.close() }
        closeSafely("PdfRenderer") { renderer?.close() }
        closeSafely("ParcelFileDescriptor") { pfd?.close() }
        if (bitmap != null && !bitmap.isRecycled) {
            bitmap.recycle()
        }
        tempFile.delete()
    }
}

/**
 * Executes a resource close action and logs failures only in debug builds.
 */
private fun closeSafely(label: String, closeAction: () -> Unit) {
    runCatching(closeAction).onFailure { err ->
        if (BuildConfig.DEBUG) {
            Log.w(PARSER_LOG_TAG, "Failed to close $label", err)
        }
    }
}

/**
 * Extracts readable text lines from a CBE PDF receipt by inflating FlateDecode streams in pure Kotlin.
 */
fun extractPdfTextLines(pdfBytes: ByteArray): List<String> {
    val rawLatin = String(pdfBytes, Charsets.ISO_8859_1)
    val fragments = mutableListOf<String>()

    for (match in PDF_STREAM_REGEX.findAll(rawLatin)) {
        val streamBytes = match.groupValues[1].toByteArray(Charsets.ISO_8859_1)
        val decoded = inflatePdfStream(streamBytes) ?: streamBytes
        val content = String(decoded, Charsets.ISO_8859_1)
        for (lit in PDF_LITERAL_STRING_REGEX.findAll(content)) {
            val cleaned = unescapePdfString(lit.groupValues[1]).trim()
            if (cleaned.isNotEmpty() && cleaned.any(Char::isLetterOrDigit)) {
                fragments.add(cleaned)
            }
        }
    }

    if (fragments.isEmpty()) {
        for (lit in PDF_LITERAL_STRING_REGEX.findAll(rawLatin)) {
            val cleaned = unescapePdfString(lit.groupValues[1]).trim()
            if (cleaned.length >= 2 && cleaned.any(Char::isLetterOrDigit)) {
                fragments.add(cleaned)
            }
        }
    }
    return fragments
}

/**
 * Attempts to zlib-inflate one PDF stream; returns null if the stream is not FlateDecode-compressed.
 */
private fun inflatePdfStream(streamBytes: ByteArray): ByteArray? {
    val inflater = Inflater()
    return try {
        inflater.setInput(streamBytes)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4 * 1024)
        var total = 0
        while (!inflater.finished() && total < MAX_INFLATE_BYTES) {
            val count = inflater.inflate(buf)
            if (count == 0) {
                if (inflater.needsInput() || inflater.needsDictionary()) break
            } else {
                out.write(buf, 0, count)
                total += count
            }
        }
        out.toByteArray().takeIf { it.isNotEmpty() }
    } catch (_: Exception) {
        null
    } finally {
        inflater.end()
    }
}

/**
 * Unescapes standard backslash sequences inside a PDF literal text string.
 */
private fun unescapePdfString(raw: String): String {
    val sb = StringBuilder(raw.length)
    var i = 0
    while (i < raw.length) {
        val ch = raw[i]
        if (ch == '\\' && i + 1 < raw.length) {
            val next = raw[i + 1]
            sb.append(
                when (next) {
                    'n' -> '\n'
                    'r', 't' -> ' '
                    else -> next
                }
            )
            i += 2
        } else {
            sb.append(ch)
            i += 1
        }
    }
    return sb.toString()
}

/**
 * Parses a JSON receipt object when an official receipt endpoint returns structured JSON.
 */
fun parseJsonReceipt(jsonText: String, transactionNumber: String): ProviderReceipt? {
    return try {
        val root = JSONObject(jsonText.trim())
        val obj = root.optJSONObject("data")
            ?: root.optJSONObject("receipt")
            ?: root.optJSONObject("transaction")
            ?: root.optJSONObject("result")
            ?: root
        val amount = findFirstJsonString(obj, listOf("amount", "transferredAmount", "settledAmount", "totalAmount", "debitAmount", "debitedAmount"))
            ?.let(::parseAmountFromText)
        val status = findFirstJsonString(obj, listOf("status", "transactionStatus", "paymentStatus", "state")).orEmpty()
        val sender = findFirstJsonString(obj, listOf("sender", "senderName", "payer", "payerName", "from", "debitedAccountHolder"))
        val receiver = findFirstJsonString(obj, listOf("receiver", "receiverName", "beneficiary", "creditedParty", "creditedPartyName", "to", "creditedAccountHolder"))
        val dateText = findFirstJsonString(obj, listOf("paymentDate", "transactionDate", "timestamp", "createdAt", "date"))
            ?.takeUnless(::isPlaceholderBankDate)
        val refId = findFirstJsonString(obj, listOf("reference", "referenceNo", "transactionId", "transactionNumber", "ftNumber"))
            ?: transactionNumber
        if (amount == null && status.isBlank()) return null
        ProviderReceipt(
            transactionNumber = refId,
            amount = amount,
            status = status,
            sender = sender,
            receiver = receiver,
            dateText = dateText
        )
    } catch (_: Exception) {
        null
    }
}

/**
 * Returns the first non-blank, non-"null" string value matching any of the supplied JSON keys.
 */
private fun findFirstJsonString(obj: JSONObject, keys: List<String>): String? {
    return keys.firstNotNullOfOrNull { key ->
        obj.opt(key)?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
    }
}

/**
 * Strips scripts, styles, and HTML tags into trimmed non-empty plain-text lines.
 */
fun htmlToPlainTextLines(html: String): List<String> {
    val withoutScripts = SCRIPT_STYLE_REGEX.replace(html, "\n")
    val withBreaks = BLOCK_TAG_REGEX.replace(withoutScripts, "\n")
    val withoutTags = ANY_TAG_REGEX.replace(withBreaks, " ")
    val decoded = decodeBasicHtmlEntities(withoutTags)
    return decoded
        .split('\n')
        .map { MULTI_SPACE_REGEX.replace(it, " ").trim() }
        .filter { it.isNotEmpty() }
}

/**
 * Decodes common HTML entities encountered in bank and telecom receipt pages.
 */
private fun decodeBasicHtmlEntities(text: String): String {
    return text
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
}

/**
 * Checks whether stripped page text explicitly says no receipt or transaction exists.
 */
internal fun looksLikeNotFoundPage(lowerText: String): Boolean {
    return NOT_FOUND_PHRASES.any { it in lowerText }
}

/**
 * Parses a stripped Telebirr receipt page using tolerant, priority-ordered label matching.
 */
fun parseTelebirrPage(lines: List<String>, transactionNumber: String): ProviderReceipt? {
    val status = findLabeledValue(lines, TELEBIRR_STATUS_LABELS).orEmpty().ifBlank { inferStatusKeyword(lines) }
    val amountRaw = findLabeledValue(lines, TELEBIRR_AMOUNT_LABELS)
    val amount = amountRaw?.let(::parseAmountFromText) ?: findFirstAmountInLines(lines)
    val sender = findLabeledValue(lines, TELEBIRR_SENDER_LABELS)
    val receiver = findLabeledValue(lines, TELEBIRR_RECEIVER_LABELS)
    val dateText = findLabeledValue(lines, TELEBIRR_DATE_LABELS, skipMetadataDateLines = true)

    if (amount == null && status.isBlank()) return null
    return ProviderReceipt(
        transactionNumber = transactionNumber,
        amount = amount,
        status = status,
        sender = sender,
        receiver = receiver,
        dateText = dateText
    )
}

/**
 * Parses a stripped or WebView-rendered CBE receipt page, supporting both narrative "Transaction Summary"
 * paragraphs (used by mbreciept.cbe.com.et) and tabular key/value PDF slips.
 */
fun parseCbePage(lines: List<String>, transactionNumber: String): ProviderReceipt? {
    val joined = lines.joinToString("\n")
    val summary = parseCbeSummarySentence(joined)
    val status = findLabeledValue(lines, CBE_STATUS_LABELS).orEmpty().ifBlank { inferStatusKeyword(lines) }
    val amountRaw = findLabeledValue(lines, CBE_AMOUNT_LABELS)
    val amount = summary?.amount ?: amountRaw?.let(::parseAmountFromText) ?: findFirstAmountInLines(lines)
    val sender = summary?.sender ?: findLabeledValue(lines, CBE_SENDER_LABELS)
    val receiver = summary?.receiver ?: findLabeledValue(lines, CBE_RECEIVER_LABELS)
    val rawDate = summary?.dateText ?: findLabeledValue(lines, CBE_DATE_LABELS, skipMetadataDateLines = true)
    val dateText = rawDate?.takeUnless(::isPlaceholderBankDate)
    val finalId = summary?.transactionNumber ?: transactionNumber

    if (amount == null && status.isBlank()) return null
    return ProviderReceipt(
        transactionNumber = finalId,
        amount = amount,
        status = status.ifBlank { if (summary != null) "Completed" else "" },
        sender = sender,
        receiver = receiver,
        dateText = dateText
    )
}

/**
 * Falls back to scanning lines for obvious completion/success status words when no status label matches.
 */
private fun inferStatusKeyword(lines: List<String>): String {
    val joined = lines.joinToString(" ").lowercase(Locale.ROOT)
    return when {
        "completed" in joined -> "Completed"
        "successful" in joined -> "Successful"
        "success" in joined -> "Success"
        "pending" in joined -> "Pending"
        "failed" in joined -> "Failed"
        else -> ""
    }
}

/**
 * Extracts the first numeric ETB/Birr amount from a single labeled value string.
 */
private fun parseAmountFromText(raw: String): BigDecimal? {
    val match = NUMERIC_AMOUNT_REGEX.find(raw) ?: return null
    return match.groupValues[1].replace(",", "").toBigDecimalOrNull()
}

/**
 * Scans all lines for a currency-tagged amount (ETB / Birr) when no amount label matched directly.
 */
private fun findFirstAmountInLines(lines: List<String>): BigDecimal? {
    for (line in lines) {
        if (!line.contains("ETB", ignoreCase = true) && !line.contains("Birr", ignoreCase = true) && !line.contains("ብር")) {
            continue
        }
        val match = AMOUNT_VALUE_REGEX.find(line) ?: continue
        match.groupValues[1].replace(",", "").toBigDecimalOrNull()?.let { return it }
    }
    return null
}
