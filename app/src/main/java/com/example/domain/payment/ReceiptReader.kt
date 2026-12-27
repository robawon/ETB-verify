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
private val CBE_COMBINED_FT_SUFFIX_REGEX = Regex("(?i)^FT[A-Z0-9]{8,12}([0-9]{8})$")

// Tunable account number regexes used to auto-read the receiver's last 8 digits on CBE receipts.
private val RECEIVER_ACCOUNT_LABEL_REGEX = Regex(
    "(?i)(?:credited\\s+account|receiver\\s*(?:account|acc\\.?)|beneficiary\\s*(?:account|acc\\.?)|recipient\\s*(?:account|acc\\.?)|to\\s*(?:account|acc\\.?))\\s*(?:no\\.?|number|#)?\\s*[:\\-]?\\s*([0-9*xX\\s\\-]{8,24})"
)
private val ANY_ACCOUNT_LABEL_REGEX = Regex(
    "(?i)(?:account\\s*(?:no\\.?|number|#)?|acc\\.?\\s*(?:no\\.?)?)\\s*[:\\-]?\\s*([0-9*xX]{8,20})"
)
private val CBE_FULL_ACCOUNT_REGEX = Regex("\\b(1000[0-9]{8,10}|[0-9]{11,16})\\b")

// Query parameter names checked when extracting a transaction ID from an official receipt URL.
private val TX_QUERY_PARAM_KEYS = setOf("transactionno", "id", "ref", "reference")

// Tunable amount regexes for ETB / Birr values.
private val AMOUNT_SUFFIX_REGEX = Regex("(?i)\\b([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)\\s*(?:ETB|Birr|ብር)\\b")
private val AMOUNT_PREFIX_REGEX = Regex("(?i)\\b(?:ETB|Birr|ብር)\\s*([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)\\b")
private val CLEAN_NUMBER_REGEX = Regex("^([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)$")

// Tunable receiver/sender/date labels for best-effort OCR extraction.
private val RECEIVER_LABELS = listOf("credited party name", "credited party", "receiver name", "receiver", "beneficiary", "merchant", "to")
private val SENDER_LABELS = listOf("payer name", "payer", "sender", "debited party", "from")
private val DATE_LABELS = listOf("payment date", "transaction date", "date & time", "date and time", "date")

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
 * Reads an in-memory receipt Bitmap on-device using ML Kit QR scanning and Latin text recognition.
 * Does not recycle the caller's bitmap and never stores or uploads the image.
 */
suspend fun readReceiptBitmap(
    bitmap: Bitmap,
    rotationDegrees: Int = 0
): ReceiptReadResult = withContext(Dispatchers.IO) {
    val image = InputImage.fromBitmap(bitmap, rotationDegrees)
    val qrValues = scanQrCodes(image)
    val ocrText = recognizeLatinText(image)
    parseReceiptText(ocrText = ocrText, qrValues = qrValues)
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

    val detectedProvider = detectProvider(ocrText, officialUrls)
    val txNumber = extractTransactionNumber(
        ocrText = ocrText,
        qrValues = qrValues + schemelessUrls,
        providerHint = detectedProvider
    )
    val amount = extractAmount(ocrText)
    val receiverText = extractLineValueAfterLabels(ocrText, RECEIVER_LABELS)
    val senderText = extractLineValueAfterLabels(ocrText, SENDER_LABELS)
    val dateText = extractLineValueAfterLabels(ocrText, DATE_LABELS)
    val receiverAccountSuffix = extractReceiverAccountSuffix(
        ocrText = ocrText,
        txNumber = txNumber,
        providerHint = detectedProvider
    )

    return ReceiptReadResult(
        ocrText = ocrText,
        qrValues = qrValues,
        detectedProvider = detectedProvider,
        claims = ReceiptClaims(
            provider = detectedProvider,
            transactionNumber = txNumber,
            amount = amount,
            receiverText = receiverText,
            senderText = senderText,
            dateText = dateText,
            receiverAccountSuffix = receiverAccountSuffix
        ),
        unofficialUrls = unofficialUrls
    )
}

/**
 * Detects whether the receipt text or official link belongs to Telebirr or CBE.
 */
fun detectProvider(text: String, officialUrls: List<String> = emptyList()): PaymentProvider? {
    for (url in officialUrls) {
        val host = extractHost(url) ?: continue
        if (host == ProviderHosts.TELEBIRR_HOST.lowercase(Locale.ROOT)) return PaymentProvider.TELEBIRR
        if (ProviderHosts.ALLOWED_CBE_HOSTS.any { it.lowercase(Locale.ROOT) == host }) return PaymentProvider.CBE
    }
    return when {
        TELEBIRR_PROVIDER_REGEX.containsMatchIn(text) -> PaymentProvider.TELEBIRR
        CBE_PROVIDER_REGEX.containsMatchIn(text) -> PaymentProvider.CBE
        else -> null
    }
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

    return null
}

/**
 * Extracts a receiver's last 8 account digits on-device from a combined CBE FT ID or OCR receipt text.
 */
fun extractReceiverAccountSuffix(
    ocrText: String,
    txNumber: String? = null,
    providerHint: PaymentProvider? = null
): String? {
    if (providerHint == PaymentProvider.TELEBIRR) return null

    // (a) Combined FT + 8 digits already embedded in the transaction number.
    if (!txNumber.isNullOrBlank()) {
        CBE_COMBINED_FT_SUFFIX_REGEX.find(txNumber.trim())?.groupValues?.get(1)?.let { return it }
    }

    // (b) Explicitly labeled receiver / credited / beneficiary account line.
    RECEIVER_ACCOUNT_LABEL_REGEX.find(ocrText)?.groupValues?.get(1)?.let { raw ->
        extractTrailingEightDigits(raw)?.let { return it }
    }

    // (c) Any "Account" line with >= 8 visible trailing digits; prefer the last (receiver) account.
    val labeledAccounts = ANY_ACCOUNT_LABEL_REGEX.findAll(ocrText)
        .mapNotNull { extractTrailingEightDigits(it.groupValues[1]) }
        .toList()
    if (labeledAccounts.isNotEmpty()) {
        return labeledAccounts.last()
    }

    // (d) Bare CBE-style 11–16 digit account numbers; skip transaction IDs and prefer the receiver (last).
    if (providerHint == PaymentProvider.CBE || ocrText.contains("FT", ignoreCase = true)) {
        val bareAccounts = CBE_FULL_ACCOUNT_REGEX.findAll(ocrText)
            .map { it.groupValues[1] }
            .filter { candidate ->
                txNumber == null || !txNumber.contains(candidate, ignoreCase = true)
            }
            .toList()
        if (bareAccounts.isNotEmpty()) {
            return bareAccounts.last().takeLast(8)
        }
    }

    return null
}

/**
 * Extracts the trailing 8 visible digits of an account string only when no mask sits inside those 8 digits.
 */
private fun extractTrailingEightDigits(raw: String): String? {
    val compact = raw.replace(Regex("[\\s\\-]"), "")
    val trailingDigits = compact.takeLastWhile(Char::isDigit)
    return if (trailingDigits.length >= 8) trailingDigits.takeLast(8) else null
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
                    if (value.isNotEmpty() && value.all { it.isLetterOrDigit() } && value.length <= 40) {
                        return value.uppercase(Locale.ROOT)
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
            lastSegment.all { it.isLetterOrDigit() } &&
            lastSegment.length <= 40
        ) {
            lastSegment.uppercase(Locale.ROOT)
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
 * Finds a best-effort value immediately after or on the line following any of the given labels.
 */
private fun extractLineValueAfterLabels(text: String, labels: List<String>): String? {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    for (i in lines.indices) {
        val line = lines[i]
        val lower = line.lowercase(Locale.ROOT)
        for (label in labels) {
            val idx = lower.indexOf(label)
            if (idx < 0) continue
            if (label.length <= 4) {
                val beforeOk = idx == 0 || !lower[idx - 1].isLetterOrDigit()
                val afterIdx = idx + label.length
                val afterOk = afterIdx >= lower.length || !lower[afterIdx].isLetterOrDigit()
                if (!beforeOk || !afterOk) continue
            }
            val remainder = line.substring(idx + label.length)
                .trimStart(' ', ':', '-', '–', '\t')
                .trim()
            if (remainder.isNotEmpty() && remainder.lowercase(Locale.ROOT) != label) {
                return remainder
            }
            if (i + 1 < lines.size) {
                return lines[i + 1]
            }
        }
    }
    return null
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
