package com.example.presentation.screens.alerts

import com.example.domain.model.HotspotZone
import com.example.domain.model.RiskLevel

enum class AlertRiskFilter {
    ALL,
    HIGH,
    MEDIUM,
    LOW
}

enum class AlertDenomFilter {
    ALL,
    ETB_100,
    ETB_200
}

data class AreaRiskBar(
    val areaName: String,
    val reportsCount: Int,
    val risk: RiskLevel
)

data class AlertsOverviewSummary(
    val activeWarningsCount: Int,
    val totalReportsCount: Int,
    val highRiskCount: Int,
    val mediumRiskCount: Int,
    val lowRiskCount: Int,
    val denom100Count: Int,
    val denom200Count: Int,
    val topAreas: List<AreaRiskBar>
) {
    val hasAlerts: Boolean get() = activeWarningsCount > 0

    val overallRisk: RiskLevel
        get() = when {
            highRiskCount > 0 -> RiskLevel.HIGH
            mediumRiskCount > 0 -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }
}

fun filterAlerts(
    hotspots: List<HotspotZone>,
    query: String,
    riskFilter: AlertRiskFilter,
    denomFilter: AlertDenomFilter
): List<HotspotZone> {
    val trimmed = query.trim().lowercase()
    return hotspots.filter { zone ->
        val matchesQuery = trimmed.isEmpty() ||
            zone.nameEn.lowercase().contains(trimmed) ||
            zone.nameAm.lowercase().contains(trimmed) ||
            zone.subCity.lowercase().contains(trimmed) ||
            zone.batchDescription.lowercase().contains(trimmed)

        val matchesRisk = when (riskFilter) {
            AlertRiskFilter.ALL -> true
            AlertRiskFilter.HIGH -> zone.risk == RiskLevel.HIGH
            AlertRiskFilter.MEDIUM -> zone.risk == RiskLevel.MEDIUM
            AlertRiskFilter.LOW -> zone.risk == RiskLevel.LOW
        }

        val matchesDenom = when (denomFilter) {
            AlertDenomFilter.ALL -> true
            AlertDenomFilter.ETB_100 -> zone.batchDescription.contains("100")
            AlertDenomFilter.ETB_200 -> zone.batchDescription.contains("200")
        }

        matchesQuery && matchesRisk && matchesDenom
    }
}

fun computeAlertsSummary(
    hotspots: List<HotspotZone>,
    isAm: Boolean = false
): AlertsOverviewSummary {
    val highCount = hotspots.count { it.risk == RiskLevel.HIGH }
    val medCount = hotspots.count { it.risk == RiskLevel.MEDIUM }
    val lowCount = hotspots.count { it.risk == RiskLevel.LOW }
    val totalReports = hotspots.sumOf { it.reportsCount }
    val denom100 = hotspots.count { it.batchDescription.contains("100") }
    val denom200 = hotspots.count { it.batchDescription.contains("200") }

    val topAreas = hotspots
        .sortedByDescending { it.reportsCount }
        .take(4)
        .map { zone ->
            AreaRiskBar(
                areaName = if (isAm) zone.nameAm.ifBlank { zone.subCity } else zone.subCity.ifBlank { zone.nameEn },
                reportsCount = zone.reportsCount,
                risk = zone.risk
            )
        }

    return AlertsOverviewSummary(
        activeWarningsCount = hotspots.size,
        totalReportsCount = totalReports,
        highRiskCount = highCount,
        mediumRiskCount = medCount,
        lowRiskCount = lowCount,
        denom100Count = denom100,
        denom200Count = denom200,
        topAreas = topAreas
    )
}

fun buildAlertShareText(alert: HotspotZone, isAm: Boolean): String {
    val name = if (isAm) alert.nameAm.ifBlank { alert.nameEn } else alert.nameEn
    val riskText = when (alert.risk) {
        RiskLevel.HIGH -> if (isAm) "ከፍተኛ ስጋት" else "High Risk"
        RiskLevel.MEDIUM -> if (isAm) "መጠነኛ ስጋት" else "Medium Risk"
        RiskLevel.LOW -> if (isAm) "ዝቅተኛ ስጋት" else "Low Risk"
    }
    return if (isAm) {
        buildString {
            appendLine("⚠️ የETB verify ማስጠንቀቂያ ($riskText)")
            appendLine("ቦታ: $name (${alert.subCity})")
            appendLine("ሪፖርቶች: ${alert.reportsCount} • ${alert.timeAgo}")
            if (alert.batchDescription.isNotBlank()) {
                appendLine("ዝርዝር: ${alert.batchDescription}")
            }
            append("እባክዎ 100 እና 200 ብር ሲቀበሉ በጥንቃቄ ያረጋግጡ።")
        }
    } else {
        buildString {
            appendLine("⚠️ ETB verify Alert ($riskText)")
            appendLine("Area: $name (${alert.subCity})")
            appendLine("Reports: ${alert.reportsCount} • ${alert.timeAgo}")
            if (alert.batchDescription.isNotBlank()) {
                appendLine("Details: ${alert.batchDescription}")
            }
            append("Please inspect 100 & 200 ETB notes carefully before accepting.")
        }
    }
}
