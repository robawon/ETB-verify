package com.example.data.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import java.util.Date

enum class UserRole(val wireValue: String) {
    BANK("bank"),
    CITY_ADMIN("city_admin");

    companion object {
        fun fromWire(raw: String?): UserRole? =
            entries.firstOrNull { it.wireValue == raw }
    }
}

enum class UserLevel(val wireValue: String) {
    STAFF("staff"),
    MANAGER("manager");

    companion object {
        fun fromWire(raw: String?): UserLevel? =
            entries.firstOrNull { it.wireValue == raw }
    }
}

enum class UserStatus(val wireValue: String) {
    PENDING("pending"),
    APPROVED("approved"),
    REJECTED("rejected"),
    DISABLED("disabled");

    companion object {
        fun fromWire(raw: String?): UserStatus? =
            entries.firstOrNull { it.wireValue == raw }
    }
}

enum class ReportStatus(val wireValue: String) {
    SUBMITTED("submitted"),
    BANK_VERIFIED("bank_verified"),
    INVESTIGATING("investigating"),
    CLOSED("closed");

    companion object {
        fun fromWire(raw: String?): ReportStatus =
            entries.firstOrNull { it.wireValue == raw } ?: SUBMITTED
    }
}

enum class BankDecision(val wireValue: String) {
    COUNTERFEIT("counterfeit"),
    GENUINE("genuine");

    companion object {
        fun fromWire(raw: String?): BankDecision? =
            entries.firstOrNull { it.wireValue == raw }
    }
}

enum class AlertSeverity(val wireValue: String) {
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high"),
    CRITICAL("critical");

    companion object {
        fun fromWire(raw: String?): AlertSeverity =
            entries.firstOrNull { it.wireValue == raw } ?: MEDIUM
    }
}

object PendingSyncStatus {
    const val WAITING = "waiting"
    const val UPLOADED = "uploaded"
    const val FAILED = "failed"
}

@Keep
@IgnoreExtraProperties
data class OfficeDoc(
    @DocumentId
    val id: String = "",
    val name: String = "",
    val type: String = "",
    val city: String = "",
    val active: Boolean = false,
    val createdAt: Timestamp? = null
) {
    val roleType: UserRole? get() = UserRole.fromWire(type)
}

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "",
    val level: String = "",
    val officeId: String = "",
    val status: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val parsedRole: UserRole? get() = UserRole.fromWire(role)
    val parsedLevel: UserLevel? get() = UserLevel.fromWire(level)
    val parsedStatus: UserStatus? get() = UserStatus.fromWire(status)
    val approved: Boolean get() = parsedStatus == UserStatus.APPROVED
    val approvedManager: Boolean get() = approved && parsedLevel == UserLevel.MANAGER
}

@Keep
@IgnoreExtraProperties
data class ReportDoc(
    @DocumentId
    val id: String = "",
    val reporterUid: String = "",
    val denomination: Long = 0L,
    val serialNumber: String = "",
    val confidence: Double = 0.0,
    val locationText: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val notes: String = "",
    val bankOfficeId: String = "",
    val cityOfficeId: String = "",
    val status: String = ReportStatus.SUBMITTED.wireValue,
    val bankDecision: String? = null,
    val bankNotes: String? = null,
    val bankUpdatedByUid: String? = null,
    val cityNotes: String? = null,
    val cityUpdatedByUid: String? = null,
    val scannedAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val parsedStatus: ReportStatus get() = ReportStatus.fromWire(status)
    val parsedBankDecision: BankDecision? get() = BankDecision.fromWire(bankDecision)
}

@Keep
@IgnoreExtraProperties
data class AlertDoc(
    @DocumentId
    val id: String = "",
    val title: String = "",
    val titleAm: String = "",
    val message: String = "",
    val messageAm: String = "",
    val cityOfficeId: String = "",
    val city: String = "",
    val severity: String = AlertSeverity.MEDIUM.wireValue,
    val denomination: Long? = null,
    val relatedSerial: String = "",
    val active: Boolean = true,
    val createdByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val parsedSeverity: AlertSeverity get() = AlertSeverity.fromWire(severity)
}

/**
 * Pure payload builders aligned 1:1 with firestore.rules.
 * Optional null keys are stripped so rules checking `!(key in data)` pass cleanly.
 */
object FirestorePayloads {
    fun userRegistrationMap(
        uid: String,
        email: String,
        displayName: String,
        role: UserRole,
        officeId: String
    ): Map<String, Any> = mapOf(
        "uid" to uid,
        "email" to email.trim(),
        "displayName" to displayName.trim(),
        "role" to role.wireValue,
        "level" to UserLevel.STAFF.wireValue,
        "officeId" to officeId.trim(),
        "status" to UserStatus.PENDING.wireValue,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun userStatusUpdateMap(nextStatus: UserStatus): Map<String, Any> = mapOf(
        "status" to nextStatus.wireValue,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun reportCreateMap(
        reporterUid: String,
        denomination: Int,
        serialNumber: String,
        confidence: Float,
        locationText: String,
        latitude: Double?,
        longitude: Double?,
        notes: String,
        bankOfficeId: String,
        cityOfficeId: String,
        scannedAtMs: Long
    ): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "reporterUid" to reporterUid,
            "denomination" to denomination,
            "serialNumber" to serialNumber.trim(),
            "confidence" to confidence.toDouble().coerceIn(0.0, 1.0),
            "locationText" to locationText.trim(),
            "bankOfficeId" to bankOfficeId.trim(),
            "cityOfficeId" to cityOfficeId.trim(),
            "status" to ReportStatus.SUBMITTED.wireValue,
            "scannedAt" to Timestamp(Date(scannedAtMs)),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (latitude != null && longitude != null) {
            raw["latitude"] = latitude
            raw["longitude"] = longitude
        }
        if (notes.isNotBlank()) {
            raw["notes"] = notes.trim()
        }
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }

    fun rateLimitMap(reportId: String): Map<String, Any> = mapOf(
        "lastReportId" to reportId,
        "lastReportAt" to FieldValue.serverTimestamp()
    )

    fun bankDecisionUpdateMap(
        decision: BankDecision,
        bankNotes: String?,
        actorUid: String
    ): Map<String, Any> {
        val nextStatus = if (decision == BankDecision.COUNTERFEIT) {
            ReportStatus.BANK_VERIFIED
        } else {
            ReportStatus.CLOSED
        }
        val raw = mutableMapOf<String, Any?>(
            "status" to nextStatus.wireValue,
            "bankDecision" to decision.wireValue,
            "bankUpdatedByUid" to actorUid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!bankNotes.isNullOrBlank()) {
            raw["bankNotes"] = bankNotes.trim()
        }
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }

    fun cityUpdateMap(
        nextStatus: ReportStatus,
        cityNotes: String?,
        actorUid: String
    ): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "status" to nextStatus.wireValue,
            "cityUpdatedByUid" to actorUid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!cityNotes.isNullOrBlank()) {
            raw["cityNotes"] = cityNotes.trim()
        }
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }

    fun alertCreateMap(
        title: String,
        titleAm: String?,
        message: String,
        messageAm: String?,
        cityOfficeId: String,
        city: String,
        severity: AlertSeverity,
        denomination: Int?,
        relatedSerial: String?,
        active: Boolean,
        createdByUid: String
    ): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "title" to title.trim(),
            "message" to message.trim(),
            "cityOfficeId" to cityOfficeId.trim(),
            "city" to city.trim(),
            "severity" to severity.wireValue,
            "active" to active,
            "createdByUid" to createdByUid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!titleAm.isNullOrBlank()) raw["titleAm"] = titleAm.trim()
        if (!messageAm.isNullOrBlank()) raw["messageAm"] = messageAm.trim()
        if (denomination != null) raw["denomination"] = denomination
        if (!relatedSerial.isNullOrBlank()) raw["relatedSerial"] = relatedSerial.trim()
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }

    fun alertUpdateMap(
        title: String,
        titleAm: String?,
        message: String,
        messageAm: String?,
        severity: AlertSeverity,
        denomination: Int?,
        relatedSerial: String?,
        active: Boolean
    ): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "title" to title.trim(),
            "message" to message.trim(),
            "severity" to severity.wireValue,
            "active" to active,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!titleAm.isNullOrBlank()) raw["titleAm"] = titleAm.trim()
        if (!messageAm.isNullOrBlank()) raw["messageAm"] = messageAm.trim()
        if (denomination != null) raw["denomination"] = denomination
        if (!relatedSerial.isNullOrBlank()) raw["relatedSerial"] = relatedSerial.trim()
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }
}
