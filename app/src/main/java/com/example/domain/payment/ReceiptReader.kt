package com.example.domain.payment

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.net.URI
import java.net.URLDecoder
import java.util.Locale
import kotlin.coroutines.resume

private const val MAX_DECODED_DIMENSION_PX = 2000

// Tunable provider-detection regexes.
private val TELEBIRR_PROVIDER_REGEX = Regex("(?i)\\b(?:telebirr|ethio\\s*telecom)\\b")
private val CBE_PROVIDER_REGEX = Regex("(?i)\\b(?:commercial\\s+bank\\s+of\\s+ethiopia|cbe)\\b")

// Tunable URL extraction regex (catches http/https links embedded in QR or OCR text).
private val URL_IN_TEXT_REGEX = Regex("https?://[^\\s<>\"'\\)]+", RegexOption.IGNORE_CASE)
// Catches official Telebirr/CBE URLs even when OCR drops the "https://" scheme.
private val SCHEMELESS_OFFICIAL_URL_REGEX = Regex(
    "(?i)(?<!//)\\b(?:transactioninfo\\.ethiotelecom\\.et|mbreciept\\.cbe\\.com\\.et|apps\\.cbe\\.com\\.et(?::100)?)/[^\\s<>\"'\\)]+"
)

// Tunable transaction number regexes near receipt/transaction/reference labels.
private val TELEBIRR_LABELED_TX_REGEX = Regex(
    "(?i)(?:transaction\\s*(?:number|no\\.?|id|ref)?|receipt\\s*(?:no\\.?|number)?|reference\\s*(?:no\\.?|number)?|txn\\s*(?:id|no\\.?))\\s*[:#\\-]?\\s*([A-Z0-9]{10})\\b"
)
private val TELEBIRR_BARE_TX_REGEX = Regex("\\b([A-Z0-9]{10})\\b")

private val CBE_LABELED_TX_REGEX = Regex(
    "(?i)(?:transaction\\s*(?:number|no\\.?|id|ref)?|receipt\\s*(?:no\\.?|number)?|reference\\s*(?:no\\.?|number)?|ft\\s*(?:no\\.?|number)?)\\s*[:#\\-]?\\s*(FT[A-Z0-9]{6,22})\\b"
)
private val CBE_BARE_TX_REGEX = Regex("(?i)\\b(FT[A-Z0-9]{6,22})\\b")
private val CBE_RECEIPT_ID_REGEX = Regex("^[A-Za-z0-9_-]{6,64}$")

// Query parameter names checked when extracting a transaction ID from an official receipt URL.
private val TX_QUERY_PARAM_KEYS = setOf("transactionno", "id", "ref", "reference")

// Tunable amount regexes for ETB / Birr values (supports "-33,008.00 (ETB)").
private val AMOUNT_SUFFIX_REGEX = Regex(
    "(?i)(?:^|[\\s\\-−(])([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)\\s*\\(?\\s*(?:ETB|Birr|ብር)\\s*\\)?(?![A-Za-z])"
)
private val AMOUNT_PREFIX_REGEX = Regex("(?i)\\b(?:ETB|Birr|ብር)\\s*([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)\\b")
private val CLEAN_NUMBER_REGEX = Regex("^([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)$")

// Tunable CBE Transaction Summary sentence regex (works across OCR line breaks and older receipts without "has been").
private val CBE_SUMMARY_REGEX = Regex(
    "(?i)(?:ETB|Birr)\\s*([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)\\s+(?:has\\s+been\\s+)?debited\\s+from\\s+(.+?)\\s+for\\s+(.+?)\\s+on\\s+(.+?)\\s+with\\s+transaction\\s+id\\s*[:#\\-]?\\s*(FT[A-Z0-9]{6,22})"
)
private val CBE_ACCOUNT_TAG_REGEX = Regex("(?i)[\\s\\-]+(?:ETB|ACC(?:OUNT)?)[\\-\\s]*\\d{3,}\\s*$")

// Tunable total-debited and fee regexes for internal receipt consistency checks.
private val AMOUNT_TOKEN = "(?:[0-9]{1,3}(?:,[0-9]{2,3})+(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)"
private val TOTAL_DEBITED_PREFIX_REGEX = Regex(
    "(?i)total\\s+(?:amount\\s+)?debited\\s*[:\\-]?\\s*(?:ETB|Birr|ብር)\\s*($AMOUNT_TOKEN)"
)
private val TOTAL_DEBITED_SUFFIX_REGEX = Regex(
    "(?i)total\\s+(?:amount\\s+)?debited\\s*[:\\-]?\\s*($AMOUNT_TOKEN)\\s*(?:ETB|Birr|ብር)"
)
private val SERVICE_OR_COMMISSION_FEE_REGEX = Regex(
    "(?i)(?:service\\s+charge|commission)(?:\\s*\\([^)]*\\))?\\s*(?:of|:)?\\s*(?:ETB|Birr|ብር)\\s*($AMOUNT_TOKEN)"
)
private val VAT_FEE_REGEX = Regex(
    "(?i)\\bvat(?:\\s*\\([^)]*\\))?\\s*(?:of|:)?\\s*(?:ETB|Birr|ብር)\\s*($AMOUNT_TOKEN)"
)
private val DISASTER_FEE_REGEX = Regex(
    "(?i)disaster\\s+recovery(?:\\s*\\([^)]*\\))?\\s*(?:of|:)?\\s*(?:ETB|Birr|ብር)\\s*($AMOUNT_TOKEN)"
)

// Tunable receiver/sender/date labels for best-effort OCR extraction.
private val RECEIVER_LABELS = listOf("transaction to", "credited party name", "credited party", "receiver name", "receiver", "beneficiary", "merchant", "to")
private val SENDER_LABELS = listOf("payer name", "payer", "sender", "debited party", "from")
private val DATE_LABELS = listOf("transaction time", "payment date", "transaction date", "date & time", "date and time", "date")

/**
 * Checks whether a URL points to one of the allow-listed official Telebirr or CBE receipt hosts.
 */
fun looksLikeOfficialHost(url: String): Boolean = isAllowedOfficialHost(url)

/**
 * Creates a QR-code-only ML Kit scanner client for live camera analysis.
 * Caller must invoke close() when done.
 */
fun createReceiptQrScanner(): BarcodeScanner {
    val options = BarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
        .build()
    return BarcodeScanning.getClient(options)
}

/**
 * Reads a receipt image on-device using ML Kit QR barcode scanning and Latin text recognition.
 * Never uploads or stores the image.
 */
suspend fun readReceiptImage(context: Context, uri: Uri): ReceiptReadResult = withContext(Dispatchers.IO) {
    val bitmap = decodeSampledBitmap(context, uri, MAX_DECODED_DIMENSION_PX)
        ?: return@withContext ReceiptReadResult(
            ocrText = "",
            qrValues = emptyList(),
            detectedProvider = null,
            claims = ReceiptClaims()
        )
    try {
        readReceiptBitmap(bitmap, rotationDegrees = 0)
    } finally {
        if (!bitmap.isRecycled) {
            bitmap.recycle()
        }
    }
}

/**
 * Reads an in-memory receipt Bitmap on-device using ML Kit QR scanning (with upscaled retry) and Latin OCR.
 * Does not recycle the caller's bitmap and never stores or uploads the image.
 */
suspend fun readReceiptBitmap(
    bitmap: Bitmap,
    rotationDegrees: Int = 0
): ReceiptReadResult = withContext(Dispatchers.IO) {
    val image = InputImage.fromBitmap(bitmap, rotationDegrees)
    var qrValues = scanQrCodes(image)
    if (qrValues.isEmpty()) {
        qrValues = retryQrWithUpscale(bitmap, rotationDegrees)
    }
    val ocrText = recognizeLatinText(image)
    parseReceiptText(ocrText = ocrText, qrValues = qrValues)
}

/**
 * Retries QR detection on an upscaled copy of the receipt bitmap to catch small or blurry QR codes.
 */
private suspend fun retryQrWithUpscale(source: Bitmap, rotationDegrees: Int): List<String> {
    val longest = maxOf(source.width, source.height)
    if (longest <= 0 || longest >= 2400) return emptyList()
    val scale = minOf(2f, 2400f / longest.toFloat())
    if (scale <= 1.15f) return emptyList()
    val targetW = (source.width * scale).toInt().coerceAtLeast(1)
    val targetH = (source.height * scale).toInt().coerceAtLeast(1)
    val upscaled = try {
        Bitmap.createScaledBitmap(source, targetW, targetH, true)
    } catch (_: OutOfMemoryError) {
        return emptyList()
    }
    return try {
        scanQrCodes(InputImage.fromBitmap(upscaled, rotationDegrees))
    } finally {
        if (upscaled !== source && !upscaled.isRecycled) {
            upscaled.recycle()
        }
    }
}

/**
 * Parses raw OCR text and QR values (or a pasted link/number) into structured receipt claims.
 */
fun parseReceiptText(
    ocrText: String,
    qrValues: List<String> = emptyList()
): ReceiptReadResult {
    val schemelessUrls = SCHEMELESS_OFFICIAL_URL_REGEX.findAll(ocrText)
        .map { "https://${it.value.trim()}" }
        .toList()
    val allUrls = (qrValues + URL_IN_TEXT_REGEX.findAll(ocrText).map { it.value }.toList() + schemelessUrls)
        .map { it.trim() }
        .filter { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
        .distinct()

    val unofficialUrls = allUrls.filterNot(::looksLikeOfficialHost)
    val officialUrls = allUrls.filter(::looksLikeOfficialHost)
    val preferredOfficialUrl = officialUrls.firstOrNull()

    val detectedProvider = detectProvider(ocrText, officialUrls)
    val txNumber = extractTransactionNumber(
        ocrText = ocrText,
        qrValues = qrValues + schemelessUrls,
        providerHint = detectedProvider
    )
    val cbeSummary = parseCbeSummarySentence(ocrText)
    val amount = cbeSummary?.amount ?: extractAmount(ocrText)
    val totalDebitedAmount = extractTotalDebitedAmount(ocrText)
    val totalFeesAmount = extractParsedFeesTotal(ocrText)
    val receiverText = cbeSummary?.receiver ?: extractLineValueAfterLabels(ocrText, RECEIVER_LABELS)
    val senderText = cbeSummary?.sender ?: extractLineValueAfterLabels(ocrText, SENDER_LABELS)
    val dateText = cbeSummary?.dateText ?: extractLineValueAfterLabels(ocrText, DATE_LABELS, skipMetadataDateLines = true)
    val ocrTxOnly = cbeSummary?.transactionNumber
        ?: extractOcrOnlyTransactionNumber(ocrText, detectedProvider)
    val finalTx = txNumber ?: cbeSummary?.transactionNumber

    return ReceiptReadResult(
        ocrText = ocrText,
        qrValues = qrValues,
        detectedProvider = detectedProvider,
        claims = ReceiptClaims(
            provider = detectedProvider,
            transactionNumber = finalTx,
            amount = amount,
            receiverText = receiverText,
            senderText = senderText,
            dateText = dateText,
            totalDebitedAmount = totalDebitedAmount,
            totalFeesAmount = totalFeesAmount,
            ocrTransactionNumber = ocrTxOnly
        ),
        unofficialUrls = unofficialUrls,
        officialReceiptUrl = preferredOfficialUrl
    )
}

/**
 * Detects whether the receipt text or official link belongs to Telebirr or CBE.
 * Also recognizes the Telebirr app receipt layout when the brand name is omitted from the screenshot.
 */
fun detectProvider(text: String, officialUrls: List<String> = emptyList()): PaymentProvider? {
    for (url in officialUrls) {
        val host = extractHost(url) ?: continue
        if (host == ProviderHosts.TELEBIRR_HOST.lowercase(Locale.ROOT)) return PaymentProvider.TELEBIRR
        if (ProviderHosts.ALLOWED_CBE_HOSTS.any { it.lowercase(Locale.ROOT) == host }) return PaymentProvider.CBE
    }
    val lower = text.lowercase(Locale.ROOT)
    val looksLikeTelebirrLayout = ("transaction time" in lower && ("transaction to" in lower || "transaction type" in lower)) ||
        ("transaction number" in lower && "(etb)" in lower)
    return when {
        TELEBIRR_PROVIDER_REGEX.containsMatchIn(text) -> PaymentProvider.TELEBIRR
        CBE_PROVIDER_REGEX.containsMatchIn(text) -> PaymentProvider.CBE
        "has been debited from" in lower && "ft" in lower -> PaymentProvider.CBE
        looksLikeTelebirrLayout -> PaymentProvider.TELEBIRR
        else -> null
    }
}

/**
 * Holds structured fields extracted from a CBE "Transaction Summary" paragraph.
 */
internal data class CbeSummaryFields(
    val amount: BigDecimal?,
    val sender: String?,
    val receiver: String?,
    val dateText: String?,
    val transactionNumber: String?
)

/**
 * Extracts amount, sender, receiver, date, and FT reference from CBE's narrative summary text.
 */
internal fun parseCbeSummarySentence(ocrText: String): CbeSummaryFields? {
    val collapsed = ocrText.replace(Regex("\\s+"), " ").trim()
    val match = CBE_SUMMARY_REGEX.find(collapsed) ?: return null
    val amount = normalizeAmountString(match.groupValues[1])
    val sender = cleanCbePartyName(match.groupValues[2])
    val receiver = cleanCbePartyName(match.groupValues[3])
    val dateText = match.groupValues[4].trim().ifEmpty { null }
    val txId = match.groupValues[5].trim().uppercase(Locale.ROOT).ifEmpty { null }
    return CbeSummaryFields(
        amount = amount,
        sender = sender,
        receiver = receiver,
        dateText = dateText,
        transactionNumber = txId
    )
}

/**
 * Strips trailing masked account suffixes like "ETB-0376" from a CBE sender or receiver name.
 */
private fun cleanCbePartyName(raw: String): String? {
    val cleaned = raw.trim().replace(CBE_ACCOUNT_TAG_REGEX, "").trim()
    return cleaned.ifEmpty { null }
}

/**
 * Extracts a transaction number from allowed QR/link URLs first, then labeled OCR regexes, then bare tokens.
 */
fun extractTransactionNumber(
    ocrText: String,
    qrValues: List<String> = emptyList(),
    providerHint: PaymentProvider? = null
): String? {
    // (a) Check QR values and schemeless links that are URLs on an allowed host.
    for (qr in qrValues) {
        val normalized = normalizeOfficialUrlCandidate(qr)
        if (looksLikeOfficialHost(normalized)) {
            extractTransactionNumberFromUrl(normalized)?.let { return it }
        }
    }
    // Also check any official URL pasted directly inside the text.
    for (match in URL_IN_TEXT_REGEX.findAll(ocrText)) {
        val url = match.value
        if (looksLikeOfficialHost(url)) {
            extractTransactionNumberFromUrl(url)?.let { return it }
        }
    }
    for (match in SCHEMELESS_OFFICIAL_URL_REGEX.findAll(ocrText)) {
        val url = "https://${match.value.trim()}"
        if (looksLikeOfficialHost(url)) {
            extractTransactionNumberFromUrl(url)?.let { return it }
        }
    }

    // (b) Check labeled regex patterns for the detected provider (or both if unknown).
    if (providerHint == PaymentProvider.CBE) {
        CBE_LABELED_TX_REGEX.find(ocrText)?.groupValues?.get(1)?.let { return it.uppercase(Locale.ROOT) }
        CBE_BARE_TX_REGEX.find(ocrText)?.groupValues?.get(1)?.let { return it.uppercase(Locale.ROOT) }
    } else if (providerHint == PaymentProvider.TELEBIRR) {
        TELEBIRR_LABELED_TX_REGEX.find(ocrText)?.groupValues?.get(1)?.let { return it.uppercase(Locale.ROOT) }
        findLikelyTelebirrToken(ocrText)?.let { return it }
    } else {
        CBE_LABELED_TX_REGEX.find(ocrText)?.groupValues?.get(1)?.let { return it.uppercase(Locale.ROOT) }
        TELEBIRR_LABELED_TX_REGEX.find(ocrText)?.groupValues?.get(1)?.let { return it.uppercase(Locale.ROOT) }
        CBE_BARE_TX_REGEX.find(ocrText)?.groupValues?.get(1)?.let { return it.uppercase(Locale.ROOT) }
        findLikelyTelebirrToken(ocrText)?.let { return it }
    }

    // (c) Check a bare pasted CBE Receipt ID (hyphens allowed, 6-64 chars, not a plain word or FT ref).
    val trimmedAll = ocrText.trim()
    if (
        (providerHint == PaymentProvider.CBE || providerHint == null) &&
        CBE_RECEIPT_ID_REGEX.matches(trimmedAll) &&
        (trimmedAll.contains('-') || trimmedAll.contains('_') || trimmedAll.any(Char::isDigit))
    ) {
        return trimmedAll
    }

    return null
}

/**
 * Prepends https:// to a schemeless official host link so URI parsing succeeds consistently.
 */
private fun normalizeOfficialUrlCandidate(raw: String): String {
    val trimmed = raw.trim()
    return if (
        !trimmed.startsWith("http://", ignoreCase = true) &&
        !trimmed.startsWith("https://", ignoreCase = true) &&
        SCHEMELESS_OFFICIAL_URL_REGEX.matches(trimmed)
    ) {
        "https://$trimmed"
    } else {
        trimmed
    }
}

/**
 * Extracts a transaction ID from an official receipt URL via query parameters or the last path segment.
 */
fun extractTransactionNumberFromUrl(url: String): String? {
    if (!looksLikeOfficialHost(url)) return null
    return try {
        val uri = URI(url.trim())
        val query = uri.rawQuery
        if (!query.isNullOrBlank()) {
            for (pair in query.split('&')) {
                val parts = pair.split('=', limit = 2)
                if (parts.size != 2) continue
                val key = URLDecoder.decode(parts[0], "UTF-8").lowercase(Locale.ROOT)
                if (key in TX_QUERY_PARAM_KEYS) {
                    val value = URLDecoder.decode(parts[1], "UTF-8").trim()
                    if (value.isNotEmpty() && CBE_RECEIPT_ID_REGEX.matches(value)) {
                        return value
                    }
                }
            }
        }
        val lastSegment = uri.path
            ?.trimEnd('/')
            ?.substringAfterLast('/')
            ?.trim()
            .orEmpty()
        if (
            lastSegment.isNotEmpty() &&
            lastSegment.lowercase(Locale.ROOT) != "receipt" &&
            CBE_RECEIPT_ID_REGEX.matches(lastSegment)
        ) {
            lastSegment
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }
}

/**
 * Finds the first 10-character alphanumeric token containing at least one digit (avoids plain words).
 */
private fun findLikelyTelebirrToken(text: String): String? {
    val upper = text.uppercase(Locale.ROOT)
    return TELEBIRR_BARE_TX_REGEX.findAll(upper)
        .map { it.groupValues[1] }
        .firstOrNull { token -> token.any(Char::isDigit) }
}

/**
 * Finds the first ETB or Birr amount in the text and normalizes it to a BigDecimal.
 */
fun extractAmount(text: String): BigDecimal? {
    AMOUNT_SUFFIX_REGEX.find(text)?.groupValues?.get(1)?.let { return normalizeAmountString(it) }
    AMOUNT_PREFIX_REGEX.find(text)?.groupValues?.get(1)?.let { return normalizeAmountString(it) }
    return null
}

/**
 * Extracts a "Total Amount Debited" value from receipt OCR text for internal consistency checking.
 */
internal fun extractTotalDebitedAmount(text: String): BigDecimal? {
    TOTAL_DEBITED_PREFIX_REGEX.find(text)?.groupValues?.get(1)?.let { return normalizeAmountString(it) }
    TOTAL_DEBITED_SUFFIX_REGEX.find(text)?.groupValues?.get(1)?.let { return normalizeAmountString(it) }
    return null
}

/**
 * Sums explicitly stated fee lines (service charge / commission, VAT, disaster recovery) when present.
 */
internal fun extractParsedFeesTotal(text: String): BigDecimal? {
    var total = BigDecimal.ZERO
    var foundAny = false
    listOf(SERVICE_OR_COMMISSION_FEE_REGEX, VAT_FEE_REGEX, DISASTER_FEE_REGEX).forEach { regex ->
        regex.find(text)?.groupValues?.get(1)?.let(::normalizeAmountString)?.let { fee ->
            total = total.add(fee)
            foundAny = true
        }
    }
    return if (foundAny) total else null
}

/**
 * Extracts a transaction ID strictly from printed OCR text (ignoring QR URLs) to cross-check against QR codes.
 */
private fun extractOcrOnlyTransactionNumber(
    ocrText: String,
    providerHint: PaymentProvider?
): String? {
    if (ocrText.isBlank()) return null
    return when (providerHint) {
        PaymentProvider.CBE -> CBE_LABELED_TX_REGEX.find(ocrText)?.groupValues?.get(1)?.uppercase(Locale.ROOT)
            ?: CBE_BARE_TX_REGEX.find(ocrText)?.groupValues?.get(1)?.uppercase(Locale.ROOT)
        PaymentProvider.TELEBIRR -> TELEBIRR_LABELED_TX_REGEX.find(ocrText)?.groupValues?.get(1)?.uppercase(Locale.ROOT)
            ?: findLikelyTelebirrToken(ocrText)
        null -> CBE_LABELED_TX_REGEX.find(ocrText)?.groupValues?.get(1)?.uppercase(Locale.ROOT)
            ?: TELEBIRR_LABELED_TX_REGEX.find(ocrText)?.groupValues?.get(1)?.uppercase(Locale.ROOT)
            ?: CBE_BARE_TX_REGEX.find(ocrText)?.groupValues?.get(1)?.uppercase(Locale.ROOT)
    }
}

/**
 * Normalizes a formatted amount string such as "1,250.00" or "1,250.00 ETB" into a BigDecimal.
 */
fun normalizeAmountString(raw: String): BigDecimal? {
    val cleaned = raw
        .replace(Regex("(?i)(ETB|Birr|ብር)"), "")
        .trim()
    if (!CLEAN_NUMBER_REGEX.matches(cleaned)) return null
    return cleaned.replace(",", "").toBigDecimalOrNull()
}

/**
 * Finds a best-effort value immediately after or on the line following the highest-priority matching label.
 */
private fun extractLineValueAfterLabels(
    text: String,
    labels: List<String>,
    skipMetadataDateLines: Boolean = false
): String? {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    return findLabeledValue(lines, labels, skipMetadataDateLines = skipMetadataDateLines)
}

/**
 * Returns the lowercase host name from a URL string, or null if malformed.
 */
private fun extractHost(url: String): String? {
    return try {
        URI(url.trim()).host?.lowercase(Locale.ROOT)?.trimEnd('.')
    } catch (_: Exception) {
        null
    }
}

/**
 * Decodes a content URI into a memory-safe Bitmap whose longest side is at most maxDimensionPx.
 */
private fun decodeSampledBitmap(context: Context, uri: Uri, maxDimensionPx: Int): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null

        var sampleSize = 1
        while (longest / sampleSize > maxDimensionPx) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    } catch (_: Exception) {
        null
    }
}

/**
 * Runs on-device ML Kit QR-code-only barcode scanning on the provided InputImage.
 */
private suspend fun scanQrCodes(image: InputImage): List<String> = suspendCancellableCoroutine { cont ->
    val options = BarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
        .build()
    val scanner = BarcodeScanning.getClient(options)
    scanner.process(image)
        .addOnSuccessListener { barcodes ->
            val values = barcodes.mapNotNull { it.rawValue?.trim() }.filter { it.isNotEmpty() }
            scanner.close()
            if (cont.isActive) cont.resume(values)
        }
        .addOnFailureListener {
            scanner.close()
            if (cont.isActive) cont.resume(emptyList())
        }
}

/**
 * Runs on-device ML Kit Latin text recognition on the provided Bitmap.
 */
suspend fun recognizeTextFromBitmap(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
    recognizeLatinText(InputImage.fromBitmap(bitmap, 0))
}

/**
 * Runs on-device ML Kit Latin text recognition on the provided InputImage.
 */
private suspend fun recognizeLatinText(image: InputImage): String = suspendCancellableCoroutine { cont ->
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    recognizer.process(image)
        .addOnSuccessListener { result ->
            recognizer.close()
            if (cont.isActive) cont.resume(result.text.orEmpty())
        }
        .addOnFailureListener {
            recognizer.close()
            if (cont.isActive) cont.resume("")
        }
}
