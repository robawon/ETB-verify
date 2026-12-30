package com.example.domain.payment

import android.content.Context
import com.example.data.local.PaymentCheckStore
import java.math.BigDecimal
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Checks a Telebirr or CBE receipt against the provider's official web page using only what is in the image or pasted link/ID.
 */
suspend fun checkPayment(
    provider: PaymentProvider,
    transactionNumber: String,
    claims: ReceiptClaims?,
    history: PaymentCheckStore,
    isAm: Boolean = false,
    unofficialLinkWarning: Boolean = false,
    officialReceiptUrl: String? = null,
    context: Context? = null
): PaymentCheckResult {
    val cleanNumber = transactionNumber.trim()
    val warnings = mutableListOf<String>()

    if (unofficialLinkWarning) {
        warnings.add(unofficialWebsiteWarning(isAm))
    }

    val previous = history.findPrevious(provider, cleanNumber)
    if (previous != null) {
        val dateText = formatShortDate(previous.timestampMillis)
        val verdictText = localizedVerdictLabel(previous.verdict, isAm)
        warnings.add(
            if (isAm) {
                "ይህ ደረሰኝ ቀደም ብሎ በ $dateText ($verdictText) ተረጋግጧል። አንድ ትክክለኛ ደረሰኝ ለብዙ ሱቆች ሊታይ ስለሚችል ክፍያው ለእርስዎ መሆኑን ያረጋግጡ።"
            } else {
                "This receipt was already checked on $dateText ($verdictText). A real receipt can be shown to many shops, so make sure this payment is really for you."
            }
        )
    }

    val fetchResult = fetchProviderReceipt(
        provider = provider,
        transactionNumber = cleanNumber,
        officialReceiptUrl = officialReceiptUrl,
        context = context
    )
    val wrongHeadline = if (isAm) {
        "ይህ ደረሰኝ ከአገልግሎት ሰጪው መረጃ ጋር አይዛመድም። ሀሰተኛ ወይም የተስተካከለ ሊሆን ይችላል።"
    } else {
        "This receipt does not match the provider's record. It is probably fake or edited."
    }

    val internalMismatches = detectInternalTampering(claims, isAm)
    val result = when (fetchResult) {
        is FetchResult.ReferenceMismatch -> PaymentCheckResult(
            verdict = PaymentVerdict.MISMATCH,
            provider = provider,
            transactionNumber = cleanNumber,
            providerReceipt = fetchResult.receipt,
            mismatches = internalMismatches + listOf(
                if (isAm) "ደረሰኙ ለሌላ ክፍያ ነው።" else fetchResult.message
            ),
            warnings = warnings,
            message = wrongHeadline
        )

        FetchResult.NotFound -> PaymentCheckResult(
            verdict = PaymentVerdict.NOT_FOUND,
            provider = provider,
            transactionNumber = cleanNumber,
            providerReceipt = null,
            mismatches = internalMismatches + listOf(
                if (isAm) {
                    "ይህ ቁጥር ወይም ሊንክ በአገልግሎት ሰጪው ገጽ ላይ አልተገኘም።"
                } else {
                    "No payment with this ID or link exists on the provider's page."
                }
            ),
            warnings = warnings,
            message = wrongHeadline
        )

        is FetchResult.UnableToCheck -> if (internalMismatches.isNotEmpty()) {
            PaymentCheckResult(
                verdict = PaymentVerdict.MISMATCH,
                provider = provider,
                transactionNumber = cleanNumber,
                providerReceipt = null,
                mismatches = internalMismatches,
                warnings = warnings,
                message = wrongHeadline
            )
        } else {
            PaymentCheckResult(
                verdict = PaymentVerdict.UNABLE_TO_CHECK,
                provider = provider,
                transactionNumber = cleanNumber,
                providerReceipt = null,
                mismatches = emptyList(),
                warnings = warnings,
                message = localizeUnableMessage(fetchResult.message, isAm)
            )
        }

        is FetchResult.Found -> evaluateFoundReceipt(
            provider = provider,
            transactionNumber = cleanNumber,
            receipt = fetchResult.receipt,
            claims = claims,
            initialMismatches = internalMismatches,
            warnings = warnings,
            isAm = isAm,
            wrongHeadline = wrongHeadline
        )
    }

    // Only save and count real answers from the provider (VERIFIED or MISMATCH).
    if (result.verdict == PaymentVerdict.VERIFIED || result.verdict == PaymentVerdict.MISMATCH) {
        history.add(
            PaymentCheckRecord(
                provider = provider,
                transactionNumber = cleanNumber,
                verdict = result.verdict,
                amount = result.providerReceipt?.amount?.let(::formatAmount),
                timestampMillis = System.currentTimeMillis()
            )
        )
    }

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
 * Compares the image's amount, date, and sender/receiver names against the fetched official receipt.
 */
private fun evaluateFoundReceipt(
    provider: PaymentProvider,
    transactionNumber: String,
    receipt: ProviderReceipt,
    claims: ReceiptClaims?,
    initialMismatches: List<String> = emptyList(),
    warnings: MutableList<String>,
    isAm: Boolean,
    wrongHeadline: String
): PaymentCheckResult {
    val mismatches = initialMismatches.toMutableList()

    detectPrintedVsProviderIdMismatch(
        ocrTx = claims?.ocrTransactionNumber,
        providerTx = receipt.transactionNumber,
        isAm = isAm
    )?.let { mismatches.add(it) }

    val claimAmount = claims?.amount
    val providerAmount = receipt.amount
    if (claimAmount != null && providerAmount != null && claimAmount.compareTo(providerAmount) != 0) {
        mismatches.add(
            if (isAm) {
                "ምስሉ ${formatAmount(claimAmount)} ብር ይላል፣ ነገር ግን አገልግሎት ሰጪው ${formatAmount(providerAmount)} ብር ይላል።"
            } else {
                "The image says ${formatAmount(claimAmount)} ETB but the provider says ${formatAmount(providerAmount)} ETB."
            }
        )
    }

    val claimReceiver = claims?.receiverText?.trim().orEmpty()
    val providerReceiver = receipt.receiver?.trim().orEmpty()
    if (claimReceiver.isNotEmpty() && providerReceiver.isNotEmpty() && !receiversMatch(claimReceiver, providerReceiver)) {
        mismatches.add(
            if (isAm) {
                "ምስሉ ተቀባዩን \"$claimReceiver\" ይላል፣ ነገር ግን አገልግሎት ሰጪው \"$providerReceiver\" ይላል።"
            } else {
                "The image says receiver \"$claimReceiver\" but the provider says \"$providerReceiver\"."
            }
        )
    }

    val claimSender = claims?.senderText?.trim().orEmpty()
    val providerSender = receipt.sender?.trim().orEmpty()
    if (claimSender.isNotEmpty() && providerSender.isNotEmpty() && !receiversMatch(claimSender, providerSender)) {
        mismatches.add(
            if (isAm) {
                "ምስሉ ላኪውን \"$claimSender\" ይላል፣ ነገር ግን አገልግሎት ሰጪው \"$providerSender\" ይላል።"
            } else {
                "The image says sender \"$claimSender\" but the provider says \"$providerSender\"."
            }
        )
    }

    val claimDate = claims?.dateText?.trim().orEmpty()
    val providerDate = receipt.dateText?.trim().orEmpty()
    if (claimDate.isNotEmpty() && providerDate.isNotEmpty() && !isPlaceholderBankDate(providerDate) && !datesRoughlyMatch(claimDate, providerDate)) {
        mismatches.add(
            if (isAm) {
                "ምስሉ ቀኑን \"$claimDate\" ይላል፣ ነገር ግን አገልግሎት ሰጪው \"$providerDate\" ይላል።"
            } else {
                "The image says date \"$claimDate\" but the provider says \"$providerDate\"."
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

    if (claims == null || (claims.amount == null && claimReceiver.isEmpty() && claimSender.isEmpty())) {
        warnings.add(
            if (isAm) {
                "ከምስሉ መጠን ወይም ስም ማንበብ አልተቻለም፤ ስለዚህ የግብይት ቁጥሩ/ሊንኩ ብቻ ተረጋግጧል።"
            } else {
                "No amount or name could be read from the image, so only the ID/link was checked."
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
                "ይህ ደረሰኝ ከአገልግሎት ሰጪው መረጃ ጋር ይዛመዳል።"
            } else {
                "This receipt matches the provider's record."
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
            message = wrongHeadline
        )
    }
}

private val CBE_FT_COMPARE_REGEX = Regex("^FT[A-Z0-9]{6,22}$")
private val TELEBIRR_ID_COMPARE_REGEX = Regex("^[A-Z0-9]{10}$")
private val FEE_TOLERANCE = BigDecimal("1.00")

/**
 * Checks whether amounts and fees printed inside the same receipt image contradict each other
 * (for example: "ETB 9,000.00 debited" alongside "Total Amount Debited ETB 2000").
 */
internal fun detectInternalTampering(claims: ReceiptClaims?, isAm: Boolean): List<String> {
    if (claims == null) return emptyList()
    val issues = mutableListOf<String>()
    val amount = claims.amount ?: return emptyList()
    val totalDebited = claims.totalDebitedAmount ?: return emptyList()

    if (totalDebited.compareTo(amount) < 0) {
        issues.add(
            if (isAm) {
                "ደረሰኙ ከራሱ ጋር ይቃረናል፤ ዋናው መጠን ${formatAmount(amount)} ብር ሲሆን ጠቅላላ የተቀነሰው ${formatAmount(totalDebited)} ብር ነው።"
            } else {
                "The receipt contradicts itself: amount is ${formatAmount(amount)} ETB but Total Amount Debited is ${formatAmount(totalDebited)} ETB."
            }
        )
        return issues
    }

    val fees = claims.totalFeesAmount
    if (fees != null) {
        val expectedTotal = amount.add(fees)
        val diff = expectedTotal.subtract(totalDebited).abs()
        val totalBelowExpected = totalDebited.compareTo(expectedTotal.subtract(FEE_TOLERANCE)) < 0
        val feesNonZeroMismatch = fees.compareTo(BigDecimal.ZERO) > 0 && diff.compareTo(FEE_TOLERANCE) > 0
        if (totalBelowExpected || feesNonZeroMismatch) {
            issues.add(
                if (isAm) {
                    "የደረሰኙ ሂሳብ አይዛመድም፤ ${formatAmount(amount)} + ${formatAmount(fees)} ክፍያ = ${formatAmount(expectedTotal)} ብር፣ ነገር ግን ደረሰኙ ጠቅላላ ${formatAmount(totalDebited)} ብር ይላል።"
                } else {
                    "The receipt math does not add up: ${formatAmount(amount)} + ${formatAmount(fees)} fees = ${formatAmount(expectedTotal)} ETB, but Total Amount Debited says ${formatAmount(totalDebited)} ETB."
                }
            )
        }
    }
    return issues
}

/**
 * Flags a fake/edited receipt when the printed FT or Telebirr ID differs from the official provider record
 * (catches scams that paste a genuine QR code onto a forged screenshot).
 */
internal fun detectPrintedVsProviderIdMismatch(
    ocrTx: String?,
    providerTx: String?,
    isAm: Boolean
): String? {
    val normOcr = ocrTx?.filter(Char::isLetterOrDigit)?.uppercase(Locale.ROOT).orEmpty()
    val normProv = providerTx?.filter(Char::isLetterOrDigit)?.uppercase(Locale.ROOT).orEmpty()
    if (normOcr.isEmpty() || normProv.isEmpty()) return null

    val bothCbeFt = CBE_FT_COMPARE_REGEX.matches(normOcr) && CBE_FT_COMPARE_REGEX.matches(normProv)
    val bothTelebirr = !normOcr.startsWith("FT") && !normProv.startsWith("FT") &&
        TELEBIRR_ID_COMPARE_REGEX.matches(normOcr) && TELEBIRR_ID_COMPARE_REGEX.matches(normProv)

    if (!bothCbeFt && !bothTelebirr) return null
    val matches = normOcr == normProv ||
        (bothCbeFt && (normOcr.startsWith(normProv) || normProv.startsWith(normOcr)))
    if (matches) return null

    return if (isAm) {
        "ምስሉ የግብይት ቁጥር \"$ocrTx\" ያሳያል፣ ነገር ግን የQR ኮዱ / አገልግሎት ሰጪው መረጃ \"$providerTx\" ነው።"
    } else {
        "The image shows transaction ID \"$ocrTx\" but the QR code / provider record is for \"$providerTx\"."
    }
}

private val MONTH_NAME_TO_NUMBER = mapOf(
    "jan" to "1", "january" to "1",
    "feb" to "2", "february" to "2",
    "mar" to "3", "march" to "3",
    "apr" to "4", "april" to "4",
    "may" to "5",
    "jun" to "6", "june" to "6",
    "jul" to "7", "july" to "7",
    "aug" to "8", "august" to "8",
    "sep" to "9", "sept" to "9", "september" to "9",
    "oct" to "10", "october" to "10",
    "nov" to "11", "november" to "11",
    "dec" to "12", "december" to "12"
)

/**
 * Checks whether two date strings share the same calendar day tokens (month/day/year),
 * converting English month names like "Dec" to numeric months before comparing.
 */
internal fun datesRoughlyMatch(imageDate: String, providerDate: String): Boolean {
    val imgTokens = extractDateTokens(imageDate)
    val provTokens = extractDateTokens(providerDate)
    if (imgTokens.isEmpty() || provTokens.isEmpty()) return true
    val imgYear = imgTokens.firstOrNull { it.length == 4 }
    val provYear = provTokens.firstOrNull { it.length == 4 }
    if (imgYear != null && provYear != null && imgYear != provYear) return false
    val shared = imgTokens.intersect(provTokens).size
    return if (imgYear != null && provYear != null) {
        shared >= 3
    } else {
        shared >= minOf(2, minOf(imgTokens.size, provTokens.size))
    }
}

/**
 * Extracts normalized numeric day/month/year tokens (without time digits when a date precedes a clock time).
 */
private fun extractDateTokens(raw: String): Set<String> {
    val datePart = raw.replace(Regex("\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:AM|PM)?\\b", RegexOption.IGNORE_CASE), " ")
    val lower = datePart.lowercase(Locale.ROOT)
    val numbers = Regex("\\d{1,4}").findAll(lower)
        .map { it.value.trimStart('0').ifEmpty { "0" } }
        .toMutableSet()
    Regex("[a-z]{3,9}").findAll(lower).forEach { match ->
        MONTH_NAME_TO_NUMBER[match.value]?.let { numbers.add(it) }
    }
    return numbers
}

/**
 * Matches expected receiver/sender text against the provider value by substring, last 4 digits, or word overlap.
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
 * Returns a localized short label for a previous payment verdict.
 */
private fun localizedVerdictLabel(verdict: PaymentVerdict, isAm: Boolean): String {
    return when (verdict) {
        PaymentVerdict.VERIFIED -> if (isAm) "ትክክል" else "RIGHT"
        PaymentVerdict.MISMATCH, PaymentVerdict.NOT_FOUND -> if (isAm) "ስህተት" else "WRONG"
        PaymentVerdict.UNABLE_TO_CHECK -> if (isAm) "ማረጋገጥ አልተቻለም" else "COULD NOT CHECK"
    }
}

/**
 * Translates common ProviderClient error messages into Amharic when needed.
 */
private fun localizeUnableMessage(message: String, isAm: Boolean): String {
    if (!isAm) return message
    val lower = message.lowercase(Locale.ROOT)
    return when {
        "no qr code or link" in lower -> "ይህ የCBE ደረሰኝ QR ኮድ ወይም ሊንክ ስለሌለው ሊረጋገጥ አይችልም። የQR ኮዱን የሚያሳይ ስክሪንሾት ወይም ከCBE መተግበሪያ የደረሰኙን ሊንክ ይጠይቁ።"
        "secure connection" in lower -> "ወደ CBE የሚደረገው ደህንነቱ የተጠበቀ ግንኙነት አልተሳካም።"
        "older receipt service" in lower -> "የCBE የድሮ ደረሰኝ አገልግሎት ብዙውን ጊዜ አይገኝም። እንደገና ይሞክሩ፣ በWi-Fi እና በሞባይል ዳታ መካከል ይቀያይሩ፣ ወይም የደረሰኙን ሊንክ ይጠቀሙ።"
        "timed out" in lower -> "ወደ CBE የሚደረገው ግንኙነት ጊዜው አልፏል። እባክዎ እንደገና ይሞክሩ።"
        "could not be read" in lower -> "የአገልግሎት ሰጪው ገጽ ሊነበብ አልቻለም።"
        "redirect" in lower -> "መደበኛ ያልሆነ አድራሻ ተከልክሏል።"
        "10-character telebirr" in lower -> "ትክክለኛ 10-ፊደል/ቁጥር የቴሌብር የግብይት ቁጥር ያስገቡ ወይም ይፋዊውን ሊንክ ይለጥፉ።"
        else -> "የአገልግሎት ሰጪውን ገጽ መድረስ አልተቻለም። የኢንተርኔት ግንኙነትዎን ያረጋግጡና እንደገና ይሞክሩ።"
    }
}
