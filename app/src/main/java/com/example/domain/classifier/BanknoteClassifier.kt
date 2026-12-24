package com.example.domain.classifier

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.domain.model.ClassificationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

class BanknoteClassifier(private val context: Context) {

    private val interpreterLock = Any()
    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var interpreter: Interpreter? = null
    @Volatile
    private var isClosed = false
    private val modelFileName = "Dense121_best_weights_mixed-III.tflite"

    companion object {
        private const val TAG = "BanknoteClassifier"
        const val INPUT_SIZE = 224
        const val MIN_CONFIDENCE_GENUINE = 0.78f
        const val MIN_CONFIDENCE_COUNTERFEIT = 0.58f
        const val MIN_MARGIN = 0.20f
        val CLASSES = listOf(
            "genuine_200_etb",
            "counterfeit_200_etb",
            "genuine_100_etb",
            "counterfeit_100_etb"
        )
    }

    init {
        initScope.launch {
            initInterpreter()
        }
    }

    /**
     * Initializes the TFLite interpreter by loading the model file from assets.
     */
    private fun initInterpreter() {
        if (isClosed) return
        val assetPath = findModelAssetPath()
        if (assetPath == null) {
            Log.i(TAG, "TFLite model ($modelFileName) not bundled in assets; model unavailable")
            return
        }

        try {
            context.assets.openFd(assetPath).use { assetFileDescriptor ->
                FileInputStream(assetFileDescriptor.fileDescriptor).use { inputStream ->
                    val fileChannel = inputStream.channel
                    val startOffset = assetFileDescriptor.startOffset
                    val declaredLength = assetFileDescriptor.declaredLength
                    val modelBuffer = fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)

                    val options = Interpreter.Options().apply {
                        setNumThreads(4)
                    }
                    val created = Interpreter(modelBuffer, options)
                    synchronized(interpreterLock) {
                        if (isClosed) {
                            created.close()
                        } else {
                            interpreter = created
                            Log.i(TAG, "DenseNet121 TFLite Model loaded successfully from assets: $assetPath")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not initialize TFLite model from assets", e)
        }
    }

    private fun findModelAssetPath(): String? {
        return try {
            val rootAssets = context.assets.list("").orEmpty()
            if (modelFileName in rootAssets) {
                return modelFileName
            }
            val modelDirAssets = context.assets.list("models").orEmpty()
            if (modelFileName in modelDirAssets) {
                return "models/$modelFileName"
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns whether the TFLite model interpreter is successfully loaded.
     */
    fun isModelLoaded(): Boolean = interpreter != null

    /**
     * Classifies the provided bitmap using the TFLite model, enhancing dim/low-quality images
     * and checking alternate orientations for portrait or uncertain photos.
     */
    fun classifyBanknote(bitmap: Bitmap, targetDenomination: Int = 0): ClassificationResult {
        val inter = interpreter
        if (inter == null) {
            return uncertainResult(
                reason = "The AI model file is missing from this build, so the note cannot be checked.",
                denomination = targetDenomination
            )
        }

        return try {
            val isPortrait = bitmap.height > (bitmap.width * 1.15f)
            val orientations = if (isPortrait) listOf(90f, 270f) else listOf(0f, 180f)

            var bestResult: ClassificationResult? = null
            val definiteResults = mutableListOf<ClassificationResult>()
            for (angle in orientations) {
                val oriented = ImagePreprocessor.rotateBitmap(bitmap, angle)
                val result = runSingleInference(inter, oriented, targetDenomination)
                if (oriented !== bitmap && !oriented.isRecycled) {
                    oriented.recycle()
                }
                if (bestResult == null || isBetterResult(result, bestResult)) {
                    bestResult = result
                }
                if (!result.isUncertain) {
                    definiteResults.add(result)
                    // Accept a confident upright/landscape result immediately without trying flipped angles.
                    if (!isPortrait && angle == 0f && (!result.isGenuine || result.confidence >= 0.90f)) {
                        break
                    }
                }
            }

            // If orientations strongly disagree on genuine vs suspect, do not guess Genuine.
            val hasGenuine = definiteResults.any { it.isGenuine }
            val hasCounterfeit = definiteResults.any { !it.isGenuine }
            if (hasGenuine && hasCounterfeit) {
                val suspectResult = definiteResults.first { !it.isGenuine }
                return uncertainResult(
                    reason = "Orientation check gave mixed signals. Try Cloud AI screening or inspect the note carefully by hand.",
                    denomination = suspectResult.denomination,
                    confidence = suspectResult.confidence,
                    probabilities = suspectResult.allProbabilities
                )
            }

            bestResult ?: uncertainResult(
                reason = "Could not analyse the photo. Please try again or verify with Cloud AI.",
                denomination = targetDenomination
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error running TFLite inference", e)
            uncertainResult(
                reason = "Something went wrong while analysing the photo. Please try again.",
                denomination = targetDenomination
            )
        }
    }

    private fun isBetterResult(candidate: ClassificationResult, current: ClassificationResult): Boolean {
        if (!candidate.isUncertain && current.isUncertain) return true
        if (candidate.isUncertain && !current.isUncertain) return false
        return candidate.confidence > current.confidence
    }

    private fun runSingleInference(
        inter: Interpreter,
        bitmap: Bitmap,
        targetDenomination: Int
    ): ClassificationResult {
        val scaled = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
        val byteBuffer = ByteBuffer.allocateDirect(1 * INPUT_SIZE * INPUT_SIZE * 3 * 4)
        byteBuffer.order(ByteOrder.nativeOrder())
        byteBuffer.rewind()

        val intValues = IntArray(INPUT_SIZE * INPUT_SIZE)
        scaled.getPixels(intValues, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)

        var pixelIdx = 0
        for (i in 0 until INPUT_SIZE) {
            for (j in 0 until INPUT_SIZE) {
                val pixel = intValues[pixelIdx++]
                val r = ((pixel shr 16) and 0xFF) / 255.0f
                val g = ((pixel shr 8) and 0xFF) / 255.0f
                val b = (pixel and 0xFF) / 255.0f
                byteBuffer.putFloat(r)
                byteBuffer.putFloat(g)
                byteBuffer.putFloat(b)
            }
        }

        val outputProbArray = Array(1) { FloatArray(CLASSES.size) }
        inter.run(byteBuffer, outputProbArray)
        if (scaled !== bitmap && !scaled.isRecycled) {
            scaled.recycle()
        }

        val rawOutputs = outputProbArray[0]
        val probabilities = if (rawOutputs.sum() in 0.95f..1.05f) {
            rawOutputs
        } else {
            softmax(rawOutputs)
        }

        val probMap = mutableMapOf<String, Float>()
        var maxIndex = 0
        var maxProb = probabilities[0]
        var secondProb = 0f
        for (idx in probabilities.indices) {
            val label = CLASSES[idx]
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

        val predictedLabel = CLASSES[maxIndex]
        val isGenuine = predictedLabel.startsWith("genuine")
        val denomination = if (predictedLabel.contains("200")) 200 else 100
        val margin = maxProb - secondProb
        Log.i(TAG, "target=$targetDenomination predicted=$predictedLabel (${(maxProb * 100).toInt()}%, margin=${(margin * 100).toInt()}%) probs=$probMap")

        if (targetDenomination in listOf(100, 200) && denomination != targetDenomination) {
            return uncertainResult(
                reason = "On-device model saw $denomination ETB, which does not match your selected $targetDenomination ETB. Try Cloud AI screening or switch denomination.",
                denomination = targetDenomination,
                confidence = maxProb,
                probabilities = probMap
            )
        }

        val requiredConfidence = if (isGenuine) MIN_CONFIDENCE_GENUINE else MIN_CONFIDENCE_COUNTERFEIT
        if (maxProb < requiredConfidence || margin < MIN_MARGIN) {
            val pct = (maxProb * 100).toInt()
            return uncertainResult(
                reason = "Only $pct% sure on-device. Try Cloud AI screening below or retake in brighter light.",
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
     * Computes the softmax probability distribution from raw model outputs.
     */
    private fun softmax(values: FloatArray): FloatArray {
        var max = Float.NEGATIVE_INFINITY
        for (v in values) {
            if (v > max) max = v
        }
        var sum = 0f
        val exp = FloatArray(values.size)
        for (i in values.indices) {
            exp[i] = kotlin.math.exp(values[i] - max)
            sum += exp[i]
        }
        for (i in values.indices) {
            exp[i] = if (sum > 0f) exp[i] / sum else 1f / values.size
        }
        return exp
    }

    /**
     * Creates an uncertain ClassificationResult with the given reason and metadata.
     */
    private fun uncertainResult(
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

    /**
     * Closes the TFLite interpreter and releases resources.
     */
    fun close() {
        synchronized(interpreterLock) {
            isClosed = true
            initScope.cancel()
            interpreter?.close()
            interpreter = null
        }
    }
}
