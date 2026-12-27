package com.example.domain.payment

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.zip.Inflater

private const val LOG_TAG = "PaymentCheck"
private const val CONNECT_TIMEOUT_MS = 10_000
private const val READ_TIMEOUT_MS = 10_000
private const val MAX_RESPONSE_BYTES = 500 * 1024
private const val MAX_REDIRECTS = 5
private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

private val VALID_TX_NUMBER_REGEX = Regex("^[A-Za-z0-9]{1,40}$")
private val CBE_SHORT_FT_REGEX = Regex("(?i)^FT[A-Z0-9]{8,14}$")
private val CBE_FULL_FT_WITH_SUFFIX_REGEX = Regex("(?i)^FT[A-Z0-9]{8,12}[0-9]{8}$")
private val PDF_STREAM_REGEX = Regex("(?s)stream\\r?\\n(.*?)\\r?\\nendstream")
private val PDF_LITERAL_STRING_REGEX = Regex("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)")
private val SCRIPT_STYLE_REGEX = Regex("(?is)<(script|style|noscript)[^>]*>.*?</\\1>")
private val BLOCK_TAG_REGEX = Regex("(?i)</?(br|p|div|tr|td|th|li|h[1-6]|table|section|article|header|footer)[^>]*>")
private val ANY_TAG_REGEX = Regex("(?s)<[^>]+>")
private val MULTI_SPACE_REGEX = Regex("[\\t\\x0B\\f\\r ]+")
private val AMOUNT_VALUE_REGEX = Regex("(?i)(?:ETB|Birr|ብር)?\\s*([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)\\s*(?:ETB|Birr|ብር)?")
private val NUMERIC_AMOUNT_REGEX = Regex("([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)")

/**
 * Single source of truth for official receipt hosts and URL templates.
 */
object ProviderHosts {
    const val TELEBIRR_HOST = "transactioninfo.ethiotelecom.et"
    const val TELEBIRR_RECEIPT_URL_TEMPLATE = "https://transactioninfo.ethiotelecom.et/receipt/{id}"

    const val CBE_RECEIPT_URL_TEMPLATE = "https://mbreciept.cbe.com.et/{id}"
    const val CBE_LEGACY_FT_URL_TEMPLATE = "https://apps.cbe.com.et:100/?id={id}"
    val ALLOWED_CBE_HOSTS: List<String> = listOf(
        "mbreciept.cbe.com.et",
        "apps.cbe.com.et"
    )

    val ALL_ALLOWED_HOSTS: List<String> = listOf(TELEBIRR_HOST) + ALLOWED_CBE_HOSTS
}

/**
 * Result of fetching a receipt directly from the provider's official web page.
 */
sealed interface FetchResult {
    data class Found(val receipt: ProviderReceipt) : FetchResult
    data object NotFound : FetchResult
    data class UnableToCheck(val message: String) : FetchResult
}

/**
 * Builds and validates the official HTTPS receipt URL for the given provider and transaction number.
 */
fun buildOfficialReceiptUrl(
    provider: PaymentProvider,
    transactionNumber: String,
    receiverAccountSuffix: String? = null
): String? {
    val cleanId = transactionNumber.trim()
    if (!VALID_TX_NUMBER_REGEX.matches(cleanId)) return null
    val suffixDigits = receiverAccountSuffix?.filter(Char::isDigit).orEmpty()
    return when (provider) {
        PaymentProvider.TELEBIRR -> ProviderHosts.TELEBIRR_RECEIPT_URL_TEMPLATE.replace("{id}", cleanId)
        PaymentProvider.CBE -> {
            val isLegacyFull = CBE_FULL_FT_WITH_SUFFIX_REGEX.matches(cleanId)
            val isShortFt = CBE_SHORT_FT_REGEX.matches(cleanId)
            when {
                isShortFt && suffixDigits.length == 8 -> {
                    ProviderHosts.CBE_LEGACY_FT_URL_TEMPLATE.replace("{id}", cleanId.uppercase(Locale.ROOT) + suffixDigits)
                }
                isLegacyFull -> {
                    ProviderHosts.CBE_LEGACY_FT_URL_TEMPLATE.replace("{id}", cleanId.uppercase(Locale.ROOT))
                }
                else -> ProviderHosts.CBE_RECEIPT_URL_TEMPLATE.replace("{id}", cleanId)
            }
        }
    }
}

/**
 * Returns true if the URL uses HTTPS/HTTP syntax and points strictly to an allow-listed official host.
 */
fun isAllowedOfficialHost(rawUrl: String): Boolean {
    return try {
        val candidate = rawUrl.trim()
        if (candidate.isEmpty()) return false
        val uri = URI(candidate)
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        if (scheme != "https" && scheme != "http") return false
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        ProviderHosts.ALL_ALLOWED_HOSTS.any { allowed -> host == allowed.lowercase(Locale.ROOT) }
    } catch (_: Exception) {
        false
    }
}

/**
 * Fetches and parses an official receipt page (HTML, JSON, or CBE PDF) with strict allow-list checks.
 */
suspend fun fetchProviderReceipt(
    provider: PaymentProvider,
    transactionNumber: String,
    receiverAccountSuffix: String? = null
): FetchResult = withContext(Dispatchers.IO) {
    val cleanId = transactionNumber.trim()
    if (!VALID_TX_NUMBER_REGEX.matches(cleanId)) {
        return@withContext FetchResult.UnableToCheck(
            "Transaction number must contain only letters and digits (up to 40 characters)."
        )
    }

    val cleanSuffix = receiverAccountSuffix?.filter(Char::isDigit).orEmpty()
    val isShortCbeFtWithoutSuffix = provider == PaymentProvider.CBE &&
        CBE_SHORT_FT_REGEX.matches(cleanId) &&
        cleanSuffix.length != 8

    val initialUrl = buildOfficialReceiptUrl(provider, cleanId, cleanSuffix)
        ?: return@withContext FetchResult.UnableToCheck("Could not build the official receipt URL.")

    var currentUrl = initialUrl
    var redirects = 0

    while (redirects <= MAX_REDIRECTS) {
        val parsedUri = try {
            URI(currentUrl)
        } catch (_: Exception) {
            return@withContext FetchResult.UnableToCheck("Invalid provider URL.")
        }

        // Enforce HTTPS only and strict allow-list host checking on every hop.
        if (parsedUri.scheme?.lowercase(Locale.ROOT) != "https" || !isAllowedOfficialHost(currentUrl)) {
            return@withContext FetchResult.UnableToCheck(
                "Blocked redirect to an unofficial or non-HTTPS website."
            )
        }

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/pdf,application/json,text/plain;q=0.9,*/*;q=0.8")
            }

            val code = connection.responseCode
            if (code in 300..399) {
                val location = connection.getHeaderField("Location")?.trim().orEmpty()
                if (location.isEmpty()) {
                    return@withContext FetchResult.UnableToCheck("Provider redirected without a target address.")
                }
                val nextUrl = try {
                    parsedUri.resolve(location).toString()
                } catch (_: Exception) {
                    return@withContext FetchResult.UnableToCheck("Provider returned an invalid redirect.")
                }
                val nextScheme = try {
                    URI(nextUrl).scheme?.lowercase(Locale.ROOT)
                } catch (_: Exception) {
                    null
                }
                if (nextScheme != "https" || !isAllowedOfficialHost(nextUrl)) {
                    return@withContext FetchResult.UnableToCheck(
                        "Blocked redirect to an unofficial website."
                    )
                }
                currentUrl = nextUrl
                redirects += 1
                continue
            }

            if (code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_GONE) {
                return@withContext FetchResult.NotFound
            }

            if (code !in 200..299) {
                return@withContext FetchResult.UnableToCheck("Provider page returned HTTP $code.")
            }

            val rawBytes = readLimitedBytes(connection)
                ?: return@withContext FetchResult.UnableToCheck("Provider response could not be read.")
            val contentType = connection.contentType?.lowercase(Locale.ROOT).orEmpty()
            val isPdf = contentType.contains("application/pdf") || startsWithPdfMagic(rawBytes)
            val utf8Text = if (isPdf) "" else rawBytes.toString(Charsets.UTF_8)
            val isJson = !isPdf && (contentType.contains("application/json") || utf8Text.trimStart().startsWith("{"))

            if (isJson) {
                val jsonReceipt = parseJsonReceipt(utf8Text, cleanId)
                if (BuildConfig.DEBUG) {
                    Log.d(LOG_TAG, "JSON response Provider=${provider.name} url=$currentUrl bytes=${rawBytes.size} parsed=${jsonReceipt != null}")
                }
                if (jsonReceipt != null) {
                    return@withContext FetchResult.Found(jsonReceipt)
                }
            }

            val lines = if (isPdf) {
                extractPdfTextLines(rawBytes)
            } else {
                htmlToPlainTextLines(utf8Text)
            }
            if (BuildConfig.DEBUG) {
                Log.d(
                    LOG_TAG,
                    "Provider=${provider.name} url=$currentUrl type='$contentType' pdf=$isPdf bytes=${rawBytes.size} lines=${lines.size}:\n${lines.take(80).joinToString("\n")}"
                )
            }

            val joinedLower = lines.joinToString(" ").lowercase(Locale.ROOT)
            if (looksLikeNotFoundPage(joinedLower)) {
                return@withContext FetchResult.NotFound
            }

            val receipt = when (provider) {
                PaymentProvider.TELEBIRR -> parseTelebirrPage(lines, cleanId)
                PaymentProvider.CBE -> parseCbePage(lines, cleanId)
            }

            return@withContext when {
                receipt != null -> FetchResult.Found(receipt)
                isShortCbeFtWithoutSuffix -> FetchResult.UnableToCheck(
                    "CBE FT references need the last 8 digits of the receiving account (or scan the receipt QR code)."
                )
                else -> FetchResult.UnableToCheck("The provider page could not be read")
            }
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(LOG_TAG, "Failed to fetch receipt for ${provider.name} $cleanId ($currentUrl)", e)
            }
            if (isShortCbeFtWithoutSuffix) {
                return@withContext FetchResult.UnableToCheck(
                    "CBE FT references need the last 8 digits of the receiving account (or scan the receipt QR code)."
                )
            }
            return@withContext FetchResult.UnableToCheck(
                "Could not reach the provider page. Check your internet connection and try again."
            )
        } finally {
            connection?.disconnect()
        }
    }

    FetchResult.UnableToCheck("Too many redirects from the provider page.")
}

/**
 * Reads up to MAX_RESPONSE_BYTES of raw bytes from an HTTP response stream.
 */
private fun readLimitedBytes(connection: HttpURLConnection): ByteArray? {
    val stream = connection.inputStream ?: return null
    return stream.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            val remaining = MAX_RESPONSE_BYTES - total
            if (remaining <= 0) break
            val toWrite = minOf(read, remaining)
            output.write(buffer, 0, toWrite)
            total += toWrite
            if (total >= MAX_RESPONSE_BYTES) break
        }
        output.toByteArray()
    }
}

/**
 * Checks whether raw response bytes begin with the standard PDF magic header (%PDF-).
 */
private fun startsWithPdfMagic(bytes: ByteArray): Boolean {
    if (bytes.size < 5) return false
    return bytes[0] == '%'.code.toByte() &&
        bytes[1] == 'P'.code.toByte() &&
        bytes[2] == 'D'.code.toByte() &&
        bytes[3] == 'F'.code.toByte() &&
        bytes[4] == '-'.code.toByte()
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
            if (cleaned.isNotEmpty() && cleaned.any { it.isLetterOrDigit() }) {
                fragments.add(cleaned)
            }
        }
    }

    if (fragments.isEmpty()) {
        for (lit in PDF_LITERAL_STRING_REGEX.findAll(rawLatin)) {
            val cleaned = unescapePdfString(lit.groupValues[1]).trim()
            if (cleaned.length >= 2 && cleaned.any { it.isLetterOrDigit() }) {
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
        while (!inflater.finished() && total < MAX_RESPONSE_BYTES) {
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
            when (val next = raw[i + 1]) {
                'n' -> { sb.append('\n'); i += 2 }
                'r' -> { sb.append(' '); i += 2 }
                't' -> { sb.append(' '); i += 2 }
                '(', ')', '\\' -> { sb.append(next); i += 2 }
                else -> { sb.append(next); i += 2 }
            }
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
        val obj = root.optJSONObject("data") ?: root.optJSONObject("receipt") ?: root
        val amountRaw = listOf("amount", "transferredAmount", "settledAmount", "totalAmount", "debitAmount")
            .firstNotNullOfOrNull { key ->
                obj.opt(key)?.toString()?.takeIf { it.isNotBlank() && it != "null" }
            }
        val amount = amountRaw?.let(::parseAmountFromText)
        val status = listOf("status", "transactionStatus", "paymentStatus", "state")
            .firstNotNullOfOrNull { key ->
                obj.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
            }
            .orEmpty()
        val sender = listOf("sender", "senderName", "payer", "payerName", "from")
            .firstNotNullOfOrNull { key ->
                obj.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
            }
        val receiver = listOf("receiver", "receiverName", "beneficiary", "creditedParty", "creditedPartyName", "to")
            .firstNotNullOfOrNull { key ->
                obj.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
            }
        val dateText = listOf("date", "paymentDate", "transactionDate", "timestamp")
            .firstNotNullOfOrNull { key ->
                obj.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
            }
        if (amount == null && status.isBlank()) return null
        ProviderReceipt(
            transactionNumber = transactionNumber,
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
 * Checks whether the stripped page explicitly says no receipt or transaction exists.
 */
private fun looksLikeNotFoundPage(lowerText: String): Boolean {
    val phrases = listOf(
        "no transaction found",
        "transaction not found",
        "receipt not found",
        "no record found",
        "invalid receipt",
        "invalid transaction",
        "does not exist",
        "not exist",
        "no data found",
        "unable to find"
    )
    return phrases.any { it in lowerText }
}

/**
 * Parses a stripped Telebirr receipt page using tolerant, case-insensitive label matching.
 * Adapt the label lists below after inspecting real Telebirr output in debug logs (tag "PaymentCheck").
 */
fun parseTelebirrPage(lines: List<String>, transactionNumber: String): ProviderReceipt? {
    val status = findLabeledValue(
        lines,
        listOf("transaction status", "payment status", "status", "የክፍያ ሁኔታ", "ሁኔታ")
    ).orEmpty().ifBlank { inferStatusKeyword(lines) }

    val amountRaw = findLabeledValue(
        lines,
        listOf("settled amount", "total amount", "total paid amount", "paid amount", "amount", "የገንዘብ መጠን", "መጠን")
    )
    val amount = amountRaw?.let(::parseAmountFromText) ?: findFirstAmountInLines(lines)

    val sender = findLabeledValue(
        lines,
        listOf("payer name", "payer", "sender", "from", "debited party", "ከፋይ")
    )
    val receiver = findLabeledValue(
        lines,
        listOf("credited party name", "credited party", "receiver name", "receiver", "beneficiary", "merchant", "to", "ተቀባይ")
    )
    val dateText = findLabeledValue(
        lines,
        listOf("payment date", "transaction date", "date & time", "date and time", "date", "ቀን")
    )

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
 * Parses a stripped CBE receipt page using tolerant, case-insensitive label matching.
 * Confirm these labels against a real CBE receipt page in debug logs (tag "PaymentCheck").
 */
fun parseCbePage(lines: List<String>, transactionNumber: String): ProviderReceipt? {
    val status = findLabeledValue(
        lines,
        listOf("transaction status", "payment status", "status", "state")
    ).orEmpty().ifBlank { inferStatusKeyword(lines) }

    val amountRaw = findLabeledValue(
        lines,
        listOf("transferred amount", "total amount debited", "total amount", "amount debited", "amount", "debit amount")
    )
    val amount = amountRaw?.let(::parseAmountFromText) ?: findFirstAmountInLines(lines)

    val sender = findLabeledValue(
        lines,
        listOf("payer", "payer name", "sender", "account holder", "debited account", "from")
    )
    val receiver = findLabeledValue(
        lines,
        listOf("receiver", "receiver name", "beneficiary", "credited party", "credited account", "to")
    )
    val dateText = findLabeledValue(
        lines,
        listOf("payment date & time", "payment date", "transaction date", "value date", "date")
    )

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
 * Searches lines for any matching label and returns either the remainder of that line or the next line.
 */
private fun findLabeledValue(lines: List<String>, labels: List<String>): String? {
    for (index in lines.indices) {
        val line = lines[index]
        val lower = line.lowercase(Locale.ROOT)
        for (label in labels) {
            val lowerLabel = label.lowercase(Locale.ROOT)
            val matchIndex = lower.indexOf(lowerLabel)
            if (matchIndex < 0) continue

            // Avoid matching short labels like "to" inside unrelated words like "total" or "customer".
            if (lowerLabel.length <= 4) {
                val beforeOk = matchIndex == 0 || !lower[matchIndex - 1].isLetterOrDigit()
                val afterIdx = matchIndex + lowerLabel.length
                val afterOk = afterIdx >= lower.length || !lower[afterIdx].isLetterOrDigit()
                if (!beforeOk || !afterOk) continue
            }

            val after = line.substring(matchIndex + lowerLabel.length)
                .trimStart(' ', ':', '-', '–', '|', '\t')
                .trim()
            if (after.isNotEmpty() && after.lowercase(Locale.ROOT) != lowerLabel) {
                return after
            }
            if (index + 1 < lines.size) {
                val nextLine = lines[index + 1].trim()
                if (nextLine.isNotEmpty()) return nextLine
            }
        }
    }
    return null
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
    val normalized = match.groupValues[1].replace(",", "")
    return normalized.toBigDecimalOrNull()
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
        val candidate = match.groupValues[1].replace(",", "").toBigDecimalOrNull()
        if (candidate != null) return candidate
    }
    return null
}
