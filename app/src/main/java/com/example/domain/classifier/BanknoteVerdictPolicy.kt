package com.example.domain.classifier

import com.example.domain.model.ClassificationResult

/**
 * Pure Kotlin verdict policy governing on-device probability thresholds,
 * orientation early-exit checks, and conservative local/Cloud AI merging.
 * Separated from TFLite interpreter management for clarity and fast unit testing.
 */
object BanknoteVerdictPolicy {
    const val MIN_CONFIDENCE_GENUINE = 0.72f
    const val MIN_CONFIDENCE_COUNTERFEIT = 0.80f
    const val MIN_MARGIN = 0.20f
    const val MIN_MARGIN_COUNTERFEIT = 0.28f
    const val HIGH_CONFIDENCE_EARLY_EXIT = 0.92f
    const val LOCAL_GENUINE_SKIP_CLOUD = 0.80f
    const val LOCAL_SUSPECT_SKIP_CLOUD = 0.92f

    val DEFAULT_CLASSES = listOf(
        "genuine_200_etb",
        "counterfeit_200_etb",
        "genuine_100_etb",
        "counterfeit_100_etb"
    )

    /**
     * Returns true when a 0-degree landscape scan is decisive enough to skip the 180-degree check.
     */
    fun shouldEarlyExitOrientation(isPortrait: Boolean, angle: Float, result: ClassificationResult): Boolean {
        return !isPortrait && angle == 0f && !result.isUncertain && result.confidence >= HIGH_CONFIDENCE_EARLY_EXIT
    }

    /**
     * Evaluates class probabilities conservatively so ambiguous notes return uncertain instead of fake.
     */
    fun evaluateProbabilities(
        probabilities: FloatArray,
        labels: List<String>,
        targetDenomination: Int
    ): ClassificationResult {
        val effectiveLabels = if (labels.size == probabilities.size) labels else DEFAULT_CLASSES
        val probMap = mutableMapOf<String, Float>()
        var maxIndex = 0
        var maxProb = -1f
        var secondProb = -1f
        for (idx in probabilities.indices) {
            val label = effectiveLabels.getOrElse(idx) { "class_$idx" }
            val p = probabilities[idx]
            probMap[label] = p
            if (p > maxProb) {
                secondProb = maxProb
                maxProb = p
                maxIndex = idx
            } else if (p > secondProb) {
                secondProb = p
            }
        }
        if (secondProb < 0f) secondProb = 0f

        val predictedLabel = effectiveLabels.getOrElse(maxIndex) { "uncertain" }
        val isGenuine = predictedLabel.startsWith("genuine")
        val denomination = if (predictedLabel.contains("200")) 200 else 100
        val margin = maxProb - secondProb

        if (targetDenomination in listOf(100, 200) && denomination != targetDenomination) {
            return buildUncertainResult(
                reason = "On-device model saw $denomination ETB, which does not match your selected $targetDenomination ETB. Try Cloud AI screening or switch denomination.",
                denomination = targetDenomination,
                confidence = maxProb,
                probabilities = probMap
            )
        }

        val requiredConfidence = if (isGenuine) MIN_CONFIDENCE_GENUINE else MIN_CONFIDENCE_COUNTERFEIT
        val requiredMargin = if (isGenuine) MIN_MARGIN else MIN_MARGIN_COUNTERFEIT
        if (maxProb < requiredConfidence || margin < requiredMargin) {
            val pct = (maxProb * 100).toInt()
            return buildUncertainResult(
                reason = "Only $pct% sure on-device. Hold the note flat in brighter, even light and scan again.",
                denomination = if (targetDenomination in listOf(100, 200)) targetDenomination else denomination,
                confidence = maxProb,
                probabilities = probMap
            )
        }

        val defects = if (!isGenuine) {
            listOf("AI model found visual patterns that do not match a genuine $denomination ETB note")
        } else {
            emptyList()
        }

        return ClassificationResult(
            label = predictedLabel,
            isGenuine = isGenuine,
            denomination = denomination,
            confidence = maxProb,
            serialNumber = "",
            defects = defects,
            rawLabel = predictedLabel,
            allProbabilities = probMap,
            isUncertain = false,
            uncertainReason = ""
        )
    }

    /**
     * Determines whether the scanner should ask Cloud AI to cross-check an on-device result.
     */
    fun shouldEscalateToCloud(useCloudFallback: Boolean, localResult: ClassificationResult?): Boolean {
        if (!useCloudFallback) return false
        if (localResult == null || localResult.isUncertain) return true
        return if (localResult.isGenuine) {
            localResult.confidence < LOCAL_GENUINE_SKIP_CLOUD
        } else {
            localResult.confidence < LOCAL_SUSPECT_SKIP_CLOUD
        }
    }

    /**
     * Combines an on-device result with a Cloud AI result without letting disagreements silently scream fake.
     */
    fun mergeLocalAndCloud(
        localResult: ClassificationResult?,
        cloudResult: ClassificationResult,
        targetDenomination: Int,
        isAm: Boolean = false
    ): ClassificationResult {
        val cloudUnavailable = cloudResult.isUncertain && cloudResult.confidence == 0f
        return when {
            localResult != null && cloudUnavailable -> localResult
            localResult != null && cloudResult.isUncertain && !localResult.isUncertain -> localResult
            localResult != null && !localResult.isUncertain && !cloudResult.isUncertain &&
                localResult.isGenuine != cloudResult.isGenuine -> buildDisagreementResult(
                localResult = localResult,
                cloudResult = cloudResult,
                targetDenomination = targetDenomination,
                isAm = isAm
            )
            localResult != null && localResult.allProbabilities.isNotEmpty() -> {
                cloudResult.copy(
                    denomination = if (cloudResult.denomination in listOf(100, 200)) {
                        cloudResult.denomination
                    } else {
                        localResult.denomination
                    },
                    allProbabilities = localResult.allProbabilities
                )
            }
            else -> cloudResult
        }
    }

    /**
     * Builds an uncertain result when on-device and Cloud AI give conflicting definite verdicts.
     */
    private fun buildDisagreementResult(
        localResult: ClassificationResult,
        cloudResult: ClassificationResult,
        targetDenomination: Int,
        isAm: Boolean
    ): ClassificationResult {
        val denom = when {
            targetDenomination in listOf(100, 200) -> targetDenomination
            localResult.denomination in listOf(100, 200) -> localResult.denomination
            cloudResult.denomination in listOf(100, 200) -> cloudResult.denomination
            else -> 0
        }
        val reason = if (isAm) {
            "የመሳሪያ AI እና የደመና AI አልተስማሙም። ብሩን በደማቅ እና እኩል ብርሃን ላይ ዘርግተው እንደገና ይቃኙ ወይም በእጅ ያረጋግጡ።"
        } else {
            "On-device and Cloud AI disagreed on this photo. Place the note flat in bright, even light and scan again, or inspect security features by hand."
        }
        return ClassificationResult(
            label = "uncertain",
            isGenuine = false,
            denomination = denom,
            confidence = minOf(localResult.confidence, cloudResult.confidence),
            serialNumber = "",
            defects = cloudResult.defects,
            rawLabel = "model_disagreement",
            allProbabilities = localResult.allProbabilities,
            isUncertain = true,
            uncertainReason = reason,
            analysisSource = cloudResult.analysisSource,
            screeningSummary = reason,
            visibleChecks = cloudResult.visibleChecks
        )
    }

    /**
     * Creates an uncertain ClassificationResult with the given reason and metadata.
     */
    fun buildUncertainResult(
        reason: String,
        denomination: Int = 0,
        confidence: Float = 0f,
        probabilities: Map<String, Float> = emptyMap()
    ): ClassificationResult {
        val denom = if (denomination in listOf(100, 200)) denomination else 0
        return ClassificationResult(
            label = "uncertain",
            isGenuine = false,
            denomination = denom,
            confidence = confidence,
            serialNumber = "",
            defects = emptyList(),
            rawLabel = "uncertain",
            allProbabilities = probabilities,
            isUncertain = true,
            uncertainReason = reason
        )
    }
}
