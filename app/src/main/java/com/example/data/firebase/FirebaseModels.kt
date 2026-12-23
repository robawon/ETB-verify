package com.example.data.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class OfficeType(val wireValue: String) {
    BANK("bank"),
    CITY_ADMIN("city_admin");

    companion object {
        fun fromWire(value: String): OfficeType =
            entries.firstOrNull { it.wireValue == value } ?: BANK
    }
}

enum class StaffLevel(val wireValue: String) {
    STAFF("staff"),
    MANAGER("manager");

    companion object {
        fun fromWire(value: String): StaffLevel =
            entries.firstOrNull { it.wireValue == value } ?: STAFF
    }
}

enum class StaffStatus(val wireValue: String) {
    PENDING("pending"),
    ACTIVE("active"),
    REJECTED("rejected");

    companion object {
        fun fromWire(value: String): StaffStatus =
            entries.firstOrNull { it.wireValue == value } ?: PENDING
    }
}

enum class ReportStatus(val wireValue: String) {
    SUBMITTED("submitted"),
    BANK_VERIFIED("bank_verified"),
    INVESTIGATING("investigating"),
    CLOSED("closed");

    companion object {
        fun fromWire(value: String): ReportStatus =
            entries.firstOrNull { it.wireValue == value } ?: SUBMITTED
    }
}

enum class BankOutcome(val wireValue: String) {
    PENDING("pending"),
    GENUINE("genuine"),
    COUNTERFEIT("counterfeit");

    companion object {
        fun fromWire(value: String): BankOutcome =
            entries.firstOrNull { it.wireValue == value } ?: PENDING
    }
}

enum class AlertSeverity(val wireValue: String) {
    INFO("info"),
    WARNING("warning"),
    CRITICAL("critical");

    companion object {
        fun fromWire(value: String): AlertSeverity =
            entries.firstOrNull { it.wireValue == value } ?: WARNING
    }
}

sealed class BackendUiState<out T> {
    data object Loading : BackendUiState<Nothing>()
    data class Success<T>(val data: T) : BackendUiState<T>()
    data class Error(val message: String) : BackendUiState<Nothing>()
}

@Keep
@IgnoreExtraProperties
data class Office(
    @DocumentId val id: String = "",
    val name: String = "",
    val type: String = "bank",
    val city: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val officeType: OfficeType get() = OfficeType.fromWire(type)
}

@Keep
@IgnoreExtraProperties
data class StaffProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val role: String = "bank",
    val level: String = "staff",
    val status: String = "pending",
    val officeId: String = "",
    val approvedBy: String? = null,
    val approvedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val roleType: OfficeType get() = OfficeType.fromWire(role)
    val staffLevel: StaffLevel get() = StaffLevel.fromWire(level)
    val staffStatus: StaffStatus get() = StaffStatus.fromWire(status)
}

@Keep
@IgnoreExtraProperties
data class CounterfeitReport(
    @DocumentId val id: String = "",
    val reporterUid: String = "",
    val denomination: Long = 200L,
    val serialNumber: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val locationText: String = "",
    val notes: String = "",
    val bankOfficeId: String = "",
    val cityOfficeId: String = "",
    val status: String = "submitted",
    val bankOutcome: String = "pending",
    val bankNotes: String = "",
    val bankReviewedBy: String? = null,
    val bankReviewedAt: Timestamp? = null,
    val cityNotes: String = "",
    val cityUpdatedBy: String? = null,
    val cityUpdatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val reportStatus: ReportStatus get() = ReportStatus.fromWire(status)
    val outcome: BankOutcome get() = BankOutcome.fromWire(bankOutcome)
}

@Keep
@IgnoreExtraProperties
data class CityAlert(
    @DocumentId val id: String = "",
    val cityOfficeId: String = "",
    val title: String = "",
    val message: String = "",
    val severity: String = "warning",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val alertSeverity: AlertSeverity get() = AlertSeverity.fromWire(severity)
}
