package com.example.presentation.screens.scanner

/**
 * Represents a single scanned banknote entry in the batch session.
 */
data class BatchEntry(
    val denomination: Int,
    val isGenuine: Boolean,
    val confidence: Float
)

/**
 * Summarizes counts and aggregated monetary values for a batch scanning session.
 */
data class BatchSummary(
    val total: Int,
    val genuineCount: Int,
    val counterfeitCount: Int,
    val genuineValue: Int,
    val counterfeitValue: Int
)

/**
 * Computes batch summary statistics by counting and summing all scanned notes.
 */
fun summarizeBatch(entries: List<BatchEntry>): BatchSummary {
    var total = 0
    var genuineCount = 0
    var counterfeitCount = 0
    var genuineValue = 0
    var counterfeitValue = 0

    for (entry in entries) {
        total++
        if (entry.isGenuine) {
            genuineCount++
            genuineValue += entry.denomination
        } else {
            counterfeitCount++
            counterfeitValue += entry.denomination
        }
    }

    return BatchSummary(
        total = total,
        genuineCount = genuineCount,
        counterfeitCount = counterfeitCount,
        genuineValue = genuineValue,
        counterfeitValue = counterfeitValue
    )
}
