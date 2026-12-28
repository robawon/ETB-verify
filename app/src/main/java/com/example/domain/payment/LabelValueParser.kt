package com.example.domain.payment

import java.util.Locale

private val NON_TRANSACTION_DATE_MARKERS = listOf(
    "vat reg",
    "vat registration",
    "reg. date",
    "reg date",
    "registration date",
    "registered",
    "tin ",
    "print date",
    "printed on",
    "issue date",
    "issued on",
    "license",
    "established",
    "incorporat",
    "certificate",
    "tax ",
    "expiry",
    "effective date"
)

private val KNOWN_PLACEHOLDER_DATES = setOf(
    "01/01/2003",
    "1/1/2003",
    "01/10/2003",
    "1970-01-01",
    "01/01/1970",
    "1900-01-01",
    "01/01/1900",
    "0001-01-01"
)

/**
 * Shared label/value extraction and metadata-date filtering helpers reused by
 * both OCR receipt scanning and official provider page parsing.
 */
internal fun isNonTransactionDateLine(lowerLine: String): Boolean {
    return NON_TRANSACTION_DATE_MARKERS.any { marker -> marker in lowerLine }
}

/**
 * Returns true if a parsed date string is a known bank/system placeholder or CBE VAT registration date.
 */
internal fun isPlaceholderBankDate(rawDate: String): Boolean {
    val normalized = rawDate.trim().substringBefore(' ').substringBefore('T')
    return normalized in KNOWN_PLACEHOLDER_DATES
}

/**
 * Searches lines for the highest-priority matching label and returns either the remainder of that line
 * or the next non-empty line, optionally skipping VAT/registration metadata lines for date labels.
 */
internal fun findLabeledValue(
    lines: List<String>,
    labels: List<String>,
    skipMetadataDateLines: Boolean = false
): String? {
    for (label in labels) {
        val lowerLabel = label.lowercase(Locale.ROOT)
        for (index in lines.indices) {
            val candidate = extractValueAtLine(lines, index, lowerLabel, skipMetadataDateLines)
            if (candidate != null) return candidate
        }
    }
    return null
}

/**
 * Attempts to extract a labeled value from a single line index (or its immediate successor).
 */
private fun extractValueAtLine(
    lines: List<String>,
    index: Int,
    lowerLabel: String,
    skipMetadataDateLines: Boolean
): String? {
    val line = lines[index]
    val lower = line.lowercase(Locale.ROOT)
    if (skipMetadataDateLines && lowerLabel in listOf("date", "value date") && isNonTransactionDateLine(lower)) {
        return null
    }
    val matchIndex = lower.indexOf(lowerLabel)
    if (matchIndex < 0) return null

    // Avoid matching short labels like "to" inside unrelated words like "total" or "customer".
    if (lowerLabel.length <= 4 && !hasWordBoundaries(lower, matchIndex, lowerLabel.length)) {
        return null
    }

    val after = line.substring(matchIndex + lowerLabel.length)
        .trimStart(' ', ':', '-', '–', '|', '\t')
        .trim()
    if (after.isNotEmpty() && after.lowercase(Locale.ROOT) != lowerLabel) {
        return after.takeUnless { skipMetadataDateLines && isPlaceholderBankDate(it) }
    }
    val nextLine = lines.getOrNull(index + 1)?.trim().orEmpty()
    if (nextLine.isEmpty()) return null
    return nextLine.takeUnless { skipMetadataDateLines && isPlaceholderBankDate(it) }
}

/**
 * Checks that a matched label substring is bounded by non-alphanumeric characters.
 */
private fun hasWordBoundaries(text: String, startIndex: Int, length: Int): Boolean {
    val beforeOk = startIndex == 0 || !text[startIndex - 1].isLetterOrDigit()
    val afterIndex = startIndex + length
    val afterOk = afterIndex >= text.length || !text[afterIndex].isLetterOrDigit()
    return beforeOk && afterOk
}
