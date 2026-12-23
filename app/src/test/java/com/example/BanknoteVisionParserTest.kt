package com.example

import com.example.data.firebase.BanknoteVisionParser
import com.example.data.firebase.VisionInspectionOutput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BanknoteVisionParserTest {

    @Test
    fun parseJson_validLowRiskNote_mapsToAssistedCloudVisionResult() {
        val json = """
            {
              "isBanknote": true,
              "denomination": 200,
              "serialNumber": "",
              "visualRiskLevel": "LOW",
              "confidence": 0.86,
              "visibleIssues": [],
              "manualCheckTipsEn": ["Tilt for color shift", "Check watermark"],
              "manualCheckTipsAm": ["ቀለም መቀየሩን ያረጋግጡ"],
              "summaryEn": "No obvious print red flags visible in this photo.",
              "summaryAm": "በዚህ ፎቶ ላይ ግልጽ የሆነ የህትመት ችግር አልታየም።"
            }
        """.trimIndent()

        val assessment = BanknoteVisionParser.parseJson(json)
        val result = BanknoteVisionParser.toClassificationResult(
            output = VisionInspectionOutput(assessment, "gemini-4-hydrogen", 1250L),
            fallbackDenomination = 100,
            ocrSerialFallback = "AB123456",
            captureQualityNote = "Good light & focus"
        )

        assertTrue(result.isGenuine)
        assertFalse(result.isUncertain)
        assertEquals(200, result.denomination)
        assertEquals("AB123456", result.serialNumber)
        assertEquals("CLOUD_VISION", result.inspectionSource)
        assertEquals("LOW", result.aiRiskLevel)
        assertEquals(2, result.aiManualTipsEn.size)
        assertEquals(1250L, result.inferenceTimeMs)
    }

    @Test
    fun parseJson_nonBanknoteOrInvalidEnum_becomesUncertain() {
        val json = """
            {
              "isBanknote": false,
              "denomination": 999,
              "serialNumber": "",
              "visualRiskLevel": "BOGUS",
              "confidence": 1.5,
              "visibleIssues": ["Not a banknote"],
              "manualCheckTipsEn": [],
              "manualCheckTipsAm": [],
              "summaryEn": "",
              "summaryAm": ""
            }
        """.trimIndent()

        val assessment = BanknoteVisionParser.parseJson(json)
        assertEquals(0, assessment.denomination)
        assertEquals("UNCERTAIN", assessment.visualRiskLevel)
        assertEquals(1.0f, assessment.confidence, 0.001f)

        val result = BanknoteVisionParser.toClassificationResult(
            output = VisionInspectionOutput(assessment, "gemini-3.5-flash-lite", 900L),
            fallbackDenomination = 100,
            ocrSerialFallback = "",
            captureQualityNote = ""
        )
        assertTrue(result.isUncertain)
        assertFalse(result.isGenuine)
        assertEquals(100, result.denomination)
    }
}
