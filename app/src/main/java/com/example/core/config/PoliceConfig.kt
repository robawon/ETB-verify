package com.example.core.config

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Single source of truth for emergency police contact configuration.
 * Keep POLICE_SMS_NUMBER separate from the voice hotline (991).
 * SMS reporting remains disabled until a tested number is set here.
 */
object PoliceConfig {
    const val POLICE_CALL_NUMBER: String = "991"
    const val POLICE_SMS_NUMBER: String = ""

    fun isSmsConfigured(): Boolean = POLICE_SMS_NUMBER.isNotBlank()

    fun buildMapLink(lat: Double, lng: Double): String {
        val latStr = String.format(Locale.US, "%.6f", lat)
        val lngStr = String.format(Locale.US, "%.6f", lng)
        return "https://maps.google.com/?q=$latStr,$lngStr"
    }

    fun formatTimestamp(timestampMs: Long): String =
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(timestampMs))

    fun buildPoliceSmsBody(
        denomination: Int,
        serialNumber: String,
        timestampMs: Long,
        placeName: String,
        lat: Double?,
        lng: Double?
    ): String {
        val lines = mutableListOf<String>()
        lines.add("ETB Verify - Suspected Counterfeit Note")
        lines.add("Denomination: ${if (denomination > 0) "$denomination ETB" else "Unknown"}")
        lines.add("Serial: ${serialNumber.ifBlank { "Not detected" }}")
        lines.add("Time: ${formatTimestamp(timestampMs)}")
        if (placeName.isNotBlank()) {
            lines.add("Place: ${placeName.trim()}")
        }
        if (lat != null && lng != null) {
            val latStr = String.format(Locale.US, "%.6f", lat)
            val lngStr = String.format(Locale.US, "%.6f", lng)
            lines.add("Coordinates: $latStr, $lngStr")
            lines.add("Map: ${buildMapLink(lat, lng)}")
        } else if (placeName.isBlank()) {
            lines.add("Location: Not available")
        }
        return lines.joinToString("\n")
    }
}
