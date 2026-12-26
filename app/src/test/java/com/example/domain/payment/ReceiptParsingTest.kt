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
}
