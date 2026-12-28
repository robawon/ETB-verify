package com.example.domain.payment

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException

private const val LOG_TAG = "PaymentCheck"
private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 15_000
private const val MAX_RESPONSE_BYTES = 500 * 1024
private const val MAX_PDF_RESPONSE_BYTES = 2 * 1024 * 1024
private const val MAX_REDIRECTS = 5
private const val MAX_NETWORK_ATTEMPTS = 2
private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

private val VALID_TELEBIRR_TX_REGEX = Regex("^[A-Za-z0-9]{10}$")
private val VALID_CBE_RECEIPT_ID_REGEX = Regex("^[A-Za-z0-9_-]{6,64}$")

// Standardised error message constants shared with PaymentChecker localization.
internal const val MSG_CBE_TLS_FAILED = "The secure connection to CBE failed"
internal const val MSG_CBE_UNREACHABLE =
    "CBE's older receipt service is often unreachable. Try again, or switch between Wi-Fi and mobile data, or use the receipt link."
internal const val MSG_CBE_TIMEOUT = "The connection to CBE timed out. Please try again."
internal const val MSG_PAGE_UNREADABLE = "The provider page could not be read"
internal const val MSG_SLIP_DIFFERENT_PAYMENT = "The slip is for a different payment"
internal const val MSG_CBE_NO_QR_OR_LINK =
    "This CBE receipt has no QR code or link, so it cannot be checked. Ask for a screenshot that shows the QR code, or for the receipt link from the CBE app."
private const val MSG_NETWORK_UNREACHABLE =
    "Could not reach the provider page. Check your internet connection and try again."

/**
 * Single source of truth for official receipt hosts, ports, and URL templates.
 */
object ProviderHosts {
    const val TELEBIRR_HOST = "transactioninfo.ethiotelecom.et"
    const val TELEBIRR_PORT = 443
    const val TELEBIRR_RECEIPT_URL_TEMPLATE = "https://transactioninfo.ethiotelecom.et/receipt/{id}"

    const val CBE_RECEIPT_HOST = "mbreciept.cbe.com.et"
    const val CBE_RECEIPT_ALT_HOST = "mbreceipt.cbe.com.et"
    const val CBE_API_HOST = "mb.cbe.com.et"
    const val CBE_RECEIPT_PORT = 443
    const val CBE_LEGACY_HOST = "apps.cbe.com.et"
    const val CBE_LEGACY_PORT = 100

    const val CBE_RECEIPT_URL_TEMPLATE = "https://mbreciept.cbe.com.et/{id}"
    val ALLOWED_CBE_HOSTS: List<String> = listOf(CBE_RECEIPT_HOST, CBE_LEGACY_HOST)
    val ALL_ALLOWED_HOSTS: List<String> = listOf(TELEBIRR_HOST) + ALLOWED_CBE_HOSTS
}

/**
 * Result of fetching a receipt directly from the provider's official web page.
 */
sealed interface FetchResult {
    data class Found(val receipt: ProviderReceipt) : FetchResult
    data object NotFound : FetchResult
    data class ReferenceMismatch(val receipt: ProviderReceipt?, val message: String) : FetchResult
    data class UnableToCheck(val message: String) : FetchResult
}

/**
 * Builds the official HTTPS receipt URL strictly from an existing allow-listed link,
 * a bare CBE Receipt ID (mbreciept.cbe.com.et/<id>), or a 10-character Telebirr transaction number.
 */
fun buildOfficialReceiptUrl(
    provider: PaymentProvider,
    transactionNumber: String,
    officialReceiptUrl: String? = null
): String? {
    val cleanUrl = officialReceiptUrl?.trim().orEmpty()
    if (cleanUrl.isNotEmpty() && isAllowedOfficialHost(cleanUrl)) {
        val host = runCatching { URI(cleanUrl).host?.lowercase(Locale.ROOT)?.trimEnd('.') }.getOrNull()
        val matchesProvider = when (provider) {
            PaymentProvider.TELEBIRR -> host == ProviderHosts.TELEBIRR_HOST.lowercase(Locale.ROOT)
            PaymentProvider.CBE -> host != null && ProviderHosts.ALLOWED_CBE_HOSTS.any { it.lowercase(Locale.ROOT) == host }
        }
        if (matchesProvider) return cleanUrl
    }

    val cleanId = transactionNumber.trim()
    return when (provider) {
        PaymentProvider.TELEBIRR -> {
            if (!VALID_TELEBIRR_TX_REGEX.matches(cleanId)) null
            else ProviderHosts.TELEBIRR_RECEIPT_URL_TEMPLATE.replace("{id}", cleanId.uppercase(Locale.ROOT))
        }
        PaymentProvider.CBE -> {
            if (cleanId.startsWith("FT", ignoreCase = true) || !VALID_CBE_RECEIPT_ID_REGEX.matches(cleanId)) {
                null
            } else {
                ProviderHosts.CBE_RECEIPT_URL_TEMPLATE.replace("{id}", cleanId)
            }
        }
    }
}

/**
 * Returns true if the URL uses HTTPS and points strictly to an allow-listed official host and port.
 */
fun isAllowedOfficialHost(rawUrl: String): Boolean {
    return try {
        val candidate = rawUrl.trim()
        if (candidate.isEmpty()) return false
        val uri = URI(candidate)
        if (uri.scheme?.lowercase(Locale.ROOT) != "https") return false
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        val effectivePort = if (uri.port == -1) 443 else uri.port
        when (host) {
            ProviderHosts.TELEBIRR_HOST.lowercase(Locale.ROOT) -> effectivePort == ProviderHosts.TELEBIRR_PORT
            ProviderHosts.CBE_RECEIPT_HOST.lowercase(Locale.ROOT) -> effectivePort == ProviderHosts.CBE_RECEIPT_PORT
            ProviderHosts.CBE_LEGACY_HOST.lowercase(Locale.ROOT) -> effectivePort == ProviderHosts.CBE_LEGACY_PORT
            else -> false
        }
    } catch (_: Exception) {
        false
    }
}

/**
 * Fetches and parses an official receipt page (HTML, JSON, or CBE PDF via PdfRenderer + ML Kit OCR).
 * Never disables TLS verification, enforces strict HTTPS host+port allow-listing, and retries once on IO errors.
 */
suspend fun fetchProviderReceipt(
    provider: PaymentProvider,
    transactionNumber: String,
    officialReceiptUrl: String? = null,
    context: Context? = null
): FetchResult = withContext(Dispatchers.IO) {
    val cleanId = transactionNumber.trim()
    val hasValidOfficialUrl = !officialReceiptUrl.isNullOrBlank() && isAllowedOfficialHost(officialReceiptUrl)

    if (provider == PaymentProvider.CBE && !hasValidOfficialUrl && cleanId.startsWith("FT", ignoreCase = true)) {
        return@withContext FetchResult.UnableToCheck(MSG_CBE_NO_QR_OR_LINK)
    }

    val initialUrl = buildOfficialReceiptUrl(provider, cleanId, officialReceiptUrl)
        ?: return@withContext FetchResult.UnableToCheck(
            if (provider == PaymentProvider.CBE) {
                MSG_CBE_NO_QR_OR_LINK
            } else {
                "Enter a valid 10-character Telebirr transaction number or paste the official link."
            }
        )

    var lastFailure: FetchResult.UnableToCheck? = null
    for (attempt in 1..MAX_NETWORK_ATTEMPTS) {
        when (val outcome = executeOfficialFetch(provider, cleanId.uppercase(Locale.ROOT), initialUrl, context)) {
            is FetchResult.UnableToCheck -> {
                lastFailure = outcome
                val retryable = outcome.message == MSG_CBE_TIMEOUT || outcome.message == MSG_CBE_UNREACHABLE
                if (!retryable || attempt == MAX_NETWORK_ATTEMPTS) {
                    return@withContext outcome
                }
            }
            else -> return@withContext outcome
        }
    }

    lastFailure ?: FetchResult.UnableToCheck(MSG_PAGE_UNREADABLE)
}

/**
 * Executes one HTTPS lookup with manual redirect validation, strict TLS, and PDF/SPA fallback support.
 */
private suspend fun executeOfficialFetch(
    provider: PaymentProvider,
    cleanId: String,
    initialUrl: String,
    context: Context?
): FetchResult {
    var currentUrl = initialUrl
    var redirects = 0
    val isCbeLegacyUrl = initialUrl.contains(ProviderHosts.CBE_LEGACY_HOST, ignoreCase = true)

    while (redirects <= MAX_REDIRECTS) {
        val parsedUri = runCatching { URI(currentUrl) }.getOrNull()
            ?: return FetchResult.UnableToCheck("Invalid provider URL.")

        if (parsedUri.scheme?.lowercase(Locale.ROOT) != "https" || !isAllowedOfficialHost(currentUrl)) {
            return FetchResult.UnableToCheck("Blocked redirect to an unofficial or non-HTTPS website.")
        }

        var connection: HttpURLConnection? = null
        try {
            connection = openOfficialConnection(currentUrl)
            val code = connection.responseCode
            if (code in 300..399) {
                currentUrl = resolveSafeRedirect(parsedUri, connection)
                    ?: return FetchResult.UnableToCheck("Blocked redirect to an unofficial website.")
                redirects += 1
                continue
            }
            if (code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_GONE) {
                return FetchResult.NotFound
            }
            if (code !in 200..299) {
                return FetchResult.UnableToCheck("Provider page returned HTTP $code.")
            }

            return processSuccessfulResponse(provider, cleanId, currentUrl, connection, isCbeLegacyUrl, context)
        } catch (e: Exception) {
            return mapFetchException(e, provider, isCbeLegacyUrl, currentUrl)
        } finally {
            connection?.disconnect()
        }
    }

    return FetchResult.UnableToCheck("Too many redirects from the provider page.")
}

/**
 * Opens an HTTPS connection with manual redirect handling and standard receipt headers.
 */
private fun openOfficialConnection(url: String): HttpURLConnection {
    return (URL(url).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        requestMethod = "GET"
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
        setRequestProperty("User-Agent", USER_AGENT)
        setRequestProperty("Accept", "text/html,application/xhtml+xml,application/pdf,application/json,text/plain;q=0.9,*/*;q=0.8")
    }
}

/**
 * Resolves a redirect target URL and returns it only if it stays on an allow-listed HTTPS host.
 */
private fun resolveSafeRedirect(baseUri: URI, connection: HttpURLConnection): String? {
    val location = connection.getHeaderField("Location")?.trim().orEmpty()
    if (location.isEmpty()) return null
    val nextUrl = runCatching { baseUri.resolve(location).toString() }.getOrNull() ?: return null
    return nextUrl.takeIf(::isAllowedOfficialHost)
}

/**
 * Dispatches a 2xx HTTP response to JSON, PDF OCR, HTML, or CBE SPA WebView parsing.
 */
private suspend fun processSuccessfulResponse(
    provider: PaymentProvider,
    cleanId: String,
    currentUrl: String,
    connection: HttpURLConnection,
    isCbeLegacyUrl: Boolean,
    context: Context?
): FetchResult {
    val contentType = connection.contentType?.lowercase(Locale.ROOT).orEmpty()
    val maxBytes = if (contentType.contains("application/pdf") || isCbeLegacyUrl) {
        MAX_PDF_RESPONSE_BYTES
    } else {
        MAX_RESPONSE_BYTES
    }
    val rawBytes = readLimitedBytes(connection, maxBytes)
        ?: return FetchResult.UnableToCheck(MSG_PAGE_UNREADABLE)
    val isPdf = contentType.contains("application/pdf") || startsWithPdfMagic(rawBytes)
    val utf8Text = if (isPdf) "" else rawBytes.toString(Charsets.UTF_8)
    val isJson = !isPdf && (contentType.contains("application/json") || utf8Text.trimStart().startsWith("{"))

    if (isJson) {
        parseJsonReceipt(utf8Text, cleanId)?.let { return FetchResult.Found(it) }
    }
    if (isPdf && provider == PaymentProvider.CBE) {
        return handleCbePdfResponse(rawBytes = rawBytes, expectedTxId = cleanId, context = context)
    }

    val lines = if (isPdf) extractPdfTextLines(rawBytes) else htmlToPlainTextLines(utf8Text)
    if (looksLikeNotFoundPage(lines.joinToString(" ").lowercase(Locale.ROOT))) {
        return FetchResult.NotFound
    }

    val receipt = when (provider) {
        PaymentProvider.TELEBIRR -> parseTelebirrPage(lines, cleanId)
        PaymentProvider.CBE -> parseCbePage(lines, cleanId)
    }
    if (receipt != null) {
        return FetchResult.Found(receipt)
    }

    if (provider == PaymentProvider.CBE && !isPdf && context != null &&
        (looksLikeJsAppShell(utf8Text, lines) || currentUrl.contains(ProviderHosts.CBE_RECEIPT_HOST, ignoreCase = true) || lines.size < 6)
    ) {
        return renderCbePageInWebView(context = context, url = currentUrl, expectedTxId = cleanId, userAgent = USER_AGENT)
    }

    return FetchResult.UnableToCheck(MSG_PAGE_UNREADABLE)
}

/**
 * Translates networking and TLS exceptions into user-friendly FetchResult.UnableToCheck messages.
 */
private fun mapFetchException(
    e: Exception,
    provider: PaymentProvider,
    isCbeLegacyUrl: Boolean,
    url: String
): FetchResult.UnableToCheck {
    if (BuildConfig.DEBUG) {
        Log.w(LOG_TAG, "Receipt fetch failure for $url", e)
    }
    val message = when (e) {
        is SSLException -> MSG_CBE_TLS_FAILED
        is SocketTimeoutException, is InterruptedIOException ->
            if (provider == PaymentProvider.CBE) MSG_CBE_TIMEOUT else MSG_NETWORK_UNREACHABLE
        is ConnectException, is UnknownHostException, is IOException ->
            if (isCbeLegacyUrl) MSG_CBE_UNREACHABLE else MSG_NETWORK_UNREACHABLE
        else -> MSG_PAGE_UNREADABLE
    }
    return FetchResult.UnableToCheck(message)
}

/**
 * Reads up to maxBytes of raw bytes from an HTTP response stream.
 */
private fun readLimitedBytes(connection: HttpURLConnection, maxBytes: Int = MAX_RESPONSE_BYTES): ByteArray? {
    val stream = connection.inputStream ?: return null
    return stream.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buffer)
            if (read <= 0) break
            val toWrite = minOf(read, maxBytes - total)
            output.write(buffer, 0, toWrite)
            total += toWrite
        }
        output.toByteArray()
    }
}
