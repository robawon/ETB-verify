package com.example.domain.payment

import android.content.Context
import android.net.http.SslError
import android.util.Log
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URI
import java.util.Locale
import kotlin.coroutines.resume

private const val WEBVIEW_LOG_TAG = "PaymentCheck"
private const val WEBVIEW_RENDER_TIMEOUT_MS = 14_000L
private const val WEBVIEW_POLL_INTERVAL_MS = 500L
private const val BLOCKED_REDIRECT_MSG = "Blocked redirect to an unofficial website."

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
    return hasSpaMarker || ("<script" in lowerHtml && lines.size <= 3)
}

/**
 * Renders an official CBE mbreciept.cbe.com.et SPA page in a headless, sandboxed WebView with strict TLS
 * verification and polls rendered text until the bank receipt appears or times out.
 */
internal suspend fun renderCbePageInWebView(
    context: Context,
    url: String,
    expectedTxId: String,
    userAgent: String
): FetchResult {
    if (!isAllowedCbeWebViewHost(url)) {
        return FetchResult.UnableToCheck(BLOCKED_REDIRECT_MSG)
    }

    var webView: WebView? = null
    var sslFailed = false
    var blockedHost = false
    return try {
        withContext(Dispatchers.Main) {
            val view = createSandboxedWebView(
                context = context,
                userAgent = userAgent,
                onSslError = { sslFailed = true },
                onBlockedHost = { blockedHost = true }
            )
            webView = view
            view.loadUrl(url)
        }

        val deadline = System.currentTimeMillis() + WEBVIEW_RENDER_TIMEOUT_MS
        var lastLines: List<String> = emptyList()
        while (System.currentTimeMillis() < deadline) {
            delay(WEBVIEW_POLL_INTERVAL_MS)
            if (sslFailed) return FetchResult.UnableToCheck(MSG_CBE_TLS_FAILED)
            if (blockedHost) return FetchResult.UnableToCheck(BLOCKED_REDIRECT_MSG)

            val bodyText = withContext(Dispatchers.Main) {
                webView?.let { readWebViewBodyText(it) }.orEmpty()
            }
            val lines = bodyText.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue

            lastLines = lines
            if (looksLikeNotFoundPage(lines.joinToString(" ").lowercase(Locale.ROOT))) {
                return FetchResult.NotFound
            }
            val parsed = parseCbePage(lines, expectedTxId)
            if (parsed != null && (parsed.amount != null || parsed.receiver != null || parsed.sender != null)) {
                if (BuildConfig.DEBUG) {
                    Log.d(WEBVIEW_LOG_TAG, "CBE WebView rendered ${lines.size} lines for $expectedTxId")
                }
                return FetchResult.Found(parsed)
            }
        }

        val finalParsed = parseCbePage(lastLines, expectedTxId)
        if (finalParsed != null) FetchResult.Found(finalParsed)
        else FetchResult.UnableToCheck(MSG_PAGE_UNREADABLE)
    } catch (e: Exception) {
        if (BuildConfig.DEBUG) {
            Log.w(WEBVIEW_LOG_TAG, "CBE WebView fallback failed for $url", e)
        }
        FetchResult.UnableToCheck(MSG_PAGE_UNREADABLE)
    } finally {
        destroyWebViewSafely(webView)
    }
}

/**
 * Configures a headless WebView restricted strictly to HTTPS official CBE hosts with no file/content access.
 */
private fun createSandboxedWebView(
    context: Context,
    userAgent: String,
    onSslError: () -> Unit,
    onBlockedHost: () -> Unit
): WebView {
    return WebView(context.applicationContext).apply {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setSupportZoom(false)
            loadsImagesAutomatically = false
            userAgentString = userAgent
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val target = request?.url?.toString().orEmpty()
                return if (isAllowedCbeWebViewHost(target)) {
                    false
                } else {
                    onBlockedHost()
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
                onSslError()
                handler?.cancel()
            }
        }
    }
}

/**
 * Tears down a temporary headless WebView safely on the Main dispatcher.
 */
private suspend fun destroyWebViewSafely(webView: WebView?) {
    if (webView == null) return
    withContext(Dispatchers.Main) {
        runCatching {
            webView.stopLoading()
            webView.clearHistory()
            webView.destroy()
        }.onFailure { err ->
            if (BuildConfig.DEBUG) {
                Log.w(WEBVIEW_LOG_TAG, "WebView cleanup failed", err)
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
            else JSONArray("[$raw]").optString(0, "")
        } catch (_: Exception) {
            ""
        }
        if (cont.isActive) cont.resume(decoded)
    }
}
