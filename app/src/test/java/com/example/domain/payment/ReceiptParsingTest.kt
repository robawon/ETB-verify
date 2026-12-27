package com.example.domain.payment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Plain JUnit tests for receipt transaction-number extraction, host allow-listing, and amount normalization.
 */
class ReceiptParsingTest {

    /**
     * Verifies extracting a Telebirr transaction number from an official Telebirr receipt URL.
     */
    @Test
    fun `extracts transaction number from Telebirr link`() {
        val url = "https://transactioninfo.ethiotelecom.et/receipt/DDQ18SQ4KF"
        assertTrue(looksLikeOfficialHost(url))
        assertEquals("DDQ18SQ4KF", extractTransactionNumberFromUrl(url))
        assertEquals(PaymentProvider.TELEBIRR, detectProvider("", listOf(url)))
    }

    /**
     * Verifies extracting a bare 10-character Telebirr transaction number and rejecting unofficial links.
     */
    @Test
    fun `extracts bare 10 character number and flags unofficial host`() {
        val bare = extractTransactionNumber("Transaction No: DDQ18SQ4KF", providerHint = PaymentProvider.TELEBIRR)
        assertEquals("DDQ18SQ4KF", bare)

        val fakeUrl = "https://telebirr-receipt-fake.example.com/receipt/DDQ18SQ4KF"
        assertFalse(looksLikeOfficialHost(fakeUrl))
        assertNull(extractTransactionNumberFromUrl(fakeUrl))
    }

    /**
     * Verifies normalizing comma-separated ETB amounts into BigDecimal values.
     */
    @Test
    fun `normalizes formatted ETB amounts`() {
        assertEquals(0, BigDecimal("1250.00").compareTo(normalizeAmountString("1,250.00 ETB")))
        assertEquals(0, BigDecimal("1250.00").compareTo(extractAmount("Settled Amount: 1,250.00 ETB")))
        assertEquals(0, BigDecimal("150").compareTo(extractAmount("ETB 150")))
    }

    /**
     * Verifies extracting a CBE FT transaction number from labeled receipt text.
     */
    @Test
    fun `extracts CBE FT reference number`() {
        val text = "Commercial Bank of Ethiopia\nReference No: FT24123ABC99\nAmount: 2,500.00 Birr"
        val parsed = parseReceiptText(text)
        assertEquals(PaymentProvider.CBE, parsed.detectedProvider)
        assertEquals("FT24123ABC99", parsed.claims.transactionNumber)
        assertEquals(0, BigDecimal("2500.00").compareTo(parsed.claims.amount))
    }

    /**
     * Verifies parsing a Telebirr URL with query parameters.
     */
    @Test
    fun `extracts transaction number from query parameter`() {
        val url = "https://transactioninfo.ethiotelecom.et/receipt?transactionno=DDQ18SQ4KF"
        assertEquals("DDQ18SQ4KF", extractTransactionNumberFromUrl(url))
    }

    /**
     * Verifies auto-extracting the receiver's last 8 account digits from CBE receipt text.
     */
    @Test
    fun `auto extracts CBE receiver account suffix preferring receiver over sender`() {
        val text = """
            Commercial Bank of Ethiopia
            Payer Account: 1000111122223
            Receiver Account: 1000999988887
            Reference No: FT26337LHS23
            Transferred Amount: 24,254.00 ETB
        """.trimIndent()
        val parsed = parseReceiptText(text)
        assertEquals(PaymentProvider.CBE, parsed.detectedProvider)
        assertEquals("FT26337LHS23", parsed.claims.transactionNumber)
        assertEquals("99988887", parsed.claims.receiverAccountSuffix)
        assertEquals(
            "https://apps.cbe.com.et:100/?id=FT26337LHS2399988887",
            buildOfficialReceiptUrl(
                provider = PaymentProvider.CBE,
                transactionNumber = parsed.claims.transactionNumber!!,
                receiverAccountSuffix = parsed.claims.receiverAccountSuffix
            )
        )
    }

    /**
     * Verifies recognizing a schemeless official CBE legacy URL and pulling its combined FT + 8-digit ID.
     */
    @Test
    fun `extracts combined CBE FT id from schemeless official link`() {
        val text = "apps.cbe.com.et:100/?id=FT26337LHS2312345678"
        val parsed = parseReceiptText(text)
        assertEquals(PaymentProvider.CBE, parsed.detectedProvider)
        assertEquals("FT26337LHS2312345678", parsed.claims.transactionNumber)
        assertEquals("12345678", parsed.claims.receiverAccountSuffix)
        assertEquals(
            "https://apps.cbe.com.et:100/?id=FT26337LHS2312345678",
            buildOfficialReceiptUrl(PaymentProvider.CBE, parsed.claims.transactionNumber!!)
        )
    }

    /**
     * Verifies masked accounts with fewer than 8 trailing digits do not return a bogus suffix.
     */
    @Test
    fun `ignores heavily masked account numbers with fewer than 8 visible digits`() {
        val text = """
            Commercial Bank of Ethiopia
            Receiver Account: 1****5678
            Reference No: FT26337LHS23
        """.trimIndent()
        val parsed = parseReceiptText(text)
        assertNull(parsed.claims.receiverAccountSuffix)
    }

    /**
     * Verifies parsing realistic CBE Customer Receipt lines extracted from a legacy PDF slip.
     */
    @Test
    fun `parses CBE receipt lines for amount, payer, receiver, and status`() {
        val lines = listOf(
            "Commercial Bank of Ethiopia",
            "Customer Receipt",
            "Payer",
            "Abebe Bikila",
            "Receiver",
            "Tigist Tufa",
            "Payment Date & Time",
            "27/12/2026, 09:49:00 AM",
            "Reference No",
            "FT26337LHS23",
            "Transferred Amount",
            "24,254.00 ETB",
            "Status",
            "Completed"
        )
        val parsed = parseCbePage(lines, "FT26337LHS23")
        assertEquals("Completed", parsed?.status)
        assertEquals(0, BigDecimal("24254.00").compareTo(parsed?.amount))
        assertEquals("Abebe Bikila", parsed?.sender)
        assertEquals("Tigist Tufa", parsed?.receiver)
    }
}
