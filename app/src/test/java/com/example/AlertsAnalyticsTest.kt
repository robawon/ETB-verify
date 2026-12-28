package com.example

import com.example.domain.model.HotspotZone
import com.example.domain.model.RiskLevel
import com.example.presentation.screens.alerts.AlertDenomFilter
import com.example.presentation.screens.alerts.AlertRiskFilter
import com.example.presentation.screens.alerts.buildAlertShareText
import com.example.presentation.screens.alerts.computeAlertsSummary
import com.example.presentation.screens.alerts.filterAlerts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertsAnalyticsTest {

    private fun zone(
        id: String,
        nameEn: String,
        subCity: String,
        risk: RiskLevel,
        reports: Int,
        desc: String
    ) = HotspotZone(
        id = id,
        nameEn = nameEn,
        nameAm = nameEn,
        risk = risk,
        reportsCount = reports,
        batchDescription = desc,
        distanceKm = 2.1,
        subCity = subCity,
        timeAgo = "2h ago",
        lat = 9.0,
        lng = 38.7
    )

    @Test
    fun computeSummary_empty_returnsCleanBaseline() {
        val summary = computeAlertsSummary(emptyList())
        assertFalse(summary.hasAlerts)
        assertEquals(0, summary.activeWarningsCount)
        assertEquals(0, summary.totalReportsCount)
        assertEquals(RiskLevel.LOW, summary.overallRisk)
        assertTrue(summary.topAreas.isEmpty())
    }

    @Test
    fun computeSummary_aggregatesRiskLevelsAndTopAreasSortedByReports() {
        val hotspots = listOf(
            zone("1", "Bole Medhanialem", "Bole", RiskLevel.MEDIUM, 4, "Suspect 100 ETB notes"),
            zone("2", "Merkato Central", "Addis Ketema", RiskLevel.HIGH, 11, "Repeated 200 ETB batch"),
            zone("3", "Piazza", "Arada", RiskLevel.LOW, 2, "Single 200 ETB report"),
            zone("4", "Megenagna", "Yeka", RiskLevel.HIGH, 7, "Suspect 200 ETB notes"),
            zone("5", "Kazanchis", "Kirkos", RiskLevel.LOW, 1, "Minor 100 ETB alert")
        )

        val summary = computeAlertsSummary(hotspots)
        assertTrue(summary.hasAlerts)
        assertEquals(5, summary.activeWarningsCount)
        assertEquals(25, summary.totalReportsCount)
        assertEquals(2, summary.highRiskCount)
        assertEquals(1, summary.mediumRiskCount)
        assertEquals(2, summary.lowRiskCount)
        assertEquals(2, summary.denom100Count)
        assertEquals(3, summary.denom200Count)
        assertEquals(RiskLevel.HIGH, summary.overallRisk)
        assertEquals(listOf("Addis Ketema", "Yeka", "Bole", "Arada"), summary.topAreas.map { it.areaName })
    }

    @Test
    fun filterAlerts_filtersByQueryRiskAndDenomination() {
        val hotspots = listOf(
            zone("1", "Merkato", "Addis Ketema", RiskLevel.HIGH, 9, "Fake 200 ETB serial AB"),
            zone("2", "Bole", "Bole", RiskLevel.MEDIUM, 3, "Suspect 100 ETB note"),
            zone("3", "Piazza", "Arada", RiskLevel.LOW, 1, "Reported 200 ETB note")
        )

        assertEquals(listOf("1"), filterAlerts(hotspots, "merk", AlertRiskFilter.HIGH, AlertDenomFilter.ETB_200).map { it.id })
        assertEquals(listOf("2"), filterAlerts(hotspots, "", AlertRiskFilter.ALL, AlertDenomFilter.ETB_100).map { it.id })
        assertTrue(filterAlerts(hotspots, "merk", AlertRiskFilter.LOW, AlertDenomFilter.ALL).isEmpty())
    }

    @Test
    fun buildAlertShareText_containsAreaRiskAndDetails() {
        val alert = zone("1", "Merkato", "Addis Ketema", RiskLevel.HIGH, 9, "Fake 200 ETB batch")
        val en = buildAlertShareText(alert, isAm = false)
        assertTrue(en.contains("High Risk"))
        assertTrue(en.contains("Merkato"))
        assertTrue(en.contains("Reports: 9"))
        assertTrue(en.contains("Fake 200 ETB batch"))

        val am = buildAlertShareText(alert, isAm = true)
        assertTrue(am.contains("ከፍተኛ ስጋት"))
        assertTrue(am.contains("Merkato"))
    }
}
