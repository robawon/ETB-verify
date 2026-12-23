package com.example

import com.example.data.firebase.SharedAlertRecord
import com.example.domain.classifier.BanknoteSerialMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BanknoteSerialMatcherTest {

    @Test
    fun normalizeSerial_stripsSpacesPunctuationAndUppercases() {
        assertEquals("AB1234567", BanknoteSerialMatcher.normalizeSerial("  ab-12 34567 "))
        assertEquals("", BanknoteSerialMatcher.normalizeSerial("a-1"))
        assertEquals("", BanknoteSerialMatcher.normalizeSerial("   "))
    }

    @Test
    fun findMatches_matchesNormalizedSerialAndAggregatesLocationsAndRisk() {
        val alerts = listOf(
            SharedAlertRecord(
                denomination = 200,
                serialNumber = "ET 998-877",
                subCity = "Bole",
                riskLevel = "MEDIUM"
            ),
            SharedAlertRecord(
                denomination = 200,
                serialNumber = "et998877",
                subCity = "Merkato",
                riskLevel = "HIGH"
            ),
            SharedAlertRecord(
                denomination = 100,
                serialNumber = "ZZ000111",
                subCity = "Piassa",
                riskLevel = "LOW"
            )
        )

        val match = BanknoteSerialMatcher.findMatches("ET-998877", alerts)
        assertNotNull(match)
        assertEquals("ET998877", match!!.normalizedSerial)
        assertEquals(2, match.matchCount)
        assertEquals(listOf("Bole", "Merkato"), match.locations)
        assertEquals("HIGH", match.highestRisk)
        assertEquals(listOf(200), match.matchedDenominations)
    }

    @Test
    fun findMatches_returnsNullWhenSerialUnknownOrTooShort() {
        val alerts = listOf(
            SharedAlertRecord(denomination = 200, serialNumber = "AA123456", subCity = "Bole", riskLevel = "HIGH")
        )
        assertNull(BanknoteSerialMatcher.findMatches("BB654321", alerts))
        assertNull(BanknoteSerialMatcher.findMatches("A1", alerts))
    }
}
