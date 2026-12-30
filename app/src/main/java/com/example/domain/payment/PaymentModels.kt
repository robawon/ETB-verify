package com.example.domain.payment

import java.math.BigDecimal

/**
 * Supported Ethiopian payment providers for receipt verification.
 */
enum class PaymentProvider {
    TELEBIRR,
    CBE
}

/**
 * Verification verdict returned after checking a payment against the official provider page.
 */
enum class PaymentVerdict {
    VERIFIED,
    MISMATCH,
    NOT_FOUND,
    UNABLE_TO_CHECK
}

/**
 * Best-effort details extracted locally from a receipt screenshot, link, or pasted text.
 */
data class ReceiptClaims(
    val provider: PaymentProvider? = null,
    val transactionNumber: String? = null,
    val amount: BigDecimal? = null,
    val receiverText: String? = null,
    val senderText: String? = null,
    val dateText: String? = null,
    val totalDebitedAmount: BigDecimal? = null,
    val totalFeesAmount: BigDecimal? = null,
    val ocrTransactionNumber: String? = null
)

/**
 * Details parsed from the provider's official receipt page.
 */
data class ProviderReceipt(
    val transactionNumber: String,
    val amount: BigDecimal?,
    val status: String,
    val sender: String?,
    val receiver: String?,
    val dateText: String?
)

/**
 * Final outcome returned to the UI after comparing receipt claims with the provider record.
 */
data class PaymentCheckResult(
    val verdict: PaymentVerdict,
    val provider: PaymentProvider,
    val transactionNumber: String,
    val providerReceipt: ProviderReceipt?,
    val mismatches: List<String>,
    val warnings: List<String>,
    val message: String
)

/**
 * Output of on-device receipt image or text reading (OCR + QR codes).
 */
data class ReceiptReadResult(
    val ocrText: String,
    val qrValues: List<String>,
    val detectedProvider: PaymentProvider?,
    val claims: ReceiptClaims,
    val unofficialUrls: List<String> = emptyList(),
    val officialReceiptUrl: String? = null
)

/**
 * Compact history record saved locally without storing receipt images or personal names.
 */
data class PaymentCheckRecord(
    val provider: PaymentProvider,
    val transactionNumber: String,
    val verdict: PaymentVerdict,
    val amount: String?,
    val timestampMillis: Long
)
