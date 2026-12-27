package com.example.domain.payment

import com.example.data.local.PaymentCheckStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Robolectric tests for PaymentCheckStore filtering/pruning and checkPayment FT-only CBE handling.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PaymentCheckStoreTest {

    /**
     * Verifies PaymentCheckStore ignores UNABLE_TO_CHECK and NOT_FOUND and only persists VERIFIED or MISMATCH.
     */
    @Test
    fun `store saves only VERIFIED or MISMATCH and ignores invalid verdicts`() {
        val tempFile = File.createTempFile("payment_checks_test", ".json")
        try {
            val store = PaymentCheckStore(tempFile)
            store.add(
                PaymentCheckRecord(
                    provider = PaymentProvider.CBE,
                    transactionNumber = "FT26337LHS23",
                    verdict = PaymentVerdict.UNABLE_TO_CHECK,
                    amount = "24,254",
                    timestampMillis = 1000L
                )
            )
            store.add(
                PaymentCheckRecord(
                    provider = PaymentProvider.CBE,
                    transactionNumber = "FT26337LHS23",
                    verdict = PaymentVerdict.NOT_FOUND,
                    amount = null,
                    timestampMillis = 2000L
                )
            )
            assertTrue(store.loadRealResults().isEmpty())
            assertNull(store.findPrevious(PaymentProvider.CBE, "FT26337LHS23"))

            store.add(
                PaymentCheckRecord(
                    provider = PaymentProvider.CBE,
                    transactionNumber = "FT26337LHS23",
                    verdict = PaymentVerdict.VERIFIED,
                    amount = "24,254",
                    timestampMillis = 3000L
                )
            )
            assertEquals(1, store.loadRealResults().size)
            assertEquals(
                PaymentVerdict.VERIFIED,
                store.findPrevious(PaymentProvider.CBE, "FT26337LHS23")?.verdict
            )
        } finally {
            tempFile.delete()
        }
    }

    /**
     * Verifies pruneInvalidVerdicts strips pre-existing UNABLE_TO_CHECK and legacy NEEDS_INFO entries from JSON.
     */
    @Test
    fun `pruneInvalidVerdicts removes legacy unable and needs info records`() {
        val tempFile = File.createTempFile("payment_checks_prune", ".json")
        try {
            tempFile.writeText(
                """
                [
                  {"provider":"CBE","transactionNumber":"FT26337LHS23","verdict":"UNABLE_TO_CHECK","amount":null,"timestampMillis":1000},
                  {"provider":"CBE","transactionNumber":"FT26337LHS24","verdict":"NEEDS_INFO","amount":null,"timestampMillis":2000},
                  {"provider":"CBE","transactionNumber":"FT26337LHS25","verdict":"MISMATCH","amount":"100","timestampMillis":3000}
                ]
                """.trimIndent(),
                Charsets.UTF_8
            )
            val store = PaymentCheckStore(tempFile)
            store.pruneInvalidVerdicts()
            val remaining = store.load()
            assertEquals(1, remaining.size)
            assertEquals("FT26337LHS25", remaining.first().transactionNumber)
            assertEquals(PaymentVerdict.MISMATCH, remaining.first().verdict)
        } finally {
            tempFile.delete()
        }
    }

    /**
     * Verifies checkPayment returns UNABLE_TO_CHECK with the "no QR code or link" message for an FT-only CBE receipt.
     */
    @Test
    fun `checkPayment returns UNABLE_TO_CHECK for FT-only CBE receipt without QR or link`() = runBlocking {
        val tempFile = File.createTempFile("payment_checks_ft_only", ".json")
        try {
            val store = PaymentCheckStore(tempFile)
            val result = checkPayment(
                provider = PaymentProvider.CBE,
                transactionNumber = "FT26337LHS23",
                claims = ReceiptClaims(transactionNumber = "FT26337LHS23"),
                history = store,
                isAm = false,
                officialReceiptUrl = null
            )
            assertEquals(PaymentVerdict.UNABLE_TO_CHECK, result.verdict)
            assertTrue(result.message.contains("no QR code or link"))
            assertTrue(result.warnings.isEmpty())
            assertTrue(store.loadRealResults().isEmpty())
        } finally {
            tempFile.delete()
        }
    }
}
