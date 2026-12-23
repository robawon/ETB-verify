package com.example.domain.classifier

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp

enum class ModelLoadState {
    LOADING,
    READY,
    MISSING,
    ERROR
}

data class ModelDiagnostics(
    val state: ModelLoadState = ModelLoadState.LOADING,
    val assetPath: String = "",
    val inputSpec: String = "224×224 RGB [0..1]",
    val numThreads: Int = 4,
    val errorMessage: String = ""
)

enum class FrameQualityLevel {
    GOOD,
    TOO_DARK,
    OVEREXPOSED,
    BLURRY
}

data class FrameQualityStatus(
    val level: FrameQualityLevel = FrameQualityLevel.GOOD,
    val brightness: Float = 0f,
    val sharpness: Float = 0f
)

data class VerdictEvaluation(
    val predictedLabel: String,
    val isGenuine: Boolean,
    val denomination: Int,
    val maxProbability: Float,
    val isUncertain: Boolean,
    val probabilityMap: Map<String, Float>
)

/**
 * Pure Kotlin preprocessing, postprocessing, and frame-quality utilities shared
 * by BanknoteClassifier, CameraX live analysis, and JVM/Robolectric unit tests.
 */
object VisionPipelineMath {

    const val DARK_LUMA_THRESHOLD = 62f
    const val OVEREXPOSED_LUMA_THRESHOLD = 212f
    const val BLUR_GRADIENT_THRESHOLD = 11f

    /**
     * Converts ARGB pixels into a direct float32 RGB ByteBuffer normalized to [0f, 1f].
     */
    fun normalizeRgbPixels(argbPixels: IntArray, inputSize: Int): ByteBuffer {
        val expected = inputSize * inputSize
        require(argbPixels.size == expected) {
            "Expected $expected pixels for ${inputSize}x$inputSize input, got ${argbPixels.size}"
        }
        val buffer = ByteBuffer.allocateDirect(expected * 3 * 4)
        buffer.order(ByteOrder.nativeOrder())
        buffer.rewind()
        for (i in 0 until expected) {
            val pixel = argbPixels[i]
            val r = ((pixel shr 16) and 0xFF) / 255.0f
            val g = ((pixel shr 8) and 0xFF) / 255.0f
            val b = (pixel and 0xFF) / 255.0f
            buffer.putFloat(r)
            buffer.putFloat(g)
            buffer.putFloat(b)
        }
        buffer.rewind()
        return buffer
    }

    /**
     * Numerically stable softmax converting arbitrary logits to probabilities summing to 1.0f.
     */
    fun computeSoftmax(values: FloatArray): FloatArray {
        if (values.isEmpty()) return FloatArray(0)
        var max = Float.NEGATIVE_INFINITY
        for (v in values) {
            if (v.isFinite() && v > max) max = v
        }
        if (!max.isFinite()) {
            return FloatArray(values.size) { 1f / values.size }
        }
        var sum = 0.0
        val expValues = DoubleArray(values.size)
        for (i in values.indices) {
            val safe = if (values[i].isFinite()) (values[i] - max).toDouble() else -50.0
            val e = exp(safe)
            expValues[i] = e
            sum += e
        }
        return FloatArray(values.size) { i ->
            if (sum > 0.0) (expValues[i] / sum).toFloat() else 1f / values.size
        }
    }

    /**
     * Normalizes raw model outputs (if not already probabilities) and applies the
     * strict minimum confidence gate.
     */
    fun evaluateOutputs(
        rawOutputs: FloatArray,
        classes: List<String>,
        minConfidence: Float
    ): VerdictEvaluation {
        require(rawOutputs.size == classes.size && classes.isNotEmpty()) {
            "Output size (${rawOutputs.size}) must match non-empty classes (${classes.size})"
        }
        val allNonNegative = rawOutputs.all { it.isFinite() && it >= 0f }
        val sum = rawOutputs.sum()
        val probabilities = if (allNonNegative && sum in 0.95f..1.05f) {
            rawOutputs.copyOf()
        } else {
            computeSoftmax(rawOutputs)
        }

        val probMap = linkedMapOf<String, Float>()
        var maxIndex = 0
        var maxProb = probabilities[0]
        for (idx in probabilities.indices) {
            val p = probabilities[idx].coerceIn(0f, 1f)
            probMap[classes[idx]] = p
            if (p > maxProb) {
                maxProb = p
                maxIndex = idx
            }
        }

        val predictedLabel = classes[maxIndex]
        val isGenuine = predictedLabel.startsWith("genuine")
        val denomination = if (predictedLabel.contains("200")) 200 else 100
        val isUncertain = maxProb < minConfidence

        return VerdictEvaluation(
            predictedLabel = predictedLabel,
            isGenuine = isGenuine,
            denomination = denomination,
            maxProbability = maxProb,
            isUncertain = isUncertain,
            probabilityMap = probMap
        )
    }

    /**
     * Evaluates frame brightness and sharpness directly from a CameraX Y-plane buffer
     * using strided center-region sampling (zero allocations per frame).
     */
    fun evaluateFrameQualityFromLuma(
        luma: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int
    ): FrameQualityStatus {
        if (width < 4 || height < 4 || luma.isEmpty() || rowStride <= 0 || pixelStride <= 0) {
            return FrameQualityStatus(FrameQualityLevel.GOOD, 128f, 20f)
        }

        // Focus on the central 60% where the banknote sits inside the guide brackets
        val startX = (width * 0.2f).toInt().coerceIn(0, width - 2)
        val endX = (width * 0.8f).toInt().coerceIn(startX + 1, width - 2)
        val startY = (height * 0.2f).toInt().coerceIn(0, height - 2)
        val endY = (height * 0.8f).toInt().coerceIn(startY + 1, height - 2)
        val step = maxOf(2, minOf(width, height) / 48)

        var lumaSum = 0L
        var gradSum = 0L
        var samples = 0L

        var y = startY
        while (y < endY) {
            val rowOffset = y * rowStride
            val nextRowOffset = (y + 1) * rowStride
            var x = startX
            while (x < endX) {
                val idx = rowOffset + x * pixelStride
                val rightIdx = rowOffset + (x + 1) * pixelStride
                val downIdx = nextRowOffset + x * pixelStride
                if (idx >= 0 && rightIdx < luma.size && downIdx < luma.size) {
                    val c = luma[idx].toInt() and 0xFF
                    val r = luma[rightIdx].toInt() and 0xFF
                    val d = luma[downIdx].toInt() and 0xFF
                    lumaSum += c
                    gradSum += abs(c - r) + abs(c - d)
                    samples++
                }
                x += step
            }
            y += step
        }

        if (samples == 0L) {
            return FrameQualityStatus(FrameQualityLevel.GOOD, 128f, 20f)
        }

        val brightness = lumaSum.toFloat() / samples
        val sharpness = (gradSum.toFloat() / samples) / 2f
        return classifyQuality(brightness, sharpness)
    }

    /**
     * Evaluates brightness and edge sharpness from a downsampled ARGB bitmap pixel array.
     */
    fun evaluateBitmapQuality(argbPixels: IntArray, width: Int, height: Int): FrameQualityStatus {
        if (width < 4 || height < 4 || argbPixels.size < width * height) {
            return FrameQualityStatus(FrameQualityLevel.GOOD, 128f, 20f)
        }
        val step = maxOf(1, minOf(width, height) / 48)
        var lumaSum = 0f
        var gradSum = 0f
        var samples = 0

        fun lumaOf(argb: Int): Float {
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            return 0.299f * r + 0.587f * g + 0.114f * b
        }

        var y = 0
        while (y < height - 1) {
            val row = y * width
            var x = 0
            while (x < width - 1) {
                val c = lumaOf(argbPixels[row + x])
                val r = lumaOf(argbPixels[row + x + 1])
                val d = lumaOf(argbPixels[row + width + x])
                lumaSum += c
                gradSum += abs(c - r) + abs(c - d)
                samples++
                x += step
            }
            y += step
        }

        if (samples == 0) return FrameQualityStatus(FrameQualityLevel.GOOD, 128f, 20f)
        val brightness = lumaSum / samples
        val sharpness = (gradSum / samples) / 2f
        return classifyQuality(brightness, sharpness)
    }

    private fun classifyQuality(brightness: Float, sharpness: Float): FrameQualityStatus {
        val level = when {
            brightness < DARK_LUMA_THRESHOLD -> FrameQualityLevel.TOO_DARK
            brightness > OVEREXPOSED_LUMA_THRESHOLD -> FrameQualityLevel.OVEREXPOSED
            sharpness < BLUR_GRADIENT_THRESHOLD -> FrameQualityLevel.BLURRY
            else -> FrameQualityLevel.GOOD
        }
        return FrameQualityStatus(level = level, brightness = brightness, sharpness = sharpness)
    }

    fun formatCaptureQualityNote(status: FrameQualityStatus, isAmharic: Boolean = false): String {
        val label = when (status.level) {
            FrameQualityLevel.GOOD -> if (isAmharic) "ጥሩ ብርሃንና ጥራት" else "Good light & focus"
            FrameQualityLevel.TOO_DARK -> if (isAmharic) "በጣም ጨለማ" else "Too dark"
            FrameQualityLevel.OVEREXPOSED -> if (isAmharic) "በጣም ብሩህ" else "Overexposed"
            FrameQualityLevel.BLURRY -> if (isAmharic) "ደብዛዛ" else "Blurry"
        }
        return "$label (Luma ${status.brightness.toInt()}, Edge ${status.sharpness.toInt()})"
    }
}
