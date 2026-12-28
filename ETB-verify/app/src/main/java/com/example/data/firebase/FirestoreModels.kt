package com.example.data.firebase

import androidx.annotation.Keep
import com.example.domain.model.RiskLevel
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudScanRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val denomination: Int = 200,
    val genuine: Boolean = false,
    val confidence: Double = 0.0,
    val serialNumber: String = "",
    val latitude: Double = 9.0320,
    val longitude: Double = 38.7420,
    val locationName: String = "Location not recorded",
    val defectsSummary: String = "",
    val notes: String = "",
    val localPhotoPath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to userId,
            "denomination" to sanitizeDenomination(denomination, allowZero = true),
            "genuine" to genuine,
            "confidence" to confidence.coerceIn(0.0, 1.0),
            "serialNumber" to serialNumber.take(64),
            "latitude" to latitude.coerceIn(-90.0, 90.0),
            "longitude" to longitude.coerceIn(-180.0, 180.0),
            "locationName" to locationName.take(160),
            "defectsSummary" to defectsSummary.take(500),
            "notes" to notes.take(1000),
            "localPhotoPath" to localPhotoPath?.takeIf { it.isNotBlank() }?.take(512),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }
}

@Keep
@IgnoreExtraProperties
data class CloudIncidentReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val denomination: Int = 200,
    val serialNumber: String = "",
    val riskLevel: String = RiskLevel.HIGH.name,
    val subCity: String = "",
    val latitude: Double = 9.0320,
    val longitude: Double = 38.7420,
    val notes: String = "",
    val anonymous: Boolean = true,
    val dispatched: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "denomination" to sanitizeDenomination(denomination, allowZero = false),
        "serialNumber" to serialNumber.take(64),
        "riskLevel" to sanitizeRiskLevel(riskLevel),
        "subCity" to subCity.take(120),
        "latitude" to latitude.coerceIn(-90.0, 90.0),
        "longitude" to longitude.coerceIn(-180.0, 180.0),
        "notes" to notes.take(1500),
        "anonymous" to anonymous,
        "dispatched" to dispatched,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class SharedAlertRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val visibility: String = "COMMUNITY",
    val denomination: Int = 200,
    val serialNumber: String = "",
    val subCity: String = "",
    val riskLevel: String = RiskLevel.HIGH.name,
    val latitude: Double = 9.0320,
    val longitude: Double = 38.7420,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "visibility" to "COMMUNITY",
        "denomination" to sanitizeDenomination(denomination, allowZero = false),
        "serialNumber" to serialNumber.take(64),
        "subCity" to subCity.take(120),
        "riskLevel" to sanitizeRiskLevel(riskLevel),
        "latitude" to latitude.coerceIn(-90.0, 90.0),
        "longitude" to longitude.coerceIn(-180.0, 180.0),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

fun sanitizeDenomination(value: Int, allowZero: Boolean): Int {
    return when (value) {
        10, 50, 100, 200 -> value
        0 -> if (allowZero) 0 else 200
        else -> 200
    }
}

fun sanitizeRiskLevel(raw: String): String {
    return when (raw.trim().uppercase()) {
        "LOW" -> RiskLevel.LOW.name
        "MEDIUM" -> RiskLevel.MEDIUM.name
        "HIGH" -> RiskLevel.HIGH.name
        else -> RiskLevel.HIGH.name
    }
}

fun parseRiskLevel(raw: String): RiskLevel {
    return when (raw.trim().uppercase()) {
        "LOW" -> RiskLevel.LOW
        "MEDIUM" -> RiskLevel.MEDIUM
        "HIGH" -> RiskLevel.HIGH
        else -> RiskLevel.MEDIUM
    }
}

fun buildCloudScanId(timestamp: Long, denomination: Int, isGenuine: Boolean): String {
    val flag = if (isGenuine) "g" else "c"
    return "scan_${timestamp}_${sanitizeDenomination(denomination, allowZero = true)}_$flag"
}
