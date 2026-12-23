package com.example

import com.example.data.firebase.BankDecision
import com.example.data.firebase.FirestorePayloads
import com.example.data.firebase.PendingSyncStatus
import com.example.data.firebase.ReportStatus
import com.example.data.firebase.UserLevel
import com.example.data.firebase.UserRole
import com.example.data.firebase.UserStatus
import com.example.data.local.PendingReportEntity
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM unit tests verifying Phase 2 offline queue defaults and Firestore payload parity.
 */
class Phase2OfflineQueueTest {

    @Test
    fun pendingReport_defaultsToWaitingStatusWithZeroAttempts() {
        val report = PendingReportEntity(
            reportId = "rep-1",
            denomination = 200,
            serialNumber = "AB1234567",
            confidence = 0.92f,
            locationText = "Merkato",
            bankOfficeId = "bank_cbe_merkato",
            cityOfficeId = "city_addis_ababa",
            scannedAt = 1_700_000_000_000L
        )
        assertEquals(PendingSyncStatus.WAITING, report.syncStatus)
        assertEquals(0, report.attemptCount)
        assertEquals("", report.lastError)
    }

    @Test
    fun reportCreateMap_omitsNullOptionalFields_andIncludesScannedAt() {
        val scannedAtMs = 1_700_000_000_000L
        val map = FirestorePayloads.reportCreateMap(
            reporterUid = "anon_1",
            denomination = 100,
            serialNumber = "XY999",
            confidence = 0.88f,
            locationText = "Piassa",
            latitude = null,
            longitude = null,
            notes = "",
            bankOfficeId = "bank_1",
            cityOfficeId = "city_1",
            scannedAtMs = scannedAtMs
        )
        assertFalse(map.containsKey("latitude"))
        assertFalse(map.containsKey("longitude"))
        assertFalse(map.containsKey("notes"))
        assertFalse(map.containsKey("id"))
        assertEquals("submitted", map["status"])
        assertTrue(map["scannedAt"] is Timestamp)
        assertEquals(scannedAtMs / 1000, (map["scannedAt"] as Timestamp).seconds)
    }

    @Test
    fun staffRegistrationMap_forcesPendingStaff() {
        val map = FirestorePayloads.userRegistrationMap(
            uid = "u1",
            email = "staff@bank.et",
            displayName = "Abebe",
            role = UserRole.BANK,
            officeId = "bank_1"
        )
        assertEquals(UserLevel.STAFF.wireValue, map["level"])
        assertEquals(UserStatus.PENDING.wireValue, map["status"])
        assertEquals("bank", map["role"])
    }

    @Test
    fun bankDecisionUpdateMap_usesAllowedFieldsOnly() {
        val counterfeitMap = FirestorePayloads.bankDecisionUpdateMap(
            decision = BankDecision.COUNTERFEIT,
            bankNotes = "No thread",
            actorUid = "bank_u1"
        )
        assertEquals(ReportStatus.BANK_VERIFIED.wireValue, counterfeitMap["status"])
        assertEquals(setOf("status", "bankDecision", "bankNotes", "bankUpdatedByUid", "updatedAt"), counterfeitMap.keys)

        val genuineMap = FirestorePayloads.bankDecisionUpdateMap(
            decision = BankDecision.GENUINE,
            bankNotes = null,
            actorUid = "bank_u1"
        )
        assertEquals(ReportStatus.CLOSED.wireValue, genuineMap["status"])
        assertEquals(setOf("status", "bankDecision", "bankUpdatedByUid", "updatedAt"), genuineMap.keys)
    }

    @Test
    fun cityUpdateMap_neverTouchesBankOrOriginalFields() {
        val map = FirestorePayloads.cityUpdateMap(
            nextStatus = ReportStatus.INVESTIGATING,
            cityNotes = "Dispatched",
            actorUid = "city_u1"
        )
        assertEquals(setOf("status", "cityNotes", "cityUpdatedByUid", "updatedAt"), map.keys)
    }
}
