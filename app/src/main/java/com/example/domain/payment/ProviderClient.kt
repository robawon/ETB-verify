package com.example.domain.payment

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.net.http.SslError
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.math.BigDecimal
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import java.util.Locale
import java.util.zip.Inflater
import javax.net.ssl.SSLException

private const val LOG_TAG = "PaymentCheck"
private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 15_000
private const val MAX_RESPONSE_BYTES = 500 * 1024
private const val MAX_PDF_RESPONSE_BYTES = 2 * 1024 * 1024
private const val MAX_REDIRECTS = 5
private const val MAX_NETWORK_ATTEMPTS = 2
private const val PDF_RENDER_SCALE = 2f
private const val MAX_PDF_BITMAP_SIDE_PX = 2400
private const val WEBVIEW_RENDER_TIMEOUT_MS = 14_000L
private const val WEBVIEW_POLL_INTERVAL_MS = 500L
private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

private val VALID_TELEBIRR_TX_REGEX = Regex("^[A-Za-z0-9]{10}$")
private val VALID_CBE_RECEIPT_ID_REGEX = Regex("^[A-Za-z0-9_-]{6,64}$")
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
private val NON_TRANSACTION_DATE_MARKERS = listOf(
    "vat reg",
    "vat registration",
    "reg. date",
    "reg date",
    "registration date",
    "registered",
    "tin ",
    "print date",
    "printed on",
    "issue date",
    "issued on",
    "license",
    "established",
    "incorporat",
    "certificate",
    "tax ",
    "expiry",
    "effective date"
)
private val KNOWN_PLACEHOLDER_DATES = setOf(
    "01/01/2003",
    "1/1/2003",
    "01/10/2003",
    "1970-01-01",
    "01/01/1970",
    "1900-01-01",
    "01/01/1900",
    "0001-01-01"
)

// Tunable Telebirr receipt parsing label constants.
private val TELEBIRR_STATUS_LABELS = listOf("transaction status", "payment status", "status", "የክፍያ ሁኔታ", "ሁኔታ")
private val TELEBIRR_AMOUNT_LABELS = listOf("settled amount", "total amount", "total paid amount", "paid amount", "amount", "የገንዘብ መጠን", "መጠን")
private val TELEBIRR_SENDER_LABELS = listOf("payer name", "payer", "sender", "from", "debited party", "ከፋይ")
private val TELEBIRR_RECEIVER_LABELS = listOf("credited party name", "credited party", "receiver name", "receiver", "beneficiary", "merchant", "to", "ተቀባይ")
private val TELEBIRR_DATE_LABELS = listOf("payment date", "transaction date", "date & time", "date and time", "date", "ቀን")

// Standardised error message constants shared with PaymentChecker localization.
internal const val MSG_CBE_TLS_FAILED = "The secure connection to CBE failed"
internal const val MSG_CBE_UNREACHABLE =
    "CBE's older receipt service is often unreachable. Try again, or switch between Wi-Fi and mobile data, or use the receipt link."
internal const val MSG_CBE_TIMEOUT = "The connection to CBE timed out. Please try again."
internal const val MSG_PAGE_UNREADABLE = "The provider page could not be read"
internal const val MSG_SLIP_DIFFERENT_PAYMENT = "The slip is for a different payment"
internal const val MSG_CBE_NO_QR_OR_LINK =
    "This CBE receipt has no QR code or link, so it cannot be checked. Ask for a screenshot that shows the QR code, or for the receipt link from the CBE app."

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
    val ALLOWED_CBE_WEBVIEW_HOSTS: List<String> = listOf(
        CBE_RECEIPT_HOST,
        CBE_RECEIPT_ALT_HOST,
        CBE_API_HOST,
        CBE_LEGACY_HOST
    )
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
 * Never builds a URL from account digits.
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
            // An FT-only reference without a QR/link cannot be checked against CBE.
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
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        if (scheme != "https") return false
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
 * Returns true if a URL is strictly HTTPS on an official CBE receipt or API host (used inside the sandboxed WebView).
 */
internal fun isAllowedCbeWebViewHost(rawUrl: String): Boolean {
    return try {
        val uri = URI(rawUrl.trim())
        if (uri.scheme?.lowercase(Locale.ROOT) != "https") return false
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        val effectivePort = if (uri.port == -1) 443 else uri.port
        when (host) {
            ProviderHosts.CBE_LEGACY_HOST.lowercase(Locale.ROOT) -> effectivePort == ProviderHosts.CBE_LEGACY_PORT
            ProviderHosts.CBE_RECEIPT_HOST.lowercase(Locale.ROOT),
            ProviderHosts.CBE_RECEIPT_ALT_HOST.lowercase(Locale.ROOT),
            ProviderHosts.CBE_API_HOST.lowercase(Locale.ROOT) -> effectivePort == 443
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
 * Executes one HTTPS lookup with manual redirect validation, strict TLS, and PDF OCR support.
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
        val parsedUri = try {
            URI(currentUrl)
        } catch (_: Exception) {
            return FetchResult.UnableToCheck("Invalid provider URL.")
        }

        // Enforce HTTPS only and strict allow-list host+port checking on every hop.
        if (parsedUri.scheme?.lowercase(Locale.ROOT) != "https" || !isAllowedOfficialHost(currentUrl)) {
            return FetchResult.UnableToCheck(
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
                    return FetchResult.UnableToCheck("Provider redirected without a target address.")
                }
                val nextUrl = try {
                    parsedUri.resolve(location).toString()
                } catch (_: Exception) {
                    return FetchResult.UnableToCheck("Provider returned an invalid redirect.")
                }
                if (!isAllowedOfficialHost(nextUrl)) {
                    return FetchResult.UnableToCheck("Blocked redirect to an unofficial website.")
                }
                currentUrl = nextUrl
                redirects += 1
                continue
            }

            if (code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_GONE) {
                return FetchResult.NotFound
            }

            if (code !in 200..299) {
                return FetchResult.UnableToCheck("Provider page returned HTTP $code.")
            }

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
                val jsonReceipt = parseJsonReceipt(utf8Text, cleanId)
                if (BuildConfig.DEBUG) {
                    Log.d(LOG_TAG, "JSON response Provider=${provider.name} url=$currentUrl bytes=${rawBytes.size} parsed=${jsonReceipt != null}")
                }
                if (jsonReceipt != null) {
                    return FetchResult.Found(jsonReceipt)
                }
            }

            if (isPdf && provider == PaymentProvider.CBE) {
                return handleCbePdfResponse(rawBytes = rawBytes, expectedTxId = cleanId, context = context)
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
                return FetchResult.NotFound
            }

            val receipt = when (provider) {
                PaymentProvider.TELEBIRR -> parseTelebirrPage(lines, cleanId)
                PaymentProvider.CBE -> parseCbePage(lines, cleanId)
            }

            if (receipt != null) {
                return FetchResult.Found(receipt)
            }

            // Newer CBE mbreciept.cbe.com.et links are JS-rendered SPAs; render in a sandboxed strict-TLS WebView.
            if (provider == PaymentProvider.CBE && !isPdf && context != null && (looksLikeJsAppShell(utf8Text, lines) || currentUrl.contains(ProviderHosts.CBE_RECEIPT_HOST, ignoreCase = true) || lines.size < 6)) {
                return renderCbePageInWebView(context = context, url = currentUrl, expectedTxId = cleanId)
            }

            return FetchResult.UnableToCheck(MSG_PAGE_UNREADABLE)
        } catch (e: SSLException) {
            if (BuildConfig.DEBUG) {
                Log.w(LOG_TAG, "TLS/certificate failure for $currentUrl", e)
            }
            return FetchResult.UnableToCheck(MSG_CBE_TLS_FAILED)
        } catch (e: SocketTimeoutException) {
            if (BuildConfig.DEBUG) {
                Log.w(LOG_TAG, "Timeout fetching $currentUrl", e)
            }
            return FetchResult.UnableToCheck(
                if (provider == PaymentProvider.CBE) MSG_CBE_TIMEOUT else "Could not reach the provider page. Check your internet connection and try again."
            )
        } catch (e: InterruptedIOException) {
            if (BuildConfig.DEBUG) {
                Log.w(LOG_TAG, "Interrupted IO fetching $currentUrl", e)
            }
            return FetchResult.UnableToCheck(
                if (provider == PaymentProvider.CBE) MSG_CBE_TIMEOUT else "Could not reach the provider page. Check your internet connection and try again."
            )
        } catch (e: ConnectException) {
            if (BuildConfig.DEBUG) {
                Log.w(LOG_TAG, "Connection failed for $currentUrl", e)
            }
            return FetchResult.UnableToCheck(
                if (isCbeLegacyUrl) MSG_CBE_UNREACHABLE else "Could not reach the provider page. Check your internet connection and try again."
            )
        } catch (e: UnknownHostException) {
            if (BuildConfig.DEBUG) {
                Log.w(LOG_TAG, "Unknown host for $currentUrl", e)
            }
            return FetchResult.UnableToCheck(
                if (isCbeLegacyUrl) MSG_CBE_UNREACHABLE else "Could not reach the provider page. Check your internet connection and try again."
            )
        } catch (e: IOException) {
            if (BuildConfig.DEBUG) {
                Log.w(LOG_TAG, "IO failure fetching $currentUrl", e)
            }
            return FetchResult.UnableToCheck(
                if (isCbeLegacyUrl) MSG_CBE_UNREACHABLE else "Could not reach the provider page. Check your internet connection and try again."
            )
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(LOG_TAG, "Unexpected error fetching receipt for ${provider.name} $cleanId ($currentUrl)", e)
            }
            return FetchResult.UnableToCheck(MSG_PAGE_UNREADABLE)
        } finally {
            connection?.disconnect()
        }
    }

    return FetchResult.UnableToCheck("Too many redirects from the provider page.")
}

/**
 * Checks whether an HTTP 200 HTML response looks like a client-rendered JavaScript SPA shell with no receipt text yet.
 */
internal fun looksLikeJsAppShell(html: String, lines: List<String>): Boolean {
    val lowerHtml = html.lowercase(Locale.ROOT)
    val joinedLower = lines.joinToString(" ").lowercase(Locale.ROOT)
    val hasSpaMarker = "id=\"root\"" in lowerHtml ||
        "id='root'" in lowerHtml ||
        "id=\"app\"" in lowerHtml ||
        "id='app'" in lowerHtml ||
        "<app-root" in lowerHtml ||
        "__next" in lowerHtml ||
        "enable javascript" in lowerHtml ||
        "enable javascript" in joinedLower ||
        "javascript is required" in joinedLower
    val hasScript = "<script" in lowerHtml
    return hasSpaMarker || (hasScript && lines.size <= 3)
}

/**
 * Renders an official CBE mbreciept.cbe.com.et SPA page in a headless, sandboxed WebView with strict TLS
 * verification and polls rendered text until the bank receipt appears or times out.
 */
private suspend fun renderCbePageInWebView(
    context: Context,
    url: String,
    expectedTxId: String
): FetchResult {
    if (!isAllowedCbeWebViewHost(url)) {
        return FetchResult.UnableToCheck("Blocked redirect to an unofficial website.")
    }

    var webView: WebView? = null
    var sslFailed = false
    var blockedHost = false
    return try {
        withContext(Dispatchers.Main) {
            val view = WebView(context.applicationContext).apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    databaseEnabled = false
                    setSupportZoom(false)
                    loadsImagesAutomatically = false
                    userAgentString = USER_AGENT
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val target = request?.url?.toString().orEmpty()
                        return if (isAllowedCbeWebViewHost(target)) {
                            false
                        } else {
                            blockedHost = true
                            true
                        }
                    }

                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                        val target = request?.url?.toString().orEmpty()
                        // Strictly block plain HTTP subresources inside the headless receipt renderer.
                        return if (target.startsWith("http://", ignoreCase = true)) {
                            WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), null)
                        } else {
                            super.shouldInterceptRequest(view, request)
                        }
                    }

                    override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                        sslFailed = true
                        handler?.cancel()
                    }
                }
            }
            webView = view
            view.loadUrl(url)
        }

        val deadline = System.currentTimeMillis() + WEBVIEW_RENDER_TIMEOUT_MS
        var lastLines: List<String> = emptyList()
        while (System.currentTimeMillis() < deadline) {
            delay(WEBVIEW_POLL_INTERVAL_MS)
            if (sslFailed) {
                return FetchResult.UnableToCheck(MSG_CBE_TLS_FAILED)
            }
            if (blockedHost) {
                return FetchResult.UnableToCheck("Blocked redirect to an unofficial website.")
            }

            val bodyText = withContext(Dispatchers.Main) {
                val active = webView ?: return@withContext ""
                readWebViewBodyText(active)
            }
            val lines = bodyText.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isNotEmpty()) {
                lastLines = lines
                val joinedLower = lines.joinToString(" ").lowercase(Locale.ROOT)
                if (looksLikeNotFoundPage(joinedLower)) {
                    return FetchResult.NotFound
                }
                val parsed = parseCbePage(lines, expectedTxId)
                if (parsed != null && (parsed.amount != null || parsed.receiver != null || parsed.sender != null)) {
                    if (BuildConfig.DEBUG) {
                        Log.d(LOG_TAG, "CBE WebView rendered ${lines.size} lines for $expectedTxId:\n${lines.take(40).joinToString("\n")}")
                    }
                    return FetchResult.Found(parsed)
                }
            }
        }

        if (BuildConfig.DEBUG) {
            Log.w(LOG_TAG, "CBE WebView timed out after ${lastLines.size} lines for $url:\n${lastLines.take(30).joinToString("\n")}")
        }
        val finalParsed = parseCbePage(lastLines, expectedTxId)
        if (finalParsed != null) {
            FetchResult.Found(finalParsed)
        } else {
            FetchResult.UnableToCheck(MSG_PAGE_UNREADABLE)
        }
    } catch (e: Exception) {
        if (BuildConfig.DEBUG) {
            Log.w(LOG_TAG, "CBE WebView fallback failed for $url", e)
        }
        FetchResult.UnableToCheck(MSG_PAGE_UNREADABLE)
    } finally {
        withContext(Dispatchers.Main) {
            try {
                webView?.stopLoading()
                webView?.clearHistory()
                webView?.destroy()
            } catch (_: Exception) {
                // Ignore cleanup exceptions on teardown.
            }
        }
    }
}

/**
 * Evaluates document.body.innerText inside a WebView and decodes the JSON-quoted string returned by Chromium.
 */
private suspend fun readWebViewBodyText(webView: WebView): String = suspendCancellableCoroutine { cont ->
    webView.evaluateJavascript("(function(){return document.body ? document.body.innerText : '';})()") { raw ->
        val decoded = try {
            if (raw.isNullOrBlank() || raw == "null") ""
            else org.json.JSONArray("[$raw]").optString(0, "")
        } catch (_: Exception) {
            ""
        }
        if (cont.isActive) cont.resume(decoded)
    }
}

/**
 * Handles a downloaded CBE PDF slip using PdfRenderer (2x scale) + ML Kit OCR, falling back to stream parsing if needed.
 * Deletes the temporary cache file immediately after rendering.
 */
private suspend fun handleCbePdfResponse(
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

    if (BuildConfig.DEBUG) {
        Log.d(LOG_TAG, "CBE PDF OCR/text (${lines.size} lines):\n${lines.take(120).joinToString("\n")}")
    }

    val joinedText = lines.joinToString("\n")
    val joinedLower = joinedText.lowercase(Locale.ROOT)
    if (looksLikeNotFoundPage(joinedLower)) {
        return FetchResult.NotFound
    }

    val receipt = parseCbePage(lines, expectedTxId)
        ?: return FetchResult.UnableToCheck(MSG_PAGE_UNREADABLE)

    // Verify the FT reference printed on the official slip matches the reference we queried.
    val expectedFtPrefix = CBE_FT_IN_SLIP_REGEX.find(expectedTxId)?.groupValues?.get(1)?.uppercase(Locale.ROOT)
        ?: expectedTxId.uppercase(Locale.ROOT)
    val slipMatchesExpected = verifyCbeSlipReferenceMatches(joinedText, expectedFtPrefix)
    if (!slipMatchesExpected) {
        return FetchResult.ReferenceMismatch(receipt, MSG_SLIP_DIFFERENT_PAYMENT)
    }

    return FetchResult.Found(receipt)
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
        val maxSide = maxOf(rawW, rawH)
        val clamp = if (maxSide > MAX_PDF_BITMAP_SIDE_PX) MAX_PDF_BITMAP_SIDE_PX.toFloat() / maxSide else 1f
        val width = (rawW * clamp).toInt().coerceAtLeast(1)
        val height = (rawH * clamp).toInt().coerceAtLeast(1)
        bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        recognizeTextFromBitmap(bitmap)
    } catch (e: Exception) {
        if (BuildConfig.DEBUG) {
            Log.w(LOG_TAG, "PdfRenderer OCR failed; will fall back to stream text extraction", e)
        }
        ""
    } finally {
        try { page?.close() } catch (_: Exception) {}
        try { renderer?.close() } catch (_: Exception) {}
        try { pfd?.close() } catch (_: Exception) {}
        if (bitmap != null && !bitmap.isRecycled) {
            bitmap.recycle()
        }
        tempFile.delete()
    }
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
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            val remaining = maxBytes - total
            if (remaining <= 0) break
            val toWrite = minOf(read, remaining)
            output.write(buffer, 0, toWrite)
            total += toWrite
            if (total >= maxBytes) break
        }
        output.toByteArray()
    }
}

/**
 * Checks whether raw response bytes begin with the standard PDF magic header (%PDF-).
 */
private fun startsWithPdfMagic(bytes: ByteArray): Boolean {
    if (bytes.size < 4) return false
    return bytes[0] == '%'.code.toByte() &&
        bytes[1] == 'P'.code.toByte() &&
        bytes[2] == 'D'.code.toByte() &&
        bytes[3] == 'F'.code.toByte()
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
        val obj = root.optJSONObject("data")
            ?: root.optJSONObject("receipt")
            ?: root.optJSONObject("transaction")
            ?: root.optJSONObject("result")
            ?: root
        val amountRaw = listOf("amount", "transferredAmount", "settledAmount", "totalAmount", "debitAmount", "debitedAmount")
            .firstNotNullOfOrNull { key ->
                obj.opt(key)?.toString()?.takeIf { it.isNotBlank() && it != "null" }
            }
        val amount = amountRaw?.let(::parseAmountFromText)
        val status = listOf("status", "transactionStatus", "paymentStatus", "state")
            .firstNotNullOfOrNull { key ->
                obj.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
            }
            .orEmpty()
        val sender = listOf("sender", "senderName", "payer", "payerName", "from", "debitedAccountHolder")
            .firstNotNullOfOrNull { key ->
                obj.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
            }
        val receiver = listOf("receiver", "receiverName", "beneficiary", "creditedParty", "creditedPartyName", "to", "creditedAccountHolder")
            .firstNotNullOfOrNull { key ->
                obj.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
            }
        val dateText = listOf("paymentDate", "transactionDate", "timestamp", "createdAt", "date")
            .firstNotNullOfOrNull { key ->
                obj.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" && !isPlaceholderBankDate(it) }
            }
        val refId = listOf("reference", "referenceNo", "transactionId", "transactionNumber", "ftNumber")
            .firstNotNullOfOrNull { key ->
                obj.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
            }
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
    return phrases.any { it in lowerText }
}

/**
 * Parses a stripped Telebirr receipt page using tolerant, case-insensitive label matching.
 * Adapt the label lists below after inspecting real Telebirr output in debug logs (tag "PaymentCheck").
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
 * Returns true if a date line represents non-transaction metadata (such as CBE's VAT registration date).
 */
private fun isNonTransactionDateLine(lowerLine: String): Boolean {
    return NON_TRANSACTION_DATE_MARKERS.any { marker -> marker in lowerLine }
}

/**
 * Returns true if a parsed date string is a known bank/system placeholder or CBE VAT registration date.
 */
internal fun isPlaceholderBankDate(rawDate: String): Boolean {
    val normalized = rawDate.trim().substringBefore(' ').substringBefore('T')
    return normalized in KNOWN_PLACEHOLDER_DATES
}

/**
 * Searches lines for the highest-priority matching label and returns either the remainder of that line
 * or the next non-empty line, optionally skipping VAT/registration metadata lines for date labels.
 */
private fun findLabeledValue(
    lines: List<String>,
    labels: List<String>,
    skipMetadataDateLines: Boolean = false
): String? {
    for (label in labels) {
        val lowerLabel = label.lowercase(Locale.ROOT)
        for (index in lines.indices) {
            val line = lines[index]
            val lower = line.lowercase(Locale.ROOT)
            if (skipMetadataDateLines && lowerLabel in listOf("date", "value date") && isNonTransactionDateLine(lower)) {
                continue
            }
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
                if (skipMetadataDateLines && isPlaceholderBankDate(after)) continue
                return after
            }
            if (index + 1 < lines.size) {
                val nextLine = lines[index + 1].trim()
                if (nextLine.isNotEmpty()) {
                    if (skipMetadataDateLines && isPlaceholderBankDate(nextLine)) continue
                    return nextLine
                }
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
