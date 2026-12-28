package com.example

import com.example.data.local.ScanRecordEntity
import com.example.presentation.screens.history.HistoryDateGroup
import com.example.presentation.screens.history.HistoryDenomFilter
import com.example.presentation.screens.history.HistoryStatusFilter
import com.example.presentation.screens.history.computeScanHistorySummary
import com.example.presentation.screens.history.filterHistoryScans
import com.example.presentation.screens.history.groupScansByDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale

class ScanHistoryAnalyticsTest {

    private fun timeAt(daysAgo: Int, hour: Int = 12): Long {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -daysAgo)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sampleScan(
        id: Long,
        denomination: Int = 200,
        isGenuine: Boolean = true,
        confidence: Float = 0.9f,
        serialNumber: String = "AB1234567",
        locationName: String = "Bole",
        defectsSummary: String = "",
        timestamp: Long = timeAt(0)
    ) = ScanRecordEntity(
        id = id,
        denomination = denomination,
        isGenuine = isGenuine,
        confidence = confidence,
        serialNumber = serialNumber,
        timestamp = timestamp,
        locationName = locationName,
        defectsSummary = defectsSummary
    )

    @Test
    fun computeSummary_emptyList_returnsZerosAndSevenBuckets() {
        val summary = computeScanHistorySummary(emptyList(), nowMs = timeAt(0, 15), locale = Locale.US)
        assertFalse(summary.hasData)
        assertEquals(0, summary.totalCount)
        assertEquals(0, summary.genuineRatePct)
        assertEquals(0, summary.genuineValueEtb)
        assertEquals(0, summary.suspectValueEtb)
        assertEquals(7, summary.dailyBuckets.size)
        assertTrue(summary.dailyBuckets.all { it.totalCount == 0 })
    }

    @Test
    fun computeSummary_countsValuesDenominationsAndSevenDayBuckets() {
        val now = timeAt(0, 16)
        val scans = listOf(
            sampleScan(1, denomination = 200, isGenuine = true, confidence = 0.95f, timestamp = timeAt(0, 10)),
            sampleScan(2, denomination = 100, isGenuine = true, confidence = 0.85f, timestamp = timeAt(0, 11)),
            sampleScan(3, denomination = 200, isGenuine = false, confidence = 0.60f, timestamp = timeAt(2, 9)),
            sampleScan(4, denomination = 100, isGenuine = false, confidence = 0.80f, timestamp = timeAt(10, 9))
        )

        val summary = computeScanHistorySummary(scans, nowMs = now, locale = Locale.US)
        assertTrue(summary.hasData)
        assertEquals(4, summary.totalCount)
        assertEquals(2, summary.genuineCount)
        assertEquals(2, summary.suspectCount)
        assertEquals(300, summary.genuineValueEtb)
        assertEquals(300, summary.suspectValueEtb)
        assertEquals(2, summary.denom100Count)
        assertEquals(2, summary.denom200Count)
        assertEquals(50, summary.genuineRatePct)
        assertEquals(80, summary.averageConfidencePct)

        // Today bucket is index 6; 2 days ago is index 4; 10 days ago is outside the 7-day window.
        assertEquals(2, summary.dailyBuckets[6].genuineCount)
        assertEquals(0, summary.dailyBuckets[6].suspectCount)
        assertEquals(1, summary.dailyBuckets[4].suspectCount)
        assertEquals(3, summary.dailyBuckets.sumOf { it.totalCount })
    }

    @Test
    fun filterHistoryScans_matchesSerialDefectStatusAndDenomination() {
        val scans = listOf(
            sampleScan(1, denomination = 200, isGenuine = true, serialNumber = "AA111111", locationName = "Merkato"),
            sampleScan(2, denomination = 100, isGenuine = false, serialNumber = "ZZ998877", locationName = "Piazza", defectsSummary = "Missing watermark"),
            sampleScan(3, denomination = 200, isGenuine = false, serialNumber = "BB223344", locationName = "Bole")
        )

        assertEquals(listOf(2L), filterHistoryScans(scans, "zz99", HistoryStatusFilter.ALL, HistoryDenomFilter.ALL).map { it.id })
        assertEquals(listOf(2L), filterHistoryScans(scans, "watermark", HistoryStatusFilter.SUSPECT, HistoryDenomFilter.ETB_100).map { it.id })
        assertEquals(listOf(3L), filterHistoryScans(scans, "", HistoryStatusFilter.SUSPECT, HistoryDenomFilter.ETB_200).map { it.id })
    }

    @Test
    fun groupScansByDate_groupsTodayYesterdayAndEarlierInOrder() {
        val now = timeAt(0, 18)
        val scans = listOf(
            sampleScan(1, timestamp = timeAt(5, 10)),
            sampleScan(2, timestamp = timeAt(0, 14)),
            sampleScan(3, timestamp = timeAt(1, 16)),
            sampleScan(4, timestamp = timeAt(0, 9))
        )

        val groups = groupScansByDate(scans, nowMs = now)
        assertEquals(
            listOf(HistoryDateGroup.TODAY, HistoryDateGroup.YESTERDAY, HistoryDateGroup.EARLIER),
            groups.map { it.first }
        )
        assertEquals(listOf(2L, 4L), groups[0].second.map { it.id })
        assertEquals(listOf(3L), groups[1].second.map { it.id })
        assertEquals(listOf(1L), groups[2].second.map { it.id })
    }
}
