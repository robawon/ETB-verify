package com.example.domain.payment

import com.example.data.local.PaymentCheckStore
import java.math.BigDecimal
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Checks a Telebirr or CBE receipt against the provider's official web page and logs the result locally.
 */
suspend fun checkPayment(
    provider: PaymentProvider,
    transactionNumber: String,
    claims: ReceiptClaims?,
    expectedAmount: BigDecimal?,
    expectedReceiver: String?,
    history: PaymentCheckStore,
    isAm: Boolean = false,
    unofficialLinkWarning: Boolean = false,
    receiverAccountSuffix: String? = null
): PaymentCheckResult {
    val cleanNumber = transactionNumber.trim().uppercase(Locale.ROOT)
    val cleanSuffix = receiverAccountSuffix?.filter(Char::isDigit)?.takeIf { it.isNotEmpty() }
    val warnings = mutableListOf<String>()

    if (unofficialLinkWarning) {
        warnings.add(unofficialWebsiteWarning(isAm))
    }

    val previous = history.findPrevious(provider, cleanNumber)
    if (previous != null) {
        val dateText = formatShortDate(previous.timestampMillis)
        warnings.add(
            if (isAm) {
                "ቀደም ብሎ በ $dateText ተረጋግጧል። አንድ ትክክለኛ ደረሰኝ ለብዙ ሱቆች ሊታይ ስለሚችል ክፍያው ለእርስዎ መሆኑን ያረጋግጡ።"
            } else {
                "Already checked on $dateText. A real receipt can be shown to many shops, so make sure this payment is really for you."
            }
        )
    }

    val fetchResult = fetchProviderReceipt(
        provider = provider,
        transactionNumber = cleanNumber,
        receiverAccountSuffix = cleanSuffix
    )
    val result = when (fetchResult) {
        FetchResult.NotFound -> PaymentCheckResult(
            verdict = PaymentVerdict.NOT_FOUND,
            provider = provider,
            transactionNumber = cleanNumber,
            providerReceipt = null,
            mismatches = emptyList(),
            warnings = warnings,
            message = if (isAm) {
                "ይህ ቁጥር ያለው ክፍያ በአገልግሎት ሰጪው ገጽ ላይ አልተገኘም። ደረሰኙ ሀሰተኛ ሊሆን ወይም ቁጥሩ ተሳስቶ ሊሆን ይችላል።"
            } else {
                "No payment with this number exists on the provider's page. The receipt is probably fake or the number is wrong."
            }
        )

        is FetchResult.UnableToCheck -> PaymentCheckResult(
            verdict = PaymentVerdict.UNABLE_TO_CHECK,
            provider = provider,
            transactionNumber = cleanNumber,
            providerReceipt = null,
            mismatches = emptyList(),
            warnings = warnings,
            message = localizeUnableMessage(fetchResult.message, isAm)
        )

        is FetchResult.Found -> evaluateFoundReceipt(
            provider = provider,
            transactionNumber = cleanNumber,
            receipt = fetchResult.receipt,
            claims = claims,
            expectedAmount = expectedAmount,
            expectedReceiver = expectedReceiver,
            warnings = warnings,
            isAm = isAm
        )
    }

    history.add(
        PaymentCheckRecord(
            provider = provider,
            transactionNumber = cleanNumber,
            verdict = result.verdict,
            amount = result.providerReceipt?.amount?.let(::formatAmount),
            timestampMillis = System.currentTimeMillis()
        )
    )

    return result
}

/**
 * Returns the standard security warning when a QR code or link points to an unofficial host.
 */
fun unofficialWebsiteWarning(isAm: Boolean): String {
    return if (isAm) {
        "ይህ ደረሰኝ ወደ መደበኛ ያልሆነ ድረ-ገጽ ይመራል። ይህ የሀሰተኛ ደረሰኝ ጠንካራ ምልክት ነው።"
    } else {
        "This receipt links to an unofficial website. This is a strong sign of a fake."
    }
}

/**
 * Compares all available screenshot claims and expected values against the fetched official receipt.
 */
private fun evaluateFoundReceipt(
    provider: PaymentProvider,
    transactionNumber: String,
    receipt: ProviderReceipt,
    claims: ReceiptClaims?,
    expectedAmount: BigDecimal?,
    expectedReceiver: String?,
    warnings: MutableList<String>,
    isAm: Boolean
): PaymentCheckResult {
    val mismatches = mutableListOf<String>()

    val claimAmount = claims?.amount
    val providerAmount = receipt.amount
    if (claimAmount != null && providerAmount != null && claimAmount.compareTo(providerAmount) != 0) {
        mismatches.add(
            if (isAm) {
                "ስክሪንሾቱ ${formatAmount(claimAmount)} ብር ይላል፣ ነገር ግን አገልግሎት ሰጪው ${formatAmount(providerAmount)} ብር ይላል።"
            } else {
                "Screenshot says ${formatAmount(claimAmount)} ETB but the provider says ${formatAmount(providerAmount)} ETB."
            }
        )
    }

    if (expectedAmount != null && providerAmount != null && expectedAmount.compareTo(providerAmount) != 0) {
        mismatches.add(
            if (isAm) {
                "የጠበቁት መጠን ${formatAmount(expectedAmount)} ብር ነው፣ ነገር ግን አገልግሎት ሰጪው ${formatAmount(providerAmount)} ብር ይላል።"
            } else {
                "You expected ${formatAmount(expectedAmount)} ETB but the provider says ${formatAmount(providerAmount)} ETB."
            }
        )
    }

    val claimReceiver = claims?.receiverText?.trim().orEmpty()
    val providerReceiver = receipt.receiver?.trim().orEmpty()
    if (claimReceiver.isNotEmpty() && providerReceiver.isNotEmpty() && !receiversMatch(claimReceiver, providerReceiver)) {
        mismatches.add(
            if (isAm) {
                "ስክሪንሾቱ ተቀባዩን \"$claimReceiver\" ይላል፣ ነገር ግን አገልግሎት ሰጪው \"$providerReceiver\" ይላል።"
            } else {
                "Screenshot says receiver \"$claimReceiver\" but the provider says \"$providerReceiver\"."
            }
        )
    }

    val cleanExpectedReceiver = expectedReceiver?.trim().orEmpty()
    if (cleanExpectedReceiver.isNotEmpty() && providerReceiver.isNotEmpty() && !receiversMatch(cleanExpectedReceiver, providerReceiver)) {
        mismatches.add(
            if (isAm) {
                "የጠበቁት ተቀባይ \"$cleanExpectedReceiver\" ነው፣ ነገር ግን አገልግሎት ሰጪው \"$providerReceiver\" ይላል።"
            } else {
                "Expected receiver \"$cleanExpectedReceiver\" does not match provider \"$providerReceiver\"."
            }
        )
    }

    val statusLower = receipt.status.lowercase(Locale.ROOT)
    val isCompleted = "completed" in statusLower || "success" in statusLower
    if (!isCompleted) {
        mismatches.add(
            if (isAm) {
                "የክፍያ ሁኔታ አልተጠናቀቀም (${receipt.status.ifBlank { "ያልታወቀ" }})"
            } else {
                "Payment status is not completed (${receipt.status.ifBlank { "unknown" }})"
            }
        )
    }

    if (claims == null || (claims.amount == null && claimReceiver.isEmpty())) {
        warnings.add(
            if (isAm) {
                "ከስክሪንሾቱ መጠን ወይም ተቀባይ ማንበብ አልተቻለም፤ ስለዚህ የግብይት ቁጥሩ ብቻ ተነጻጽሯል።"
            } else {
                "No amount or receiver could be read from the screenshot, so only the number was compared."
            }
        )
    }

    return if (mismatches.isEmpty()) {
        PaymentCheckResult(
            verdict = PaymentVerdict.VERIFIED,
            provider = provider,
            transactionNumber = transactionNumber,
            providerReceipt = receipt,
            mismatches = emptyList(),
            warnings = warnings,
            message = if (isAm) {
                "ከአገልግሎት ሰጪው መረጃ ጋር ይዛመዳል።"
            } else {
                "Matches the provider's record."
            }
        )
    } else {
        PaymentCheckResult(
            verdict = PaymentVerdict.MISMATCH,
            provider = provider,
            transactionNumber = transactionNumber,
            providerReceipt = receipt,
            mismatches = mismatches,
            warnings = warnings,
            message = if (isAm) {
                "ዝርዝሮቹ አይዛመዱም፤ ሀሰተኛ ወይም የተስተካከለ ደረሰኝ ሊሆን ይችላል።"
            } else {
                "Details do not match: possible fake or edited receipt."
            }
        )
    }
}

/**
 * Matches expected receiver text against the provider receiver by substring, last 4 digits, or word overlap.
 */
internal fun receiversMatch(expected: String, actual: String): Boolean {
    val expLower = expected.trim().lowercase(Locale.ROOT)
    val actLower = actual.trim().lowercase(Locale.ROOT)
    if (expLower.isEmpty() || actLower.isEmpty()) return true
    if (actLower.contains(expLower) || expLower.contains(actLower)) return true

    val expDigits = expLower.filter(Char::isDigit)
    val actDigits = actLower.filter(Char::isDigit)
    if (expDigits.length >= 4 && actDigits.contains(expDigits.takeLast(4))) return true

    val expWords = expLower.split(Regex("[^a-z0-9\\u1200-\\u137F]+")).filter { it.length >= 2 }.toSet()
    val actWords = actLower.split(Regex("[^a-z0-9\\u1200-\\u137F]+")).filter { it.length >= 2 }.toSet()
    if (expWords.isEmpty()) return false
    val overlap = expWords.count { it in actWords }
    return overlap * 2 >= expWords.size
}

/**
 * Formats a BigDecimal currency amount with comma separators and optional decimals.
 */
fun formatAmount(amount: BigDecimal): String {
    val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = if (amount.stripTrailingZeros().scale() > 0) 2 else 0
        maximumFractionDigits = 2
    }
    return formatter.format(amount)
}

/**
 * Formats a Unix epoch timestamp into a short readable date string.
 */
private fun formatShortDate(timestampMillis: Long): String {
    return SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US).format(Date(timestampMillis))
}

/**
 * Translates common ProviderClient error messages into Amharic when needed.
 */
private fun localizeUnableMessage(message: String, isAm: Boolean): String {
    if (!isAm) return message
    val lower = message.lowercase(Locale.ROOT)
    return when {
        "last 8 digits" in lower -> "ለ CBE FT ቁጥር የተቀባዩን ሂሳብ የመጨረሻ 8 አሃዞች ያስገቡ (ወይም የደረሰኙን QR ኮድ ይቃኙ)።"
        "could not be read" in lower -> "የአገልግሎት ሰጪው ገጽ ሊነበብ አልቻለም።"
        "redirect" in lower -> "መደበኛ ያልሆነ አድራሻ ተከልክሏል።"
        "only letters and digits" in lower -> "የግብይት ቁጥሩ ፊደላትና ቁጥሮች ብቻ መያዝ አለበት (እስከ 40)።"
        else -> "የአገልግሎት ሰጪውን ገጽ መድረስ አልተቻለም። የኢንተርኔት ግንኙነትዎን ያረጋግጡና እንደገና ይሞክሩ።"
    }
}
