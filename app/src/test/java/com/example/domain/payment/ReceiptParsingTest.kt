package com.example.domain.payment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Plain JUnit tests for receipt transaction-number extraction, host allow-listing, URL building,
 * date matching, and amount normalization.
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
     * Verifies extracting a CBE FT transaction number and amount from labeled receipt text.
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
     * Verifies a bare hyphenated CBE Receipt ID builds the mbreciept.cbe.com.et URL cleanly.
     */
    @Test
    fun `builds official URL for bare hyphenated CBE receipt id`() {
        val receiptId = "0123-ABCD-9876"
        val parsed = parseReceiptText(receiptId)
        assertEquals(receiptId, parsed.claims.transactionNumber)
        assertEquals(
            "https://mbreciept.cbe.com.et/$receiptId",
            buildOfficialReceiptUrl(PaymentProvider.CBE, receiptId)
        )
    }

    /**
     * Verifies an existing allow-listed apps.cbe.com.et:100 URL is preserved exact as it is.
     */
    @Test
    fun `preserves allow-listed CBE legacy link exact as received`() {
        val link = "https://apps.cbe.com.et:100/?id=FT26337LHS2312345678"
        val parsed = parseReceiptText(link)
        assertEquals(PaymentProvider.CBE, parsed.detectedProvider)
        assertEquals(link, parsed.officialReceiptUrl)
        assertEquals(
            link,
            buildOfficialReceiptUrl(PaymentProvider.CBE, "FT26337LHS2312345678", parsed.officialReceiptUrl)
        )
    }

    /**
     * Verifies recognizing a schemeless official CBE legacy URL and preserving it as HTTPS.
     */
    @Test
    fun `extracts official CBE link from schemeless link`() {
        val text = "apps.cbe.com.et:100/?id=FT26337LHS2312345678"
        val parsed = parseReceiptText(text)
        assertEquals(PaymentProvider.CBE, parsed.detectedProvider)
        assertEquals("https://apps.cbe.com.et:100/?id=FT26337LHS2312345678", parsed.officialReceiptUrl)
        assertEquals(
            "https://apps.cbe.com.et:100/?id=FT26337LHS2312345678",
            buildOfficialReceiptUrl(PaymentProvider.CBE, parsed.claims.transactionNumber!!, parsed.officialReceiptUrl)
        )
    }

    /**
     * Verifies an FT-only CBE reference without a QR code or link returns no official URL.
     */
    @Test
    fun `returns null URL for FT-only CBE reference without QR or link`() {
        assertNull(buildOfficialReceiptUrl(PaymentProvider.CBE, "FT26337LHS23", officialReceiptUrl = null))
    }

    /**
     * Verifies strict HTTPS host and port allow-listing rejects plain HTTP and unexpected ports.
     */
    @Test
    fun `strictly allows only official HTTPS hosts and ports`() {
        assertTrue(isAllowedOfficialHost("https://apps.cbe.com.et:100/?id=FT26337LHS2312345678"))
        assertTrue(isAllowedOfficialHost("https://mbreciept.cbe.com.et/FT26337LHS23"))
        assertTrue(isAllowedOfficialHost("https://transactioninfo.ethiotelecom.et/receipt/DDQ18SQ4KF"))

        assertFalse(isAllowedOfficialHost("http://apps.cbe.com.et:100/?id=FT26337LHS2312345678"))
        assertFalse(isAllowedOfficialHost("https://apps.cbe.com.et:8080/?id=FT26337LHS2312345678"))
        assertFalse(isAllowedOfficialHost("https://apps.cbe.com.et/?id=FT26337LHS2312345678"))
        assertFalse(isAllowedOfficialHost("https://evil.example.com/receipt/DDQ18SQ4KF"))
    }

    /**
     * Verifies datesRoughlyMatch accepts equivalent calendar dates and flags mismatched days or years.
     */
    @Test
    fun `compares receipt dates roughly by calendar tokens`() {
        assertTrue(datesRoughlyMatch("27/12/2026 09:49", "2026-12-27"))
        assertFalse(datesRoughlyMatch("27/12/2026", "20/12/2025"))
        assertFalse(datesRoughlyMatch("27/12/2026", "05/03/2026"))
    }

    /**
     * Verifies verifyCbeSlipReferenceMatches catches slips belonging to a different FT reference.
     */
    @Test
    fun `verifies CBE slip reference matches queried FT number`() {
        val matchingSlip = "Customer Receipt\nReference No: FT26337LHS23\nAmount: 24,254.00 ETB"
        val differentSlip = "Customer Receipt\nReference No: FT99999XYZ11\nAmount: 24,254.00 ETB"
        assertTrue(verifyCbeSlipReferenceMatches(matchingSlip, "FT26337LHS23"))
        assertFalse(verifyCbeSlipReferenceMatches(differentSlip, "FT26337LHS23"))
        assertFalse(verifyCbeSlipReferenceMatches("Customer Receipt\nAmount: 24,254.00 ETB", "FT26337LHS23"))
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

    /**
     * Verifies parsing the real CBE Transaction Summary paragraph layout shown in the user's screenshot.
     */
    @Test
    fun `parses real CBE transaction summary paragraph`() {
        val text = """
            Transaction Completed Successfully!
            Transaction Summary
            ETB 24,254.00 has been debited from Robel
            Wondwesen Bekele ETB-0376 for Zeritu Amare
            Gerba ETB-5522 on Dec 03, 2026 05:52 PM
            with transaction ID: FT26337LHS23. Reason:
            MB Transfer
            Total Amount Debited: ETB24257.60
            Commercial Bank of Ethiopia
        """.trimIndent()
        val parsed = parseReceiptText(text)
        assertEquals(PaymentProvider.CBE, parsed.detectedProvider)
        assertEquals("FT26337LHS23", parsed.claims.transactionNumber)
        assertEquals(0, BigDecimal("24254.00").compareTo(parsed.claims.amount))
        assertEquals("Robel Wondwesen Bekele", parsed.claims.senderText)
        assertEquals("Zeritu Amare Gerba", parsed.claims.receiverText)
        val dateText = parsed.claims.dateText
        assertEquals("Dec 03, 2026 05:52 PM", dateText)
        assertTrue(dateText != null && datesRoughlyMatch(dateText, "2026-12-03"))
        assertFalse(dateText != null && datesRoughlyMatch(dateText, "2026-11-03"))
    }

    /**
     * Verifies parsing the real Telebirr app receipt layout even when the word Telebirr is absent.
     */
    @Test
    fun `parses real Telebirr receipt layout without brand name`() {
        val text = """
            Successful
            -33,008.00 (ETB)
            Transaction Time: 2026/08/24 21:03:45
            Transaction Type: Transfer Money
            Transaction To: minesnot
            Transaction Number: DHO54YZ723
            QR Code
        """.trimIndent()
        val parsed = parseReceiptText(text)
        assertEquals(PaymentProvider.TELEBIRR, parsed.detectedProvider)
        assertEquals("DHO54YZ723", parsed.claims.transactionNumber)
        assertEquals(0, BigDecimal("33008.00").compareTo(parsed.claims.amount))
        assertEquals("minesnot", parsed.claims.receiverText)
        assertEquals("2026/08/24 21:03:45", parsed.claims.dateText)
    }

    /**
     * Verifies parseCbePage extracts all fields from a WebView-rendered CBE mbreciept.cbe.com.et summary page.
     */
    @Test
    fun `parses rendered CBE SPA receipt summary page`() {
        val lines = listOf(
            "Thank you",
            "Success",
            "Transaction Completed Successfully!",
            "Transaction Summary",
            "ETB 24,254.00 has been debited from Robel Wondwesen Bekele ETB-0376 for Zeritu Amare Gerba ETB-5522 on Dec 03, 2026 05:52 PM with transaction ID: FT26337LHS23. Reason: MB Transfer"
        )
        val parsed = parseCbePage(lines, "v2-hfHCx0nVVkJSQGkwckaV")
        assertEquals("FT26337LHS23", parsed?.transactionNumber)
        assertEquals("Completed", parsed?.status)
        assertEquals(0, BigDecimal("24254.00").compareTo(parsed?.amount))
        assertEquals("Robel Wondwesen Bekele", parsed?.sender)
        assertEquals("Zeritu Amare Gerba", parsed?.receiver)
        assertEquals("Dec 03, 2026 05:52 PM", parsed?.dateText)
    }

    /**
     * Verifies SPA shell detection and strict HTTPS host checking for the CBE headless WebView renderer.
     */
    @Test
    fun `detects JS SPA shell and strictly allow-lists CBE WebView hosts`() {
        val spaHtml = "<!doctype html><html><body><div id=\"root\"></div><script src=\"/assets/index.js\"></script></body></html>"
        assertTrue(looksLikeJsAppShell(spaHtml, emptyList()))
        assertFalse(looksLikeJsAppShell("<html><body><p>Amount: 500 ETB</p><p>Status: Completed</p><p>Payer: A</p><p>Receiver: B</p></body></html>", listOf("Amount: 500 ETB", "Status: Completed", "Payer: A", "Receiver: B")))

        assertTrue(isAllowedCbeWebViewHost("https://mbreciept.cbe.com.et/v2-hfHCx0nVVkJSQGkwckaV"))
        assertTrue(isAllowedCbeWebViewHost("https://mb.cbe.com.et/api/v1/transactions/public/transaction-detail/v2-hfHCx0nVVkJSQGkwckaV"))
        assertFalse(isAllowedCbeWebViewHost("http://mbreciept.cbe.com.et/v2-hfHCx0nVVkJSQGkwckaV"))
        assertFalse(isAllowedCbeWebViewHost("https://evil.example.com/v2-hfHCx0nVVkJSQGkwckaV"))
    }

    /**
     * Verifies CBE VAT Reg. Date (01/01/2003) is skipped in favor of the actual transaction date.
     */
    @Test
    fun `skips CBE VAT registration date and picks real payment date`() {
        val lines = listOf(
            "Commercial Bank of Ethiopia",
            "VAT Reg. Date: 01/01/2003",
            "Status: COMPLETED",
            "Amount: 155 ETB",
            "Sender: Robel Wondwesen Bekele",
            "Receiver: Hawaz Atalay Melese",
            "Payment Date & Time: Dec 28, 2026 03:18 PM"
        )
        val parsed = parseCbePage(lines, "v2-hfHCx0ZoiOms5zpOneZn")
        assertEquals(0, BigDecimal("155").compareTo(parsed?.amount))
        assertEquals("COMPLETED", parsed?.status)
        assertEquals("Robel Wondwesen Bekele", parsed?.sender)
        assertEquals("Hawaz Atalay Melese", parsed?.receiver)
        assertEquals("Dec 28, 2026 03:18 PM", parsed?.dateText)
    }

    /**
     * Verifies split-line VAT Reg. Date (01/01/2003) does not produce a fake date mismatch.
     */
    @Test
    fun `ignores standalone VAT registration placeholder date`() {
        val lines = listOf(
            "VAT Reg. Date",
            "01/01/2003",
            "Amount: 155 ETB",
            "Status: COMPLETED",
            "Sender: Robel Wondwesen Bekele",
            "Receiver: Hawaz Atalay Melese"
        )
        val parsed = parseCbePage(lines, "v2-hfHCx0ZoiOms5zpOneZn")
        assertNull(parsed?.dateText)
        assertTrue(isPlaceholderBankDate("01/01/2003"))
        assertFalse(isPlaceholderBankDate("28/12/2026"))
        assertTrue(datesRoughlyMatch("Dec 28, 2026 03:18 PM", "28/12/2026 15:18"))
        assertFalse(datesRoughlyMatch("Dec 28, 2026 03:18 PM", "Dec 27, 2026 03:18 PM"))
    }

    /**
     * Verifies the fake green CBE receipt (9,000.00 debited vs Total Amount Debited 2000) is parsed and flagged as tampered.
     */
    @Test
    fun `detects internal amount contradiction on fake green CBE receipt`() {
        val text = """
            Thank You!
            Success
            Message
            ETB 9,000.00 debited from ABDI NUMER A/TEMAM for Mr Bereket Teketel Lonasako-ETB-2677 on 22-Jan-2025 with transaction ID: FT25023M59ZB.
            Total Amount Debited ETB 2000 with commission of ETB 0 and 15% VAT of ETB0.00.
            Commercial Bank of Ethiopia
        """.trimIndent()
        val parsed = parseReceiptText(text)
        assertEquals(PaymentProvider.CBE, parsed.detectedProvider)
        assertEquals("FT25023M59ZB", parsed.claims.transactionNumber)
        assertEquals("FT25023M59ZB", parsed.claims.ocrTransactionNumber)
        assertEquals(0, BigDecimal("9000.00").compareTo(parsed.claims.amount))
        assertEquals(0, BigDecimal("2000").compareTo(parsed.claims.totalDebitedAmount))
        assertEquals("ABDI NUMER A/TEMAM", parsed.claims.senderText)
        assertEquals("Mr Bereket Teketel Lonasako", parsed.claims.receiverText)
        assertEquals("22-Jan-2025", parsed.claims.dateText)

        val tampering = detectInternalTampering(parsed.claims, isAm = false)
        assertTrue(tampering.isNotEmpty())
    }

    /**
     * Verifies a genuine purple CBE receipt with matching service charge, VAT, and disaster recovery passes math checks.
     */
    @Test
    fun `accepts genuine CBE receipt whose amount plus fees equals total debited`() {
        val text = """
            ETB 24,254.00 has been debited from Robel Wondwesen Bekele ETB-0376 for Zeritu Amare Gerba ETB-5522 on Dec 03, 2026 05:52 PM with transaction ID: FT26337LHS23. Reason: MB Transfer
            Total Amount Debited: ETB24257.60 with Service Charge of ETB3.00, VAT (15%) of ETB0.45 and Disaster Recovery (5%) of ETB0.15.
            Commercial Bank of Ethiopia
        """.trimIndent()
        val parsed = parseReceiptText(text)
        assertEquals(0, BigDecimal("24254.00").compareTo(parsed.claims.amount))
        assertEquals(0, BigDecimal("24257.60").compareTo(parsed.claims.totalDebitedAmount))
        assertEquals(0, BigDecimal("3.60").compareTo(parsed.claims.totalFeesAmount))
        assertTrue(detectInternalTampering(parsed.claims, isAm = false).isEmpty())
    }

    /**
     * Verifies a stolen real QR code pasted onto a forged receipt with a different FT ID is flagged immediately.
     */
    @Test
    fun `flags mismatch when printed FT ID differs from provider record`() {
        val mismatch = detectPrintedVsProviderIdMismatch(
            ocrTx = "FT25023M59ZB",
            providerTx = "FT26337LHS23",
            isAm = false
        )
        assertTrue(mismatch != null)
        assertNull(
            detectPrintedVsProviderIdMismatch(
                ocrTx = "FT26337LHS23",
                providerTx = "FT26337LHS23",
                isAm = false
            )
        )
    }
}
