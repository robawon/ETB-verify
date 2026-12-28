package com.example.presentation.screens.history

import com.example.data.local.ScanRecordEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class HistoryStatusFilter {
    ALL,
    GENUINE,
    SUSPECT
}

enum class HistoryDenomFilter(val value: Int?) {
    ALL(null),
    ETB_100(100),
    ETB_200(200)
}

enum class HistoryDateGroup {
    TODAY,
    YESTERDAY,
    EARLIER
}

data class DailyScanBucket(
    val dayLabel: String,
    val startOfDayMs: Long,
    val genuineCount: Int,
    val suspectCount: Int
) {
    val totalCount: Int get() = genuineCount + suspectCount
}

data class ScanHistorySummary(
    val totalCount: Int,
    val genuineCount: Int,
    val suspectCount: Int,
    val genuineValueEtb: Int,
    val suspectValueEtb: Int,
    val denom100Count: Int,
    val denom200Count: Int,
    val genuineRatePct: Int,
    val averageConfidencePct: Int,
    val dailyBuckets: List<DailyScanBucket>
) {
    val hasData: Boolean get() = totalCount > 0
}

fun filterHistoryScans(
    scans: List<ScanRecordEntity>,
    query: String,
    statusFilter: HistoryStatusFilter,
    denomFilter: HistoryDenomFilter
): List<ScanRecordEntity> {
    val trimmed = query.trim()
    return scans.filter { scan ->
        val matchesQuery = trimmed.isEmpty() ||
            scan.locationName.contains(trimmed, ignoreCase = true) ||
            scan.denomination.toString().contains(trimmed) ||
            scan.serialNumber.contains(trimmed, ignoreCase = true) ||
            scan.defectsSummary.contains(trimmed, ignoreCase = true)

        val matchesStatus = when (statusFilter) {
            HistoryStatusFilter.ALL -> true
            HistoryStatusFilter.GENUINE -> scan.isGenuine
            HistoryStatusFilter.SUSPECT -> !scan.isGenuine
        }

        val matchesDenom = denomFilter.value == null || scan.denomination == denomFilter.value

        matchesQuery && matchesStatus && matchesDenom
    }
}

fun computeScanHistorySummary(
    scans: List<ScanRecordEntity>,
    nowMs: Long = System.currentTimeMillis(),
    locale: Locale = Locale.getDefault()
): ScanHistorySummary {
    val total = scans.size
    val genuineCount = scans.count { it.isGenuine }
    val suspectCount = total - genuineCount
    val genuineValue = scans.filter { it.isGenuine }.sumOf { it.denomination }
    val suspectValue = scans.filter { !it.isGenuine }.sumOf { it.denomination }
    val denom100Count = scans.count { it.denomination == 100 }
    val denom200Count = scans.count { it.denomination == 200 }
    val genuineRatePct = if (total > 0) ((genuineCount * 100f) / total).toInt() else 0
    val averageConfidencePct = if (total > 0) {
        ((scans.sumOf { it.confidence.toDouble() } / total) * 100.0).toInt().coerceIn(0, 100)
    } else {
        0
    }

    val dayFormat = SimpleDateFormat("EEE", locale)
    val startOfToday = startOfDayMillis(nowMs)
    val dayStarts = (6 downTo 0).map { offset ->
        shiftDays(startOfToday, -offset)
    }

    val dailyBuckets = dayStarts.mapIndexed { idx, dayStart ->
        val dayEnd = if (idx < dayStarts.lastIndex) dayStarts[idx + 1] else shiftDays(dayStart, 1)
        val inDay = scans.filter { it.timestamp in dayStart until dayEnd }
        DailyScanBucket(
            dayLabel = dayFormat.format(Date(dayStart)).take(1).uppercase(locale),
            startOfDayMs = dayStart,
            genuineCount = inDay.count { it.isGenuine },
            suspectCount = inDay.count { !it.isGenuine }
        )
    }

    return ScanHistorySummary(
        totalCount = total,
        genuineCount = genuineCount,
        suspectCount = suspectCount,
        genuineValueEtb = genuineValue,
        suspectValueEtb = suspectValue,
        denom100Count = denom100Count,
        denom200Count = denom200Count,
        genuineRatePct = genuineRatePct,
        averageConfidencePct = averageConfidencePct,
        dailyBuckets = dailyBuckets
    )
}

fun groupScansByDate(
    scans: List<ScanRecordEntity>,
    nowMs: Long = System.currentTimeMillis()
): List<Pair<HistoryDateGroup, List<ScanRecordEntity>>> {
    val startOfToday = startOfDayMillis(nowMs)
    val startOfYesterday = shiftDays(startOfToday, -1)

    val sorted = scans.sortedByDescending { it.timestamp }
    val grouped = sorted.groupBy { scan ->
        when {
            scan.timestamp >= startOfToday -> HistoryDateGroup.TODAY
            scan.timestamp >= startOfYesterday -> HistoryDateGroup.YESTERDAY
            else -> HistoryDateGroup.EARLIER
        }
    }

    return listOf(HistoryDateGroup.TODAY, HistoryDateGroup.YESTERDAY, HistoryDateGroup.EARLIER)
        .mapNotNull { group ->
            val items = grouped[group]
            if (items.isNullOrEmpty()) null else group to items
        }
}

private fun startOfDayMillis(timestampMs: Long): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = timestampMs
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

private fun shiftDays(baseStartMs: Long, deltaDays: Int): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = baseStartMs
    cal.add(Calendar.DAY_OF_YEAR, deltaDays)
    return cal.timeInMillis
}
