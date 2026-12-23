package com.example

import com.example.domain.classifier.BanknoteClassifier
import com.example.domain.classifier.FrameQualityLevel
import com.example.domain.classifier.VisionPipelineMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionPipelineMathTest {

    @Test
    fun normalizeRgbPixels_mapsChannelsToZeroOneFloatOrder() {
        val pixels = intArrayOf(
            0xFFFF0000.toInt(), // Red
            0xFF00FF00.toInt(), // Green
            0xFF0000FF.toInt(), // Blue
            0xFF808080.toInt()  // Mid gray
        )
        val buffer = VisionPipelineMath.normalizeRgbPixels(pixels, inputSize = 2)
        assertEquals(4 * 3 * 4, buffer.capacity())

        // Red
        assertEquals(1.0f, buffer.float, 0.001f)
        assertEquals(0.0f, buffer.float, 0.001f)
        assertEquals(0.0f, buffer.float, 0.001f)
        // Green
        assertEquals(0.0f, buffer.float, 0.001f)
        assertEquals(1.0f, buffer.float, 0.001f)
        assertEquals(0.0f, buffer.float, 0.001f)
        // Blue
        assertEquals(0.0f, buffer.float, 0.001f)
        assertEquals(0.0f, buffer.float, 0.001f)
        assertEquals(1.0f, buffer.float, 0.001f)
        // Mid gray
        val mid = 0x80 / 255.0f
        assertEquals(mid, buffer.float, 0.001f)
        assertEquals(mid, buffer.float, 0.001f)
        assertEquals(mid, buffer.float, 0.001f)
    }

    @Test
    fun computeSoftmax_handlesExtremeLogitsAndSumsToOne() {
        val probs = VisionPipelineMath.computeSoftmax(floatArrayOf(1000f, 1001f, 999f, 998f))
        assertEquals(4, probs.size)
        assertTrue(probs.all { it.isFinite() && it in 0f..1f })
        assertEquals(1.0f, probs.sum(), 0.001f)
        assertTrue(probs[1] > probs[0])
    }

    @Test
    fun computeSoftmax_handlesNonFiniteInputsGracefully() {
        val probs = VisionPipelineMath.computeSoftmax(floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, 0f, 0f))
        assertEquals(4, probs.size)
        assertTrue(probs.all { it.isFinite() && it in 0f..1f })
        assertEquals(1.0f, probs.sum(), 0.001f)
    }

    @Test
    fun evaluateOutputs_enforcesStrict80PercentGate() {
        val classes = BanknoteClassifier.CLASSES

        // Genuine 200 ETB at 85% -> confident genuine
        val genuine = VisionPipelineMath.evaluateOutputs(
            floatArrayOf(0.85f, 0.05f, 0.05f, 0.05f),
            classes,
            BanknoteClassifier.MIN_CONFIDENCE
        )
        assertFalse(genuine.isUncertain)
        assertTrue(genuine.isGenuine)
        assertEquals(200, genuine.denomination)

        // Borderline 79.9% -> MUST route to Scan Again (uncertain)
        val borderline = VisionPipelineMath.evaluateOutputs(
            floatArrayOf(0.799f, 0.101f, 0.05f, 0.05f),
            classes,
            BanknoteClassifier.MIN_CONFIDENCE
        )
        assertTrue(borderline.isUncertain)
        assertEquals(4, borderline.probabilityMap.size)

        // Counterfeit 100 ETB at 90% -> confident counterfeit
        val fake100 = VisionPipelineMath.evaluateOutputs(
            floatArrayOf(0.02f, 0.05f, 0.03f, 0.90f),
            classes,
            BanknoteClassifier.MIN_CONFIDENCE
        )
        assertFalse(fake100.isUncertain)
        assertFalse(fake100.isGenuine)
        assertEquals(100, fake100.denomination)
    }

    @Test
    fun evaluateFrameQualityFromLuma_detectsDarkOverexposedBlurryAndGood() {
        val w = 32
        val h = 32

        val dark = ByteArray(w * h) { 25.toByte() }
        assertEquals(
            FrameQualityLevel.TOO_DARK,
            VisionPipelineMath.evaluateFrameQualityFromLuma(dark, w, h, w, 1).level
        )

        val bright = ByteArray(w * h) { 240.toByte() }
        assertEquals(
            FrameQualityLevel.OVEREXPOSED,
            VisionPipelineMath.evaluateFrameQualityFromLuma(bright, w, h, w, 1).level
        )

        val flatBlur = ByteArray(w * h) { 128.toByte() }
        assertEquals(
            FrameQualityLevel.BLURRY,
            VisionPipelineMath.evaluateFrameQualityFromLuma(flatBlur, w, h, w, 1).level
        )

        // Alternating high-contrast grid simulates sharp banknote micro-print
        val sharp = ByteArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if ((x + y) % 2 == 0) 80.toByte() else 185.toByte()
        }
        assertEquals(
            FrameQualityLevel.GOOD,
            VisionPipelineMath.evaluateFrameQualityFromLuma(sharp, w, h, w, 1).level
        )
    }
}
