package com.example.domain.classifier

import com.example.data.firebase.SharedAlertRecord

data class DuplicateSerialMatchResult(
    val normalizedSerial: String,
    val matchCount: Int,
    val locations: List<String>,
    val highestRisk: String,
    val matchedDenominations: List<Int>
)

/**
 * Pure helper for normalizing Ethiopian Birr serial numbers and matching them
 * against live Firestore community counterfeit alerts.
 */
object BanknoteSerialMatcher {
    private val NON_ALNUM_REGEX = Regex("[^A-Z0-9]")

    fun normalizeSerial(raw: String): String {
        val cleaned = raw.trim().uppercase().replace(NON_ALNUM_REGEX, "")
        return if (cleaned.length >= 4) cleaned else ""
    }

    fun findMatches(
        serial: String,
        alerts: List<SharedAlertRecord>
    ): DuplicateSerialMatchResult? {
        val target = normalizeSerial(serial)
        if (target.isEmpty() || alerts.isEmpty()) return null

        val matching = alerts.filter { alert ->
            val candidate = normalizeSerial(alert.serialNumber)
            candidate.isNotEmpty() && candidate == target
        }
        if (matching.isEmpty()) return null

        val locations = matching
            .map { it.subCity.trim().ifEmpty { "Unknown Area" } }
            .distinct()
        val highestRisk = when {
            matching.any { it.riskLevel.equals("HIGH", ignoreCase = true) } || matching.size >= 3 -> "HIGH"
            matching.any { it.riskLevel.equals("MEDIUM", ignoreCase = true) } || matching.size >= 2 -> "MEDIUM"
            else -> "LOW"
        }
        val denominations = matching
            .map { it.denomination }
            .filter { it > 0 }
            .distinct()
            .sorted()

        return DuplicateSerialMatchResult(
            normalizedSerial = target,
            matchCount = matching.size,
            locations = locations,
            highestRisk = highestRisk,
            matchedDenominations = denominations
        )
    }
}
