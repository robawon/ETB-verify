package com.example.domain.classifier

import com.example.domain.model.ClassificationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies conservative banknote verdict thresholds, orientation early-exit, and local/cloud merging.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BanknoteVerdictPolicyTest {

    /**
     * Ensures borderline counterfeit probabilities return uncertain instead of falsely flagging fake.
     */
    @Test
    fun `weak counterfeit probability returns uncertain`() {
        val probs = floatArrayOf(0.35f, 0.62f, 0.02f, 0.01f)
        val result = BanknoteClassifier.evaluateProbabilities(
            probabilities = probs,
            labels = BanknoteClassifier.DEFAULT_CLASSES,
            targetDenomination = 200
        )
        assertTrue(result.isUncertain)
        assertFalse(result.isGenuine)
        assertEquals(200, result.denomination)
    }

    /**
     * Ensures a clear counterfeit prediction passes the stricter confidence and margin checks.
     */
    @Test
    fun `strong counterfeit probability returns suspect`() {
        val probs = floatArrayOf(0.10f, 0.86f, 0.02f, 0.02f)
        val result = BanknoteClassifier.evaluateProbabilities(
            probabilities = probs,
            labels = BanknoteClassifier.DEFAULT_CLASSES,
            targetDenomination = 200
        )
        assertFalse(result.isUncertain)
        assertFalse(result.isGenuine)
        assertEquals("counterfeit_200_etb", result.label)
    }

    /**
     * Ensures genuine probabilities at 75% with clear margin are accepted without being forced uncertain.
     */
    @Test
    fun `solid genuine probability returns genuine`() {
        val probs = floatArrayOf(0.75f, 0.22f, 0.02f, 0.01f)
        val result = BanknoteClassifier.evaluateProbabilities(
            probabilities = probs,
            labels = BanknoteClassifier.DEFAULT_CLASSES,
            targetDenomination = 200
        )
        assertFalse(result.isUncertain)
        assertTrue(result.isGenuine)
        assertEquals("genuine_200_etb", result.label)
    }

    /**
     * Ensures a 0-degree counterfeit result below 92% does not skip the 180-degree orientation check.
     */
    @Test
    fun `orientation early exit requires high confidence for both verdicts`() {
        val moderateSuspect = ClassificationResult(
            label = "counterfeit_200_etb",
            isGenuine = false,
            denomination = 200,
            confidence = 0.84f,
            serialNumber = "",
            isUncertain = false
        )
        val veryStrongSuspect = moderateSuspect.copy(confidence = 0.94f)
        assertFalse(BanknoteClassifier.shouldEarlyExitOrientation(isPortrait = false, angle = 0f, result = moderateSuspect))
        assertTrue(BanknoteClassifier.shouldEarlyExitOrientation(isPortrait = false, angle = 0f, result = veryStrongSuspect))
    }

    /**
     * Ensures solid local genuine results skip Cloud AI while moderate suspects get double-checked.
     */
    @Test
    fun `cloud escalation skips confident genuine and checks moderate suspect`() {
        val genuine85 = ClassificationResult(
            label = "genuine_200_etb",
            isGenuine = true,
            denomination = 200,
            confidence = 0.85f,
            serialNumber = "",
            isUncertain = false
        )
        val suspect85 = genuine85.copy(label = "counterfeit_200_etb", isGenuine = false)
        assertFalse(BanknoteClassifier.shouldEscalateToCloud(useCloudFallback = true, localResult = genuine85))
        assertTrue(BanknoteClassifier.shouldEscalateToCloud(useCloudFallback = true, localResult = suspect85))
    }

    /**
     * Ensures disagreement between definite local and Cloud AI results returns uncertain instead of fake.
     */
    @Test
    fun `local genuine and cloud suspect disagreement returns uncertain`() {
        val local = ClassificationResult(
            label = "genuine_200_etb",
            isGenuine = true,
            denomination = 200,
            confidence = 0.78f,
            serialNumber = "",
            isUncertain = false,
            allProbabilities = mapOf("genuine_200_etb" to 0.78f, "counterfeit_200_etb" to 0.22f)
        )
        val cloud = ClassificationResult(
            label = "counterfeit_200_etb",
            isGenuine = false,
            denomination = 200,
            confidence = 0.85f,
            serialNumber = "",
            isUncertain = false,
            analysisSource = CloudVisionScreener.SOURCE_CLOUD_AI
        )
        val merged = BanknoteClassifier.mergeLocalAndCloud(local, cloud, targetDenomination = 200, isAm = false)
        assertTrue(merged.isUncertain)
        assertEquals("model_disagreement", merged.rawLabel)
        assertEquals(0.78f, merged.confidence, 0.001f)
    }

    /**
     * Ensures Cloud AI suspect verdicts below 80% become uncertain while 70% likely genuine is kept.
     */
    @Test
    fun `cloud json parsing gates suspect more strictly than genuine`() {
        val weakSuspectJson = """
            {"verdict":"suspect","denomination":200,"confidence":0.72,"summary":"Lighting cast","lightingIssue":false}
        """.trimIndent()
        val parsedSuspect = CloudVisionScreener.parseScreeningJson(weakSuspectJson, targetDenomination = 200)
        assertTrue(parsedSuspect.isUncertain)

        val strongSuspectJson = """
            {"verdict":"suspect","denomination":200,"confidence":0.88,"summary":"Mirrored text","lightingIssue":false}
        """.trimIndent()
        val parsedStrong = CloudVisionScreener.parseScreeningJson(strongSuspectJson, targetDenomination = 200)
        assertFalse(parsedStrong.isUncertain)
        assertFalse(parsedStrong.isGenuine)

        val genuineJson = """
            {"verdict":"likely_genuine","denomination":100,"confidence":0.70,"summary":"Layout matches","lightingIssue":false}
        """.trimIndent()
        val parsedGenuine = CloudVisionScreener.parseScreeningJson(genuineJson, targetDenomination = 100)
        assertFalse(parsedGenuine.isUncertain)
        assertTrue(parsedGenuine.isGenuine)
    }
}
