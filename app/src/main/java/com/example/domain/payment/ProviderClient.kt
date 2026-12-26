package com.example.domain.payment

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

private const val LOG_TAG = "PaymentCheck"
private const val CONNECT_TIMEOUT_MS = 10_000
private const val READ_TIMEOUT_MS = 10_000
private const val MAX_RESPONSE_BYTES = 500 * 1024
private const val MAX_REDIRECTS = 5
private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

private val VALID_TX_NUMBER_REGEX = Regex("^[A-Za-z0-9]{1,40}$")
private val SCRIPT_STYLE_REGEX = Regex("(?is)<(script|style|noscript)[^>]*>.*?</\\1>")
private val BLOCK_TAG_REGEX = Regex("(?i)</?(br|p|div|tr|td|th|li|h[1-6]|table|section|article|header|footer)[^>]*>")
private val ANY_TAG_REGEX = Regex("(?s)<[^>]+>")
private val MULTI_SPACE_REGEX = Regex("[\\t\\x0B\\f\\r ]+")
private val AMOUNT_VALUE_REGEX = Regex("(?i)(?:ETB|Birr|ብር)?\\s*([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)\\s*(?:ETB|Birr|ብር)?")
private val NUMERIC_AMOUNT_REGEX = Regex("([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)")

/**
 * Single source of truth for official receipt hosts and URL templates.
 * IMPORTANT: Confirm the exact CBE receipt URL host, path, and HTML format with a real CBE receipt.
 */
object ProviderHosts {
    const val TELEBIRR_HOST = "transactioninfo.ethiotelecom.et"
    const val TELEBIRR_RECEIPT_URL_TEMPLATE = "https://transactioninfo.ethiotelecom.et/receipt/{id}"

    // Confirm the exact CBE address and format with a real receipt before releasing.
    const val CBE_RECEIPT_URL_TEMPLATE = "https://mbreciept.cbe.com.et/{id}"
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
fun buildOfficialReceiptUrl(provider: PaymentProvider, transactionNumber: String): String? {
    val cleanId = transactionNumber.trim()
    if (!VALID_TX_NUMBER_REGEX.matches(cleanId)) return null
    val template = when (provider) {
        PaymentProvider.TELEBIRR -> ProviderHosts.TELEBIRR_RECEIPT_URL_TEMPLATE
        PaymentProvider.CBE -> ProviderHosts.CBE_RECEIPT_URL_TEMPLATE
    }
    return template.replace("{id}", cleanId)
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
 * Fetches and parses an official receipt page from Telebirr or CBE with strict allow-list checks.
 */
suspend fun fetchProviderReceipt(
    provider: PaymentProvider,
    transactionNumber: String
): FetchResult = withContext(Dispatchers.IO) {
    val cleanId = transactionNumber.trim()
    if (!VALID_TX_NUMBER_REGEX.matches(cleanId)) {
        return@withContext FetchResult.UnableToCheck(
            "Transaction number must contain only letters and digits (up to 40 characters)."
        )
    }

    val initialUrl = buildOfficialReceiptUrl(provider, cleanId)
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
                setRequestProperty("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.8")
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

            val html = readLimitedBody(connection)
                ?: return@withContext FetchResult.UnableToCheck("Provider response could not be read.")

            val lines = htmlToPlainTextLines(html)
            if (BuildConfig.DEBUG) {
                Log.d(LOG_TAG, "Provider=${provider.name} id=$cleanId lines=${lines.size}:\n${lines.take(80).joinToString("\n")}")
            }

            val joinedLower = lines.joinToString(" ").lowercase(Locale.ROOT)
            if (looksLikeNotFoundPage(joinedLower)) {
                return@withContext FetchResult.NotFound
            }

            val receipt = when (provider) {
                PaymentProvider.TELEBIRR -> parseTelebirrPage(lines, cleanId)
                PaymentProvider.CBE -> parseCbePage(lines, cleanId)
            }

            return@withContext if (receipt != null) {
                FetchResult.Found(receipt)
            } else {
                FetchResult.UnableToCheck("The provider page could not be read")
            }
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(LOG_TAG, "Failed to fetch receipt for ${provider.name} $cleanId", e)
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
 * Reads up to MAX_RESPONSE_BYTES from an HTTP response stream so oversized pages cannot exhaust memory.
 */
private fun readLimitedBody(connection: HttpURLConnection): String? {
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
        output.toString(Charsets.UTF_8.name())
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
